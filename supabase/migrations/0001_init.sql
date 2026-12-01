-- cropgrowth: initial schema (draft, not yet run against a live database)
-- Rules: every table has company_id; IDs are UUIDs made on the phone;
-- changes are additive only; row-level security on every table.

create type user_role      as enum ('owner', 'admin', 'manager', 'officer');
create type user_status    as enum ('invited', 'active', 'revoked');
create type crop           as enum ('tomato', 'chilli', 'okra');
create type parent_kind    as enum ('female', 'male');
create type pollination    as enum ('hand', 'male_sterile_genetic', 'male_sterile_cytoplasmic');
create type condition3     as enum ('good', 'fair', 'poor');
create type lot_status     as enum ('active', 'harvested', 'received', 'tested');
create type lab_outcome    as enum ('pass', 'fail');

-- ---------- Companies and people ----------
create table companies (
  id                 uuid primary key default gen_random_uuid(),
  name               text not null,
  plan               text not null default 'pilot',
  officer_seat_limit int  not null default 10,
  admin_seat_limit   int  not null default 1,
  area_unit          text not null default 'acre',
  created_at         timestamptz not null default now()
);

create table territories (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  state      text not null,
  cluster    text not null,
  created_at timestamptz not null default now()
);

-- One row per signed-in person. id matches auth.users.id.
create table profiles (
  id             uuid primary key references auth.users(id),
  company_id     uuid not null references companies(id),
  email          text not null,
  role           user_role   not null default 'officer',
  status         user_status not null default 'invited',
  territory_id   uuid references territories(id),
  device_id      text,                       -- the one phone this account may use
  device_changes int not null default 0,     -- counted for the licence guardrail
  created_at     timestamptz not null default now(),
  unique (company_id, email)
);

-- ---------- Master data (admin) ----------
create table hybrids (
  id          uuid primary key default gen_random_uuid(),
  company_id  uuid not null references companies(id),
  crop        crop not null,
  name        text not null,
  method      pollination not null default 'hand',
  created_at  timestamptz not null default now(),
  unique (company_id, name)
);

create table parent_lots (
  id          uuid primary key default gen_random_uuid(),
  company_id  uuid not null references companies(id),
  hybrid_id   uuid not null references hybrids(id),
  kind        parent_kind not null,
  lot_number  text not null,
  created_at  timestamptz not null default now(),
  unique (company_id, lot_number)
);

-- Admin defaults per crop: stage day ranges, required flags, lists, tips.
create table crop_templates (
  id          uuid primary key default gen_random_uuid(),
  company_id  uuid not null references companies(id),
  crop        crop not null,
  stage_days  jsonb not null,                -- {"crossing":[30,70], ...}
  field_flags jsonb not null default '{}',   -- {"X08":"O", ...} overrides of spec/fields.csv
  settings    jsonb not null default '{}',   -- sample_plants, gps_tolerance_m, selfie mode, tips
  updated_at  timestamptz not null default now(),
  unique (company_id, crop)
);

-- ---------- Field records ----------
create table growers (
  id           uuid primary key,
  company_id   uuid not null references companies(id),
  territory_id uuid references territories(id),
  name         text not null,
  village      text not null,
  district     text not null,
  state        text not null,
  phone        text,
  consent      boolean not null,
  consent_at   timestamptz,
  created_by   uuid not null references profiles(id),
  created_at   timestamptz not null default now(),
  check (consent)
);

create table grower_officers (
  company_id uuid not null references companies(id),
  grower_id  uuid not null references growers(id),
  officer_id uuid not null references profiles(id),
  primary key (grower_id, officer_id)
);

create table plots (
  id            uuid primary key,
  company_id    uuid not null references companies(id),
  grower_id     uuid not null references growers(id),
  name          text not null,
  pin_lat       double precision not null,
  pin_lng       double precision not null,
  pin_accuracy_m real,
  boundary      jsonb,                       -- optional list of [lat, lng]
  area          numeric(10,2) not null check (area > 0),
  soil          text not null,
  irrigation    text not null,
  previous_crop text,
  created_by    uuid not null references profiles(id),
  created_at    timestamptz not null default now(),
  unique (grower_id, name)
);

