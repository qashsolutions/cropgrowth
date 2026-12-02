-- Found by load testing a Growth-size company (50 officers, 2,500 lots, 40,000 visits):
-- the team page took 28 seconds and would have timed out; saving one visit took half a second.
-- Cause: every access rule called my_company(), my_role() and auth.uid() once per row.
-- Fix: wrap those calls in a scalar sub-select so Postgres works them out once per query.
-- The rules themselves are unchanged; tests/sql/attack_test.sql was re-run afterwards.
-- After: team page 0.5 s, one visit 14 ms.
do $$
declare pol record; q2 text; w2 text;
begin
  for pol in select schemaname, tablename, policyname, qual, with_check from pg_policies where schemaname in ('public','storage')
      and (coalesce(qual,'') ~ '(my_company|my_role|is_superadmin|auth\.uid)\(\)' or coalesce(with_check,'') ~ '(my_company|my_role|is_superadmin|auth\.uid)\(\)') loop
    q2 := regexp_replace(regexp_replace(pol.qual, '(?<!select )\m(my_company|my_role|is_superadmin)\(\)', '(select \1())', 'g'), '(?<!select )auth\.uid\(\)', '(select auth.uid())', 'g');
    w2 := regexp_replace(regexp_replace(pol.with_check, '(?<!select )\m(my_company|my_role|is_superadmin)\(\)', '(select \1())', 'g'), '(?<!select )auth\.uid\(\)', '(select auth.uid())', 'g');
    execute format('alter policy %I on %I.%I%s%s', pol.policyname, pol.schemaname, pol.tablename,
      case when q2 is not null then ' using (' || q2 || ')' else '' end, case when w2 is not null then ' with check (' || w2 || ')' else '' end);
  end loop;
end $$;
-- New policies must be written the same way: (select my_company()), never bare my_company().

create index if not exists flags_open_by_lot on flags (lot_id) where not resolved;
create index if not exists lots_plot on lots (plot_id);
create index if not exists growers_organiser on growers (organiser_id);
create index if not exists grower_officers_officer on grower_officers (officer_id, grower_id);
create index if not exists pickings_lot on pickings (lot_id);
create index if not exists seed_receipts_lot on seed_receipts (lot_id);
create index if not exists lab_results_lot on lab_results (lot_id);
create index if not exists notes_visit on notes (visit_id);
create index if not exists visit_photos_visit on visit_photos (visit_id);
