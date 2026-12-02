# Cropgrowth Android app

Native Kotlin and Jetpack Compose. Package `app.cropgrowth`. Android 13 and newer.

## Open it
1. Open the `android/` folder in Android Studio.
2. Copy `local.properties.example` to `local.properties`. Fill in the Supabase URL and publishable key.
   Android Studio adds `sdk.dir` itself. This file is never committed.
3. Run the `app` configuration on a phone or emulator.

Command line: `./gradlew :app:assembleDebug` builds the app. `./gradlew test` runs every test.

## Tests (no phone needed)
| Tests | What they prove |
|---|---|
| `core/rules` RulesTest | Rules R1 to R17 give the spec's worked answers |
| `core/rules` NegativeRulesTest | Bad and hostile input is refused and never crashes |
| `app` ScreensTest | Every screen opens on a simulated Android; good forms save, bad ones do not |
| `app` SyncTest | The sync engine against a fake server: order, shape, refusals, expired sign-in, no signal, junk replies |

The screen and sync tests use Robolectric, which fakes Android on the plain Java machine.
They cannot test the camera, GPS, the lock prompt or real network conditions.

## Modules
| Module | What it holds | May depend on |
|---|---|---|
| `templates` | Field list and crop defaults, read from `/spec` at build time | nothing |
| `core:rules` | Rules R1 to R17 from `spec/rules.md`, with tests | templates |
| `core:data` | On-phone database, sign-in, server calls, GPS, the sync interface | core:rules |
| `core:ui` | Theme, line icons, the form drawn from the field list, photo and GPS buttons | core:data |
| `feature:growers` `feature:lots` `feature:visits` `feature:harvest` `feature:lab` | One feature each | core and templates only |
| `app` | Sign-in, lock, sync screen, navigation. The only module that knows every feature | everything |

The root build file fails the build if a feature depends on another feature (build rule 5).

## How it works
- Every record is written to the phone first, keyed by field id from `spec/fields.csv`. It works with no signal.
- Forms are drawn from `spec/fields.csv`. Add a field there and it appears on the screen.
- Sync runs when the app opens, when the network returns, a few seconds after a save, and in the background with the app closed (`SyncWorker`).
- `SyncEngine` is the one door to the server. `PlainSync` is a simple stand-in until PowerSync replaces it in `AppGraph.kt`.
- Sign-in is an emailed 6-digit code, behind the `Auth` class so passkeys can replace it later.
- No AI anywhere. Every number comes from `core:rules`.

## Not done or not tested yet
- Never run on a real phone or emulator. Screens are tested on a simulated Android only.
- The Supabase sign-in email must include the code (`{{ .Token }}`) for the code screen to work.
- The selfie uses the phone's camera app, which cannot be forced to the front camera.
- Photos sync one by one with no resume. Large backlogs on weak signal are untested.
- The device id is a random id per install. Play Integrity is the later hardening step.
- Sign-in tokens sit in the app's private storage, not in the hardware keystore.
- The release build is not yet shrunk or obfuscated, and has no Play Integrity check.
- Editing a saved visit before sync, and note photos (CN03), are not built.
- The on-site check uses the plot pin. The walked boundary is stored but not yet used for the check.
- Stage days for the eight crops added in December 2026 are drafts.
