# Decision log

| Date | Decision | Why | Status |
|---|---|---|---|
| 2026-12-01 | Native Android for officers, website for admin | Offline data safety on the phone | Agreed |
| 2026-12-01 | Managed Postgres with a sync engine | Avoid writing sync by hand | Proposed, untested |
| 2026-12-01 | Stage-specific visit fields stored as JSON keyed by field ID | New fields need no schema change | Proposed |
| 2026-12-01 | Plot location is a GPS pin; boundary optional | Works offline, one tap | Agreed |
| 2026-12-01 | Defaults with admin and per-lot overrides | Timing varies by region, soil, irrigation | Agreed |
| 2026-12-01 | Pick-list rule builder in version 1; no flow canvas | Fewer ways to build a wrong rule | Agreed |
| 2026-12-01 | One seat, one person, one phone; selfie at visits | Stop shared logins | Agreed |
| 2026-12-01 | Selfies reviewed by people, no face matching | No AI at runtime | Agreed |
| 2026-12-01 | Lot cap per plan | Would remove the gain from sharing | Not decided |
| 2026-12-01 | Database: Supabase project `cropgrowth`, Mumbai (ap-south-1) | Close to users in India | Superseded: first created in the wrong organization (Nireekshanam) |
| 2026-12-01 | Keep `my_company()` and `my_role()` callable by signed-in users | Access rules need them; they return only the caller's own company and role. The advisor warning is accepted. | Agreed in build |
| 2026-12-01 | Android package name: `com.qashsolutions.cropgrowth` | Withdrawn the same day: the owner wants a name without qashsolutions. Waiting on a product domain. | On hold |
| 2026-12-01 | Product domain `cropgrowth.app`; Android package `app.cropgrowth` | Keeps the product separate from qashsolutions; one domain serves the website and passkeys | Agreed, domain purchase pending |
| 2026-12-01 | Server decides on-site from the plot pin, not the phone | The phone's own claim could be faked | Built and tested |
| 2026-12-01 | Sharing flag when two visits by one account imply over 120 km/h | Deterministic, tunable per company | Built and tested |
| 2026-12-01 | Second phone returns "blocked" and raises a flag; phone moves over the yearly cap raise a flag, not a block | Honest users are never stopped in the field | Built and tested |
| 2026-12-01 | Selfies in their own storage bucket, readable by admin and owner only | Privacy; used for flag review only | Built and tested |
| 2026-12-01 | Known limit: the device ID is reported by the app | A tampered app could lie. Closing this needs Google Play Integrity checks, later | Open |
| 2026-12-01 | Admin website hosted on Vercel, project `web`, root folder `web/`, auto-deploys from `main` | Owner's choice | Live |
| 2026-12-01 | Admins sign in by email link until `cropgrowth.app` is live; passkeys replace it behind `web/lib/auth.ts` | Passkeys need the domain | Interim |
| 2026-12-01 | Website uses only the Supabase URL and publishable key, set in Vercel, never in git | No secret key in the browser | Done |
| 2026-12-01 | Database rebuilt in the owner's Supabase organization (Qash Solutions Inc), project `cropgrowth`, Mumbai | The first project sat in a friend's organization by mistake | Done. All 6 migrations applied; 63 checks passed. The old project must be deleted by its owner. |
| 2026-12-01 | Vercel Authentication turned off for the `web` project | It blocked everyone outside the Vercel team. Access is controlled by app sign-in and database rules. No data yet. | Done, owner approved |
| 2026-12-01 | Superadmin (product owner) creates companies, sets seats and plan, can suspend; listed in `platform_admins`, added by hand in SQL only | Seats are what customers pay for | Built, 17 checks passed |
| 2026-12-01 | Sign-ins logged with IP address, browser and device ID | Evidence for flag review; not proof of identity | Built; IP capture unverified until a real sign-in |
| 2026-12-01 | IMEI is not collected | Android 10+ blocks it for ordinary apps | Decided |
| 2026-12-01 | Lots board computed on the server (`lot_board`), dates in India time | One place for rules R1, R2, R4, R5 | Built, 16 values checked |
| 2026-12-01 | Email sign-in needs a real email service before any customer uses it | Supabase's built-in sender allows 2 emails an hour and is for testing only | Open, needs owner |
| 2026-12-01 | Rules: one condition each; "Flag the lot" runs on the server when a visit syncs; a rule must be tested before it can be turned on, and editing turns it off | Fewer ways to build a wrong rule | Built, 16 checks passed |
| 2026-12-01 | Rule actions for the phone (show message, require field, bring visit forward) wait for the Android app | They act on the officer's screen | Open |
| 2026-12-01 | Hold before the Android app until pricing is agreed with the pilot customer | The app is the largest remaining piece | Owner's call |
| 2026-12-01 | Public website at `/`: benefits, four-step flow with phone screens, features by role, pricing, API (marked coming soon), pilot request form | Owner asked for it ahead of the pricing talk | Built. Prices and the founders offer are the owner's draft figures, not yet agreed with a customer |
| 2026-12-01 | Phone screens on the website are the design files exported as static HTML with sample data | The Android app is not built yet; the page says so | Done |
| 2026-12-01 | Pilot requests are stored in the database; only the product owner can read them | No public email address needed | Built, tested |
| 2026-12-01 | Company settings page: name, area unit (locked once plots exist), selfie setting, plan, recent sign-ins | Owner asked | Built, 10 checks passed |
| 2026-12-01 | Lots page is grouped: admins see State, then Officer, then Crop, then Stage; officers see only their own lots by Crop, then Stage | Owner asked. Admins manage by territory, officers by their own work | Built. `lot_overview()` tested for admin and two officers; page not yet used by a person |
| 2026-12-01 | Officers can sign in to the website, read-only, with one page: My lots | Needed for the officer view on a laptop or tablet. Visits are still recorded only in the phone app | Built. Row-level security limits the rows, not the page |
| 2026-12-01 | Public page marks phone-only features "With the Android app"; hero says pilot places are open, not "now in pilot" | The app is not built and no pilot has started; the page must not claim otherwise | Done |
| 2026-12-01 | Public page says "For owners", not "owners and managers" | The manager role is built but switched off | Done |
| 2026-12-01 | Founders plan: first 10 companies get 50% off the Growth plan | Owner's call | On the public page. The 4-year term is kept from the earlier wording; owner to confirm. Not yet agreed with a customer |
| 2026-12-01 | Every plan has a 30-day trial; the full year is paid up front when the trial ends | Owner's call | On the public page only. Nothing in the product tracks or enforces the trial yet |
| 2026-12-01 | Public pricing: Enterprise plan removed; Seasonal plan added at Rs 5,000 for one season, after the 30-day trial | Owner's call. Lets a company see a full crop cycle before a yearly plan | On the public page only. Seat limits for Seasonal not set. The `enterprise` plan value stays in the database (additive-only rule) |
| 2026-12-01 | Stay on the free Supabase and Vercel plans for now | Owner's call, to keep costs near zero | Known limits: Vercel's free plan is for non-commercial use; free Supabase pauses after a week idle and has no backups |
| 2026-12-01 | Seasonal plan includes 1 admin and up to 3 field officers | Owner's call | On the public page |
| 2026-12-01 | Pilot request form and its section removed from the public page | Owner's call | Done. The form component, the `pilot_requests` table and the owner's list stay (additive-only rule). The page now has no way for a visitor to contact us |
| 2026-12-01 | Public page gets a Help section: questions come from the `faqs` table, edited by the product owner on a new Help page | Owner asked for questions driven from the app, not hardcoded | Built. 13 checks passed. 19 starting questions seeded |
| 2026-12-01 | Help search with autocomplete is plain word matching in the browser; picking a result jumps to that question, topic or page section | Owner asked. No AI at runtime (hard rule 1) | Built |
| 2026-12-01 | "Ask us" form: question, feature request or free month. Stored in `pilot_requests` with new `kind` and `done` columns | Owner asked. Additive change; no new table | Built. Hidden trap field plus a cap of 30 messages an hour |
| 2026-12-01 | `faqs` has no `company_id` | It is platform content, like `platform_admins` and `pilot_requests`; hard rule 3 is about company data | Owner to confirm the exception |
| 2026-12-01 | Android app built: `android/`, package `app.cropgrowth`, Android 13 and newer (minSdk 33) | Owner's call: most officer phones run 13 or newer | Compiles to a debug APK; 11 rule tests pass. Never run on a device |
| 2026-12-01 | Phone forms are drawn from `spec/fields.csv` at build time | One source of truth; a new field needs no screen change | Built |
| 2026-12-01 | Sync sits behind `SyncEngine`; `PlainSync` (direct to Supabase) is a stand-in until PowerSync | Owner: PowerSync later, its free plan stops after a week idle | Built. Officer inserts checked against the live access rules |
| 2026-12-01 | Phone sign-in is an emailed 6-digit code, behind `Auth` | No domain yet for passkeys or app links | Needs the code added to the Supabase email template |
| 2026-12-01 | `set_lot_day0()` (migration 0013): an assigned officer sets day 0 once; an admin may correct it | Officers cannot update lots; day 0 is often known only at a later visit | Built, 8 checks passed |
| 2026-12-01 | Build tools pinned to AGP 8.13.2, Kotlin 2.2.21, Compose BOM 2025.12.01 | Latest stable lines that are known to work together; AGP 9 left for a later upgrade | Android Studio will offer the upgrade |
| 2026-12-02 | Attack and bad-input testing of the phone app and its server access | Owner asked | 20 rule tests and 36 server attack checks pass. Dynamic testing on a device not done |
| 2026-12-02 | Server refuses future-dated visits, non-field data and fruit set above flowers; flags visits with no GPS or over 14 days late (migration 0014) | Found by attack testing: the app blocked these but the server did not | Built and tested |
| 2026-12-02 | Phone: refuses fake-GPS readings, locks again after a minute away, wipes photos at sign-out; rules reject Infinity, oversized numbers, long text, values off the list | Found by bad-input testing | Built. Fake-GPS check can be beaten on a rooted phone |
| 2026-12-02 | Screen and sync tests run on a simulated Android (Robolectric) with a fake server | No emulator is possible in the build workspace; owner approved | 23 screen tests and 6 sync tests pass. Camera, GPS and lock prompt still need a real phone |
| 2026-12-02 | A junk network reply (Wi-Fi login page, cut-off download, rows with no id) no longer crashes the app | Found by the new sync test | Fixed: becomes a plain "try again" message; work stays on the phone |
| 2026-12-02 | The seed company's own process list (shared by the owner) is now a source for the spec | It names an organiser, codes, 11 crops and stages we had not built | Compared field by field; six gaps closed below |
| 2026-12-02 | Organiser: a local contact for a group of growers, with a 3-digit code. No login. The field officer keys in the details; a grower can be linked to one | Owner's call: organisers are villagers without a modern phone | Built: `organisers` table, phone form, website list and export |
| 2026-12-02 | Eight more crops: watermelon, cucumber, bitter gourd, ridge gourd, snake gourd, onion, capsicum, sweet corn | Owner's call. "Hot Pepper" on the company's list is our chilli | Built. Their stage days are drafts and need the company's numbers |
| 2026-12-02 | Sweet corn and onion skip the flower and fruit counts at crossing | They are not hand-crossed | Built. They may need their own pollination fields later |
| 2026-12-02 | Lot ID uses the company's code format when hybrid, organiser and farmer codes all exist; otherwise the short form (rule R11) | The format came from an AI suggestion in the company's document, built from the company's own codes | Built and tested. Owner to confirm the company wants this format |
| 2026-12-02 | Crop codes HP, OK, TO, WM, CU, BG, RG, SG, ON, CA, SC; season codes Kharif 01, Rabi 02 | The company asked for 2-letter and 2-digit codes but did not list them | Assumed. Owner to confirm with the company |
| 2026-12-02 | Farmer gets code, address, taluk, pincode, email and location codes. All optional | From the company's list. Kept optional so an officer is not blocked in the field | Built |
| 2026-12-02 | Farm gets a photo and a walked boundary (tap at each corner). Area unit can be guntas or cents | From the company's list. Still one unit per company; "2 acres 10 guntas" style is not supported | Built. The on-site check still uses the pin, not the boundary |
| 2026-12-02 | Rogueing counts, maturity date and plow down are fields inside the existing visit stages, not new stages | Keeps stage days, the lot board and rules unchanged. Mapping table is in `spec/rules.md` | Built |
| 2026-12-02 | Photo fields inside a stage form are uploaded and stored as server paths | Found while adding plow-down photo: the isolation photo would have sent the phone's file path | Fixed and tested |
| 2026-12-02 | `organisers` server checks were run (20 pass) but the script is not saved in `tests/sql` | Ran short of time | To do |
| 2026-12-02 | Admin's Lots page becomes "Team and lots": State, then Officer, then Organiser, then Crop, then Stage, with grower, lot, late and flagged counts at every level | Owner asked for one view across officers and organisers | Built. `lot_overview_team()` tested for an admin and an officer |
| 2026-12-02 | "Team and lots" gains two scorecards: Officers and Organisers, side by side, with growers, lots, late, flagged and last visit | Owner asked to close the gaps: no per-person table, people with no lots were missing, an organiser under two officers was split | Built. People with no lots show with zeros; each organiser is one row. Seen live only with no data |
| 2026-12-02 | Second round of negative testing, on everything added today | Owner asked | Server: 32 attacks, 15 got through at first; all closed by migration 0018 and re-run. Phone: 11 new break-it tests, 3 crashed at first; fixed. 68 phone tests pass |
| 2026-12-02 | Server guards on organisers, growers, plots and lots (migration 0018): same-company links, text limits, valid pin and boundary, photo path inside the company folder, sane lot ID, year and area | The app already refused these; the server did not | Built. `tests/sql/integrity_test.sql` |
| 2026-12-02 | A crop the installed app does not know gets a safe default template | An older app would have crashed when the server gained a new crop | Fixed and tested |
| 2026-12-02 | Team page groups are keyed with a separator that cannot be typed, and matched exactly | A name containing "/" would have mislabelled or mixed groups | Fixed. Not seen with real data |
| 2026-12-02 | Load test with mock data for each plan size (3, 10 and 50 officers; 50 lots per officer; 16 visits per lot) | Owner asked | Seasonal and Starter were fine. Growth was not: the team page took 28 s and one visit save 0.5 s |
| 2026-12-02 | Access rules now work out the signed-in user's company and role once per query, not once per row; nine indexes added (migration 0019) | Cause of the Growth slowdown | Growth after: team page 0.5 s, visit save 14 ms. Access rules re-tested: 33 checks pass |
| 2026-12-02 | Website and phone read large results in pages of 1,000 | The server returns at most 1,000 rows per request; a Growth company has 2,500 lots, so the team page and phone sync would have silently lost rows | Fixed. Phone paging tested with 2,005 rows; website paging builds but is untested with real volume |
| 2026-12-02 | Load test limits | One database connection, so no test of many phones syncing at once; no photos | `tests/sql/load_test.sql`. Photo storage is the real ceiling on the free plan |
| 2026-12-02 | Phone syncs by itself: when the network returns, and five seconds after a save. Only one sync runs at a time | Owner asked. Work is saved on the phone first, so a failed try loses nothing | Built; the one-at-a-time guard is tested. Runs while the app is open only; syncing with the app closed is a later step |
| 2026-12-02 | Background sync: the phone sends waiting work with the app closed, once it has a network | Owner confirmed officers do lose signal at some plots | Built with Android's WorkManager; 3 tests pass. Not run on a real phone |
| 2026-12-02 | Bulk photo test: 20 visits with 60 files of 2 MB each (120 MB) against a fake server; and a failure mid-batch | Owner asked | Every file arrives whole, once. A failed upload leaves one visit waiting; nothing else is re-sent. Real storage and real networks untested |
| 2026-12-02 | Limits: 100 visits per officer per day (a company can have its own number), 12 photos per visit, 6 per photo field on the phone, 5 MB per file | Owner asked what the daily limit is; there was none | Built (migration 0020) and tested |
| 2026-12-02 | Export page: Excel (.xlsx) or CSV; field photos by date range as a zip (up to 200); team page prints or saves as PDF | Owner asked for reports and for photos on the company's own systems | Excel file checked by opening it with a spreadsheet library. Photo zip and PDF print build but are untested with real data |
| 2026-12-02 | Scope change: targets, parent seed balance, crop calendar, walked area, projection, insights charts and spreadsheet import move into version 1 | Owner asked after comparing with neoInt: these are what a seed company's office needs | `CLAUDE.md` scope updated. Sales, wider inventory, weather and imagery stay out |
| 2026-12-02 | The "predictive view" is rule R14: seed received, else the officer's estimate, else expected yield times the company's own past ratio (3 or more records), else expected yield. Each lot shows which one it used | Hard rule 1: no AI at runtime. A fixed sum can be checked by hand | Built in SQL and Kotlin against the same worked examples. Not a statistical forecast; it does not know weather or pests |
| 2026-12-02 | Rules R12 (area from corners), R13 (calendar), R15 (seed balance); fields C12, PL01, TG01, TG02; migration 0021 | Same request | 27 database checks and 4 new phone tests pass |
| 2026-12-02 | Import reads .xlsx or .csv in the browser, checks every row, shows the problems, and saves only on Import. It covers past season results, hybrids and organisers. Rows already saved are skipped | Owner asked how old Excel data gets in | Growers and plots are not imported: a grower needs consent and an officer, a plot needs a GPS pin |
| 2026-12-02 | Charts: one shared bar chart, three fixed colours checked for colour-blind safety, a legend, hover values and a table under each chart | So every chart reads the same way and no value depends on colour alone | Built. Seen only with test data |
| 2026-12-02 | One `plans` table holds price, seats, photo storage, visits per day, photos per visit and image size. The pricing page, Companies page, seat check, daily limits and storage check all read it | Owner asked that every plan state its quotas; the numbers were typed in two places | Built (migration 0022). Storage: Seasonal 5 GB, Starter 25 GB, Growth 120 GB, confirmed by the owner; sized on an estimate of 1 GB per officer per season |
| 2026-12-02 | Rule R16: a company works during its trial, while paid up, and for 10 business days of grace after either ends. After that admins and officers are closed out, on website and phone. The phone keeps the dates and applies the rule offline | Owner: use only if subscribed and active; grace of 10 business days | Built in SQL and Kotlin against the same examples. Grace gives full use, not read-only. Holidays are not counted out. Our own company is on an internal plan that never ends |
| 2026-12-02 | Rule R17: a reminder email is queued for each owner and admin every other day of the grace period, by a daily job at 09:00 India time | Owner asked | Queue and job built and tested. Nothing is sent yet: there is no domain or email service. The product owner sees the queue on the Companies page and can send by hand |
| 2026-12-02 | Photo uploads stop when a company's storage reaches its plan. Usage is counted at most every 10 minutes | Quotas must be real, not only printed | Built and tested with made-up file sizes; not with real uploads |
| 2026-12-02 | No payment processing. The product owner records the paid-until date | Payments are out of scope | Built on the Companies page |
| 2026-12-02 | Modularity audit. Found: Insights worked out stage, area conversion and past ratio in the browser; plan numbers typed into the pricing page; nine past-result fields missing from `spec/fields.csv`; the save-file helper copied three times | Owner asked whether we had digressed | All four fixed: `lot_outlook()` and `crop_ratios()` in SQL, `plans` table, fields PR01 to PR09, `web/lib/download.ts` |
| 2026-12-02 | `lot_projection()` kept; `lot_outlook()` added with three more columns and the old name reads it | Hard rule 4: never drop. My first draft dropped and re-created the function | Fixed before it ran |
| 2026-12-02 | Prices: Seasonal ₹8,000 a season, Starter ₹1,20,000 a year, Growth ₹4,00,000 a year. New Enterprise plan with no listed price: the card says "Talk to us" | Owner's decision | Migration 0024, a data change in the `plans` table only. Enterprise starts a company at 5 admins, 100 officers and 250 GB; the product owner sets the real figures per company. Storage is still one number per plan, so two Enterprise companies cannot yet have different storage |
| 2026-12-02 | Payments: Stripe later, once the Android app is published | Owner's decision | Until then the product owner records paid-until dates by hand |
| 2026-12-03 | Seasonal price is ₹12,000 a season | Owner's decision | Migration 0026, one row in the `plans` table |
| 2026-12-05 | Phone: a search box on Visits and Growers; filters on Visits by district, organiser and crop; tapping an organiser opens their growers and lots; a fourth tab, Search, finds lots, growers and organisers | An officer covers several districts, organisers, growers and crops, and the lists were flat | Built. Search is a new feature module that depends on core only. One matcher (`Find`) serves every search box. It reads the phone's own store, so it works offline. 92 simulated tests pass |
| 2026-12-05 | A click-through demo of every app screen, as a design canvas with sample data | For demos before the app is on a phone | Built from the app's code and field list. It is a copy: it must be updated by hand when a screen changes |
| 2026-12-05 | Website: an Overview page for owners and admins. Every lot grouped by field officer, state, crop or organiser, with organisers, growers and lots beneath; area, crop state, days since planting, days to harvest; search, sort, two charts, Excel and PDF | Owner asked for a visual, searchable, sortable company view | Built on a new `company_outlook()` function that joins the two existing ones. Grouping and sorting live in `web/lib/outlook.ts`; no rule is worked out in the browser. Officers show by email: there is no name field for staff yet |
| 2026-12-06 | Picking gets an optional Remarks field (H06). The date already starts as today and opens a calendar; the demo now shows a calendar too | Owner's review of the picking screen | Migration 0028, sync mapping, 93 simulated tests pass. Fruit quality stays Good, Fair, Poor until the seed company names the 3 to 5 checks it wants at picking |
| 2026-12-06 | Picking quality becomes a company scorecard (rule R18): built-in checks for fruit maturity, genetic purity, disease, even ripening and plant shape (on), sound fruit and handling (off to start), plus two of the company's own. The admin ranks by drag and drop, sets a weight for each and switches them on or off. The officer rates each Good, Fair or Poor and the picking gets a weighted score out of 100 | Owner: Good, Fair, Poor alone is generic; companies differ and want to decide what counts | Migration 0029, Kotlin and SQL against one worked example, website Quality page, phone picking screen. The old single quality question shows only when a phone has no checks yet. Checks are one list per company, not per crop. Scores are not yet on the Overview or Insights pages |

