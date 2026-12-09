# Build rules for this repo

Read these before any change. They come from the product spec.

## Scope
- Version 1 only: organisers, growers, plots, lots, weekly visits, pickings, seed receipt,
  lab result, admin web, rule builder, licence guardrails, production targets, parent seed
  balance, crop calendar, area from walked corners, projection, insights charts, spreadsheet import,
  plans with quotas, trial, subscription dates, grace period and reminder queue,
  company quality checks with rank, weight and a weighted picking score (rule R18),
  seed receipt as a document: number, check code, QR code, signature, PDF share, check page (rule R19).
- Crops: 11 vegetable crops. Tomato, chilli and okra come first; the other eight have draft stage days.
- Plans: prices and quotas live only in the `plans` table. Never type a seat, storage or price number
  into a page. Access follows rule R16; the product owner records paid-until dates by hand.
- Out: sales, inventory beyond parent seed balance, taking payments, grower logins, other languages,
  imagery, weather, public API, iOS. Put new ideas in `docs/later.md`.
- Insights and projections are fixed sums over the company's own records (rules R12 to R15).
  Never call them a forecast or AI. Charts use `web/components/Bars.tsx` and its fixed colour order.

## Hard rules
1. No AI or ML call at runtime. Calculations are the rules in `spec/rules.md`.
2. A field exists only if it is in `spec/fields.csv`. Add it there first. A farming term gets one plain line in
   `spec/help.csv` (same field ID); forms show it under the field as "What is this?".
3. Every table has `company_id` and row-level security. Two product-wide lists have no
   `company_id` by design: `plans` and `faqs`. They still have row-level security.
4. Additive changes only: add columns and API fields, never rename or drop. To change what a
   function returns, add a new function and make the old name read it (see `lot_outlook`).
   One exception: removing data an officer must not see is allowed, and recorded (see `my_access`, migration 0036).
8. The admin is the parent. An officer reads only what they recorded, what sits under the growers they were given,
   and what the admin set up for them. Every new table needs an officer rule; test it in `tests/sql/officer_scope_test.sql`.
5. Feature modules (growers, lots, visits, harvest, lab, search) depend on core and
   templates only, never on each other. The build must fail otherwise.
6. Phone-side rules are Kotlin. Server-side are SQL or Python. Both are
   tested against the same worked examples in `spec/rules.md`. The website never works a rule
   out itself; it asks the server and only adds up and draws.
7. Record IDs are UUIDs created on the phone. A visit is edited only by its
   author, and only until it has synced.

## Screen copy
- One headline per screen. Sentences of 8 words or fewer. Grade 6 words.
- A line SVG icon beside every action and status. Never an icon alone.

## Defaults and overrides
Built-in default, then admin default per crop, then officer value per lot.
Log every override with who and when. Units and required flags are admin-only.

## Fixed names
- Android package: `app.cropgrowth`. Once published it can never change.
- Product domain: `cropgrowth.app` (admin website and passkeys). Confirm it is bought before building sign-in.

## Not verified yet
- Passkeys on Supabase are beta. Keep sign-in behind one interface.
- Photo sync through the sync engine is untested.
- Requiring face or fingerprint differs by phone model. The app now refuses a phone with no screen lock; untested on a real phone.
- The "only invited" account check (`hook_only_invited`) does nothing until it is switched on in the Supabase
  dashboard: Authentication, Hooks, Before User Created, Postgres function `public.hook_only_invited`.
- A first-time officer getting a code by email has never been tried end to end.
- The "Is this you?" step on the phone and the invite check step on the Users page have not been seen on a screen.
- Any email can be invited. There is no rule that it must be a company address.
- Notes from the office (`asks`, rule R20) exist on the server and in the demo. The real phone and website do not show them yet.
- There is no push notification. A note reaches the phone at its next sync. Push needs Firebase Cloud Messaging.
- No email tells an officer they were invited. The admin tells them; the officer then asks for a code in the app.
- The company logo upload (Settings) and its download to the phone have not been tried with a real picture.
- The Android app is tested on a simulated Android only, never on a real phone or emulator.
- Phone sign-in needs the 6-digit code in the Supabase email template.
- The "What is this?" help lines (`spec/help.csv`) are our own wording. The seed company has not read them.
- The Good, Fair and Poor meanings for the five built-in checks are our own wording too.
- The Quality page's drag and drop has not been tried in a browser.
- The receipt PDF has never been made: the simulated Android has no PDF engine. Its layout, the share list and the
  signature box under a real finger all need a real phone.
- The receipt QR holds plain text until `RECEIPT_LINK` (phone) and `NEXT_PUBLIC_RECEIPT_LINK` (website) are set to the
  bought domain. The `/check` page and the Receipts page have not been opened in a browser.
- The signature is required on every receipt. The seed company has not confirmed that suits the field.
- The click-through demo is a hand-made copy of the app's screens. Change it whenever a screen changes.
- Reminder emails are queued but not sent: no sender is set up (needs the domain and an email service).
- The plan-ended screens (website and phone) have been tested by rule, never seen by a real lapsed company.
- Storage quotas (8 to 32 GB on the public plans) rest on an estimate of 1 GB per officer per season.
- Field work is refused from any phone but the one bound to the account. Older app builds that do not send the
  phone ID can no longer sync visits, pickings or receipts. Untested on a real phone.
- Insights, Plan, Import, Overview and Home pages have not been seen with real company data. Home has been seen with its sample rows only.
- Amounts due to growers and organisers (pay rates, quality steps) exist only in the click-through demo. There is no server table or rule yet.
- Import has not been tried with a file saved by Microsoft Excel itself.
- The Home map's state borders (DataMeet India) are from before 2019, and its India outline has not been checked
  against the Survey of India's official boundary. Check both before showing the map to customers.
- Stage days for the eight newer crops, and the crop and season codes, await the seed company.
