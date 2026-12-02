-- Help questions shown on the public website, and messages sent from it.
-- Both are platform-level: they belong to the product owner, not to a company.

-- 1. Help questions (FAQ). The website reads them; the product owner edits them.
create table faqs (
  id         uuid primary key default gen_random_uuid(),
  section    text not null check (length(trim(section)) between 1 and 40),
  question   text not null check (length(trim(question)) between 1 and 160),
  answer     text not null check (length(trim(answer)) between 1 and 600),
  sort       int  not null default 0,
  published  boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table faqs enable row level security;
create policy faq_read on faqs for select to anon, authenticated using (published);
grant select on faqs to anon, authenticated;

create function sa_faqs() returns setof faqs
language plpgsql stable security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  return query select * from faqs order by section, sort, created_at;
end
$$;
revoke execute on function sa_faqs() from public, anon;
grant execute on function sa_faqs() to authenticated;

create function sa_save_faq(p_id uuid, p_section text, p_question text, p_answer text, p_sort int, p_published boolean)
returns uuid language plpgsql security definer set search_path = public as $$
declare v uuid;
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  if length(trim(coalesce(p_section, ''))) = 0 then raise exception 'Enter a section'; end if;
  if length(trim(coalesce(p_question, ''))) = 0 then raise exception 'Enter a question'; end if;
  if length(trim(coalesce(p_answer, ''))) = 0 then raise exception 'Enter an answer'; end if;
  if p_id is null then
    insert into faqs (section, question, answer, sort, published)
    values (trim(p_section), trim(p_question), trim(p_answer), coalesce(p_sort, 0), coalesce(p_published, true))
    returning id into v;
  else
    update faqs set section = trim(p_section), question = trim(p_question), answer = trim(p_answer),
                    sort = coalesce(p_sort, 0), published = coalesce(p_published, true), updated_at = now()
     where id = p_id returning id into v;
    if v is null then raise exception 'Question not found'; end if;
  end if;
  return v;
end
$$;
revoke execute on function sa_save_faq(uuid, text, text, text, int, boolean) from public, anon;
grant execute on function sa_save_faq(uuid, text, text, text, int, boolean) to authenticated;

-- 2. Messages from the website reuse pilot_requests: a type and a done mark are added.
alter table pilot_requests
  add column kind text not null default 'pilot' check (kind in ('pilot', 'question', 'feature', 'trial')),
  add column done boolean not null default false;

-- A simple brake on spam: at most 30 messages an hour, from anyone.
create function pilot_requests_guard() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (select count(*) from pilot_requests where created_at > now() - interval '1 hour') >= 30 then
    raise exception 'Too many messages. Try again later.';
  end if;
  new.done := false;
  new.created_at := now();
  return new;
end
$$;
revoke execute on function pilot_requests_guard() from public, anon, authenticated;
create trigger pilot_requests_guard before insert on pilot_requests
  for each row execute function pilot_requests_guard();

create function sa_mark_request(p_id uuid, p_done boolean) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not is_superadmin() then raise exception 'Not allowed'; end if;
  update pilot_requests set done = coalesce(p_done, false) where id = p_id;
end
$$;
revoke execute on function sa_mark_request(uuid, boolean) from public, anon;
grant execute on function sa_mark_request(uuid, boolean) to authenticated;

-- 3. Starting questions. The product owner can change them on the Help page.
-- Order runs across the whole list: a section sits where its first question sits.
insert into faqs (section, sort, question, answer) values
  ('Getting started', 101, 'Who is Cropgrowth for?', 'Seed companies that grow hybrid seed with contract farmers. We start with tomato, chilli and okra.'),
  ('Getting started', 102, 'How do I start?', 'Send us a note in the Ask us section. We set up your company and first admin. You sign in with an email link.'),
  ('Getting started', 103, 'Do farmers need to log in?', 'No. Only your own staff use Cropgrowth.'),
  ('Getting started', 104, 'Which languages does it support?', 'English only, for now.'),
  ('Pricing and trial', 201, 'Is there a free trial?', 'Yes. Every plan starts with a 30-day free trial.'),
  ('Pricing and trial', 202, 'What happens after the trial?', 'You pick a plan and pay up front. You can pay for one season or one year.'),
  ('Pricing and trial', 203, 'What is the Seasonal plan?', 'One season for ₹5,000. It covers 1 admin and up to 3 field officers.'),
  ('Pricing and trial', 204, 'What is the Founders plan?', 'The first 10 companies get 50% off the Growth plan. It needs a 4-year plan.'),
  ('Pricing and trial', 205, 'Do prices include tax?', 'No. Prices are in Indian rupees. Taxes are extra.'),
  ('Field visits', 301, 'How often is a plot visited?', 'Once a week. The next visit is set 7 days later.'),
  ('Field visits', 302, 'How do you know the officer was at the plot?', 'Each plot has a GPS pin. Every visit is checked against it.'),
  ('Field visits', 303, 'Can a visit be changed later?', 'No. Once a visit syncs, it is locked.'),
  ('Field visits', 304, 'Can we set our own stage days?', 'Yes. Admins set them for each crop. Officers can adjust them for a lot.'),
  ('Your data', 401, 'Who can see our data?', 'Only your own company''s users. Database rules keep each company apart.'),
  ('Your data', 402, 'Can we get our data out?', 'Yes. Admins can download CSV files at any time.'),
  ('Your data', 403, 'Do you use AI on our data?', 'No. Every number comes from a fixed rule you can check.'),
  ('Phone app', 501, 'Is the Android app ready?', 'Not yet. It is being built. The admin website works today.'),
  ('Phone app', 502, 'Is there an iPhone app?', 'No. The phone app is for Android only.'),
  ('Phone app', 503, 'Will it work with no signal?', 'Yes, once the app is ready. Visits save on the phone and sync later.');