## 2026-12-06: What Good, Fair and Poor mean; remarks; help for terms
- Each quality check now carries five short texts: about the check, what Good, Fair and Poor mean, and what to write in the remark.
  The five built-in checks ship with default wording; an admin can rewrite all of it on the Quality page. Migration 0030.
- On the phone, the line under a check shows the meaning of the level picked. It changes with the choice.
- A Fair or Poor rating needs a remark for that check (3 letters or more, 300 at most). The phone asks; the server refuses a picking without it.
  A Good rating needs none. Field H09, stored as `pickings.check_notes`. Rule R18.
- The Quality page lists the latest rated pickings with each rating and remark (`picking_quality()`).
- Farming terms get plain-words help: `spec/help.csv`, one line per field ID, shown as "What is this?" under the field. 62 fields have one.
  A test fails if a help line names a missing field, is over 90 letters, or has a sentence over 8 words.
- `tests/sql/quality_checks_test.sql` was run: 31 of 31 as expected.

## 2026-12-06: The seed receipt is a document the grower can keep
- Each receipt has a number and a check code, both taken from the record ID the phone makes (rule R19). They work with no signal.
- The receipt names who handed the seed over (grower, organiser or other) and carries that person's signature, drawn on the screen.
  The signature is kept as pen strokes in text, so it syncs with the record. There is no picture file. Fields R07 to R11. Migration 0031.
