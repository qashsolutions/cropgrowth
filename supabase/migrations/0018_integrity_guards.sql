-- Closes gaps found by negative testing on 2 Dec 2026. The phone app already refuses all of
-- these; the guards stop someone who skips the app and writes to the server directly.
--  * a grower linked to another company's organiser; a lot using another company's hybrid or parent seed
--  * oversized text, a GPS pin off the earth, a junk or enormous boundary, a photo path in another company's folder
--  * a lot ID with odd characters, an impossible year, more contracted area than the plot has

create function guard_text(label text, value text, max_len int) returns void
language plpgsql immutable set search_path = public as $$
begin
  if value is not null and length(value) > max_len then raise exception '% is too long', label; end if;
end
$$;

create function organisers_guard() returns trigger language plpgsql set search_path = public as $$
begin
  perform guard_text('Village', new.village, 80); perform guard_text('District', new.district, 80); perform guard_text('Taluk', new.taluk, 80);
  perform guard_text('Address', new.address1, 200); perform guard_text('Address', new.address2, 200); perform guard_text('Email', new.email, 160);
  return new;
end
$$;
create trigger organisers_guard before insert or update on organisers for each row execute function organisers_guard();

create function growers_guard() returns trigger language plpgsql security definer set search_path = public as $$
begin
  perform guard_text('Name', new.name, 120); perform guard_text('Village', new.village, 80); perform guard_text('District', new.district, 80);
  perform guard_text('Taluk', new.taluk, 80); perform guard_text('Address', new.address1, 200); perform guard_text('Address', new.address2, 200);
  perform guard_text('Email', new.email, 160);
  if new.organiser_id is not null and not exists (select 1 from organisers o where o.id = new.organiser_id and o.company_id = new.company_id) then
    raise exception 'Organiser not found';
  end if;
  return new;
end
$$;
create trigger growers_guard before insert or update on growers for each row execute function growers_guard();

create function plots_guard() returns trigger language plpgsql set search_path = public as $$
declare pt jsonb;
begin
  perform guard_text('Plot name', new.name, 80); perform guard_text('Previous crop', new.previous_crop, 80);
  if new.pin_lat is not null and (new.pin_lat < -90 or new.pin_lat > 90) then raise exception 'GPS pin is not valid'; end if;
  if new.pin_lng is not null and (new.pin_lng < -180 or new.pin_lng > 180) then raise exception 'GPS pin is not valid'; end if;
  if new.photo_path is not null and (length(new.photo_path) > 200 or position(new.company_id::text || '/' in new.photo_path) <> 1) then
    raise exception 'Photo path is not valid';
  end if;
  if new.boundary is not null then
    if jsonb_typeof(new.boundary) <> 'array' or jsonb_array_length(new.boundary) < 3 or jsonb_array_length(new.boundary) > 200 then
      raise exception 'Boundary needs 3 to 200 corners';
    end if;
    for pt in select * from jsonb_array_elements(new.boundary) loop
      if jsonb_typeof(pt) <> 'array' or jsonb_array_length(pt) <> 2
         or jsonb_typeof(pt->0) <> 'number' or jsonb_typeof(pt->1) <> 'number'
         or (pt->>0)::numeric not between -90 and 90 or (pt->>1)::numeric not between -180 and 180 then
        raise exception 'Boundary corner is not valid';
      end if;
    end loop;
  end if;
  return new;
end
$$;
create trigger plots_guard before insert or update on plots for each row execute function plots_guard();

create function lots_guard() returns trigger language plpgsql security definer set search_path = public as $$
declare plot_area numeric;
begin
  if new.lot_code !~ '^[A-Z0-9-]{3,30}$' then raise exception 'Lot ID is not valid'; end if;
  if new.season !~ '^[A-Za-z ]{2,20}$' then raise exception 'Season is not valid'; end if;
  if new.year < 2020 or new.year > 2100 then raise exception 'Year is not valid'; end if;
  if not exists (select 1 from hybrids h where h.id = new.hybrid_id and h.company_id = new.company_id) then raise exception 'Hybrid not found'; end if;
  if not exists (select 1 from parent_lots x where x.id = new.female_parent_lot_id and x.company_id = new.company_id and x.hybrid_id = new.hybrid_id and x.kind = 'female') then
    raise exception 'Female parent lot does not match the hybrid';
  end if;
  if not exists (select 1 from parent_lots x where x.id = new.male_parent_lot_id and x.company_id = new.company_id and x.hybrid_id = new.hybrid_id and x.kind = 'male') then
    raise exception 'Male parent lot does not match the hybrid';
  end if;
  select p.area into plot_area from plots p where p.id = new.plot_id and p.company_id = new.company_id;
  if not found then raise exception 'Plot not found'; end if;
  if new.contracted_area is not null and (new.contracted_area <= 0 or new.contracted_area > plot_area) then
    raise exception 'Contracted area cannot be more than the plot area';
  end if;
  return new;
end
$$;
create trigger lots_guard before insert or update on lots for each row execute function lots_guard();

revoke execute on function organisers_guard() from public, anon, authenticated;
revoke execute on function growers_guard() from public, anon, authenticated;
revoke execute on function plots_guard() from public, anon, authenticated;
revoke execute on function lots_guard() from public, anon, authenticated;
