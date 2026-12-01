-- Fixes from the Supabase security advisor after 0001.
-- 1. Pin search_path on functions.
alter function fruit_set_pct(int, int)      set search_path = public;
alter function yield_pct(numeric, numeric)  set search_path = public;
alter function enforce_seat_limit()         set search_path = public;

-- 2. Signed-out callers must not call the access helpers.
--    Signed-in users keep access: the row-level security policies call them,
--    and they only return the caller's own company and role.
revoke execute on function my_company() from public, anon;
revoke execute on function my_role()    from public, anon;
grant  execute on function my_company() to authenticated;
grant  execute on function my_role()    to authenticated;