- After saving, the officer sees the receipt with a QR code and a "Share receipt" button. The PDF is made on the phone and goes to the
  phone's share list. It is drawn from the record each time, not stored as a file.
- A receipt can be edited on the phone until it has synced. The product owner chose this over "locked once saved".
  A PDF shared before a correction can differ from the final record; the PDF says when it was made before syncing.
- QR code: both kinds are built. With no link set it holds the number and code as text. With the domain set it opens `/check`,
  which shows the receipt's facts and no names, with no sign-in. The link is one constant on the phone and one setting on the website.
- Website: a Receipts page lists every receipt, opens one for printing or saving as PDF, and checks a number and code.
  The QR text comes from the server (`receipt_qr`, migration 0032), so the website works no rule out.
- New libraries: ZXing core on the phone (Apache 2.0) and qrcode-generator on the website and in the demo (MIT).
- `tests/sql/receipt_test.sql` was run: 14 of 14 as expected before the QR check was added to it; the QR function was checked on its own.

## 2026-12-06: Company logo and name; who may sign in; the lock is required
- The admin sets the company name (2 to 40 letters) and logo on the Settings page. Logo: PNG, JPG or WebP, under 500 KB,
  each side 256 to 1024 pixels. The phone gives it a 72 dp square (fitted, never cropped) and the name two lines beside it.
