-- Seed distribution, production targets, area from the boundary, crop calendar and projections.
-- Rules R12 to R15 in spec/rules.md. Fixed sums only; no AI. All additive.

alter table lots add column seed_issued_on date;
alter table parent_lots add column quantity_g numeric check (quantity_g >= 0);

-- What the company plans to produce, per season and hybrid. Admins set it.
create table production_targets (
  id             uuid primary key default gen_random_uuid(),
  company_id     uuid not null references companies(id),
  season         text not null check (season ~ '^[A-Za-z ]{2,20}$'),
  year           int  not null check (year between 2020 and 2100),
  hybrid_id      uuid not null references hybrids(id),
  target_area    numeric check (target_area > 0),
  target_seed_kg numeric check (target_seed_kg > 0),
  created_by     uuid references profiles(id),
  created_at     timestamptz not null default now(),
  unique (company_id, season, year, hybrid_id)
);
alter table production_targets enable row level security;
create policy target_read on production_targets for select to authenticated using (company_id = (select my_company()));
create policy target_admin on production_targets for all to authenticated
  using (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin'))
  with check (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin'));
grant select, insert, update, delete on production_targets to authenticated;

-- Results from seasons before the app, uploaded from the company's own spreadsheets.
-- Used for history charts and for the past ratio in rule R14.
create table past_results (
  id          uuid primary key default gen_random_uuid(),
  company_id  uuid not null references companies(id),
  season      text not null check (season ~ '^[A-Za-z ]{2,20}$'),
  year        int  not null check (year between 2000 and 2100),
  crop        crop not null,
  hybrid      text not null check (length(hybrid) between 1 and 80),
  grower      text check (length(grower) <= 120),
  village     text check (length(village) <= 80),
  area        numeric check (area > 0 and area < 100000),
  expected_kg numeric check (expected_kg >= 0 and expected_kg < 10000000),
  received_kg numeric check (received_kg >= 0 and received_kg < 10000000),
  created_by  uuid references profiles(id),
  created_at  timestamptz not null default now()
);
alter table past_results enable row level security;
create index past_results_company on past_results (company_id, crop);
create policy past_read on past_results for select to authenticated
  using (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin', 'manager'));
create policy past_admin on past_results for all to authenticated
  using (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin'))
  with check (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin') and created_by = (select auth.uid()));
grant select, insert, update, delete on past_results to authenticated;

-- R12. Area in square metres from a list of [lat, lng] corners.
create function boundary_area_m2(b jsonb) returns numeric
language plpgsql immutable set search_path = public as $$
declare n int; lat0 float8; total float8 := 0; i int; x1 float8; y1 float8; x2 float8; y2 float8; r constant float8 := 6371000;
begin
  if b is null or jsonb_typeof(b) <> 'array' then return null; end if;
  n := jsonb_array_length(b);
  if n < 3 then return null; end if;
  select avg((p->>0)::float8) into lat0 from jsonb_array_elements(b) p;
  for i in 0 .. n - 1 loop
    x1 := r * cos(radians(lat0)) * radians((b->i->>1)::float8);           y1 := r * radians((b->i->>0)::float8);
    x2 := r * cos(radians(lat0)) * radians((b->((i + 1) % n)->>1)::float8); y2 := r * radians((b->((i + 1) % n)->>0)::float8);
    total := total + (x1 * y2 - x2 * y1);
  end loop;
  return round((abs(total) / 2)::numeric, 1);
end
$$;

-- R13 and R14. One row per lot: its dates and its projected seed yield.
create function lot_projection() returns table (
  id uuid, lot_code text, season text, year int, crop text, hybrid_id uuid, hybrid text, grower text, state text, status text,
  day0 date, contracted_area numeric, declared_area numeric, walked_area_m2 numeric,
  expected_kg numeric, estimate_kg numeric, received_kg numeric, fruit_set numeric,
  projected_kg numeric, basis text, crossing_from date, preharvest_from date, harvest_from date, harvest_to date)
language sql stable security invoker set search_path = public as $$
  with base as (
    select l.id, l.lot_code, l.season, l.year, h.crop, l.hybrid_id, h.name as hybrid, g.name as grower, g.state, l.status::text as status,
           l.day0, l.contracted_area, p.area as declared_area, boundary_area_m2(p.boundary) as walked,
           l.expected_yield_kg as expected,
           coalesce(l.stage_days, (select nullif(t.stage_days, '{}'::jsonb) from crop_templates t where t.company_id = l.company_id and t.crop = h.crop), default_stage_days(h.crop)) as sd
    from lots l join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id join hybrids h on h.id = l.hybrid_id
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
    select crop, sum(received) / nullif(sum(expected), 0) as ratio, count(*) as n from (
      select b.crop, b.expected, rec.kg as received from base b join rec on rec.lot_id = b.id where b.expected > 0
      union all
      select pr.crop, pr.expected_kg, pr.received_kg from past_results pr where pr.expected_kg > 0 and pr.received_kg is not null
    ) x group by crop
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
         coalesce(est.first_pick, b.day0 + (b.sd->'harvest'->>0)::int), b.day0 + (b.sd->'harvest'->>1)::int
  from base b left join est on est.lot_id = b.id left join fs on fs.lot_id = b.id left join rec on rec.lot_id = b.id left join hist on hist.crop = b.crop
$$;
revoke execute on function lot_projection() from public, anon;
grant execute on function lot_projection() to authenticated;

-- R15. Parent seed: in stock, issued to lots, and what is left.
create function seed_balance() returns table (
  id uuid, hybrid_id uuid, hybrid text, crop text, kind text, lot_number text, quantity_g numeric, issued_g numeric, balance_g numeric, lots int)
language sql stable security invoker set search_path = public as $$
  select pl.id, pl.hybrid_id, h.name, h.crop::text, pl.kind::text, pl.lot_number, pl.quantity_g,
         coalesce(i.issued, 0), pl.quantity_g - coalesce(i.issued, 0), coalesce(i.lots, 0)::int
  from parent_lots pl join hybrids h on h.id = pl.hybrid_id
  left join lateral (
    select sum(case when pl.kind = 'female' then l.female_seed_g else l.male_seed_g end) as issued, count(*) as lots
    from lots l where (pl.kind = 'female' and l.female_parent_lot_id = pl.id) or (pl.kind = 'male' and l.male_parent_lot_id = pl.id)
  ) i on true
  order by h.name, pl.kind, pl.lot_number
$$;
revoke execute on function seed_balance() from public, anon;
grant execute on function seed_balance() to authenticated;
create index if not exists lots_female_parent on lots (female_parent_lot_id);
create index if not exists lots_male_parent on lots (male_parent_lot_id);
