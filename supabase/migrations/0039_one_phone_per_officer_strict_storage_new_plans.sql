-- 1. One account, one phone, enforced on every write. An account was already bound to one phone at sign-in
--    (register_device). Now every visit, picking and seed receipt an officer sends must carry that phone's ID.
--    A second phone holding the same account's sign-in cannot add field work.
alter table visits add column device_id text check (device_id is null or length(device_id) between 8 and 100);
alter table pickings add column device_id text check (device_id is null or length(device_id) between 8 and 100);
alter table seed_receipts add column device_id text check (device_id is null or length(device_id) between 8 and 100);

create function require_bound_device() returns trigger language plpgsql security definer set search_path = public as $$
declare p profiles;
begin
  select * into p from profiles where id = auth.uid();
  if found and p.role = 'officer' and (new.device_id is null or p.device_id is null or new.device_id <> p.device_id) then
    raise exception 'This phone is not linked to your account';
  end if;
  return new;
end
$$;
revoke execute on function require_bound_device() from public, anon, authenticated;
create trigger visits_bound_device before insert or update on visits for each row execute function require_bound_device();
create trigger pickings_bound_device before insert or update on pickings for each row execute function require_bound_device();
create trigger receipts_bound_device before insert or update on seed_receipts for each row execute function require_bound_device();

-- 2. Storage is enforced strictly: every upload checks the exact space used now, not a 10-minute-old count.
--    At most one photo (5 MB) can land past the limit. Same function name and result (hard rule 4).
create function storage_bytes_exact(p_company uuid) returns bigint language sql stable security definer set search_path = public as $$
  select coalesce(sum((o.metadata->>'size')::bigint), 0) from storage.objects o
   where o.bucket_id in ('visit-photos', 'visit-selfies') and o.name like p_company::text || '/%'
$$;
revoke execute on function storage_bytes_exact(uuid) from public, anon, authenticated;
create or replace function storage_has_room() returns boolean language sql security definer set search_path = public as $$
  select storage_bytes_exact(c.id) < pl.storage_gb::bigint * 1073741824
  from companies c join plans pl on pl.key = c.plan where c.id = my_company()
$$;

-- 3. New plans, set by the product owner on 6 Dec 2026: ₹2,000 a month per field officer (₹24,000 a year) and
--    ₹3,000 a month for the admin (₹36,000 a year). The admin price never changes. Bigger teams pay less per officer:
--      3 officers  0% off: 36,000 + 3 x 24,000            = ₹1,08,000
--      5 officers 10% off: 36,000 + 5 x 21,600            = ₹1,44,000
--      7 officers 15% off: 36,000 + 7 x 20,400 = 1,78,800 -> ₹1,79,000
--     10 officers 20% off: 36,000 + 10 x 19,200           = ₹2,28,000
--     15 officers 25% off: 36,000 + 15 x 18,000           = ₹3,06,000
--    Storage: about 1 GB per officer per season, two seasons a year, plus 2 GB.
--    25 visits a day per officer is far above one person's day, and low enough that sharing one sign-in shows.
insert into plans (key, label, sort, public, needs_subscription, price_inr, period, note, admin_seats, officer_seats, storage_gb,
                   visits_per_day, photos_per_visit, max_photo_mb, trial_days, grace_days, custom) values
  ('three',   '3 officers',  1, true, true, 108000, 'year', 'For a small team',      1, 3,  8, 25, 12, 5, 30, 10, false),
  ('five',    '5 officers',  2, true, true, 144000, 'year', '10% less per officer',  1, 5,  12, 25, 12, 5, 30, 10, false),
  ('seven',   '7 officers',  3, true, true, 179000, 'year', '15% less per officer',  1, 7,  16, 25, 12, 5, 30, 10, false),
  ('ten',     '10 officers', 4, true, true, 228000, 'year', '20% less per officer',  1, 10, 22, 25, 12, 5, 30, 10, false),
  ('fifteen', '15 officers', 5, true, true, 306000, 'year', '25% less per officer',  1, 15, 32, 25, 12, 5, 30, 10, false)
on conflict (key) do nothing;
-- The older plans stay for any company already on them, but are no longer offered.
update plans set public = false where key in ('seasonal', 'team', 'starter', 'growth');
update plans set sort = 6, note = 'For teams above 15 officers' where key = 'enterprise';
update faqs set published = false where question in ('What is the Seasonal plan?', 'What is the Team plan?');
update faqs set answer = 'For teams above 15 field officers. Seats and storage fit your team. Write to us for a price.' where question = 'What is the Enterprise plan?';
insert into faqs (section, question, answer, sort, published)
select f.section, 'How are plans priced?', 'Each plan has 1 admin and a set number of field officers. Bigger teams pay less for each officer.', 202, true
from faqs f where f.question = 'What is the Enterprise plan?'
and not exists (select 1 from faqs where question = 'How are plans priced?');