- The phone shows them at the top of the sign-in and lock screens and on the receipt PDF. It learns them at its first sync and
  keeps them after sign-out. A brand-new install cannot know the company before the first sign-in, so it shows none until then.
  We chose not to look a company up by email before sign-in: that would tell a stranger which company an email belongs to.
- Logos sit in a public storage bucket (`company-logos`): a logo is not a secret. Only an owner or admin can put one up. Migration 0033.
- Found and fixed: the phone asked for a code with "do not make an account", so a first-time invited officer could not get one.
  The phone now lets the account be made, and the server hook `hook_only_invited` refuses any email that is not invited,
  not already a member, and not a platform admin. The hook must be switched on once in the Supabase dashboard.
- The lock is now required. A phone with no face, finger or PIN lock is not let in; the screen says to set one.
  This is the phone's own lock, not a passkey. Passkeys still wait for the domain.
- `tests/sql/brand_invite_test.sql` was run: 13 of 13 as expected.

## 2026-12-06: Name and employee ID with every invite
- The admin types first name, last name and employee ID with the email. Before the invite is saved, the page reads all of it back
  ("Check before you invite"). An employee ID can be used once per company. Migration 0034.
- The Users page shows name and employee ID for every person and pending invite. Older users show "Not set"; the admin can add them.
- On the phone, after a good code, the app shows "Is this you?" with the name, employee ID, email and company.
  "Yes, this is me" opens the app. "This is not me" signs out. We show this after the code, not after the email alone:
  showing it for any typed email would hand staff names to strangers.
