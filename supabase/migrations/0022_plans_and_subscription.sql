-- Plans with their quotas in one place, subscriptions, and two rules moved off the website.
--  * plans: the one list of prices and quotas. The public pricing page, the Companies page,
--    the seat check, the daily limits and the storage check all read it.
--  * A company can be used during its trial, while its subscription is paid up, and for a grace
--    period of 10 business days after either ends (rule R16). A reminder email is queued for its
--    admins every other day of the grace period (rule R17).
--  * Photo storage is checked against the plan before each upload.
--  * Stage, area in the company's unit and the past ratio now come from SQL only (hard rule 6);
--    the Insights page used to work them out again in the browser.
-- All additive. lot_outlook() is lot_projection() with three more columns; the old name still works.

create function india_today() returns date language sql stable set search_path = public as $$
  select (now() at time zone 'Asia/Kolkata')::date
$$;

-- ---------- Plans ----------
-- No company_id: this is the product's own price list, the same for everyone (like faqs).
create table plans (
  key                text primary key check (key ~ '^[a-z_]{2,20}$'),
  label              text not null check (length(label) between 2 and 30),
  sort               int  not null default 0,
  public             boolean not null default true,      -- shown on the pricing page
  needs_subscription boolean not null default true,      -- false: never expires (our own pilot plan)
  price_inr          int check (price_inr >= 0),
  period             text not null check (period in ('season', 'year', 'none')),
  note               text check (length(note) <= 80),
  admin_seats        int not null check (admin_seats >= 1),
  officer_seats      int not null check (officer_seats >= 1),
  storage_gb         int not null check (storage_gb >= 1),
  visits_per_day     int not null check (visits_per_day between 1 and 1000),
  photos_per_visit   int not null check (photos_per_visit between 1 and 50),
  max_photo_mb       int not null check (max_photo_mb = 5),   -- the storage buckets enforce 5 MB for everyone
  trial_days         int not null default 30 check (trial_days between 0 and 365),
  grace_days         int not null default 10 check (grace_days between 0 and 60)   -- business days, Monday to Friday
);
alter table plans enable row level security;
create policy plan_read on plans for select to anon, authenticated using (true);
grant select on plans to anon, authenticated;
insert into plans (key, label, sort, public, needs_subscription, price_inr, period, note, admin_seats, officer_seats, storage_gb, visits_per_day, photos_per_visit, max_photo_mb) values
  ('pilot',    'Pilot',    0, false, false, null,   'none',   'Internal use',                    1, 10, 5,   100, 12, 5),
  ('seasonal', 'Seasonal', 1, true,  true,  5000,   'season', 'Try one season after your trial', 1, 3,  5,   100, 12, 5),
  ('starter',  'Starter',  2, true,  true,  108000, 'year',   '₹9,000 a month, billed yearly',   1, 10, 25,  100, 12, 5),
  ('growth',   'Growth',   3, true,  true,  300000, 'year',   'For larger teams',                2, 50, 120, 100, 12, 5);

-- ---------- Each company is on exactly one plan ----------
alter table companies add constraint companies_plan_fk foreign key (plan) references plans(key);
alter table companies add column trial_ends_on date not null default ((now() at time zone 'Asia/Kolkata')::date + 30);
alter table companies add column paid_until date;

-- R16. Can this company use the product on a given day?
-- Business days are Monday to Friday. Public holidays are not counted out.
create function add_business_days(d date, n int) returns date language sql immutable set search_path = public as $$
  select coalesce((select max(x) from (
    select g::date as x from generate_series(d + 1, d + n * 2 + 7, interval '1 day') g where extract(isodow from g) < 6 order by g limit n) s), d)
$$;

create function access_state_on(p_company uuid, p_day date) returns text
language sql stable security definer set search_path = public as $$
  select case
    when c.suspended then 'suspended'
    when not pl.needs_subscription then 'active'
    when c.paid_until >= p_day then 'active'
    when c.trial_ends_on >= p_day then 'trial'
    when p_day <= add_business_days(greatest(coalesce(c.paid_until, c.trial_ends_on), c.trial_ends_on), pl.grace_days) then 'grace'
    when c.paid_until is not null then 'plan_ended'
    else 'trial_ended' end
  from companies c join plans pl on pl.key = c.plan where c.id = p_company
