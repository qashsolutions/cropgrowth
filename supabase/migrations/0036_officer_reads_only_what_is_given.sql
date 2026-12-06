-- The admin is the parent. A field officer reads only (1) what they recorded themselves and what sits under the
-- growers they were given, and (2) what the admin set up for them to work with. Nothing else, by default.
-- Every rule below is RESTRICTIVE: it is ANDed with the company rule, so it can only take rows away, and only from
-- officers. Admins and managers are unchanged. No policy is dropped (hard rule 4).
--
-- Kept for officers, because the admin gives them to do the work: hybrids, crop templates (stage days),
-- quality checks, plans and FAQs (product-wide), their own growers and everything under them.

-- 1. The company row holds the plan, paid-until dates, seats and settings. Officers get only the name and logo.
create policy companies_not_officer on companies as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer');
create function my_brand() returns table (id uuid, name text, logo_path text)
language sql stable security definer set search_path = public as $$
  select c.id, c.name, c.logo_path from companies c where c.id = my_company()
$$;
revoke execute on function my_brand() from public, anon;
grant execute on function my_brand() to authenticated;

-- 2. Storage use is the admin's business.
create policy usage_not_officer on company_usage as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer');

-- 3. Parent seed stock (quantity_g) is the admin's. Officers get only the lot numbers they pick when starting a lot.
create policy parent_lots_not_officer on parent_lots as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer');
create function my_parent_lots() returns table (id uuid, hybrid_id uuid, kind text, lot_number text)
language sql stable security definer set search_path = public as $$
  select x.id, x.hybrid_id, x.kind::text, x.lot_number from parent_lots x where x.company_id = my_company()
$$;
revoke execute on function my_parent_lots() from public, anon;
grant execute on function my_parent_lots() to authenticated;

-- 4. Organisers: the ones the officer added, the ones over their own growers, and the ones in the territory the
--    admin gave them. An officer with no territory sees no others.
create policy organisers_officer_scope on organisers as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer'
         or created_by = (select auth.uid())
         or exists (select 1 from growers g where g.organiser_id = organisers.id)
         or state = (select t.state from profiles p join territories t on t.id = p.territory_id where p.id = (select auth.uid())));

-- 5. Territories: only the officer's own.
create policy territories_officer_own on territories as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer'
         or id = (select p.territory_id from profiles p where p.id = (select auth.uid())));

-- 6. Production targets and the rule builder's rules are the office's planning, not field work.
create policy targets_not_officer on production_targets as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer');
create policy rules_not_officer on rules as restrictive for select to authenticated
  using ((select my_role()) is distinct from 'officer');

-- 7. my_access(): an officer's phone needs the plan dates to lock itself offline (rule R16), not seat counts or
--    storage use. Those keys are removed for officers only. This narrows what officers receive; it is a deliberate,
--    recorded exception to hard rule 4 for security. Admins receive exactly what they did before.
create or replace function my_access() returns jsonb
language plpgsql security definer set search_path = public as $$
declare p profiles; c companies; pl plans; st text; ended date; grace_end date; out jsonb;
begin
  select * into p from profiles where id = auth.uid();
  if not found then return null; end if;
  select * into c from companies where id = p.company_id;
  select * into pl from plans where key = c.plan;
  st := access_state(c.id);
  ended := greatest(coalesce(c.paid_until, c.trial_ends_on), c.trial_ends_on);
  grace_end := add_business_days(ended, pl.grace_days);
  out := jsonb_build_object(
    'state', st, 'account', p.status, 'role', p.role, 'company', c.name, 'plan', pl.key, 'plan_label', pl.label,
    'suspended', c.suspended, 'needs_subscription', pl.needs_subscription, 'trial_ends_on', c.trial_ends_on, 'paid_until', c.paid_until,
    'grace_days', pl.grace_days, 'ended_on', ended, 'grace_ends_on', grace_end,
    'days_left', case st when 'trial' then c.trial_ends_on - india_today() when 'active' then c.paid_until - india_today() when 'grace' then grace_end - india_today() end,
    'admin_seats', c.admin_seat_limit, 'officer_seats', c.officer_seat_limit,
    'admins_used', seats_used(c.id, false), 'officers_used', seats_used(c.id, true),
    'storage_gb', pl.storage_gb, 'storage_bytes', storage_bytes_now(c.id),
    'storage_full', storage_bytes_now(c.id) >= pl.storage_gb::bigint * 1073741824,
    'visits_per_day', coalesce((c.settings->>'daily_visit_limit')::int, pl.visits_per_day),
    'photos_per_visit', pl.photos_per_visit, 'max_photo_mb', pl.max_photo_mb);
  if p.role = 'officer' then
    out := out - 'plan' - 'admin_seats' - 'officer_seats' - 'admins_used' - 'officers_used' - 'storage_gb' - 'storage_bytes';
  end if;
  return out;
end
$$;
