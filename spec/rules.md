# Rules (fixed, deterministic)

Each worked example is a test case for both the Kotlin and the server code.

| ID | Rule | Definition | Example |
|---|---|---|---|
| R1 | Days after start | visit date - day0 date | day0 10 Oct, visit 1 Dec -> 52 |
| R2 | Suggested stage | stage whose [from, to] contains R1, using the lot's ranges | tomato defaults, day 52 -> crossing |
| R3 | Stage override | officer may pick another stage; V04 required; store both | |
| R4 | Next visit due | last visit date + 7 days; overdue when today > due | last 1 Dec -> due 8 Dec, overdue 9 Dec |
| R5 | Fruit set % | X06 / X05 * 100, 1 decimal; null if X05 = 0 | 62 / 140 -> 44.3 |
| R6 | Yield vs estimate | R01 / PH02 * 100, whole number | 18 / 24 -> 75 |
| R7 | Save check | visit cannot complete while a mandatory field is empty or invalid; drafts allowed | X06 150 with X05 140 -> rejected |
| R8 | On-site | distance(V02, P02) <= tolerance (default 50 m) -> on-site; else saved and flagged | |
| R9 | Lot status | active -> harvested (first picking) -> received (receipt) -> tested (lab result) | |
| R10 | Edit window | author edits a visit until it syncs; then read-only | |

## Added December 2026 (from the seed company's process list)

### R11. Lot ID from codes
When the hybrid, organiser and farmer all have codes, the lot ID is built from them:
season (2) + year (2) + crop (2) + hybrid (4) + organiser (3) + farmer (6) + farm number (1 or 2).
Season codes: Kharif 01, Rabi 02. Crop codes are in `spec/crop_templates.json`.
The farm number is the plot's position among that farmer's plots, starting at 1.

Worked example: Kharif 2026, Chilli (HP), hybrid 1234, organiser 015, farmer TS0042, first farm
gives `0126HP1234015TS00421`.

If any of the three codes is missing, the lot ID is the short form: crop letter, year, hyphen,
four characters (for example `T26-A1B2`).

### R7 additions: more checks on what is typed
| Rule text in fields.csv | Meaning | Example |
|---|---|---|
| `N digits` | Exactly N digits, nothing else | `3 digits`: `015` passes, `15` fails |
| `N alnum` | Exactly N capital letters or digits | `6 alnum`: `TS0042` passes, `ts-42` fails |
| `email` | Looks like an email address | `a@b.co` passes, `a@b` fails |

### Where the company's stages are recorded
| Company's stage | Recorded as |
|---|---|
| Vegetative | Vegetative visit |
| Male rogueing | Vegetative visit: Male off-types removed (VG09) |
| Female rogueing before transplantation | Nursery visit: Female off-types removed (N08) |
| Pollination | Crossing visit |
| Female rogueing before maturity | Vegetative (VG10) and Crossing (X12) visits |
| Maturity | Pre-harvest visit: Maturity date (PH05) |
| Female rogueing before harvest | Pre-harvest visit: Final roguing done (PH01), Off-types removed (PH04) |
| Estimation of seed yield | Pre-harvest visit: Seed yield estimate (PH02) |
| Harvesting | Pickings |
| Plow down | Harvest visit: Plow down done, date and photo (PD01 to PD03) |
| Seed collection, final seed yield | Seed receipt, with % of the estimate (R6) |

Sweet corn and onion are not hand-crossed, so the flower and fruit counts (X03 to X07, X10) do not apply to them.

## Added 2 December 2026: area, calendar and projections

These are fixed sums. No AI. Each has one worked example that both the phone and the server are tested against.

### R12. Area from the walked boundary
Take the corners in order. Treat the plot as flat (it is small): one degree of latitude is 111,194.93 m,
and one degree of longitude is that times the cosine of the plot's middle latitude. Area is half the
absolute sum of (x1*y2 - x2*y1) around the corners (the shoelace formula).
1 acre = 4,046.86 m2. 1 gunta = 101.17 m2. 1 cent = 40.47 m2. 1 hectare = 10,000 m2.

Worked example: corners (11.000, 77.000), (11.000, 77.001), (11.001, 77.001), (11.001, 77.000)
give 12,137.1 m2, which is 3.00 acres.
Fewer than 3 corners gives no area.

### R13. Crop calendar
A stage starts on day 0 plus the stage's first day. Harvest runs from day 0 plus the first harvest day
to day 0 plus the last harvest day. If the officer recorded an expected first picking (PH03), that date
replaces the start of the harvest window.

Worked example: tomato, day 0 on 10 Oct 2026, built-in stage days. Crossing starts 9 Nov 2026.
Pre-harvest starts 20 Dec 2026. Harvest runs 3 Jan 2027 to 7 Feb 2027.
No day 0 gives no dates.

### R14. Projected seed yield for a lot
Use the first of these that exists:
1. Seed received (R01, summed): the actual figure.
2. The newest pre-harvest estimate (PH02).
3. Expected yield (C10) times the company's own past ratio for that crop.
4. Expected yield (C10) as typed.