- Any email address can be invited; it need not be on the company's domain. Only the invited address can sign in.
  "Use another email" on the phone is now "Fix the email": it is there to correct a typing mistake.
- The receipt's "Received by" and the Sync tab now show the officer's name and employee ID.
- `tests/sql/person_test.sql` was run: 8 of 8 as expected.

## 2026-12-06: The admin is the parent; officers see only what they need
- Officer work flows up: everything an officer records syncs to the company and the office sees all of it.
- Officers read down only what they need: their own growers and everything under them (already enforced since migration 0003),
  plus the lists the admin sets (hybrids, parent seed, stage days, quality checks, the company name and logo).
- Found and fixed: an officer could read every colleague's profile row (email, name, employee ID, phone link).
  Migration 0035 adds a restrictive rule so an officer reads only their own row. Admins and managers are unchanged.
  `tests/sql/officer_scope_test.sql` was run: 5 of 5 as expected.
- Still open: an officer can read the whole company row (plan and paid-until dates) and every organiser in the company.
  Neither is shown in the app. Tightening the company row needs the website to read plan details another way.

## 2026-12-06: Officers read only what they recorded or were given
- Migration 0036 closes every remaining gap, each with a restrictive read rule that applies to officers only:
  the company row (plan, dates, seats), storage use, parent seed stock, other organisers, other territories,
  production targets and the rule builder's rules. The phone now gets the company name and logo from `my_brand()`
  and parent lot numbers from `my_parent_lots()`, never from the tables.
