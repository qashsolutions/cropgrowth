-- The admin is the parent: a field officer's work flows up to the office, and the officer sees only what
-- they need. Until now an officer could read every colleague's row in profiles (email, name, employee ID,
-- phone link). This restrictive rule is ANDed with the company rule, so an officer now reads only their own
-- row. Admins and managers are unchanged. Additive only (hard rule 4): no policy is dropped.
create policy profiles_officer_self on profiles as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer' or id = (select auth.uid()));
