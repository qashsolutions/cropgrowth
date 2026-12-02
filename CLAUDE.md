# Build rules for this repo

Read these before any change. They come from the product spec.

## Scope
- Version 1 only: organisers, growers, plots, lots, weekly visits, pickings, seed receipt,
  lab result, admin web, rule builder, licence guardrails.
- Crops: 11 vegetable crops. Tomato, chilli and okra come first; the other eight have draft stage days.
- Out: sales, inventory, payments, grower logins, other languages, imagery,
  analytics dashboards, public API, iOS. Put new ideas in `docs/later.md`.

## Hard rules
1. No AI or ML call at runtime. Calculations are the rules in `spec/rules.md`.
2. A field exists only if it is in `spec/fields.csv`. Add it there first.
3. Every table has `company_id` and row-level security.
4. Additive changes only: add columns and API fields, never rename or drop.
5. Feature modules (growers, lots, visits, harvest, lab) depend on core and
   templates only, never on each other. The build must fail otherwise.
6. Phone-side rules are Kotlin. Server-side are SQL or Python. Both are
   tested against the same worked examples in `spec/rules.md`.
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
- Requiring face or fingerprint differs by phone model.
- The Android app is tested on a simulated Android only, never on a real phone or emulator.
- Phone sign-in needs the 6-digit code in the Supabase email template.
- Stage days for the eight newer crops, and the crop and season codes, await the seed company.
