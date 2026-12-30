# Copilot instructions for Alpha (CoupleFit)

Alpha is an Android couple-fitness app (`com.couplefit`): Kotlin 2.0.21, Jetpack Compose with Material 3, Hilt, Room, DataStore, WorkManager, Glance, read-only Health Connect, and Firebase. The binding rules are in `AGENTS.md` at the repo root. Read it and `Documentation/TASKS.md` before suggesting changes.

## Always
- Health Connect is **read-only**. Never suggest a `WRITE_*` health permission.
- **Room is the single source of truth.** UI and the widget read Room. Use the repository layer for shared data. Pairing, session state and live nudges also use Firebase directly.
- The documented Spark baseline assumes no deployed Cloud Functions. The app pairs, unlinks, scores challenges and sends nudges itself. `firestore.rules` is the security boundary.
- A change to a write path changes `firestore.rules`, the Kotlin transaction that must satisfy it, and the tests together.
- Never include secrets, `keystore.properties`, `*.jks` or the live `app/google-services.json`.
- Use design tokens, not literals: `VeriPalette` (Jade is you, Magenta is your partner, Lime is together), `AppSpacing` (4, 8, 12, 16, 24, 32 dp), `Shapes`, `VeriMotion`. Helvetica Neue only.
- Interactive targets are at least 44 x 44 dp with a role, state and label. Honour reduce motion.
- Show only real data. Missing is "—", an older partner record is "Last synced <date>", never a made-up zero. A control appears only if it works.

## Kotlin
- `catch (e: Exception)` around suspend code must rethrow `CancellationException` first.
- Collect flows with lifecycle awareness. Do not allocate paths, brushes or shaders in a draw pass.
- Surgical changes only. No speculative abstractions. Delete dead code you create.

## Tests and commands
```powershell
.\gradlew.bat testDebugUnitTest               # all tests must pass, see Documentation/EVALS.md
.\gradlew.bat compileDebugAndroidTestKotlin   # must compile
.\gradlew.bat lintDebug                       # 0 errors expected
```
Never delete, skip or weaken a test to get green. Dates in tests are relative to now.

## Reviewing a pull request
Check, in order: security (permissions, rules, secrets, logging of email, invite code or health values), data correctness (today-only partner data, revoke behaviour, reboot-safe steps), coroutine cancellation, accessibility (44 dp, TalkBack, reduce motion), then style. Flag any new Markdown file: the document set is fixed (see `AGENTS.md` section 1).

## Commits
Conventional commits: `feat(scope):`, `fix(scope):`, `docs:`, `chore(release):`, `ci:`.
