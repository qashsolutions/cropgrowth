-- Who an invited person is: first name, last name and employee ID, typed by the admin with the email.
-- The admin checks them before inviting; the person checks them on the phone after signing in. Additive only (hard rule 4).
alter table invites add column first_name text check (first_name is null or length(first_name) between 1 and 40);
alter table invites add column last_name text check (last_name is null or length(last_name) between 1 and 40);
alter table invites add column employee_id text check (employee_id is null or length(employee_id) between 1 and 20);
alter table profiles add column first_name text check (first_name is null or length(first_name) between 1 and 40);
alter table profiles add column last_name text check (last_name is null or length(last_name) between 1 and 40);
alter table profiles add column employee_id text check (employee_id is null or length(employee_id) between 1 and 20);

-- Is this employee ID already used in my company, by someone other than p_except?
create function employee_id_taken(p_emp text, p_except uuid default null) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from profiles p where p.company_id = my_company() and p.status <> 'revoked' and lower(p.employee_id) = lower(btrim(p_emp)) and p.id is distinct from p_except)
      or exists (select 1 from invites i where i.company_id = my_company() and i.accepted_at is null and lower(i.employee_id) = lower(btrim(p_emp)))
$$;
revoke execute on function employee_id_taken(text, uuid) from public, anon, authenticated;

-- The invite, with the person's details. The old invite_user still does the seat and email checks.
create function invite_person(p_email text, p_role user_role, p_first text, p_last text, p_emp text, p_territory uuid default null)
returns uuid language plpgsql security definer set search_path = public as $$
declare new_id uuid;
begin
  if length(btrim(coalesce(p_first, ''))) not between 1 and 40 or length(btrim(coalesce(p_last, ''))) not between 1 and 40 then raise exception 'Enter the first and last name'; end if;
  if length(btrim(coalesce(p_emp, ''))) not between 1 and 20 then raise exception 'Enter the employee ID'; end if;
  if employee_id_taken(p_emp) then raise exception 'That employee ID is already used'; end if;
  new_id := invite_user(p_email, p_role, p_territory);
  update invites set first_name = btrim(p_first), last_name = btrim(p_last), employee_id = btrim(p_emp) where id = new_id;
  return new_id;
end
$$;
revoke execute on function invite_person(text, user_role, text, text, text, uuid) from public, anon;
grant execute on function invite_person(text, user_role, text, text, text, uuid) to authenticated;

-- For people invited before these details existed, or to fix a typo.
create function set_person(p_user uuid, p_first text, p_last text, p_emp text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  if length(btrim(coalesce(p_first, ''))) not between 1 and 40 or length(btrim(coalesce(p_last, ''))) not between 1 and 40 then raise exception 'Enter the first and last name'; end if;
  if length(btrim(coalesce(p_emp, ''))) not between 1 and 20 then raise exception 'Enter the employee ID'; end if;
  if employee_id_taken(p_emp, p_user) then raise exception 'That employee ID is already used'; end if;
  update profiles set first_name = btrim(p_first), last_name = btrim(p_last), employee_id = btrim(p_emp) where id = p_user and company_id = my_company();
  if not found then raise exception 'Not allowed'; end if;
end
$$;
revoke execute on function set_person(uuid, text, text, text) from public, anon;
grant execute on function set_person(uuid, text, text, text) to authenticated;

-- Same as before, and the person's details now come across from the invite.
create or replace function accept_invite() returns text
language plpgsql security definer set search_path = public as $$
declare e text; i invites; existing user_role;
begin
  select role into existing from profiles where id = auth.uid();
  if found then return existing::text; end if;
  select lower(u.email) into e from auth.users u where u.id = auth.uid();
  if e is null then return 'none'; end if;
  select * into i from invites where email = e and accepted_at is null;
  if not found then return 'none'; end if;
  insert into profiles (id, company_id, email, role, status, territory_id, first_name, last_name, employee_id)
  values (auth.uid(), i.company_id, e, i.role,
          case when i.role = 'officer' then 'invited'::user_status else 'active'::user_status end,
          i.territory_id, i.first_name, i.last_name, i.employee_id);
  update invites set accepted_at = now() where id = i.id;
  return i.role::text;
end
$$;

-- What the phone shows right after sign-in, so the person can say "yes, this is me". Only ever the caller's own row.
create function my_identity() returns table (first_name text, last_name text, employee_id text, email text, company text)
language sql stable security definer set search_path = public as $$
  select p.first_name, p.last_name, p.employee_id, p.email, c.name from profiles p join companies c on c.id = p.company_id
  where p.id = auth.uid() and p.status <> 'revoked'
$$;
revoke execute on function my_identity() from public, anon;
grant execute on function my_identity() to authenticated;
