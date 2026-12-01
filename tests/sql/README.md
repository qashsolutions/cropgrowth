# Database tests

Paste a file into the Supabase SQL editor and run it. Each test ends with an
error whose message lists every check as `actual (expected)`, and rolls back.

| File | Covers | Checks |
|---|---|---|
| `access_rules_test.sql` | Company isolation, officer scope, write-once visits | 18 |
| `guardrails_test.sql` | One-phone rule, on-site check, sharing flags, photo storage | 22 |

Invites (0005) were tested the same way with 19 checks; that script is not saved yet.

Last full run: 2026-12-01 on the rebuilt database, all checks passed.