create table lots (
  id                   uuid primary key,
  company_id           uuid not null references companies(id),
  plot_id              uuid not null references plots(id),
  hybrid_id            uuid not null references hybrids(id),
  lot_code             text not null,
  season               text not null,
  year                 int  not null,
  female_parent_lot_id uuid not null references parent_lots(id),
  male_parent_lot_id   uuid not null references parent_lots(id),
  female_seed_g        numeric(10,2) not null check (female_seed_g > 0),
  male_seed_g          numeric(10,2) not null check (male_seed_g > 0),
  contracted_area      numeric(10,2) not null check (contracted_area > 0),
  expected_yield_kg    numeric(10,2),
  day0                 date,                 -- transplant (tomato, chilli) or sowing (okra)
  stage_days           jsonb,                -- per-lot override of the template; null = use template
  sample_plants        int not null default 10,
  status               lot_status not null default 'active',
  created_by           uuid not null references profiles(id),
  created_at           timestamptz not null default now(),
  unique (company_id, lot_code)
);

create table visits (
  id              uuid primary key,
  company_id      uuid not null references companies(id),
  lot_id          uuid not null references lots(id),
  officer_id      uuid not null references profiles(id),
  visited_at      timestamptz not null,
  lat             double precision,
  lng             double precision,
  accuracy_m      real,
  on_site         boolean,
  stage           text not null,
  suggested_stage text,
  override_reason text,
  crop_condition  condition3 not null,
  data            jsonb not null default '{}',  -- stage fields keyed by field ID, e.g. {"X05":140,"X06":62}
  selfie_path     text,
  synced_at       timestamptz not null default now(),
  check (stage = suggested_stage or suggested_stage is null or override_reason is not null)
);

create table visit_photos (
  id         uuid primary key,
  company_id uuid not null references companies(id),
  visit_id   uuid not null references visits(id),
  path       text not null,
  created_at timestamptz not null default now()
);

create table notes (
  id         uuid primary key,
  company_id uuid not null references companies(id),
  visit_id   uuid not null references visits(id),
  category   text not null,
  body       text not null,
  created_at timestamptz not null default now()
);

create table pickings (
  id          uuid primary key,
  company_id  uuid not null references companies(id),
  lot_id      uuid not null references lots(id),
  picking_no  int  not null,
  picked_on   date not null,
  fruit_kg    numeric(10,2) not null check (fruit_kg > 0),
  tagged_only boolean not null,
  quality     condition3,
  created_by  uuid not null references profiles(id),
  created_at  timestamptz not null default now(),
  unique (lot_id, picking_no)
);

create table seed_receipts (
  id            uuid primary key,
  company_id    uuid not null references companies(id),
  lot_id        uuid not null references lots(id),
  received_at   text not null,               -- 'farm' or 'company_point'
  received_on   date not null,
  seed_kg       numeric(10,2) not null check (seed_kg > 0),
  moisture_pct  numeric(5,2)  not null check (moisture_pct between 0 and 100),
  method        text,
  ferment_hours numeric(5,1),
  created_by    uuid not null references profiles(id),
  created_at    timestamptz not null default now()
);

create table lab_results (
  id              uuid primary key default gen_random_uuid(),
  company_id      uuid not null references companies(id),
  lot_id          uuid not null references lots(id),
  germination_pct numeric(5,2) not null check (germination_pct between 0 and 100),
  purity_pct      numeric(5,2) not null check (purity_pct between 0 and 100),
  result          lab_outcome not null,
  tested_on       date not null,
  remarks         text,
  created_by      uuid not null references profiles(id),
  created_at      timestamptz not null default now()
);

-- ---------- Rule builder, flags, audit ----------
create table rules (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  crop       crop,                           -- null = all crops
  stage      text,                           -- null = any stage
  field_id   text not null,                  -- an id from spec/fields.csv, or 'day'
  comparison text not null,                  -- is, is_not, below, above, is_empty, same_2_visits
  value      text,
  action     text not null,                  -- message, flag_lot, require_field, bring_visit_forward
  action_arg text,
  enabled    boolean not null default false, -- off until tested
  priority   int not null default 0,
  updated_by uuid references profiles(id),
  updated_at timestamptz not null default now()
);

create table flags (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  lot_id     uuid references lots(id),
  visit_id   uuid references visits(id),
  rule_id    uuid references rules(id),
  kind       text not null,                  -- rule, sharing, workload, off_site
  message    text not null,
  resolved   boolean not null default false,
  created_at timestamptz not null default now()
);