The past ratio is total seed received divided by total expected yield, over finished lots of that crop
plus any past results the company has uploaded. It is used only when there are 3 or more such records
with both numbers; otherwise step 4 applies.

Worked example: past records for tomato total 100 kg expected and 80 kg received, so the ratio is 0.80.
A lot expecting 24 kg projects 19.2 kg. If it has an estimate of 22 kg, it projects 22 kg.
If it has received 18 kg, it projects 18 kg.

### R15. Seed balance for a parent lot
Balance = quantity received into stock (PL01) minus seed issued to lots from that parent lot (C07 or C08).
Worked example: 500 g in stock, lots issued 120 g and 80 g, balance 300 g. No stock figure gives no balance.


### R13 additions. Days to harvest and progress through the season
- Days to harvest = harvest start date minus today. Negative once harvest has started. None when day 0 is not known.
- Progress = days since day 0, as a percent of the days from day 0 to the end of harvest, kept between 0 and 100.

Worked example: tomato on day 52. Harvest starts on day 85 and ends on day 120. Days to harvest 33. Progress 43%.

### R18. Quality score for a picking
Each company keeps its own list of quality checks: up to five built-in ones and two of its own. Each has a
weight from 0 to 100 and an order. At a picking the officer rates each active check Good, Fair or Poor.

Score = sum of (weight x points) over the rated checks, divided by the sum of their weights, to one decimal.
Good is 100 points, Fair 50, Poor 0. Weights need not add up to 100. No rated check, or no weight: no score.
The score is fixed when the picking is saved; changing weights later does not change old scores.

Each check says in plain words what Good, Fair and Poor mean; the phone shows the meaning of the level picked.
A Fair or Poor rating needs a remark of 3 letters or more for that check. A Good rating needs none.

Worked example: weights 30, 30, 20, 10, 10 with Good, Fair, Good, Poor, Good.
(30x100 + 30x50 + 20x100 + 10x0 + 10x100) / 100 = 75.0.
Only the first two rated, both Good: 100.0.

### R16. Can a company use the product today?
Each company is on one plan. Its quotas (admins, officers, photo storage, visits per officer per day,
photos per visit, image size) are the plan's row in the `plans` table, and nowhere else.

The state on a given day is the first of these that fits:
1. `suspended`: the product owner has paused the company.
2. `active`: the plan needs no subscription, or the day is on or before the paid-until date.
3. `trial`: the day is on or before the trial end date.
4. `grace`: the day is within 10 business days after the later of those two dates.
5. `plan_ended` if the company ever paid, else `trial_ended`.

Work is allowed in `active`, `trial` and `grace`. Otherwise admins and officers have no access, on the
website and on the phone. Business days are Monday to Friday; public holidays are not counted out.
The phone keeps the dates from its last sync, so it reaches the same answer with no signal.

Worked examples (1 Jan 2027 is a Friday):
- 10 business days after Fri 1 Jan 2027 is Fri 15 Jan 2027. After Wed 30 Dec 2026 it is Wed 13 Jan 2027.
- Trial ends 30 Dec 2026, never paid: 30 Dec trial, 31 Dec grace, 13 Jan grace, 14 Jan trial_ended.
- Paid until 1 Jan 2027: 1 Jan active, 2 Jan grace, 15 Jan grace, 16 Jan plan_ended.

### R17. Reminder emails in the grace period
While a company is in `grace`, each active owner and admin gets one email on day 1, 3, 5 ... after the end date.
Worked example: paid until 1 Jan 2027. Emails on 2, 4, 6, 8, 10, 12 and 14 Jan. None on 1, 3 or 16 Jan.

## R19. Receipt number and check code
Both come from the receipt's record ID, which the phone makes. So the phone can print them with no signal,
and the server gets the same answer. Take the ID without its dashes, in capital letters.
- Receipt number: `R-`, the first 5 characters, `-`, the next 5.
- Check code: the last 8 characters.
- QR code text: with no website link set, `CROPGROWTH RECEIPT <number> CODE <code>`.
  With a link set, `<link>/check?r=<number>&c=<code>`.

Worked example: ID `3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60` gives number `R-3F2A9-1BC4D` and code `3D4E5F60`.
The QR text is `CROPGROWTH RECEIPT R-3F2A9-1BC4D CODE 3D4E5F60`, or with the link `https://cropgrowth.app`,
`https://cropgrowth.app/check?r=R-3F2A9-1BC4D&c=3D4E5F60`.

A receipt can be edited on the phone until it has synced. After that it is fixed.
The receipt names who handed the seed over and carries their signature.

## R20. Notes from the office to an officer
An owner, admin or manager pins a note to a lot for the officer who works it. Only that officer and the office see it.
- The note stays on top of every phone screen until the officer taps "Got it". That records when it was seen.
- To answer, the officer writes a reply of 2 letters or more. That records when it was done. The office cannot be answered empty.
- The officer cannot change the note itself, only see it, answer it and reply.
- A note with no answer 24 hours after it was sent shows on the office's Today page under "Needs you",
  with how many hours it has waited and whether it was seen.

Worked example: sent at 09:00 on 5 Dec, seen at 11:30, no answer. At 09:00 on 6 Dec it shows as overdue: 24 hours, seen.
