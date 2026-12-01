-- Lots board for the admin website. Rules R1, R2, R4 and R5 computed on the server.
-- Dates use India time. Access follows the caller's row-level security.

-- Built-in stage days. Must match spec/crop_templates.json.
create function default_stage_days(c crop) returns jsonb
language sql immutable set search_path = public as $$
  select case c
    when 'tomato' then '{"vegetative":[0,29],"crossing":[30,70],"preharvest":[71,84],"harvest":[85,120]}'::jsonb
    when 'chilli' then '{"vegetative":[0,39],"crossing":[40,85],"preharvest":[86,94],"harvest":[95,150]}'::jsonb
    when 'okra'   then '{"vegetative":[0,39],"crossing":[40,74],"preharvest":[75,79],"harvest":[80,115]}'::jsonb
  end
$$;

-- R2: the stage whose day range holds day d.
create function stage_for_day(sd jsonb, d int) returns text
language sql immutable set search_path = public as $$
  select case
    when d is null then 'registration'
    when d < 0 then 'nursery'
    else coalesce(
      (select e.key from jsonb_each(sd) e
        where d between (e.value->>0)::int and (e.value->>1)::int limit 1),
      'past harvest')
  end
$$;

create function lot_board() returns table (
  id uuid, lot_code text, grower text, plot text, state text, crop text, hybrid text,
  season text, year int, status text, day_no int, stage text, last_visit date,
  next_due date, days_late int, fruit_set numeric, crop_condition text, open_flags int)
language sql stable security invoker set search_path = public as $$
  with base as (
    select l.id, l.lot_code, g.name as grower, p.name as plot, g.state, h.crop, h.name as hybrid,
           l.season, l.year, l.status, l.day0, l.created_at,
           coalesce(l.stage_days,
                    (select nullif(t.stage_days, '{}'::jsonb) from crop_templates t
                      where t.company_id = l.company_id and t.crop = h.crop),
                    default_stage_days(h.crop)) as sd,
           (now() at time zone 'Asia/Kolkata')::date as today
    from lots l
    join plots p on p.id = l.plot_id
    join growers g on g.id = p.grower_id
    join hybrids h on h.id = l.hybrid_id
  ), lv as (
    select distinct on (v.lot_id) v.lot_id, v.visited_at, v.data, v.crop_condition
    from visits v order by v.lot_id, v.visited_at desc
  ), due as (
    select b.*, lv.visited_at, lv.data, lv.crop_condition as cond,
           coalesce((lv.visited_at at time zone 'Asia/Kolkata')::date,
                    (b.created_at at time zone 'Asia/Kolkata')::date) + 7 as next_due
    from base b left join lv on lv.lot_id = b.id
  )
  select d.id, d.lot_code, d.grower, d.plot, d.state, d.crop::text, d.hybrid, d.season, d.year,
         d.status::text, (d.today - d.day0), stage_for_day(d.sd, d.today - d.day0),
         (d.visited_at at time zone 'Asia/Kolkata')::date, d.next_due,
         greatest(d.today - d.next_due, 0),
         fruit_set_pct((d.data->>'X06')::int, (d.data->>'X05')::int),
         d.cond::text,
         (select count(*)::int from flags f where f.lot_id = d.id and not f.resolved)
  from due d
  order by greatest(d.today - d.next_due, 0) desc, d.next_due
$$;

revoke execute on function lot_board() from public, anon;
grant execute on function lot_board() to authenticated;
