-- Admin rule builder: one condition per rule, checked on the server when a visit syncs.
-- "Flag the lot" runs here. Other actions are applied by the phone app.

alter table rules add column tested_at timestamptz;
alter table rules add constraint rules_comparison_ok
  check (comparison in ('is', 'is_not', 'below', 'above', 'is_empty', 'same_2_visits'));
alter table rules add constraint rules_action_ok
  check (action in ('flag_lot', 'message', 'require_field', 'bring_visit_forward'));

-- One comparison. Numbers compare as numbers; text ignores case.
create function rule_matches(val text, comparison text, target text) returns boolean
language sql immutable set search_path = public as $$
  select case comparison
    when 'is'            then val is not null and lower(val) = lower(target)
    when 'same_2_visits' then val is not null and lower(val) = lower(target)
    when 'is_not'        then val is null or lower(val) <> lower(target)
    when 'is_empty'      then val is null or val = ''
    when 'below' then case when val ~ '^-?\d+(\.\d+)?$' and target ~ '^-?\d+(\.\d+)?$'
                           then val::numeric < target::numeric else false end
    when 'above' then case when val ~ '^-?\d+(\.\d+)?$' and target ~ '^-?\d+(\.\d+)?$'
                           then val::numeric > target::numeric else false end
    else false
  end
$$;

-- The value of one field on one visit. 'day' and X07 are calculated.
create function visit_field_value(v visits, field text, day0 date) returns text
language sql stable set search_path = public as $$
  select case field
    when 'day' then ((v.visited_at at time zone 'Asia/Kolkata')::date - day0)::text
    when 'X07' then fruit_set_pct((v.data->>'X06')::int, (v.data->>'X05')::int)::text
    when 'V05' then v.crop_condition::text
    else v.data->>field
  end
$$;

create function visit_apply_rules() returns trigger
language plpgsql security definer set search_path = public as $$
declare r rules; c crop; d0 date; prev visits; hit boolean;
begin
  select h.crop, l.day0 into c, d0
    from lots l join hybrids h on h.id = l.hybrid_id where l.id = new.lot_id;
  for r in
    select * from rules x
    where x.company_id = new.company_id and x.enabled and x.action = 'flag_lot'
      and (x.crop is null or x.crop = c) and (x.stage is null or x.stage = new.stage)
    order by x.priority, x.updated_at
  loop
    hit := rule_matches(visit_field_value(new, r.field_id, d0), r.comparison, r.value);
    if hit and r.comparison = 'same_2_visits' then
      select * into prev from visits p
        where p.lot_id = new.lot_id and p.id <> new.id and p.visited_at < new.visited_at
        order by p.visited_at desc limit 1;
      hit := found and rule_matches(visit_field_value(prev, r.field_id, d0), 'is', r.value);
    end if;
    if hit then
      insert into flags (company_id, lot_id, visit_id, rule_id, kind, message)
      values (new.company_id, new.lot_id, new.id, r.id, 'rule',
              coalesce(nullif(r.action_arg, ''),
                       r.field_id || ' ' || r.comparison || ' ' || coalesce(r.value, '')));
    end if;
  end loop;
  return new;
end
$$;
revoke execute on function visit_apply_rules() from public, anon, authenticated;

create trigger visits_rules after insert on visits
  for each row execute function visit_apply_rules();

-- A rule must be tested before it is turned on. Editing it turns it off again.
create function rules_guard() returns trigger
language plpgsql set search_path = public as $$
begin
  if tg_op = 'UPDATE' and
     (new.field_id, new.comparison, new.value, new.stage, new.crop, new.action)
     is distinct from
     (old.field_id, old.comparison, old.value, old.stage, old.crop, old.action) then
    new.tested_at := null;
    new.enabled := false;
  end if;
  if new.enabled and new.tested_at is null then
    raise exception 'Test the rule before turning it on';
  end if;
  new.updated_at := now();
  new.updated_by := auth.uid();
  return new;
end
$$;

create trigger rules_guard before insert or update on rules
  for each row execute function rules_guard();

-- Try a rule against a sample value. Marks the rule as tested.
create function test_rule(p_rule uuid, p_value text) returns boolean
language plpgsql security definer set search_path = public as $$
declare r rules;
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  select * into r from rules where id = p_rule and company_id = my_company();
  if not found then raise exception 'Not allowed'; end if;
  update rules set tested_at = now() where id = r.id;
  return rule_matches(nullif(p_value, ''), r.comparison, r.value);
end
$$;
revoke execute on function test_rule(uuid, text) from public, anon;
grant execute on function test_rule(uuid, text) to authenticated;
