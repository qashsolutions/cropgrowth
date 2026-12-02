-- Closes three gaps found by attack testing. The phone app already blocks these;
-- this stops someone who skips the app and calls the server directly.
--  1. A visit dated in the future is refused.
--  2. Visit data must be field ids only, of sane size, and fruit set cannot exceed flowers tagged.
--  3. A visit with no GPS, or one that arrives more than 14 days late, is flagged for review.
create function visits_guard() returns trigger
language plpgsql set search_path = public as $$
declare k text;
begin
  if new.visited_at > now() + interval '15 minutes' then
    raise exception 'Visit date is in the future';
  end if;
  if jsonb_typeof(new.data) <> 'object' or pg_column_size(new.data) > 16384 then
    raise exception 'Visit data is not valid';
  end if;
  for k in select jsonb_object_keys(new.data) loop
    if k !~ '^[A-Z]{1,2}[0-9]{2}$' then raise exception 'Unknown field %', left(k, 20); end if;
  end loop;
  if (new.data ? 'X05') and (new.data ? 'X06')
     and jsonb_typeof(new.data->'X05') = 'number' and jsonb_typeof(new.data->'X06') = 'number'
     and ((new.data->>'X06')::numeric > (new.data->>'X05')::numeric or (new.data->>'X06')::numeric < 0 or (new.data->>'X05')::numeric < 0) then
    raise exception 'Fruits set cannot be more than flowers tagged';
  end if;
  return new;
end
$$;
revoke execute on function visits_guard() from public, anon, authenticated;
create trigger visits_guard before insert on visits for each row execute function visits_guard();

create function visits_review_flags() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.lat is null or new.lng is null then
    insert into flags (company_id, lot_id, visit_id, kind, message)
    values (new.company_id, new.lot_id, new.id, 'off_site', 'Visit recorded with no GPS');
  end if;
  if new.visited_at < now() - interval '14 days' then
    insert into flags (company_id, lot_id, visit_id, kind, message)
    values (new.company_id, new.lot_id, new.id, 'late_sync',
            'Visit arrived ' || extract(day from now() - new.visited_at)::int || ' days after its date');
  end if;
  return new;
end
$$;
revoke execute on function visits_review_flags() from public, anon, authenticated;
create trigger visits_review_flags after insert on visits for each row execute function visits_review_flags();
