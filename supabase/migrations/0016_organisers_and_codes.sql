-- From the seed company's process list: organisers, codes, fuller farmer and farm details.
-- Everything here is additive.

-- 1. Organiser: the local contact who coordinates farmers for a field officer. No login.
create table organisers (
  id            uuid primary key,
  company_id    uuid not null references companies(id),
  code          text not null check (code ~ '^[0-9]{3}$'),
  name          text not null check (length(trim(name)) between 1 and 120),
  address1      text, address2 text,
  village_code  text check (village_code ~ '^[0-9]{2}$'),
  village       text not null,
  taluk         text,
  taluk_code    text check (taluk_code ~ '^[0-9]{2}$'),
  district_code text check (district_code ~ '^[0-9]{2}$'),
  district      text not null,
  state         text not null check (state in ('TN', 'MH', 'KA', 'AP', 'TS')),
  pincode       text check (pincode ~ '^[0-9]{6}$'),
  mobile        text check (mobile ~ '^[0-9]{10}$'),
  email         text check (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
  created_by    uuid not null references profiles(id),
  created_at    timestamptz not null default now(),
  unique (company_id, code)
);
alter table organisers enable row level security;
create index organisers_company on organisers (company_id);
-- Everyone in the company can see organisers; any staff member can add one; only admins change or remove.
create policy organiser_read on organisers for select to authenticated using (company_id = my_company());
create policy organiser_insert on organisers for insert to authenticated
  with check (company_id = my_company() and created_by = auth.uid());
create policy organiser_admin on organisers for all to authenticated
  using (company_id = my_company() and my_role() in ('owner', 'admin'))
  with check (company_id = my_company() and my_role() in ('owner', 'admin'));
grant select, insert, update, delete on organisers to authenticated;

-- 2. Farmer: code, address, location codes, email, and the organiser they work under.
alter table growers
  add column farmer_code   text check (farmer_code ~ '^[A-Z0-9]{6}$'),
  add column address1      text,
  add column address2      text,
  add column village_code  text check (village_code ~ '^[0-9]{2}$'),
  add column taluk         text,
  add column taluk_code    text check (taluk_code ~ '^[0-9]{2}$'),
  add column district_code text check (district_code ~ '^[0-9]{2}$'),
  add column pincode       text check (pincode ~ '^[0-9]{6}$'),
  add column email         text check (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
  add column organiser_id  uuid references organisers(id);
create unique index growers_farmer_code on growers (company_id, farmer_code) where farmer_code is not null;

-- 3. Farm: a photo. (The boundary column already exists.)
alter table plots add column photo_path text;

-- 4. Hybrid and parent line codes.
alter table hybrids
  add column code        text check (code ~ '^[0-9]{4}$'),
  add column female_code text check (female_code ~ '^[A-Z0-9]{4}$'),
  add column male_code   text check (male_code ~ '^[A-Z0-9]{4}$');
create unique index hybrids_code on hybrids (company_id, code) where code is not null;

-- 5. The long lot ID (rule R11) needs no change: lots.lot_code is plain text.

-- 6. Built-in stage days for the new crops. Drafts until the seed company confirms them.
create or replace function default_stage_days(c crop) returns jsonb
language sql immutable set search_path = public as $$
  select case c::text
    when 'tomato'       then '{"vegetative":[0,29],"crossing":[30,70],"preharvest":[71,84],"harvest":[85,120]}'::jsonb
    when 'chilli'       then '{"vegetative":[0,39],"crossing":[40,85],"preharvest":[86,94],"harvest":[95,150]}'::jsonb
    when 'okra'         then '{"vegetative":[0,39],"crossing":[40,74],"preharvest":[75,79],"harvest":[80,115]}'::jsonb
    when 'watermelon'   then '{"vegetative":[0,34],"crossing":[35,60],"preharvest":[61,80],"harvest":[81,110]}'::jsonb
    when 'cucumber'     then '{"vegetative":[0,29],"crossing":[30,55],"preharvest":[56,75],"harvest":[76,100]}'::jsonb
    when 'bitter_gourd' then '{"vegetative":[0,39],"crossing":[40,75],"preharvest":[76,90],"harvest":[91,130]}'::jsonb
    when 'ridge_gourd'  then '{"vegetative":[0,39],"crossing":[40,75],"preharvest":[76,95],"harvest":[96,135]}'::jsonb
    when 'snake_gourd'  then '{"vegetative":[0,39],"crossing":[40,75],"preharvest":[76,95],"harvest":[96,135]}'::jsonb
    when 'onion'        then '{"vegetative":[0,59],"crossing":[60,100],"preharvest":[101,120],"harvest":[121,150]}'::jsonb
    when 'capsicum'     then '{"vegetative":[0,39],"crossing":[40,85],"preharvest":[86,94],"harvest":[95,150]}'::jsonb
    when 'sweet_corn'   then '{"vegetative":[0,44],"crossing":[45,65],"preharvest":[66,85],"harvest":[86,110]}'::jsonb
  end
$$;

-- 7. Area units: guntas and cents join acres and hectares. Still one unit per company, set by an admin.
create or replace function update_company_settings(p_name text, p_area_unit text, p_selfie_mode text)
returns void language plpgsql security definer set search_path = public as $$
declare c companies;
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  select * into c from companies where id = my_company();
  if length(trim(coalesce(p_name, ''))) = 0 or length(p_name) > 80 then
    raise exception 'Enter a company name, 80 letters or fewer';
  end if;
  if p_area_unit not in ('acre', 'hectare', 'gunta', 'cent') then raise exception 'Unit must be acre, hectare, gunta or cent'; end if;
  if p_selfie_mode not in ('every_visit', 'first_of_day', 'off') then raise exception 'Unknown selfie setting'; end if;
  if p_area_unit <> c.area_unit and exists (select 1 from plots where company_id = c.id) then
    raise exception 'The area unit is fixed once plots exist';
  end if;
  update companies
     set name = trim(p_name), area_unit = p_area_unit,
         settings = settings || jsonb_build_object('selfie_mode', p_selfie_mode)
   where id = c.id;
  insert into audit_log (company_id, actor_id, entity, entity_id, field, old_value, new_value)
  values (c.id, auth.uid(), 'company', c.id, 'settings',
          c.name || ' / ' || c.area_unit || ' / ' || coalesce(c.settings->>'selfie_mode', 'every_visit'),
          trim(p_name) || ' / ' || p_area_unit || ' / ' || p_selfie_mode);
end
$$;
