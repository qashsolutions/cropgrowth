-- Where each lot is, for the map on the admin Home page: the plot's saved pin.
-- Built on company_tree(), so it returns the same rows to the same people (none to an officer).
create or replace function public.lot_pins()
returns table (id uuid, pin_lat double precision, pin_lng double precision)
language sql stable security invoker set search_path = public as $$
  select t.id, p.pin_lat, p.pin_lng
  from company_tree() t join lots l on l.id = t.id join plots p on p.id = l.plot_id
  where p.pin_lat is not null and p.pin_lng is not null
$$;
grant execute on function public.lot_pins() to authenticated;