$$;
create function access_state(p_company uuid) returns text
language sql stable security definer set search_path = public as $$
  select access_state_on(p_company, india_today())
$$;
revoke execute on function access_state_on(uuid, date) from public, anon, authenticated;
revoke execute on function access_state(uuid) from public, anon, authenticated;

-- Every access rule goes through these two. Once the grace period is over, a company loses access the
-- same way a suspended one does: admins and officers alike, website and phone.
create or replace function my_company() returns uuid
language sql stable security definer set search_path = public as $$
  select p.company_id from profiles p
  where p.id = auth.uid() and p.status = 'active' and access_state(p.company_id) in ('active', 'trial', 'grace')
$$;
create or replace function my_role() returns user_role
language sql stable security definer set search_path = public as $$
  select p.role from profiles p
  where p.id = auth.uid() and p.status = 'active' and access_state(p.company_id) in ('active', 'trial', 'grace')
$$;

-- ---------- Storage used, counted at most once every 10 minutes ----------
create table company_usage (
  company_id    uuid primary key references companies(id),
  storage_bytes bigint not null default 0,
  counted_at    timestamptz not null default 'epoch'
);
alter table company_usage enable row level security;
create policy usage_read on company_usage for select to authenticated using (company_id = (select my_company()));
grant select on company_usage to authenticated;

create function storage_bytes_now(p_company uuid) returns bigint
language plpgsql security definer set search_path = public as $$
declare u company_usage; n bigint;
begin
  select * into u from company_usage where company_id = p_company;
  if found and u.counted_at > now() - interval '10 minutes' then return u.storage_bytes; end if;
  select coalesce(sum((o.metadata->>'size')::bigint), 0) into n from storage.objects o
   where o.bucket_id in ('visit-photos', 'visit-selfies') and o.name like p_company::text || '/%';
  insert into company_usage (company_id, storage_bytes, counted_at) values (p_company, n, now())
    on conflict (company_id) do update set storage_bytes = excluded.storage_bytes, counted_at = excluded.counted_at;
  return n;
end
$$;
revoke execute on function storage_bytes_now(uuid) from public, anon, authenticated;

create function storage_has_room() returns boolean
language sql security definer set search_path = public as $$
  select storage_bytes_now(c.id) < pl.storage_gb::bigint * 1073741824
  from companies c join plans pl on pl.key = c.plan where c.id = my_company()
$$;
revoke execute on function storage_has_room() from public, anon;
grant execute on function storage_has_room() to authenticated;
-- A second rule on top of the existing upload rules: no upload once the plan's storage is full.
create policy photos_quota on storage.objects as restrictive for insert to authenticated
  with check (bucket_id not in ('visit-photos', 'visit-selfies') or (select storage_has_room()));

-- ---------- What the signed-in person's company may do: for the website and the phone ----------
-- Works even when access has ended, so the screen can say why.
create function my_access() returns jsonb
language plpgsql security definer set search_path = public as $$
declare p profiles; c companies; pl plans; st text; ended date; grace_end date;
begin
  select * into p from profiles where id = auth.uid();
  if not found then return null; end if;
  select * into c from companies where id = p.company_id;
  select * into pl from plans where key = c.plan;
  st := access_state(c.id);
  ended := greatest(coalesce(c.paid_until, c.trial_ends_on), c.trial_ends_on);
  grace_end := add_business_days(ended, pl.grace_days);
  return jsonb_build_object(
    'state', st, 'account', p.status, 'role', p.role, 'company', c.name, 'plan', pl.key, 'plan_label', pl.label,
    'suspended', c.suspended, 'needs_subscription', pl.needs_subscription, 'trial_ends_on', c.trial_ends_on, 'paid_until', c.paid_until,
    'grace_days', pl.grace_days, 'ended_on', ended, 'grace_ends_on', grace_end,
    'days_left', case st when 'trial' then c.trial_ends_on - india_today() when 'active' then c.paid_until - india_today() when 'grace' then grace_end - india_today() end,
    'admin_seats', c.admin_seat_limit, 'officer_seats', c.officer_seat_limit,
    'admins_used', seats_used(c.id, false), 'officers_used', seats_used(c.id, true),
    'storage_gb', pl.storage_gb, 'storage_bytes', storage_bytes_now(c.id),
    'storage_full', storage_bytes_now(c.id) >= pl.storage_gb::bigint * 1073741824,
    'visits_per_day', coalesce((c.settings->>'daily_visit_limit')::int, pl.visits_per_day),
    'photos_per_visit', pl.photos_per_visit, 'max_photo_mb', pl.max_photo_mb);