create table audit_log (
  id         bigint generated always as identity primary key,
  company_id uuid not null references companies(id),
  actor_id   uuid references profiles(id),
  entity     text not null,
  entity_id  uuid,
  field      text,
  old_value  text,
  new_value  text,
  at         timestamptz not null default now()
);

create index on growers (company_id, territory_id);
create index on plots (grower_id);
create index on lots (company_id, status);
create index on visits (lot_id, visited_at desc);
create index on visits (officer_id, visited_at desc);
create index on flags (company_id, resolved);

-- ---------- Calculations (same worked examples as spec/rules.md) ----------
-- R5: fruit set %. 62 of 140 -> 44.3
create function fruit_set_pct(fruits_set int, flowers_tagged int) returns numeric
language sql immutable as $$
  select case when flowers_tagged is null or flowers_tagged = 0 then null
              else round(fruits_set::numeric / flowers_tagged * 100, 1) end
$$;

-- R6: yield against estimate. 18 of 24 -> 75
create function yield_pct(received_kg numeric, estimate_kg numeric) returns numeric
language sql immutable as $$
  select case when estimate_kg is null or estimate_kg = 0 then null
              else round(received_kg / estimate_kg * 100, 0) end
$$;

-- ---------- Licence guardrail: seat limit enforced by the server ----------
create function enforce_seat_limit() returns trigger
language plpgsql as $$
declare
  used  int;
  seats int;
begin
  if new.status = 'revoked' then
    return new;
  end if;
  if new.role = 'officer' then
    select officer_seat_limit into seats from companies where id = new.company_id;
    select count(*) into used from profiles
      where company_id = new.company_id and role = 'officer'
        and status <> 'revoked' and id <> new.id;
  elsif new.role in ('admin', 'manager') then
    select admin_seat_limit into seats from companies where id = new.company_id;
    select count(*) into used from profiles
      where company_id = new.company_id and role in ('admin', 'manager')
        and status <> 'revoked' and id <> new.id;
  else
    return new;
  end if;
  if used >= seats then
    raise exception 'Seat limit reached for this plan';
  end if;
  return new;
end
$$;

create trigger profiles_seat_limit
  before insert or update of role, status on profiles
  for each row execute function enforce_seat_limit();

-- ---------- Row-level security ----------
create function my_company() returns uuid
language sql stable security definer set search_path = public as $$
  select company_id from profiles where id = auth.uid() and status = 'active'
$$;

create function my_role() returns user_role
language sql stable security definer set search_path = public as $$
  select role from profiles where id = auth.uid() and status = 'active'
$$;

-- Company isolation on every table: a user reads and writes only their company's rows.
do $$
declare t text;
begin
  foreach t in array array[
    'territories','profiles','hybrids','parent_lots','crop_templates','growers',
    'grower_officers','plots','lots','visits','visit_photos','notes','pickings',
    'seed_receipts','lab_results','rules','flags','audit_log']
  loop
    execute format('alter table %I enable row level security', t);
    execute format(
      'create policy company_read on %I for select using (company_id = my_company())', t);
  end loop;

  -- Admin-only tables: only admins change master data, users, templates and rules.
  foreach t in array array[
    'territories','profiles','hybrids','parent_lots','crop_templates',
    'grower_officers','rules','lab_results']
  loop
    execute format(
      'create policy admin_write on %I for all
         using (company_id = my_company() and my_role() in (''owner'',''admin''))
         with check (company_id = my_company() and my_role() in (''owner'',''admin''))', t);
  end loop;

  -- Field tables: officers and managers add records for their own company.
  foreach t in array array[
    'growers','plots','lots','visit_photos','notes','pickings','seed_receipts']
  loop
    execute format(
      'create policy field_insert on %I for insert
         with check (company_id = my_company() and my_role() in (''officer'',''manager''))', t);
  end loop;
end
$$;

alter table companies enable row level security;
create policy own_company on companies for select using (id = my_company());

-- A visit is written only by its author. Admins cannot record visits.
create policy visit_insert on visits for insert
  with check (company_id = my_company() and officer_id = auth.uid()
              and my_role() in ('officer', 'manager'));

-- To do next: narrow officer reads to assigned growers (grower_officers),
-- device binding check at sign-in, sharing and workload flags, owner console views.
