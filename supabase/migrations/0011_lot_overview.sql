-- Lot overview for grouped views: the lots board plus district and assigned officers.
-- Admins group by state, officer, crop and stage. Officers see only their own lots
-- (row-level security), grouped by crop and stage. lot_board() is kept unchanged.
create function lot_overview() returns table (
  id uuid, lot_code text, grower text, plot text, state text, district text, officers text,
  crop text, hybrid text, season text, year int, status text, day_no int, stage text,
  last_visit date, next_due date, days_late int, fruit_set numeric, crop_condition text, open_flags int)
language sql stable security invoker set search_path = public as $$
  select b.id, b.lot_code, b.grower, b.plot, b.state, g.district,
         coalesce((select string_agg(pr.email, ', ' order by pr.email)
                     from grower_officers a join profiles pr on pr.id = a.officer_id
                    where a.grower_id = g.id), 'Unassigned'),
         b.crop, b.hybrid, b.season, b.year, b.status, b.day_no, b.stage,
         b.last_visit, b.next_due, b.days_late, b.fruit_set, b.crop_condition, b.open_flags
  from lot_board() b
  join lots l on l.id = b.id
  join plots p on p.id = l.plot_id
  join growers g on g.id = p.grower_id
$$;
revoke execute on function lot_overview() from public, anon;
grant execute on function lot_overview() to authenticated;
