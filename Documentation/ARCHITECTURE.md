# Architecture

> Reviewed 2026-12-28 on `release/2.3.2`, including local launch and palette changes. Android declares **2.2.0 (7)**. Live Firebase deployment and release signing require separate verification.
>
> Explore the [Archify diagrams](../.archify/index.html) and [CodeBread map](../.codebread/index.html). See [product requirements](PRD.md), [screen specifications](DESIGN.md) and [security boundaries](SECURITY.md).

Alpha (codename *CoupleFit*, `applicationId com.couplefit`) has one Android module. View models expose state to Compose. Room supplies health history and cached challenges. DataStore supplies sharing choices and profile fields. Firebase Auth, Firestore listeners and optional Cloud Functions support linking and communication. GitHub Releases supplies APK updates.

## 1. System overview

```mermaid
flowchart LR
  HC[Health Connect] -->|Daily aggregates and local samples| ROOM[(Room v4)]
  SENSOR[Step counter] -->|Foreground fallback| ROOM
  ROOM --> VM[View models]
  PREFS[(DataStore)] -->|Profile and preferences| VM
  VM --> UI[Compose screens]
  ROOM --> WIDGET[Glance widget]
  ROOM -->|Daily totals| SYNC[SyncRepositoryImpl]
  PREFS -->|Sharing flags| SYNC
  SYNC -->|Merge allowed fields| FS[(Firestore)]
  FS -->|Partner rows and challenge results| ROOM
  FS <-->|Pairing and nudges| VM
  WIDGET -->|Poke| FS
  FS -. Optional triggers .-> CF[Cloud Functions]
  CF -. FCM .-> PHONE[Partner phone]
```

| Path | Responsibility | Failure boundary |
| :-- | :-- | :-- |
| Phone | Room, DataStore, cached session, sensor baseline, Compose and Glance | A local reading or saved preference can precede remote acknowledgment. |
| Direct Firestore path (Spark) | Android transactions link and unlink accounts. Clients publish daily aggregates, score challenges and listen for pending nudges. | `firestore.rules` governs client requests. The receiving app needs an active listener for immediate delivery. Client-side deletion is best effort. |
| Optional Functions path | Callables handle account operations. Firestore triggers send pushes and award milestones. A scheduler evaluates challenges. | Server code uses Admin SDK permissions. Verify authentication, per-user limits, scopes and deletion separately. Direct client permissions still apply when functions exist. |
| Update path | Release builds read GitHub metadata and use the Android installer. | The client checks package, version and signing identity. Android owns installation approval. |

## 2. Technology stack

Versions come from `gradle/libs.versions.toml` and `app/build.gradle.kts`.

| Layer | Technology |
| :-- | :-- |
| Language and build | Kotlin 2.0.21, KSP 2.0.21-1.0.28, AGP 8.7.2, JVM 17, Gradle 8.14.9 |
| UI | Jetpack Compose (BOM 2024.10.00), Material 3, Navigation Compose 2.8.3 dependency (the active shell switches on state), kotlinx-serialization 1.7.3 |
| Widget | Jetpack Glance 1.1.1 |
| DI | Hilt 2.51.1, `androidx.hilt` 1.2.0 (WorkManager and Navigation integration) |
| Local data | Room 2.6.1 (`exportSchema = false`), DataStore Preferences 1.1.1 |
| Health | Health Connect client 1.1.0 (read-only), device step counter |
| Background | WorkManager 2.9.1 |
| Pairing | ZXing core 3.5.4 (QR encode and decode), Google Code Scanner 16.1.0 (no camera permission), Android NFC host card emulation |
| Cloud | Firebase BOM 33.5.1: Auth, Firestore, Functions client, Messaging, App Check (Play Integrity), Analytics, Crashlytics 3.0.2 plugin, Performance 1.4.2 plugin, Remote Config |
| Auth | Credential Manager 1.3.0 and googleid 1.1.1 (Google sign-in), plus a guest/demo mode |
| Media and imaging | Media3 ExoPlayer 1.4.1 (optional video component), Coil 2.7.0, AGSL shaders (API 33+) |
| Logging | Timber 5.0.1 (debug builds only) |
| Tests | JUnit 4.13.2, MockK 1.13.13, Turbine 1.2.0, coroutines-test, Compose UI test, Espresso |
| Backend code | `functions/`: TypeScript, Node 22, `firebase-functions` 4.6, `firebase-admin` 12, mocha |
| SDK levels | `minSdk 29`, `targetSdk 35`, `compileSdk 35` |