- Organisers an officer sees: the ones they added, the ones over their own growers, and the ones in the territory the admin gave them.
- `my_access()` no longer sends seat counts, storage use or the plan key to officers. This narrows an existing function,
  a recorded exception to hard rule 4 for security. Admins get exactly what they got before.
- `tests/sql/officer_scope_test.sql` was run: 18 of 18 as expected.

## 2026-12-06: Notes from the office (rule R20)
- New table `asks` (migration 0037), fields AK01 to AK04. The office sends a note on a lot to one officer.
- On the phone the note stays on top of every screen until the officer taps "Got it". Closing it needs a written reply.
- Notes with no reply 24 hours after sending show on the office Today page (`asks_overdue()`).
- Not a push notification: it arrives at the next sync. A push would need Firebase Cloud Messaging (a Google account,
  a key kept as a server secret, and a small server function). Not set up; waiting on the product owner.
- `tests/sql/asks_test.sql` was run: 11 of 11 as expected. The real app and website screens are not built yet; the demo shows the flow.

## 2026-12-06: Prices per user per season, and a Team plan
- The product owner set US$50 per user (admin or officer) per season, two seasons a year. Prices stay in rupees in `plans`,
  converted at about ₹94.85 to US$1 on 6 Dec 2026 and rounded to the nearest ₹1,000 (migration 0038):
  Seasonal 1+3, one season ₹19,000 · Team 1+5, one year ₹57,000 (new) · Starter 1+10, one year ₹1,04,000 · Growth 2+50, one year ₹4,93,000.