end
$$;
revoke execute on function my_access() from public, anon;
grant execute on function my_access() to authenticated;

-- ---------- Product owner: put a company on a plan and record its trial and paid-up dates ----------
-- Seats start from the plan. The owner can still change seats for one company on the Companies page.
create function sa_set_plan(p_company uuid, p_plan text, p_trial_ends_on date, p_paid_until date) returns void
language plpgsql security definer set search_path = public as $$
declare pl plans; old companies;
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  select * into pl from plans where key = p_plan;
  if not found then raise exception 'Plan not found'; end if;
  select * into old from companies where id = p_company;
  if not found then raise exception 'Company not found'; end if;
  if p_trial_ends_on is null then raise exception 'Trial end date is needed'; end if;
  update companies set plan = pl.key, trial_ends_on = p_trial_ends_on, paid_until = p_paid_until,
         officer_seat_limit = case when old.plan = pl.key then officer_seat_limit else pl.officer_seats end,
         admin_seat_limit   = case when old.plan = pl.key then admin_seat_limit   else pl.admin_seats end
   where id = p_company;
end
$$;
revoke execute on function sa_set_plan(uuid, text, date, date) from public, anon;
grant execute on function sa_set_plan(uuid, text, date, date) to authenticated;

create function sa_subscriptions() returns table (
  id uuid, plan text, trial_ends_on date, paid_until date, state text, storage_bytes bigint, storage_gb int)
language plpgsql security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query select c.id, c.plan, c.trial_ends_on, c.paid_until, access_state(c.id), storage_bytes_now(c.id), pl.storage_gb
               from companies c join plans pl on pl.key = c.plan;
end
$$;
revoke execute on function sa_subscriptions() from public, anon;
grant execute on function sa_subscriptions() to authenticated;

-- ---------- Daily limits now come from the plan ----------
create or replace function visit_limits() returns trigger language plpgsql security definer set search_path = public as $$
declare cap int; n int; day_start timestamptz;
begin
  select coalesce((c.settings->>'daily_visit_limit')::int, pl.visits_per_day, 100) into cap
    from companies c join plans pl on pl.key = c.plan where c.id = new.company_id;
  day_start := (date_trunc('day', new.visited_at at time zone 'Asia/Kolkata')) at time zone 'Asia/Kolkata';
  select count(*) into n from visits v where v.officer_id = new.officer_id and v.visited_at >= day_start and v.visited_at < day_start + interval '1 day';
  if n >= coalesce(cap, 100) then raise exception 'Daily visit limit reached'; end if;
  return new;
end
$$;
create or replace function visit_photo_limits() returns trigger language plpgsql security definer set search_path = public as $$
declare cap int;
begin
  select pl.photos_per_visit into cap from companies c join plans pl on pl.key = c.plan where c.id = new.company_id;
  if (select count(*) from visit_photos p where p.visit_id = new.visit_id) >= coalesce(cap, 12) then raise exception 'Photo limit for this visit reached'; end if;
  if length(new.path) > 200 or position(new.company_id::text || '/' in new.path) <> 1 then raise exception 'Photo path is not valid'; end if;
  return new;
end
$$;

-- ---------- Rules R12 and R14 in one place ----------
create function area_unit_m2(unit text) returns numeric language sql immutable set search_path = public as $$
  select case unit when 'acre' then 4046.8564224 when 'gunta' then 101.17141056 when 'cent' then 40.468564224 when 'hectare' then 10000 end::numeric
$$;

