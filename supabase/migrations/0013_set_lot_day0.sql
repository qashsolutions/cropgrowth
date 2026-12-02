-- The phone records day 0 (transplant or sowing date) on a visit, often after the lot
-- has synced. Officers cannot update lots directly, so this function sets it once.
create function set_lot_day0(p_lot uuid, p_day0 date) returns void
language plpgsql security definer set search_path = public as $$
declare l lots;
begin
  if p_day0 is null then raise exception 'Enter a date'; end if;
  select x.* into l from lots x join plots p on p.id = x.plot_id
   where x.id = p_lot and x.company_id = my_company()
     and (my_role() in ('owner', 'admin', 'manager')
          or exists (select 1 from grower_officers a where a.grower_id = p.grower_id and a.officer_id = auth.uid()));
  if not found then raise exception 'Not allowed'; end if;
  if l.day0 is not null and my_role() = 'officer' then return; end if;   -- first value stands; an admin may correct it
  update lots set day0 = p_day0 where id = p_lot;
  insert into audit_log (company_id, actor_id, entity, entity_id, field, old_value, new_value)
  values (l.company_id, auth.uid(), 'lot', l.id, 'day0', l.day0::text, p_day0::text);
end
$$;
revoke execute on function set_lot_day0(uuid, date) from public, anon;
grant execute on function set_lot_day0(uuid, date) to authenticated;
