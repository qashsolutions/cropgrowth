-- The on-site distance now comes from the crop template the admin edits,
-- then the company setting, then 50 m.
create or replace function visit_set_on_site() returns trigger
language plpgsql security definer set search_path = public as $$
declare plat double precision; plng double precision; c crop; tol numeric;
begin
  if new.lat is null or new.lng is null then
    new.on_site := null;
    return new;
  end if;
  select p.pin_lat, p.pin_lng, h.crop into plat, plng, c
    from lots l join plots p on p.id = l.plot_id join hybrids h on h.id = l.hybrid_id
    where l.id = new.lot_id;
  select coalesce(
    (select (t.settings->>'gps_tolerance_m')::numeric from crop_templates t
       where t.company_id = new.company_id and t.crop = c),
    (select (settings->>'gps_tolerance_m')::numeric from companies where id = new.company_id),
    50) into tol;
  new.on_site := haversine_m(new.lat, new.lng, plat, plng) <= tol;
  return new;
end
$$;
