-- The Overview page: every lot with its state, officer, organiser and grower, its area, crop state,
-- days since planting, days to harvest and how far through its season it is.
-- Built from the two functions that already hold the rules, so nothing is worked out twice.
create function company_outlook() returns table (
  id uuid, lot_code text, state text, district text, village text, officers text, organiser text, grower text, plot text,
  crop text, hybrid text, season text, year int, status text, stage text, day_no int, days_late int,
  area numeric, area_unit text, walked_area numeric, harvest_from date, harvest_to date, days_to_harvest int, progress_pct int, projected_kg numeric)
language sql stable security invoker set search_path = public as $$
  select t.id, t.lot_code, t.state, t.district, g.village, t.officers, t.organiser, t.grower, t.plot,
         t.crop, t.hybrid, t.season, t.year, t.status, t.stage, t.day_no, t.days_late,
         o.contracted_area, o.area_unit, o.walked_area, o.harvest_from, o.harvest_to, o.harvest_from - india_today(),
         case when o.day0 is null or o.harvest_to <= o.day0 then null
              else greatest(0, least(100, round(100.0 * (india_today() - o.day0) / (o.harvest_to - o.day0))))::int end,
         o.projected_kg
  from lot_overview_team() t join lot_outlook() o on o.id = t.id
  join lots l on l.id = t.id join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id
$$;
revoke execute on function company_outlook() from public, anon;
grant execute on function company_outlook() to authenticated;