- Starter goes down from ₹1,20,000; Seasonal and Growth go up. Enterprise stays "talk to us".
- Team gets 15 GB, on the same estimate of about 1 GB per officer per season. A new FAQ explains it.
- Plan notes no longer carry a price, so a price change is one number per plan.
- The Founders offer (50% off Growth) follows the new Growth price automatically.

## 2026-12-06: One account, one phone; strict storage; new plan ladder
- Sharing one sign-in between officers: the account was already bound to one phone at sign-in, and a second phone raised a
  "sharing" flag. Now the server also refuses every visit, picking and seed receipt that does not carry the bound phone's ID
  (migration 0039). Visits far apart in too little time already raise a flag (max 120 km/h). Each visit has a live selfie
  only the office sees. The daily cap is now 25 visits per officer on the new plans, so two people on one sign-in stand out.
- Storage: uploads now check the exact space used at that moment, not a 10-minute-old count. At most one 5 MB photo can pass the limit.
- Plans, set by the product owner: ₹2,000 a month per officer and ₹3,000 a month for the admin, yearly, with less per officer
  for bigger teams (0, 10, 15, 20, 25% off the officer part; the admin part never changes):
  3 officers ₹1,08,000 · 5 ₹1,44,000 · 7 ₹1,79,000 · 10 ₹2,28,000 · 15 ₹3,06,000 · Enterprise above 15.
  The discount steps are our proposal. Seasonal, Team, Starter and Growth are hidden, kept for anyone already on them.
