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
| 2026-12-01 | Database: Supabase project `cropgrowth`, Mumbai (ap-south-1) | Close to users in India | Done |
| 2026-12-01 | Keep `my_company()` and `my_role()` callable by signed-in users | Access rules need them; they return only the caller's own company and role. The advisor warning is accepted. | Agreed in build |
| 2026-12-01 | Android package name: `com.qashsolutions.cropgrowth` | Withdrawn the same day: the owner wants a name without qashsolutions. Waiting on a product domain. | On hold |
| 2026-12-01 | Product domain `cropgrowth.app`; Android package `app.cropgrowth` | Keeps the product separate from qashsolutions; one domain serves the website and passkeys | Agreed, domain purchase pending |
