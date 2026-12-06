-- The admin's share of a plan's price, so the pricing page can show the price per officer without typing any number
-- into the page. The admin's share is the same on every plan (₹36,000 a year). Additive only.
alter table plans add column admin_price_inr int check (admin_price_inr is null or admin_price_inr >= 0);
update plans set admin_price_inr = 36000 where key in ('three', 'five', 'seven', 'ten', 'fifteen');