-- The past ratio per crop: seed received over seed expected, from finished lots and uploaded past results.
create function crop_ratios() returns table (crop text, records int, ratio numeric)
language sql stable security invoker set search_path = public as $$
  select x.crop, count(*)::int, sum(x.received) / nullif(sum(x.expected), 0) from (
    select h.crop::text as crop, l.expected_yield_kg as expected, r.kg as received
    from lots l join hybrids h on h.id = l.hybrid_id
    join (select lot_id, sum(seed_kg) as kg from seed_receipts group by lot_id) r on r.lot_id = l.id
    where l.expected_yield_kg > 0
    union all
    select pr.crop::text, pr.expected_kg, pr.received_kg from past_results pr where pr.expected_kg > 0 and pr.received_kg is not null
  ) x group by x.crop
$$;
revoke execute on function crop_ratios() from public, anon;
grant execute on function crop_ratios() to authenticated;

-- R13 and R14, with the stage and the walked area in the company's own unit.
create function lot_outlook() returns table (
  id uuid, lot_code text, season text, year int, crop text, hybrid_id uuid, hybrid text, grower text, state text, status text,
  day0 date, contracted_area numeric, declared_area numeric, walked_area_m2 numeric,
  expected_kg numeric, estimate_kg numeric, received_kg numeric, fruit_set numeric,
  projected_kg numeric, basis text, crossing_from date, preharvest_from date, harvest_from date, harvest_to date,
  stage text, walked_area numeric, area_unit text)
language sql stable security invoker set search_path = public as $$
  with base as (
    select l.id, l.lot_code, l.season, l.year, h.crop, l.hybrid_id, h.name as hybrid, g.name as grower, g.state, l.status::text as status,
           l.day0, l.contracted_area, p.area as declared_area, boundary_area_m2(p.boundary) as walked, c.area_unit,
           l.expected_yield_kg as expected,
           coalesce(l.stage_days, (select nullif(t.stage_days, '{}'::jsonb) from crop_templates t where t.company_id = l.company_id and t.crop = h.crop), default_stage_days(h.crop)) as sd
    from lots l join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id join hybrids h on h.id = l.hybrid_id join companies c on c.id = l.company_id
  ), est as (
    select distinct on (v.lot_id) v.lot_id, (v.data->>'PH02')::numeric as est,
           case when v.data->>'PH03' ~ '^\d{4}-\d{2}-\d{2}$' then (v.data->>'PH03')::date end as first_pick
    from visits v where jsonb_typeof(v.data->'PH02') = 'number' order by v.lot_id, v.visited_at desc
  ), fs as (
    select distinct on (v.lot_id) v.lot_id, fruit_set_pct((v.data->>'X06')::int, (v.data->>'X05')::int) as pct
    from visits v where jsonb_typeof(v.data->'X05') = 'number' and jsonb_typeof(v.data->'X06') = 'number' order by v.lot_id, v.visited_at desc
  ), rec as (
    select r.lot_id, sum(r.seed_kg) as kg from seed_receipts r group by r.lot_id
  ), hist as (
    select cr.crop, cr.ratio, cr.records as n from crop_ratios() cr
  )
  select b.id, b.lot_code, b.season, b.year, b.crop::text, b.hybrid_id, b.hybrid, b.grower, b.state, b.status,
         b.day0, b.contracted_area, b.declared_area, b.walked,
         b.expected, est.est, rec.kg, fs.pct,
         round(case when rec.kg is not null then rec.kg
                    when est.est is not null then est.est
                    when hist.n >= 3 and hist.ratio is not null then b.expected * hist.ratio
                    else b.expected end, 1),
         case when rec.kg is not null then 'received' when est.est is not null then 'estimate'
              when hist.n >= 3 and hist.ratio is not null and b.expected is not null then 'history'
              when b.expected is not null then 'expected' end,
         b.day0 + (b.sd->'crossing'->>0)::int, b.day0 + (b.sd->'preharvest'->>0)::int,
         coalesce(est.first_pick, b.day0 + (b.sd->'harvest'->>0)::int), b.day0 + (b.sd->'harvest'->>1)::int,
         case when b.status <> 'active' then 'closed' else stage_for_day(b.sd, india_today() - b.day0) end,
         round(b.walked / area_unit_m2(b.area_unit), 2), b.area_unit
  from base b left join est on est.lot_id = b.id left join fs on fs.lot_id = b.id left join rec on rec.lot_id = b.id left join hist on hist.crop = b.crop::text
