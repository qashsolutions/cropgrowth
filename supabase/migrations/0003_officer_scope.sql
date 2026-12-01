-- Officers see and write only their assigned growers and what hangs off them.
-- Admins, managers and owners see the whole company. Visits stay write-once.

-- The officer who registers a grower is assigned to it.
create function assign_creator_to_grower() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (select role from profiles where id = new.created_by) = 'officer' then
    insert into grower_officers (company_id, grower_id, officer_id)
    values (new.company_id, new.id, new.created_by)
    on conflict do nothing;
  end if;
  return new;
end
$$;
revoke execute on function assign_creator_to_grower() from public, anon, authenticated;

create trigger growers_assign_creator
  after insert on growers
  for each row execute function assign_creator_to_grower();

-- ---------- Read rules ----------
drop policy company_read on grower_officers;
create policy assignment_read on grower_officers for select
  using (company_id = my_company()
         and (my_role() <> 'officer' or officer_id = auth.uid()));

drop policy company_read on growers;
create policy grower_read on growers for select
  using (company_id = my_company()
         and (my_role() <> 'officer'
              or created_by = auth.uid()
              or exists (select 1 from grower_officers a
                         where a.grower_id = growers.id and a.officer_id = auth.uid())));

-- Each child table is visible when its parent is visible.
drop policy company_read on plots;
create policy plot_read on plots for select
  using (company_id = my_company()
         and exists (select 1 from growers g where g.id = plots.grower_id));

drop policy company_read on lots;
create policy lot_read on lots for select
  using (company_id = my_company()
         and exists (select 1 from plots p where p.id = lots.plot_id));

drop policy company_read on visits;
create policy visit_read on visits for select
  using (company_id = my_company()
         and exists (select 1 from lots l where l.id = visits.lot_id));

drop policy company_read on visit_photos;
create policy photo_read on visit_photos for select
  using (company_id = my_company()
         and exists (select 1 from visits v where v.id = visit_photos.visit_id));

drop policy company_read on notes;
create policy note_read on notes for select
  using (company_id = my_company()
         and exists (select 1 from visits v where v.id = notes.visit_id));

drop policy company_read on pickings;
create policy picking_read on pickings for select
  using (company_id = my_company()
         and exists (select 1 from lots l where l.id = pickings.lot_id));

drop policy company_read on seed_receipts;
create policy receipt_read on seed_receipts for select
  using (company_id = my_company()
         and exists (select 1 from lots l where l.id = seed_receipts.lot_id));

drop policy company_read on lab_results;
create policy lab_read on lab_results for select
  using (company_id = my_company()
         and exists (select 1 from lots l where l.id = lab_results.lot_id));

-- ---------- Write rules ----------
-- Registration: any active user, for their own company, under a parent they can see.
drop policy field_insert on growers;
create policy grower_insert on growers for insert
  with check (company_id = my_company() and created_by = auth.uid());

create policy grower_update on growers for update
  using (company_id = my_company()
         and (my_role() <> 'officer'
              or exists (select 1 from grower_officers a
                         where a.grower_id = growers.id and a.officer_id = auth.uid())))
  with check (company_id = my_company());

drop policy field_insert on plots;
create policy plot_insert on plots for insert
  with check (company_id = my_company() and created_by = auth.uid()
              and exists (select 1 from growers g where g.id = grower_id));

create policy plot_update on plots for update
  using (company_id = my_company()
         and exists (select 1 from growers g where g.id = plots.grower_id))
  with check (company_id = my_company());

drop policy field_insert on lots;
create policy lot_insert on lots for insert
  with check (company_id = my_company() and created_by = auth.uid()
              and exists (select 1 from plots p where p.id = plot_id));

-- Field work: officers and managers only. Admins cannot record it.
drop policy visit_insert on visits;
create policy visit_insert on visits for insert
  with check (company_id = my_company() and officer_id = auth.uid()
              and my_role() in ('officer', 'manager')
              and exists (select 1 from lots l where l.id = lot_id));

drop policy field_insert on visit_photos;
create policy photo_insert on visit_photos for insert
  with check (company_id = my_company()
              and exists (select 1 from visits v
                          where v.id = visit_id and v.officer_id = auth.uid()));

drop policy field_insert on notes;
create policy note_insert on notes for insert
  with check (company_id = my_company()
              and exists (select 1 from visits v
                          where v.id = visit_id and v.officer_id = auth.uid()));

drop policy field_insert on pickings;
create policy picking_insert on pickings for insert
  with check (company_id = my_company() and created_by = auth.uid()
              and my_role() in ('officer', 'manager')
              and exists (select 1 from lots l where l.id = lot_id));

drop policy field_insert on seed_receipts;
create policy receipt_insert on seed_receipts for insert
  with check (company_id = my_company() and created_by = auth.uid()
              and my_role() in ('officer', 'manager')
              and exists (select 1 from lots l where l.id = lot_id));

-- No update or delete rule exists for visits, photos, notes, pickings or
-- receipts, so a synced record cannot be changed (rule R10).
