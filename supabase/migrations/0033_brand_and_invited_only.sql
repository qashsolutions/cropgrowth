-- 1. The company's logo and name, set by its admin and shown on the phone and on receipts.
-- 2. Only invited emails can ever get an account. Additive only (hard rule 4).

-- Logo: one small picture per company, in a public bucket (a logo is not a secret; the phone and the receipt read it by link).
-- Path: company-logos/<company_id>/logo-<time>.<png|jpg|webp>. A new upload gets a new path, so phones notice the change.
alter table companies add column logo_path text check (logo_path is null or length(logo_path) <= 200);
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types) values
  ('company-logos', 'company-logos', true, 512000, array['image/png', 'image/jpeg', 'image/webp'])
on conflict (id) do nothing;
create policy logo_upload on storage.objects for insert to authenticated
  with check (bucket_id = 'company-logos' and (storage.foldername(name))[1] = (select my_company())::text and (select my_role()) in ('owner', 'admin'));

create function set_company_logo(p_path text) returns void language plpgsql security definer set search_path = public as $$
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  if p_path is not null and p_path !~ ('^' || my_company()::text || '/logo-[0-9]+\.(png|jpg|webp)$') then raise exception 'Not a logo of this company'; end if;
  update companies set logo_path = p_path where id = my_company();
end
$$;
create function set_company_name(p_name text) returns void language plpgsql security definer set search_path = public as $$
begin
  if my_role() not in ('owner', 'admin') then raise exception 'Not allowed'; end if;
  if length(btrim(coalesce(p_name, ''))) not between 2 and 40 then raise exception 'The name needs 2 to 40 letters'; end if;
  update companies set name = btrim(p_name) where id = my_company();
end
$$;
revoke execute on function set_company_logo(text), set_company_name(text) from public, anon;
grant execute on function set_company_logo(text), set_company_name(text) to authenticated;

-- Supabase Auth calls this just before it makes a new account ("Before User Created" hook; switch it on in the
-- dashboard under Authentication, Hooks). An email gets an account only if an admin has invited it, it already
-- belongs to a company, or it is a platform admin. Everyone else is refused and no code is emailed.
create function hook_only_invited(event jsonb) returns jsonb language plpgsql security definer set search_path = public as $$
declare e text := lower(coalesce(event->'user'->>'email', ''));
begin
  if exists (select 1 from invites i where i.email = e and i.accepted_at is null)
     or exists (select 1 from profiles p where lower(p.email) = e and p.status <> 'revoked')
     or exists (select 1 from platform_admins a where a.email = e) then
    return '{}'::jsonb;
  end if;
  return jsonb_build_object('error', jsonb_build_object('http_code', 403, 'message', 'Your admin must invite you first.'));
end
$$;
revoke execute on function hook_only_invited(jsonb) from public, anon, authenticated;
grant execute on function hook_only_invited(jsonb) to supabase_auth_admin;
