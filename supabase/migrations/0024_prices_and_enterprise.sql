-- New prices, and an Enterprise plan whose price is agreed with us.
-- Prices live only in this table; the pricing page reads them.
alter table plans add column custom boolean not null default false;   -- true: price and quotas are agreed per company

update plans set price_inr = 8000 where key = 'seasonal';
update plans set price_inr = 120000, note = '₹10,000 a month, billed yearly' where key = 'starter';
update plans set price_inr = 400000 where key = 'growth';

-- The seats and storage here are only where a new Enterprise company starts; the product owner sets them per company.
insert into plans (key, label, sort, public, needs_subscription, custom, price_inr, period, note, admin_seats, officer_seats, storage_gb, visits_per_day, photos_per_visit, max_photo_mb)
values ('enterprise', 'Enterprise', 4, true, true, true, null, 'year', 'For teams above 50 officers', 5, 100, 250, 100, 12, 5);

-- The help text no longer repeats a price.
update faqs set answer = 'One season, paid up front. It covers 1 admin and up to 3 field officers. See Pricing for the price.'
 where question = 'What is the Seasonal plan?';
insert into faqs (section, question, answer, sort)
select f.section, 'What is the Enterprise plan?', 'For teams above 50 field officers. Seats and storage fit your team. Write to us for a price.', f.sort + 1
from faqs f where f.question = 'What is the Seasonal plan?';
