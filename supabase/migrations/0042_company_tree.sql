-- One row per lot with every fact the admin Home page draws: who it sits under
-- (state, officer, organiser, grower), its stage, visits, seed and quality.
-- Security invoker: row-level security decides what each caller sees. An officer sees only their own lots.
-- The website only adds these rows up and draws them. It works no rule out itself.
create or replace function public.company_tree()
returns table (
  id uuid, lot_code text, crop text, hybrid text, plot text, state text,
  officer_id uuid, officer text, organiser_id uuid, organiser text, organiser_village text,
  grower_id uuid, grower text, village text,
  area numeric, area_unit text, stage text, day_no integer, days_late integer,
  days_to_harvest integer, progress_pct integer, last_visit date, next_due date,
  target_kg numeric, received_kg numeric, quality numeric, pickings integer,
  visits_7d integer, on_site_7d integer, open_flags integer, open_asks integer, last_sync timestamptz)
language sql stable security invoker set search_path = public as $$
  select c.id, c.lot_code, c.crop, c.hybrid, c.plot, c.state,
         ofc.id, coalesce(nullif(trim(coalesce(ofc.first_name, '') || ' ' || coalesce(ofc.last_name, '')), ''), ofc.email, 'No officer'),
         og.id, coalesce(og.name, 'No organiser'), og.village,
         g.id, g.name, g.village,
         c.area, c.area_unit, c.stage, c.day_no, c.days_late, c.days_to_harvest, c.progress_pct,
         b.last_visit, b.next_due,
         o.expected_kg, coalesce(o.received_kg, 0),
         (select round(avg(pk.quality_score)) from pickings pk where pk.lot_id = c.id and pk.quality_score is not null),
         (select count(*)::int from pickings pk where pk.lot_id = c.id),
         (select count(*)::int from visits v where v.lot_id = c.id and v.visited_at >= now() - interval '7 days'),
         (select count(*)::int from visits v where v.lot_id = c.id and v.visited_at >= now() - interval '7 days' and v.on_site),
         coalesce(b.open_flags, 0),
         (select count(*)::int from asks a where a.lot_id = c.id and a.done_at is null),
         (select max(v.synced_at) from visits v where v.lot_id = c.id)
  from company_outlook() c
  join lots l on l.id = c.id
  join plots p on p.id = l.plot_id
  join growers g on g.id = p.grower_id
  left join organisers og on og.id = g.organiser_id
  left join lateral (select pr.* from grower_officers go2 join profiles pr on pr.id = go2.officer_id
                     where go2.grower_id = g.id order by pr.first_name nulls last, pr.email limit 1) ofc on true
  left join lot_outlook() o on o.id = c.id
  left join lot_board() b on b.id = c.id
$$;
grant execute on function public.company_tree() to authenticated;
