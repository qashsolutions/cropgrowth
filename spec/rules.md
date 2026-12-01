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
