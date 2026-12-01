-- Photo storage, the one-phone rule, and server-side visit checks.

-- ---------- Photo storage ----------
-- Paths: visit-photos/<company_id>/<visit_id>/<photo_id>.jpg
--        visit-selfies/<company_id>/<visit_id>/selfie.jpg
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types) values
  ('visit-photos',  'visit-photos',  false, 5242880, array['image/jpeg','image/webp']),
  ('visit-selfies', 'visit-selfies', false, 5242880, array['image/jpeg','image/webp'])
on conflict (id) do nothing;

create policy photos_upload on storage.objects for insert to authenticated
  with check (bucket_id = 'visit-photos'
              and (storage.foldername(name))[1] = my_company()::text
              and my_role() in ('officer', 'manager'));

create policy photos_read on storage.objects for select to authenticated
  using (bucket_id = 'visit-photos'
         and (storage.foldername(name))[1] = my_company()::text
         and (owner_id = auth.uid()::text
              or exists (select 1 from visits v
                         where v.id::text = (storage.foldername(name))[2])));

create policy selfies_upload on storage.objects for insert to authenticated
  with check (bucket_id = 'visit-selfies'
              and (storage.foldername(name))[1] = my_company()::text
              and my_role() in ('officer', 'manager'));

-- Selfies are for flag review only: admins and the owner, never other officers.
create policy selfies_read on storage.objects for select to authenticated
  using (bucket_id = 'visit-selfies'
         and (storage.foldername(name))[1] = my_company()::text
         and my_role() in ('owner', 'admin'));

-- ---------- Company settings and flag visibility ----------
alter table companies add column settings jsonb not null default '{}';
-- keys: gps_tolerance_m (50), max_speed_kmh (120), device_change_cap (2)

drop policy company_read on flags;
create policy flag_read on flags for select
  using (company_id = my_company() and my_role() in ('owner', 'admin', 'manager'));
create policy flag_resolve on flags for update
  using (company_id = my_company() and my_role() in ('owner', 'admin'))
  with check (company_id = my_company());

drop policy company_read on audit_log;
create policy audit_read on audit_log for select
  using (company_id = my_company() and my_role() in ('owner', 'admin'));

-- ---------- One seat, one phone ----------
create table device_changes (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  user_id    uuid not null references profiles(id),
  changed_by uuid not null references profiles(id),
  old_device text,
  at         timestamptz not null default now()
);
alter table device_changes enable row level security;
create policy device_change_read on device_changes for select
  using (company_id = my_company() and my_role() in ('owner', 'admin'));

-- The app calls this right after sign-in. Returns bound, ok or blocked.
create function register_device(p_device text) returns text
language plpgsql security definer set search_path = public as $$
declare p profiles;
begin
  select * into p from profiles where id = auth.uid() for update;
  if not found then raise exception 'No account'; end if;
  if p.status = 'revoked' then raise exception 'Account revoked'; end if;
  if p_device is null or length(p_device) < 8 then raise exception 'Bad device id'; end if;
  if p.device_id is null then
    update profiles set device_id = p_device, status = 'active' where id = p.id;
    return 'bound';
  elsif p.device_id = p_device then
    return 'ok';
  end if;
  insert into flags (company_id, kind, message)
  values (p.company_id, 'sharing', 'Sign-in tried from a second phone: ' || p.email);
  return 'blocked';
end
$$;
revoke execute on function register_device(text) from public, anon;
grant  execute on function register_device(text) to authenticated;

-- An admin frees an account so it can bind to a new phone. Counted per year.
create function move_device(p_user uuid) returns text
language plpgsql security definer set search_path = public as $$
declare t profiles; n int; cap int;
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  select * into t from profiles where id = p_user and company_id = my_company() for update;
  if not found then raise exception 'Not allowed'; end if;
  insert into device_changes (company_id, user_id, changed_by, old_device)
  values (t.company_id, t.id, auth.uid(), t.device_id);
  update profiles set device_id = null, device_changes = device_changes + 1 where id = t.id;
  select count(*) into n from device_changes
    where user_id = t.id and at > now() - interval '365 days';
  select coalesce((settings->>'device_change_cap')::int, 2) into cap
    from companies where id = t.company_id;
  if n > cap then
    insert into flags (company_id, kind, message)
    values (t.company_id, 'device_changes', n || ' phone changes in a year: ' || t.email);
  end if;
  return 'moved';
end
$$;
revoke execute on function move_device(uuid) from public, anon;
grant  execute on function move_device(uuid) to authenticated;

-- ---------- Server-side visit checks ----------
create function haversine_m(lat1 double precision, lng1 double precision,
                            lat2 double precision, lng2 double precision)
returns double precision language sql immutable set search_path = public as $$
  select 6371000 * 2 * asin(sqrt(
    power(sin(radians(lat2 - lat1) / 2), 2) +
    cos(radians(lat1)) * cos(radians(lat2)) * power(sin(radians(lng2 - lng1) / 2), 2)))
$$;

-- R8: the server decides on-site from the plot pin, not the phone.
create function visit_set_on_site() returns trigger
language plpgsql security definer set search_path = public as $$
declare plat double precision; plng double precision; tol numeric;
begin
  if new.lat is null or new.lng is null then
    new.on_site := null;
    return new;
  end if;
  select p.pin_lat, p.pin_lng into plat, plng
    from lots l join plots p on p.id = l.plot_id where l.id = new.lot_id;
  select coalesce((settings->>'gps_tolerance_m')::numeric, 50) into tol
    from companies where id = new.company_id;
  new.on_site := haversine_m(new.lat, new.lng, plat, plng) <= tol;
  return new;
end
$$;

-- Flags: off-site visits, and two visits too far apart to travel between.
create function visit_raise_flags() returns trigger
language plpgsql security definer set search_path = public as $$
declare o record; km numeric; hrs numeric; vmax numeric;
begin
  if new.on_site is false then
    insert into flags (company_id, lot_id, visit_id, kind, message)
    values (new.company_id, new.lot_id, new.id, 'off_site', 'Visit recorded away from the plot');
  end if;
  if new.lat is not null and new.lng is not null then
    select lat, lng, visited_at into o from visits
      where officer_id = new.officer_id and id <> new.id and lat is not null
      order by abs(extract(epoch from (visited_at - new.visited_at))) limit 1;
    if found then
      km  := haversine_m(new.lat, new.lng, o.lat, o.lng) / 1000;
      hrs := abs(extract(epoch from (new.visited_at - o.visited_at))) / 3600;
      select coalesce((settings->>'max_speed_kmh')::numeric, 120) into vmax
        from companies where id = new.company_id;
      if km > 1 and (hrs = 0 or km / hrs > vmax) then
        insert into flags (company_id, lot_id, visit_id, kind, message)
        values (new.company_id, new.lot_id, new.id, 'sharing',
                round(km) || ' km from another visit ' || round(hrs * 60) || ' min apart');
      end if;
    end if;
  end if;
  return new;
end
$$;
revoke execute on function visit_set_on_site()  from public, anon, authenticated;
revoke execute on function visit_raise_flags()  from public, anon, authenticated;

create trigger visits_on_site before insert on visits
  for each row execute function visit_set_on_site();
create trigger visits_flags after insert on visits
  for each row execute function visit_raise_flags();
