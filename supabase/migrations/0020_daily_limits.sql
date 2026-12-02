-- Daily limits, so one account cannot flood the system (by mistake, by a bug, or on purpose).
--  * 100 visits per officer per India day. A company can have its own number in
--    companies.settings -> daily_visit_limit (the product owner sets it).
--  * 12 photos per visit, and a photo row must point inside the company's own folder.
-- Each file is already limited to 5 MB and to JPEG or WebP by the storage buckets.
create function visit_limits() returns trigger language plpgsql security definer set search_path = public as $$
declare cap int; n int; day_start timestamptz;
begin
  select coalesce((c.settings->>'daily_visit_limit')::int, 100) into cap from companies c where c.id = new.company_id;
  day_start := (date_trunc('day', new.visited_at at time zone 'Asia/Kolkata')) at time zone 'Asia/Kolkata';
  select count(*) into n from visits v where v.officer_id = new.officer_id and v.visited_at >= day_start and v.visited_at < day_start + interval '1 day';
  if n >= coalesce(cap, 100) then raise exception 'Daily visit limit reached'; end if;
  return new;
end
$$;
revoke execute on function visit_limits() from public, anon, authenticated;
create trigger visit_limits before insert on visits for each row execute function visit_limits();

create function visit_photo_limits() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if (select count(*) from visit_photos p where p.visit_id = new.visit_id) >= 12 then raise exception 'Photo limit for this visit reached'; end if;
  if length(new.path) > 200 or position(new.company_id::text || '/' in new.path) <> 1 then raise exception 'Photo path is not valid'; end if;
  return new;
end
$$;
revoke execute on function visit_photo_limits() from public, anon, authenticated;
create trigger visit_photo_limits before insert on visit_photos for each row execute function visit_photo_limits();