$$;
revoke execute on function lot_outlook() from public, anon;
grant execute on function lot_outlook() to authenticated;

-- The old name keeps its columns and now reads the new function, so there is one implementation.
create or replace function lot_projection() returns table (
  id uuid, lot_code text, season text, year int, crop text, hybrid_id uuid, hybrid text, grower text, state text, status text,
  day0 date, contracted_area numeric, declared_area numeric, walked_area_m2 numeric,
  expected_kg numeric, estimate_kg numeric, received_kg numeric, fruit_set numeric,
  projected_kg numeric, basis text, crossing_from date, preharvest_from date, harvest_from date, harvest_to date)
language sql stable security invoker set search_path = public as $$
  select o.id, o.lot_code, o.season, o.year, o.crop, o.hybrid_id, o.hybrid, o.grower, o.state, o.status,
         o.day0, o.contracted_area, o.declared_area, o.walked_area_m2, o.expected_kg, o.estimate_kg, o.received_kg, o.fruit_set,
         o.projected_kg, o.basis, o.crossing_from, o.preharvest_from, o.harvest_from, o.harvest_to
  from lot_outlook() o
$$;

-- ---------- R17. Reminder emails during the grace period ----------
-- One row per email to send. A daily job fills it; a sender (not built yet) empties it.
create table email_outbox (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  to_email   text not null,
  kind       text not null check (kind in ('grace_reminder')),
  due_on     date not null,
  subject    text not null,
  body       text not null,
  created_at timestamptz not null default now(),
  sent_at    timestamptz,
  unique (company_id, to_email, kind, due_on)
);
alter table email_outbox enable row level security;   -- no policies: only the functions below touch it

-- Queues a reminder for each active owner and admin on day 1, 3, 5 ... after access ended, while in grace.
-- Safe to run twice on the same day.
create function queue_reminders(p_day date default india_today()) returns int
language plpgsql security definer set search_path = public as $$
declare n int;
begin
  insert into email_outbox (company_id, to_email, kind, due_on, subject, body)
  select c.id, p.email, 'grace_reminder', p_day, 'Your Cropgrowth ' || e.what || ' has ended',
         format(E'Your %s ended on %s.\nYour team can work until %s.\nAfter that, sign-in stops for everyone.\nTo keep going, choose a plan.\nWrite to us from the Cropgrowth website.',
                e.what, to_char(e.ended, 'FMDD Mon YYYY'), to_char(add_business_days(e.ended, pl.grace_days), 'FMDD Mon YYYY'))
  from companies c join plans pl on pl.key = c.plan
  cross join lateral (select greatest(coalesce(c.paid_until, c.trial_ends_on), c.trial_ends_on) as ended,
                             case when c.paid_until is null then 'trial' else 'plan' end as what) e
  join profiles p on p.company_id = c.id and p.role in ('owner', 'admin') and p.status = 'active'
  where access_state_on(c.id, p_day) = 'grace' and (p_day - e.ended) % 2 = 1
  on conflict do nothing;
  get diagnostics n = row_count;
  return n;
end
$$;
revoke execute on function queue_reminders(date) from public, anon, authenticated;

create function sa_outbox() returns table (id uuid, company text, to_email text, due_on date, subject text, body text, sent_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query select o.id, c.name, o.to_email, o.due_on, o.subject, o.body, o.sent_at
               from email_outbox o join companies c on c.id = o.company_id order by o.due_on desc, c.name limit 200;
end
$$;
create function sa_mark_email_sent(p_id uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  update email_outbox set sent_at = now() where id = p_id and sent_at is null;
end
$$;
revoke execute on function sa_outbox() from public, anon;
revoke execute on function sa_mark_email_sent(uuid) from public, anon;
grant execute on function sa_outbox() to authenticated;
grant execute on function sa_mark_email_sent(uuid) to authenticated;