- `tests/sql/device_and_storage_test.sql` was run: 8 of 8 as expected. subscription_test now expects 6 public plans.

## 2026-12-06: Pricing page shows the price per officer
- `plans.admin_price_inr` (migration 0040) holds the admin's share (₹36,000 a year on every new plan), so the page can show
  the price per officer, the percent less than the smallest plan, and what each added officer costs, with no price typed into the page.
- Each card shows "₹X per officer a year, N% less". A table under the cards compares all plans.
- The page no longer mentions paying for a season. The Founders card is unchanged, pending a decision.

## Pricing page is one slider (2026-12-06)
The six plan cards and the per-officer table became one slider. The buyer picks a team size;
the page shows the smallest plan that fits. The admin line stays the same; officer rate, saving and
storage follow the plan. "16+" shows Enterprise. All figures still come from the `plans` table.

## Founders offer removed (2026-12-06)
The Founders card is gone from the pricing section. Its help question is unpublished (migration 0041), not deleted.

## Admin Home page with drill-down (2026-12-08)
New first page for admins: `/home`. Five pictures on top (season by stage, visits on time, seed received,
quality, needs you), then one level at a time: company, state, field officer, organiser, grower, lot.
Click (or double-click) a card to open it; the trail at the top goes back. The same five pictures show at every level.
Rows come from a new server function `company_tree()` (migration 0042, security invoker, so row rules apply;
an officer gets no rows). Tested in `tests/sql/company_tree_test.sql` (10 checks). The page only counts and adds up.
While a company has no lots, the page shows sample rows with a "Sample data" label. They match the click-through demo.
Sign-in links now land on Home. Overview stays for the table view and Excel.

## Map on the admin Home page (2026-12-08)
Home now shows a map of India above the cards, and on each lot. One pin per lot, at the plot's saved GPS point
(new server function `lot_pins()`, migration 0043, built on `company_tree()` so the same people see the same rows;
3 more checks in `tests/sql/company_tree_test.sql`). Green with a tick: all fine. Red with "!": a late visit, an open
note or flag, or a check-in away from the plot. The map zooms to the pins of the level you are on; a small India
locator shows where. Click a pin to open its lot. Borders: DataMeet India maps (CC BY 4.0), simplified, in
`web/public/maps/india.json`. No map service or key is used. The click-through demo's Today map uses the same file.