## 3. Repository layout

| Path | Role |
| :-- | :-- |
| `app/` | Android code in `src/main`, JVM tests in `src/test`, device tests in `src/androidTest` |
| `functions/` | Cloud Functions in TypeScript (`src/index.ts`) with mocha tests (`test/`) |
| `firestore.rules`, `firestore.indexes.json`, `firebase.json` | Security rules, 2 composite indexes plus 2 collection-group overrides, emulator and deploy config |
| `gradle/`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` | Gradle 8.14.9 wrapper with a pinned distribution checksum. Use JDK 17 in Android Studio or set `JAVA_HOME` for command-line builds. |
| `release/` | Repository APK `Alpha-v2.2.0.apk`. Verify the signature and manifest before distributing any local artifact. |
| `scripts/generate_app_icons.ps1` | The Phase 73 launcher-icon generator, from `icon.png`. Stale: it does not produce the current "Path" icon (DESIGN §6), and running it would overwrite it (`ICON-GEN-01`). |
| `.github/workflows/android.yml` | CI: lint, unit tests, debug and R8 release builds |
| `.github/readme/` | Generated README artwork: `src/*.mjs` generators and the output SVGs and JPGs |
| `.github/ci/google-services.placeholder.json` | Dummy Firebase config so CI can build without secrets |
| `Documentation/` | The project documents listed in the README |
| `.agents/skills/`, `.cursor/rules/`, `.github/copilot-instructions.md` | Agent instructions (see [AGENTS.md](../AGENTS.md)) |
| `.archify/`, `.codebread/`, `.diorama/` | Local architecture, dependency and animation artifacts. Android does not load these files. |
| `.planning/`, `.gemini/rules/` | Earlier plans and agent rules |
| `package.json`, `astryx-themes.js` | Astryx web design-system tooling. Not used by the Android app. |
| `graphify-out/`, `.bug-hunter/`, `logs/` | Local, gitignored tool output |

## 4. Android package map

Start at [MainActivity](../app/src/main/java/com/couplefit/MainActivity.kt) for the screens or [CoupleFitApplication](../app/src/main/java/com/couplefit/CoupleFitApplication.kt) for process initialization. Packages below are relative to `app/src/main/java/com/couplefit/`.

| Package | Responsibility and primary entry points |
| :-- | :-- |
| `data/healthconnect`, `data/sensor` | `HealthConnectManager` checks reads and refreshes aggregates. `HardwareStepSensorManager` tracks the device counter and day baseline. |
| `data/local` | `HealthDatabase`, `HealthDao`, entities, migrations and `CoupleFitPreferencesDataStore` |
| `data/remote` | `FirebaseAuthManager` handles login and session state. `CoupleLinkManager` handles callables, direct transactions, deletion and link listeners. |
| `data/repository` | Health, partner, sync and challenge implementations. `SyncRepositoryImpl` constructs the Firestore payload. |
| `data/pairing`, `service` | `InviteCodes`, `QrCodes`, `NfcInvite`, device helpers, `PairingApduService`, `SyncWorker` and FCM reception |
| `data/model`, `domain/model`, `domain/repository` | Session and auth models, scoring, names and interfaces |
| `di`, `util` | Hilt bindings, notification channels, Remote Config, network and Health Connect intents |
| `ui/auth`, `ui/navigation`, `ui/network` | Auth state machine, QR and NFC entry, feedback overlay, adaptive tab shell and offline state |
| `ui/dashboard`, `ui/healthconnect` | Today, adaptive layout, permission launchers, sync diagnostics, `HealthConnectViewModel` and `PartnerToday` |
| `ui/veri`, `ui/theme`, `ui/glass`, `ui/components` | Path launch, Cobalt Shift, hero, tiles, metric detail, colour and type tokens, haptics, glass and shared controls |
| `ui/challenge`, `ui/trends`, `ui/hub`, `ui/settings` | Duels, activity summaries, profile editing, sharing switches, transparency and account actions |
| `widget` | Glance receiver and widget, Hilt entry point and `PokeActionCallback` |
| `data/update`, `ui/update` | GitHub release parsing, verification, snooze, installation, `AppUpdateViewModel` and update overlay |

## 5. Data layer

### Room (`HealthDatabase`, version 4)

| Table | Key | Content |
| :-- | :-- | :-- |
| `health_metrics` | `{metricType}_{timestamp}` | Local samples including heart rate and oxygen saturation. The daily upload ignores sample rows. |
| `health_daily_aggregates` | `dateStr` (`YYYY-MM-DD`, local time) | Daily steps, estimated active minutes, total calories, mean heart rate and oxygen average. The key contains no account ID. |
| `partner_daily_aggregates` | `{partnerId}_{dateStr}` | Partner daily totals (older table) |
| `partnerDaily` | `{partnerId}_{dateStr}` | Partner daily totals read by the dashboard, trends and metric detail |
| `coupleChallenges` | challenge id | Challenge definition, both progress values, winner |

Migrations `1→2`, `2→3` and `3→4` are handwritten. `exportSchema = false`, so no schema JSON is kept and migration coverage depends on the tests (`HealthDaoTest`, `HealthDaoPartnerTest`).

### DataStore

- `CoupleFitPreferencesDataStore` holds profile details, pairing date, FCM token, last sync, linked-confirmation state, the Health Connect changes token and a Samsung bridge flag. Steps, Workouts and Calories default on. Heart rate and blood oxygen default off.
- `AppUpdateRepository` stores its snooze in `update_snoozed_version` and `update_snoozed_until`.
- `MainActivity` reads appearance preferences from `couplefit_prefs`. `FirebaseAuthManager` writes the couple ID, partner ID, name and birthday to `couplefit_session_cache` and clears that cache on sign-out.

### Health ingestion

1. `HealthConnectManager.permissions` requests ten read types. Steps, heart rate, total calories and oxygen saturation supply readings. Active calories, distance, exercise, power, speed and sleep remain unused. The manifest declares background reads separately from this request set.
2. `syncViaChangesApi` checks a stored token, refreshes it when necessary and queries today's aggregates from local midnight. It uses the Health Connect steps aggregate to account for overlapping phone and watch records. It does not replay a complete history of changed days.
3. Active minutes are estimated as integer steps divided by 100, capped at 180. Heart rate is a daily mean. Raw heart and oxygen samples come from the preceding 24 hours. The oxygen mean uses that rolling window, which can cross midnight.
4. A zero result can retain an earlier positive local aggregate. Foreground fallback compares the hardware step counter with the local total. Verify both genuine zeros and corrections after upstream data removal.
5. Health Connect is read-only. Debug sample controls can populate Room with synthetic data. A later sync can read those rows, so keep testing isolated from real couples.

## 6. Firestore data model

Rules are in `firestore.rules`. The full permission table is in [SECURITY.md](SECURITY.md).

| Path | Content | Written by |
| :-- | :-- | :-- |
| `users/{uid}` | Profile: name, `coupleId`, `partnerId`, `status`, FCM token, birthday | Owner. Link fields only to values the couple backs after the write. |
| `users/{uid}/sharedView/{date}` | Legacy path covered by rules and account cleanup. Current sync targets the couple’s daily subcollection. | Owner |
| `invites/{code}` | 6-digit code, `createdBy`, `coupleId`, `status`, `expiresAt` | Creator and validated redeemer |
| `couples/{coupleId}` | `members` (max 2), `status` (`INVITING`, `LINKED`, `UNLINKED`, `CANCELLED`), `inviteCode`, member names and birthdays, sync diagnostics | Membership only through the invite protocol |
| `couples/{id}/daily/{uid}_{date}` | Steps, active minutes, calories, heart rate, SpO₂ (only metrics the owner shares) | Owner, linked members only |
| `couples/{id}/challenges/{id}` | `STEPS_RACE`, `TOTAL_STEPS` or `ACTIVE_MINUTES_STREAK`, goal, dates, winner | Members create. Only the server updates progress. |
| `couples/{id}/milestones/{id}` | Awarded milestones | Server only (`allow write: if false`) |
| `couples/{id}/nudges/{id}` | `PENDING` to `SEEN` cheers | Sender creates. The recipient marks `SEEN` |
| `rateLimits/{key}` | Redeem and nudge limiter state | Cloud Functions only (Admin SDK) |

Indexes (`firestore.indexes.json`): `nudges (senderUid, status, createdAt desc)`, `invites (createdBy, status)`, and collection-group overrides on `daily.userId` and `nudges.senderUid`.

## 7. Sync pipeline

### Refresh and delivery

1. **Foreground.** `HealthConnectViewModel.onDashboardResumed` rebinds observations when the local date changes and limits automatic refreshes to roughly one minute apart. Pull-to-refresh also runs the health and partner paths.
2. **Background.** `CoupleFitApplication` schedules unique work `CoupleFitSyncWorker` every six hours with network and battery constraints. `SyncWorker.enqueueImmediateSync` replaces the pending one-time request and sets exponential backoff.
3. **Worker.** Read Health Connect when available and permitted. For an eligible session, force today's upload and fetch the partner's day. Request a Glance refresh. Exceptions reaching the outer handler retry up to three times. Failed repository results can pass through to `Result.success()`, so worker completion alone cannot establish delivery.
4. **Partner.** `PartnerRepositoryImpl` reads the partner profile and daily documents, caches records in Room and supports a live daily listener. `PartnerToday` separates today's row from the most recent older sync date. The partner tile displays “—” when missing. Other presentations still need the same handling (§13).
5. **Challenges.** `ChallengeRepositoryImpl` listens to both challenge and daily documents. It runs `ChallengeScoring` locally, caches entities, and emits Room updates. Clients create challenges and cannot directly update progress. Optional Functions can write outcomes.

### Upload contract

`SyncRepositoryImpl.uploadMyDailyAggregate` reads the local aggregate and DataStore flags, then merges into `couples/{coupleId}/daily/{uid}_{date}` with a 15-second timeout. A successful write records the timestamp and date. Ordinary calls skip repeats within 15 minutes on the same date. Forced calls bypass this check.

| Field | Sharing condition | Source |
| :-- | :-- | :-- |
| `userId`, `dateStr`, `lastUpdated` | Included in a daily write | Session UID, local ISO date, client time |
| `steps` | Steps | Daily total or zero when absent |
| `activeMinutes` | Workouts | Estimated minutes or zero |
| `calories` | Calories **or** Workouts | Total calories or zero |
| `avgHr`, `avgSpo2` | Corresponding flag and a positive reading | Daily heart mean and rolling oxygen mean |

Disabled fields use `FieldValue.delete()`. A missing positive vital with sharing still enabled leaves the prior remote value intact on merge. `revokeSharedMetric` scans the current couple's document IDs for the owner prefix and deletes a field in batches of up to 500. Other devices may still have cached copies. The separate `FirebaseSyncManager.prepareDailyAggregatePayload` helper does not drive this write path.

**Separate diagnostic path.** `HealthConnectViewModel` also calls `mirrorSyncDiagnosticsToFirestore` for the profile and couple. Its diagnostics include step counts and step source even when Steps is off. Test both destinations independently from the daily document. See [security findings](SECURITY.md).

## 8. Pairing architecture

One six-digit code can arrive four ways. `InviteCodes.parse` recognizes an exact six-digit code, `https://couplefit.app/invite/{code}`, `couplefit://invite/{code}`, or either link with `?code=`.

| Path | Mechanism |
| :-- | :-- |
| Type or paste | `EnterCodeScreen` accepts six digits. A signed-in user can trigger automatic redemption on the sixth digit. |
| Link | Android App Link and custom scheme into `MainActivity.handleDeepLink`. A link **prefills only**. The user must confirm the code (`PAIR-BH-04`). |
| QR | Inviter shows and shares a QR of the invite link (`QrCodes.bitmap`, shared through the FileProvider's `cache/shared/` path). Joiner scans with Google Code Scanner or picks an image (bounded ZXing decode). Valid scans fill the code slots for confirmation. |
| NFC | The inviter's `PairingApduService` (host card emulation, AID `F0434F55504C45464954`, `requireDeviceUnlock`) answers `SELECT` with the code only while the invite screen is started. The joiner's `TapToPairScreen` reads it in reader mode and redeems. The result APDU is a hint only. |

**The redeem transaction (Spark).** The rules validate coupled writes with `getAfter` and `existsAfter`.

- **Create invite:** `invites/{code}` (`PENDING`, client lifetime 24 h, rules ceiling 25 h) + `couples/{id}` (`members == [me]`, `INVITING`) + my profile pointer. Older pending invites become `REPLACED`. Refused if I am already paired.
- **Redeem:** invite `PENDING → REDEEMED by me`, couple `[creator] → [creator, me]` and `LINKED`, both profiles point at each other. Refused if expired, my own code, or either user is already paired.
- **Unlink:** clear my pointers, clear my partner's pointer back to me, couple `LINKED → UNLINKED`.

With functions deployed, `createInvite`, `redeemInvite` and `unlinkCouple` do the same on the server and add a 10-per-hour redeem limiter. The client calls the callable first (30 s timeout) and switches to the in-app transaction only on a bare 404.

**Completion and feedback.** `AuthViewModel.completeLink` is the single idempotent place that finishes a link. It sets `pairingFeedback = Success(viaNfc)` only when the previous step was `InvitePartner` or `EnterCode`, so an app restart never replays the animation. `MainActivity` draws `PairingFeedbackOverlay` above page content and blinks the torch once on NFC successes. Normal completion goes straight to `Dashboard`. `LinkedConfirmation` remains in the type and shell. The active flow does not emit it.

## 9. Cloud Functions (`functions/src/index.ts`)

| Function | Trigger | Purpose |
| :-- | :-- | :-- |
| `createInvite` | Callable | Mint a 6-digit code (`crypto.randomInt`), valid 24 h |
| `redeemInvite` | Callable | Validate and link two accounts (max 2). Limiter `rateLimits/redeem_{uid}`, 10 per hour |
| `unlinkCouple` | Callable | Dissolve the pairing for both partners |
| `deleteUserData` | Callable | Erase the user's data, including collection-group nudges and daily docs |
| `onDailyAggregateUpdated` | Firestore write | Milestones (10k steps, goals, streaks), once per day |
| `onNudgeCreated` | Firestore create | FCM push to the partner with a transactional per-sender cooldown |
| `evaluateChallengesScheduled` | Hourly cron | Score active challenges, declare winners |
| `evaluateChallengesNow` | Callable | On-demand evaluation of the caller's couple only |

Run `npm run build` and `npm test` from `functions/`. The TypeScript entry `src/index.ts` compiles to `lib/src/index.js`, the `main` in `functions/package.json`. Pure tests cover scoring, nudges and milestones. Use `npm run test:rules` with the Firestore emulator to exercise the rule suite.

## 10. UI architecture

- **Shell.** `MainActivity` renders `AuthFlowStep` from `AuthViewModel`. A cached linked session goes to Today, an unlinked one to Invite, and an unauthenticated one to sign-in. A pending invitation may redirect to Enter code. Guest mode can seed demo partner rows.
- **Navigation.** The activity holds `currentTab` and `isSettingsOpen` in Compose state. `CoupleFitNavigationSuite` hosts Today, Challenges, Trends and Couple Hub. Settings replaces the shell while open. System Back closes Settings or returns another main tab to Today. `HealthConnect` and `ChallengeDetail` exist as route types without active destinations.
- **Details.** Today stores `openMetric`. The seven-day view combines local and partner Room flows in `MetricHistoryViewModel`. Today and Challenges share one challenge listener per linked session. A change of user or link cancels the previous collection and clears its results. Trends combines a year of Room rows with the active partner’s rows, skipping the partner query when unlinked. It derives rolling 1-, 7-, 30- and 365-day windows, refreshes the date on resume and groups the year by calendar month. Couple Hub combines profile preferences and a local shared streak. Settings exposes Couple, Sync, Display and Privacy.
- **Ambient background.** `VeriAmbientBackground` draws Cobalt Shift behind navigation. A background coroutine samples `cobaltLight` at 12 intervals per second of the loop. Each redraw interpolates the vertex colours of a 16 × 40 mesh at the current display time. Reduce motion uses the opening frame.
- **Veri kit** (`ui/veri`). Aura (colour-field) cards, cream pill buttons, `VeriSegmented`, dot-matrix numerals, the tick-ruler sync dial, live hero (You / Together / partner), live monitor strip, and a full-screen metric detail with a seven-day two-person graph. Motion is specified once in `VeriMotion` (see [DESIGN.md](DESIGN.md)).
- **Launcher entry** (`MainActivity`, `AlphaLaunch`, `AlphaPath`). The Compose intro runs once on a fresh launcher start. Session and invite handling remain active while the logo animates. The existing auth step selects the destination. Direct links, restored activities and resumes do not replay it.
- **Glass.** The compact dock records the page behind it in `LocalAppBackdrop`. `AuraCard(glassBackdrop = true)` supplies `LocalVeriBackdrop` for nested controls with saturation ×1.6 and 3–8 dp blur. Live blur starts at API 31, the AGSL lens at 33. Unsupported surfaces keep painted glass. Ambient video is disabled by default.
- **Adaptive layout.** The dock switches to a rail at 600 dp. Today stays in a centred column until 840 dp. At that width, `DashboardAdaptiveScreen` splits into master and detail panes. Reading containers use `readableMeasure`.
- **Home-screen widget.** `CoupleFitAppWidget` renders local Room data. `PokeActionCallback` marks the poke optimistically, checks for a linked session and calls `PartnerRepository.sendNudge`. `SyncWorker` refreshes widget instances.
- **Nudges on Spark.** The app listens for `PENDING` nudges addressed to the user, shows a toast and a notification with a heartbeat haptic, and marks them `SEEN`. With functions, FCM can reach a closed app subject to delivery and notification settings.
- **Update prompt.** `MainActivity` hosts `AppUpdateViewModel` above every auth step and draws `HoldToChargeUpdateOverlay` (a dialog window) when it offers an update. The overlay owns only gesture and motion state. `UpdateUiState` comes from the view model, except `Charging`, which the overlay derives from the finger. The release flow is in §12.

## 11. Dependency injection and platform services

- Hilt modules: `DatabaseModule` (Room and DAO), `FirebaseModule` (Firebase singletons), `NetworkModule` (connectivity observer), `RepositoryModule` (binds the four repository interfaces). `SyncWorker` is a `@HiltWorker`, and the default WorkManager initializer is removed in the manifest so Hilt creates workers.
- Notification channels `channel_nudges` and `channel_milestones` (`NotificationHelper`). Remote Config carries challenge goals and flags (`RemoteConfigManager`). Crashlytics collection is off in debug builds.

## 12. Build, CI and release

```powershell
.\gradlew.bat testDebugUnitTest               # JVM tests, see EVALS.md for recorded runs
.\gradlew.bat compileDebugAndroidTestKotlin   # instrumented tests compile
.\gradlew.bat lintDebug                       # review the generated report
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease                 # R8 and resource shrinking
```

- **CI** (`.github/workflows/android.yml`, runs on push and PR to `main` or `master`): JDK 17 Temurin, Gradle setup, the Firebase config from the `GOOGLE_SERVICES_JSON` secret or the placeholder, then `lintDebug`, `testDebugUnitTest`, `assembleDebug`, `assembleRelease -x uploadCrashlyticsMappingFileRelease`, and artifact uploads. First green run: 2026-12-02, about 12 minutes.
- **Signing.** `assembleRelease` signs only if `keystore.properties` exists in the repo root. Otherwise it produces an unsigned APK and never falls back to a debug key. CI artifacts are therefore unsigned. See [SECURITY.md](SECURITY.md).
- **Release steps** are in `.agents/skills/alpha-release/SKILL.md`.
- **In-app updates** run in release builds. Debug builds skip the check because their key cannot update a release installation.
  1. **Check.** Once per launch, `AppUpdateRepository.checkForUpdate` reads `https://api.github.com/repos/Akashdeepsahu12/Alpha/releases/latest`. It offers the release only if it is not a draft or pre-release, its tag (`vX.Y.Z`) is numerically newer than `BuildConfig.VERSION_NAME`, and it has an `.apk` asset under this repository's `releases/download/` path. `isMandatory` is `VERSION_CODE < update_min_version_code` (Remote Config, default 0). "Remind me later" snoozes that version for 24 h. A mandatory update ignores the snooze and has no dismiss.
  2. **Download.** A full hold starts the download into `cacheDir/updates/alpha-update.apk`. It is capped at the announced size and 200 MiB, and checked against the asset's `sha256` digest when GitHub provides one.
  3. **Verify.** `PackageManager.getPackageArchiveInfo` must show the same package, a higher `versionCode`, and the same signing certificates as the installed app. A failed check deletes the file.
  4. **Install.** The system installer opens through the FileProvider (`ACTION_VIEW`, `REQUEST_INSTALL_PACKAGES`), and Android asks the user to allow installs from Alpha the first time.

  Releases are published on GitHub with the APK attached from v2.1.0, the first build that has the updater, so the first offer comes with the release after it. See [SECURITY.md](SECURITY.md) §5 and §7.

## 13. Architecture audit

The following source observations need targeted verification. [TASKS.md](TASKS.md) tracks remediation and [EVALS.md](EVALS.md) describes test coverage.

| Boundary | Observation | Check before release |
| :-- | :-- | :-- |
| Account isolation | Local daily rows use only the date. `CoupleFitAppWidget` calls the date-only `HealthDao.getPartnerDaily` overload. | Verify account switch, unlink, sign-out and a second partner on the same day. Old rows must never appear for a new account. |
| Sharing and deletion | Workouts includes calories. Direct deletion targets the current couple and catches some cleanup errors. | Confirm field removal in current and historical documents, cache invalidation, and truthful failure reporting. |
| Sync | Background read permission is absent from the request set. Worker success can mask a repository failure. | Test denied background access, offline retries, partial grants, midnight and stale positive readings. |
| Presentation | `DashboardAdaptiveScreen` creates six chart points from steps for all metrics and hardcodes 94% alignment. The live hero can announce zero for missing partner steps. | Drive charts from measured series or show the empty state. Compare compact, expanded and spoken results. |
| Hub and settings | Hub presence follows local connectivity. Its heartbeat animation sends no nudge. The Samsung bridge setting stores a flag without a working bridge. | Distinguish local feedback from confirmed remote actions. Verify the Reduce motion preference across tabs. |
| Backup | `allowBackup` and the XML inclusion rules cover shared preferences including the session cache. | Check the intended account and SDK data exclusions on cloud restore and device transfer. |
| Build | `app/build.gradle.kts` disables tasks containing `AarMetadata`. | Recheck dependency and compile SDK compatibility before removing the workaround. |
