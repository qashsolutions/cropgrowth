-- The seed receipt becomes a document: its own number and check code (rule R19), who handed the seed over,
-- their signature, a list for the office and a check anyone holding the receipt can run. Additive only (hard rule 4).
alter table seed_receipts add column handed_by text check (handed_by is null or handed_by in ('Grower', 'Organiser', 'Other'));
alter table seed_receipts add column handed_name text check (handed_name is null or length(handed_name) between 2 and 80);
-- The signature is the pen strokes as text ("M40 120 L52 118 ..."), in a 600 by 200 box. No file to store or sync.
alter table seed_receipts add column signature text check (signature is null or (length(signature) <= 8000 and signature ~ '^[ML0-9 ]+$'));

-- R19. Both come from the record ID, which the phone makes, so the phone can print them with no signal.
create function receipt_no(p_id uuid) returns text language sql immutable as $$
  select 'R-' || upper(substr(replace(p_id::text, '-', ''), 1, 5)) || '-' || upper(substr(replace(p_id::text, '-', ''), 6, 5))
$$;
create function receipt_code(p_id uuid) returns text language sql immutable as $$
  select upper(right(replace(p_id::text, '-', ''), 8))
$$;
alter table seed_receipts add column receipt_no text generated always as (receipt_no(id)) stored;
alter table seed_receipts add column check_code text generated always as (receipt_code(id)) stored;
create index seed_receipts_no on seed_receipts (receipt_no);

-- For the Receipts page. Row-level security decides what is seen.
create function receipt_list() returns table (
  id uuid, receipt_no text, check_code text, received_on date, received_at text, seed_kg numeric, moisture_pct numeric, method text,
  handed_by text, handed_name text, signature text, lot_id uuid, lot_code text, crop text, hybrid text, grower text, village text, state text,
  organiser text, officer text, company text)
language sql stable security invoker set search_path = public as $$
  select r.id, r.receipt_no, r.check_code, r.received_on, r.received_at, r.seed_kg, r.moisture_pct, r.method, r.handed_by, r.handed_name, r.signature,
         l.id, l.lot_code, h.crop::text, h.name, g.name, g.village, g.state, coalesce(o.code || ' · ' || o.name, 'No organiser'), coalesce(pr.email, ''), c.name
  from seed_receipts r join lots l on l.id = r.lot_id join hybrids h on h.id = l.hybrid_id join plots p on p.id = l.plot_id join growers g on g.id = p.grower_id
  join companies c on c.id = r.company_id left join organisers o on o.id = g.organiser_id left join profiles pr on pr.id = r.created_by
$$;
revoke execute on function receipt_list() from public, anon;
grant execute on function receipt_list() to authenticated;

-- The check behind the QR code. Anyone with the number and the code printed on a receipt may ask; no sign-in.
-- It answers with the few facts printed on that receipt and no names. A wrong number or code gets nothing.
create function receipt_check(p_no text, p_code text) returns table (
  company text, receipt_no text, received_on date, seed_kg numeric, moisture_pct numeric, crop text, lot_code text, received_at text)
language sql stable security definer set search_path = public as $$
  select c.name, r.receipt_no, r.received_on, r.seed_kg, r.moisture_pct, h.crop::text, l.lot_code, r.received_at
  from seed_receipts r join lots l on l.id = r.lot_id join hybrids h on h.id = l.hybrid_id join companies c on c.id = r.company_id
  where r.receipt_no = upper(btrim(p_no)) and r.check_code = upper(btrim(p_code)) and length(btrim(p_code)) = 8
$$;
revoke execute on function receipt_check(text, text) from public;
grant execute on function receipt_check(text, text) to anon, authenticated;
