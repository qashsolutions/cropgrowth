-- Invitations: the admin invites by email; the person signs in and is linked
-- to their company. No secret key is needed in the website or the app.

create table invites (
  id           uuid primary key default gen_random_uuid(),
  company_id   uuid not null references companies(id),
  email        text not null,
  role         user_role not null,
  territory_id uuid references territories(id),
  invited_by   uuid references profiles(id),
  created_at   timestamptz not null default now(),
  accepted_at  timestamptz,
  check (email = lower(email)),
  check (role <> 'owner')
);
create unique index invites_one_pending on invites (email) where accepted_at is null;
alter table invites enable row level security;
create policy invite_read on invites for select
  using (company_id = my_company() and my_role() in ('owner', 'admin'));

-- Seats used = active or invited people + invitations not yet accepted.
create function seats_used(p_company uuid, p_officer boolean) returns int
language sql stable security definer set search_path = public as $$
  select (select count(*) from profiles
            where company_id = p_company and status <> 'revoked'
              and ((p_officer and role = 'officer') or (not p_officer and role in ('admin','manager'))))::int
       + (select count(*) from invites
            where company_id = p_company and accepted_at is null
              and ((p_officer and role = 'officer') or (not p_officer and role in ('admin','manager'))))::int
$$;
revoke execute on function seats_used(uuid, boolean) from public, anon, authenticated;

create function invite_user(p_email text, p_role user_role, p_territory uuid default null)
returns uuid language plpgsql security definer set search_path = public as $$
declare c companies; e text := lower(trim(p_email)); new_id uuid;
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  if p_role = 'owner' then raise exception 'Not allowed'; end if;
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then raise exception 'Check the email address'; end if;
  select * into c from companies where id = my_company();
  if exists (select 1 from profiles where email = e and status <> 'revoked') then
    raise exception 'This person already has an account';
  end if;
  if p_role = 'officer' and seats_used(c.id, true) >= c.officer_seat_limit then
    raise exception 'Seat limit reached for this plan';
  end if;
  if p_role in ('admin', 'manager') and seats_used(c.id, false) >= c.admin_seat_limit then
    raise exception 'Seat limit reached for this plan';
  end if;
  insert into invites (company_id, email, role, territory_id, invited_by)
  values (c.id, e, p_role, p_territory, auth.uid()) returning id into new_id;
  return new_id;
end
$$;

create function cancel_invite(p_invite uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  delete from invites where id = p_invite and company_id = my_company() and accepted_at is null;
end
$$;

-- Called right after sign-in. Links the signed-in email to its invitation.
-- Officers stay "invited" until their phone is bound by register_device.
create function accept_invite() returns text
language plpgsql security definer set search_path = public as $$
declare e text; i invites; existing user_role;
begin
  select role into existing from profiles where id = auth.uid();
  if found then return existing::text; end if;
  select lower(u.email) into e from auth.users u where u.id = auth.uid();
  if e is null then return 'none'; end if;
  select * into i from invites where email = e and accepted_at is null;
  if not found then return 'none'; end if;
  insert into profiles (id, company_id, email, role, status, territory_id)
  values (auth.uid(), i.company_id, e, i.role,
          case when i.role = 'officer' then 'invited'::user_status else 'active'::user_status end,
          i.territory_id);
  update invites set accepted_at = now() where id = i.id;
  return i.role::text;
end
$$;

create function revoke_user(p_user uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  if p_user = auth.uid() then raise exception 'You cannot revoke yourself'; end if;
  update profiles set status = 'revoked', device_id = null
    where id = p_user and company_id = my_company() and role <> 'owner';
  if not found then raise exception 'Not allowed'; end if;
end
$$;

-- Product owner only: start a new customer company with its first admin.
create function create_company(p_name text, p_admin_email text,
                               p_officer_seats int default 10, p_admin_seats int default 1)
returns uuid language plpgsql security definer set search_path = public as $$
declare cid uuid;
begin
  insert into companies (name, officer_seat_limit, admin_seat_limit)
  values (p_name, p_officer_seats, p_admin_seats) returning id into cid;
  insert into invites (company_id, email, role) values (cid, lower(trim(p_admin_email)), 'admin');
  return cid;
end
$$;
revoke execute on function create_company(text, text, int, int) from public, anon, authenticated;

revoke execute on function invite_user(text, user_role, uuid) from public, anon;
revoke execute on function cancel_invite(uuid) from public, anon;
revoke execute on function accept_invite() from public, anon;
revoke execute on function revoke_user(uuid) from public, anon;
grant  execute on function invite_user(text, user_role, uuid) to authenticated;
grant  execute on function cancel_invite(uuid) to authenticated;
grant  execute on function accept_invite() to authenticated;
grant  execute on function revoke_user(uuid) to authenticated;
