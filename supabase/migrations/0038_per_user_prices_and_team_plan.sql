-- New prices, set by the product owner on 6 Dec 2026: US$50 per user per season, two seasons a year.
-- Prices stay in rupees in this table only. Converted at about ₹94.85 to US$1 (6 Dec 2026), rounded to the nearest ₹1,000.
--   Seasonal  1 admin + 3 officers, one season:  4 x $50       = $200   -> ₹19,000
--   Team      1 admin + 5 officers, one year:    6 x $50 x 2   = $600   -> ₹57,000   (new)
--   Starter   1 admin + 10 officers, one year:  11 x $50 x 2   = $1,100 -> ₹1,04,000
--   Growth    2 admins + 50 officers, one year: 52 x $50 x 2   = $5,200 -> ₹4,93,000
-- Notes no longer carry a price, so a price change is one number.
update plans set price_inr = 19000 where key = 'seasonal';
update plans set price_inr = 104000, note = 'For up to 10 field officers', sort = 3 where key = 'starter';
update plans set price_inr = 493000, sort = 4 where key = 'growth';
update plans set sort = 5 where key = 'enterprise';
-- Storage: about 1 GB per officer per season (the same estimate as the other plans), plus room.
insert into plans (key, label, sort, public, needs_subscription, price_inr, period, note, admin_seats, officer_seats, storage_gb,
                   visits_per_day, photos_per_visit, max_photo_mb, trial_days, grace_days, custom)
values ('team', 'Team', 2, true, true, 57000, 'year', 'For up to 5 field officers', 1, 5, 15, 100, 12, 5, 30, 10, false)
on conflict (key) do nothing;
insert into faqs (section, question, answer, sort, published)
select f.section, 'What is the Team plan?', 'One year, paid up front. It covers 1 admin and up to 5 field officers. See Pricing for the price.', 203, true
from faqs f where f.question = 'What is the Seasonal plan?'
and not exists (select 1 from faqs where question = 'What is the Team plan?');
