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
