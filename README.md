# cropgrowth

Hybrid seed production monitoring. Field officers record weekly visits to
contract growers' plots, offline on Android, from sowing to lab result.
First crops: tomato, chilli, okra.

## Parts

| Part | Where | Status |
|---|---|---|
| Machine-readable spec | `spec/` | Draft |
| Database and access rules | `supabase/migrations/` | Applied to the cropgrowth Supabase project (Qash Solutions Inc, Mumbai) |
| Android app (Kotlin, Compose) | `android/` | Not started |
| Public website and admin site (Next.js) | `web/` | Live on Vercel. Public home page, sign-in, Users, Templates, Hybrids, Lots, Rules, Export, Settings and the owner Companies page |

## Principles

1. Forms are data. Fields, stages and rules live in `spec/` and in database templates.
2. One module per feature, on a shared core. Feature modules never import each other.
3. No AI at runtime. Every calculation is a fixed rule.
4. Changes only add. Never rename or remove a column or API field.
5. Every record carries a `company_id`. One company never sees another's data.

The human-readable product spec and the screen designs are kept outside this
repo and are the source of truth. `spec/` is the machine copy and must match.

## Secrets

- Real values live only in `.env`, which git ignores. `.env.example` lists the names.
- `scripts/check_secrets.sh` fails if a secret file or key-like value is tracked.
  It runs on every push. Run it yourself before pushing.
