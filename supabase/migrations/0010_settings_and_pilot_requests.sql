-- Company settings an admin may change, and pilot requests from the public website.

create function update_company_settings(p_name text, p_area_unit text, p_selfie_mode text)
returns void language plpgsql security definer set search_path = public as $$
declare c companies;
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  select * into c from companies where id = my_company();
  if length(trim(coalesce(p_name, ''))) = 0 or length(p_name) > 80 then
    raise exception 'Enter a company name, 80 letters or fewer';
  end if;
  if p_area_unit not in ('acre', 'hectare') then raise exception 'Unit must be acre or hectare'; end if;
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
revoke execute on function update_company_settings(text, text, text) from public, anon;
grant execute on function update_company_settings(text, text, text) to authenticated;

-- Anyone may send a pilot request. Only the product owner can read them.
create table pilot_requests (
  id         uuid primary key default gen_random_uuid(),
  name       text not null check (length(name) between 1 and 80),
  company    text not null check (length(company) between 1 and 120),
  email      text not null check (email ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' and length(email) <= 160),
  officers   int check (officers between 1 and 100000),
  message    text check (length(message) <= 1000),
  created_at timestamptz not null default now()
);
alter table pilot_requests enable row level security;
create policy pilot_request_send on pilot_requests for insert to anon, authenticated with check (true);
grant insert on pilot_requests to anon, authenticated;

create function sa_pilot_requests() returns setof pilot_requests
language plpgsql stable security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query select * from pilot_requests order by created_at desc limit 200;
end
$$;
revoke execute on function sa_pilot_requests() from public, anon;
grant execute on function sa_pilot_requests() to authenticated;
