-- Superadmin (product owner) controls, company suspension, and a sign-in log.

alter table companies add column suspended boolean not null default false;

-- Product owners, by email. Rows are added by hand in SQL, never from the app.
create table platform_admins (
  email      text primary key check (email = lower(email)),
  created_at timestamptz not null default now()
);
alter table platform_admins enable row level security;

create function is_superadmin() returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from platform_admins pa
                 join auth.users u on lower(u.email) = pa.email
                 where u.id = auth.uid())
$$;

-- A suspended company's users lose all access at once.
create or replace function my_company() returns uuid
language sql stable security definer set search_path = public as $$
  select p.company_id from profiles p join companies c on c.id = p.company_id
  where p.id = auth.uid() and p.status = 'active' and not c.suspended
$$;

create or replace function my_role() returns user_role
language sql stable security definer set search_path = public as $$
  select p.role from profiles p join companies c on c.id = p.company_id
  where p.id = auth.uid() and p.status = 'active' and not c.suspended
$$;

-- Sign-in log: who, when, from which address and device. Evidence for flag review.
create table sign_ins (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references auth.users(id),
  company_id uuid references companies(id),
  at         timestamptz not null default now(),
  ip         text,
  user_agent text,
  device_id  text
);
alter table sign_ins enable row level security;
create policy sign_in_read on sign_ins for select
  using (company_id = my_company() and my_role() in ('owner', 'admin'));
create index on sign_ins (user_id, at desc);

create function log_sign_in(p_device text default null) returns void
language plpgsql security definer set search_path = public as $$
declare h json; addr text;
begin
  if auth.uid() is null then return; end if;
  begin
    h := current_setting('request.headers', true)::json;
  exception when others then
    h := null;
  end;
  addr := coalesce(h->>'cf-connecting-ip', h->>'x-real-ip', split_part(h->>'x-forwarded-for', ',', 1));
  insert into sign_ins (user_id, company_id, ip, user_agent, device_id)
  values (auth.uid(), (select company_id from profiles where id = auth.uid()),
          nullif(trim(addr), ''), left(h->>'user-agent', 300), p_device);
end
$$;

-- ---------- Superadmin console ----------
create function sa_companies() returns table (
  id uuid, name text, plan text, officer_seat_limit int, admin_seat_limit int, suspended boolean,
  officers_used int, admins_used int, open_flags int, active_lots int, created_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query
    select c.id, c.name, c.plan, c.officer_seat_limit, c.admin_seat_limit, c.suspended,
           seats_used(c.id, true), seats_used(c.id, false),
           (select count(*)::int from flags f where f.company_id = c.id and not f.resolved),
           (select count(*)::int from lots l where l.company_id = c.id and l.status = 'active'),
           c.created_at
    from companies c order by c.created_at;
end
$$;

create function sa_create_company(p_name text, p_admin_email text, p_officer_seats int,
                                  p_admin_seats int, p_plan text)
returns uuid language plpgsql security definer set search_path = public as $$
declare cid uuid; e text := lower(trim(p_admin_email));
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  if length(trim(p_name)) = 0 then raise exception 'Enter a company name'; end if;
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then raise exception 'Check the email address'; end if;
  if p_officer_seats < 1 or p_admin_seats < 1 then raise exception 'Seats must be 1 or more'; end if;
  if exists (select 1 from invites where email = e and accepted_at is null)
     or exists (select 1 from profiles where email = e and status <> 'revoked') then
    raise exception 'That email is already in use';
  end if;
  cid := create_company(trim(p_name), e, p_officer_seats, p_admin_seats);
  update companies set plan = coalesce(nullif(trim(p_plan), ''), 'pilot') where companies.id = cid;
  return cid;
end
$$;

create function sa_update_company(p_company uuid, p_officer_seats int, p_admin_seats int,
                                  p_plan text, p_suspended boolean)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  if p_officer_seats < 1 or p_admin_seats < 1 then raise exception 'Seats must be 1 or more'; end if;
  update companies set officer_seat_limit = p_officer_seats, admin_seat_limit = p_admin_seats,
         plan = coalesce(nullif(trim(p_plan), ''), plan), suspended = p_suspended
   where companies.id = p_company;
  if not found then raise exception 'Company not found'; end if;
end
$$;

create function sa_flags() returns table (
  id uuid, company text, kind text, message text, created_at timestamptz, resolved boolean)
language plpgsql stable security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query
    select f.id, c.name, f.kind, f.message, f.created_at, f.resolved
    from flags f join companies c on c.id = f.company_id
    order by f.created_at desc limit 200;
end
$$;

revoke execute on function is_superadmin() from public, anon;
revoke execute on function log_sign_in(text) from public, anon;
revoke execute on function sa_companies() from public, anon;
revoke execute on function sa_create_company(text, text, int, int, text) from public, anon;
revoke execute on function sa_update_company(uuid, int, int, text, boolean) from public, anon;
revoke execute on function sa_flags() from public, anon;
grant execute on function is_superadmin() to authenticated;
grant execute on function log_sign_in(text) to authenticated;
grant execute on function sa_companies() to authenticated;
grant execute on function sa_create_company(text, text, int, int, text) to authenticated;
grant execute on function sa_update_company(uuid, int, int, text, boolean) to authenticated;
grant execute on function sa_flags() to authenticated;
