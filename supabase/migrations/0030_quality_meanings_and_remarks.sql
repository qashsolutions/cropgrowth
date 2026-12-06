-- Quality checks say in plain words what Good, Fair and Poor mean, and a Fair or Poor rating needs a remark (rule R18).
-- Additive only (hard rule 4).
alter table quality_checks add column good_text text check (good_text is null or length(good_text) <= 120);
alter table quality_checks add column fair_text text check (fair_text is null or length(fair_text) <= 120);
alter table quality_checks add column poor_text text check (poor_text is null or length(poor_text) <= 120);
alter table quality_checks add column note_hint text check (note_hint is null or length(note_hint) <= 120);

create function quality_default_text(p_key text) returns table (hint text, good_text text, fair_text text, poor_text text, note_hint text)
language sql immutable set search_path = public as $$
  select t.hint, t.good_text, t.fair_text, t.poor_text, t.note_hint from (values
    ('maturity',  'How ripe the picked fruit is.',              'All fruit is fully ripe.',                     'Some fruit is early or overripe.',           'Much fruit is unripe or rotting.',           'Say how much fruit, and why.'),
    ('purity',    'Off-types and untagged fruit kept out.',     'No off-type plants. Only tagged fruit.',       'A few off-types or untagged fruit.',         'Many off-types or untagged fruit.',          'Say how many plants or fruit.'),
    ('disease',   'Disease on the plants or the fruit.',        'No disease on plants or fruit.',               'Disease on a few plants.',                   'Disease on many plants or fruit.',           'Name the disease. Say how many plants.'),
    ('ripening',  'How evenly fruit ripens. How plants stand.', 'Fruit ripens together. Plants stand well.',    'Ripening is uneven, or some plants lean.',   'Very uneven ripening, or many plants down.', 'Say which part of the plot.'),
    ('soundness', 'Damage to fruit. Time to extraction.',       'No damaged fruit. Extraction is on time.',     'Some damaged fruit, or extraction is late.', 'Much damaged fruit, or extraction very late.', 'Say what damage, and how much.')
  ) as t(key, hint, good_text, fair_text, poor_text, note_hint) where t.key = p_key
$$;

update quality_checks q set (hint, good_text, fair_text, poor_text, note_hint) =
  (select d.hint, d.good_text, d.fair_text, d.poor_text, d.note_hint from quality_default_text(q.key) d)
  where q.key is not null and q.good_text is null;

create or replace function seed_quality_checks(p_company uuid) returns void language sql security definer set search_path = public as $$
  insert into quality_checks (company_id, key, label, sort, weight, active, hint, good_text, fair_text, poor_text, note_hint)
  select p_company, k.key, k.label, k.sort, k.weight, k.active, d.hint, d.good_text, d.fair_text, d.poor_text, d.note_hint
  from (values ('maturity', 'Fruit maturity', 1, 25, true), ('purity', 'Genetic purity', 2, 25, true), ('disease', 'Disease free', 3, 25, true),
               ('ripening', 'Even ripening and plant shape', 4, 25, true), ('soundness', 'Sound fruit and handling', 5, 20, false)) as k(key, label, sort, weight, active)
  cross join lateral quality_default_text(k.key) d
  on conflict do nothing
$$;

alter table pickings add column check_notes jsonb;

create or replace function picking_checks_guard() returns trigger language plpgsql security definer set search_path = public as $$
declare k text; v text;
begin
  if new.check_notes is not null then
    if jsonb_typeof(new.check_notes) <> 'object' then raise exception 'Quality remarks are not valid'; end if;
    for k, v in select * from jsonb_each_text(new.check_notes) loop
      if new.checks is null or not (new.checks ? k) then raise exception 'A quality remark has no rating'; end if;
      if length(v) > 300 then raise exception 'A quality remark is too long'; end if;
    end loop;
  end if;
  if new.checks is null then new.quality_score := null; return new; end if;
  if jsonb_typeof(new.checks) <> 'object' then raise exception 'Quality checks are not valid'; end if;
  if (select count(*) from jsonb_object_keys(new.checks)) > 7 then raise exception 'Too many quality checks'; end if;
  for k, v in select * from jsonb_each_text(new.checks) loop
    if v not in ('Good', 'Fair', 'Poor') then raise exception 'A quality check must be Good, Fair or Poor'; end if;
    if not exists (select 1 from quality_checks q where q.id::text = k and q.company_id = new.company_id) then raise exception 'A quality check is not on the company list'; end if;
    if v in ('Fair', 'Poor') and length(btrim(coalesce(new.check_notes->>k, ''))) < 3 then raise exception 'A Fair or Poor rating needs a remark'; end if;
  end loop;
  new.quality_score := quality_score(new.company_id, new.checks);
  return new;
end
$$;
create trigger picking_notes_guard before update of check_notes on pickings for each row execute function picking_checks_guard();

-- For the Quality page: each picking with its ratings, remarks and score. Row-level security decides what is seen.
create function picking_quality() returns table (
  id uuid, picked_on date, picking_no int, lot_id uuid, lot_code text, crop text, hybrid text, grower text, village text, state text, organiser text, officer text,
  fruit_kg numeric, quality_score numeric, checks jsonb, check_notes jsonb, remarks text)
language sql stable security invoker set search_path = public as $$
  select k.id, k.picked_on, k.picking_no, l.id, l.lot_code, h.crop::text, h.name, g.name, g.village, g.state,
         coalesce(o.code || ' · ' || o.name, 'No organiser'), coalesce(pr.email, ''), k.fruit_kg, k.quality_score, k.checks, k.check_notes, k.remarks
  from pickings k join lots l on l.id = k.lot_id join hybrids h on h.id = l.hybrid_id join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id
  left join organisers o on o.id = g.organiser_id left join profiles pr on pr.id = k.created_by
$$;
revoke execute on function picking_quality() from public, anon;
grant execute on function picking_quality() to authenticated;
