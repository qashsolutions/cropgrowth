-- The admin's team view: every lot with its officer and its organiser, so the Lots page
-- can group State > Officer > Organiser > Crop > Stage. Row-level security still scopes the rows.
create function lot_overview_team() returns table (
  id uuid, lot_code text, grower text, plot text, state text, district text, officers text, organiser text,
  crop text, hybrid text, season text, year int, status text, day_no int, stage text,
  last_visit date, next_due date, days_late int, fruit_set numeric, crop_condition text, open_flags int)
language sql stable security invoker set search_path = public as $$
  select o.id, o.lot_code, o.grower, o.plot, o.state, o.district, o.officers,
         coalesce((select og.code || ' · ' || og.name from organisers og where og.id = g.organiser_id), 'No organiser'),
         o.crop, o.hybrid, o.season, o.year, o.status, o.day_no, o.stage,
         o.last_visit, o.next_due, o.days_late, o.fruit_set, o.crop_condition, o.open_flags
  from lot_overview() o join lots l on l.id = o.id join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id
$$;
revoke execute on function lot_overview_team() from public, anon;
grant execute on function lot_overview_team() to authenticated;
