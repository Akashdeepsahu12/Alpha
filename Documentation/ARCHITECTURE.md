# Architecture

> Updated 2026-12-22 for the Cobalt Shift preview on `release/v2.3.0`. The build still declares v2.2.0 (code 7). The original architecture review covered `f438170` on 2026-12-04.
> Product intent: [PRD.md](PRD.md). Visual language: [DESIGN.md](DESIGN.md). Trust model and rules: [SECURITY.md](SECURITY.md).

Alpha (codename *CoupleFit*, `applicationId com.couplefit`) is a single-module Android app plus an optional Firebase backend. It follows Clean Architecture with MVVM, unidirectional data flow, and an **offline-first single source of truth**: every screen and the home-screen widget read Room, and the network only syncs it.

## 1. System overview

```mermaid
flowchart LR
  HC[Health Connect<br/>Changes API] --> ROOM[(Room v4<br/>source of truth)]
  SENSOR[Step sensor<br/>fallback] --> ROOM
  ROOM --> UI[Compose UI<br/>4 tabs + detail views]
  ROOM --> WIDGET[Glance widget]
  ROOM -- daily aggregates only --> SYNC[Foreground sync +<br/>SyncWorker every 6 h]
  SYNC --> FS[(Cloud Firestore<br/>rules-enforced)]
  FS -- partner daily docs --> ROOM
  FS -. optional, Blaze plan .-> CF[Cloud Functions<br/>8 functions]
  CF -. FCM push .-> PHONE[Partner phone]
```

Two runtime modes share one codebase:

| Mode | When | What changes |
| :-- | :-- | :-- |
| **Spark (current production)** | Firebase project `couplefit-6053a` is on the free plan; no function is deployed | The app pairs, unlinks, deletes data, scores challenges and delivers nudges itself. `firestore.rules` enforces the same limits the functions would. |
| **Blaze (optional)** | `firebase deploy --only functions` | Server-side pairing, hourly challenge scoring, milestones and FCM pushes. No app change is needed. |

## 2. Technology stack

Versions come from `gradle/libs.versions.toml` and `app/build.gradle.kts`.

| Layer | Technology |
| :-- | :-- |
| Language and build | Kotlin 2.0.21, KSP 2.0.21-1.0.28, AGP 8.7.2, JVM 17, Gradle 8.14.9 |
| UI | Jetpack Compose (BOM 2024.10.00), Material 3, Navigation Compose 2.8.3 (type-safe `@Serializable` routes), kotlinx-serialization 1.7.3 |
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
| `app/` | The Android app (130 main Kotlin files, 28,435 non-blank lines, 48 unit-test files and 9 instrumented-test files) |
| `functions/` | Cloud Functions in TypeScript (`src/index.ts`) with mocha tests (`test/`) |
| `firestore.rules`, `firestore.indexes.json`, `firebase.json` | Security rules, 2 composite indexes plus 2 collection-group overrides, emulator and deploy config |
| `gradle/`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` | Gradle 8.14.9 wrapper with a pinned distribution checksum. Use JDK 17 in Android Studio or set `JAVA_HOME` for command-line builds. |
| `release/` | The current signed APK, `Alpha-v2.1.0.apk`, also attached to its GitHub Release (older APKs live at their git tags) |
| `scripts/generate_app_icons.ps1` | The Phase 73 launcher-icon generator, from `icon.png`. Stale: it does not produce the current "Path" icon (DESIGN §6), and running it would overwrite it (`ICON-GEN-01`). |
| `.github/workflows/android.yml` | CI: lint, unit tests, debug and R8 release builds |
| `.github/readme/` | Generated README artwork: `src/*.mjs` generators and the output SVGs and JPGs |
| `.github/ci/google-services.placeholder.json` | Dummy Firebase config so CI can build without secrets |
| `Documentation/` | The project documents listed in the README |
| `.agents/skills/`, `.cursor/rules/`, `.github/copilot-instructions.md` | Agent instructions (see [AGENTS.md](../AGENTS.md)) |
| `.planning/`, `.codebread/`, `.gemini/rules/` | Tool state from earlier agent workflows (GSD plans, a code map, Gemini rules). Not part of the product. |
| `firebase/functions/` | **Legacy** Node 18 copy of the functions. Not deployed. See §13. |
| `package.json`, `astryx-themes.js` | Astryx web design-system tooling. Not used by the Android app. |
| `graphify-out/`, `.bug-hunter/`, `logs/` | Local, gitignored tool output |

## 4. Android package map

Counts are non-blank lines under `app/src/main/java/com/couplefit/`.

| Package | Files | Lines | Responsibility |
| :-- | --: | --: | :-- |
| (root) | 2 | 461 | `CoupleFitApplication` (Firebase, App Check, notification channels, 6-hour worker, FCM token), `MainActivity` (auth flow, nav shell, deep links, pairing overlay, torch, update prompt) |
| `data/healthconnect` | 2 | 496 | `HealthConnectManager` (permissions, aggregate reads, Changes API sync), legacy `HealthConnectSyncWorker` |
| `data/sensor` | 1 | 116 | `HardwareStepSensorManager`: step-counter fallback with reboot-safe daily baseline |
| `data/local` | 4 | 583 | Room database, DAO, entities, `CoupleFitPreferencesDataStore` |
| `data/remote` | 3 | 1,383 | `FirebaseAuthManager` (sign-in, session, link fields), `CoupleLinkManager` (invite, redeem, unlink, in-app and callable paths), `FirebaseSyncManager` (upload payload) |
| `data/repository` | 4 | 802 | Health, Partner, Sync and Challenge repositories |
| `data/pairing` | 4 | 271 | `InviteCodes` (strict parser), `QrCodes`, `NfcInvite` (APDU protocol), `PairingDevice` (share, scan, torch) |
| `data/update` | 2 | 280 | `AppUpdateFeed` (pure: GitHub release to `AppUpdateInfo`, version compare, highlights), `AppUpdateRepository` (check, download, verify, installer intent, snooze) |
| `data/model`, `domain/model`, `domain/repository` | 10 | 327 | Session and auth models, `ChallengeScoring`, `PartnerNames`, repository interfaces |
| `di` | 4 | 106 | Hilt modules: database, Firebase, network, repository bindings |
| `service` | 3 | 193 | `SyncWorker`, `CoupleFitFirebaseMessagingService`, `PairingApduService` |
| `util` | 5 | 373 | Notification helper and channels, Remote Config (including `update_min_version_code`), connectivity, Health Connect intent helper |
| `widget` | 4 | 356 | Glance widget, poke action callback, Hilt entry point |
| `ui/auth` | 7 | 2,140 | Sign-in, invite, enter-code, tap-to-pair, linked confirmation, `PairingVisuals`, `AuthViewModel` |
| `ui/dashboard` | 8 | 2,290 | Today screen, adaptive two-pane layout, sync diagnostic banner and dialog |
| `ui/veri` | 11 | 3,166 | Cobalt Shift lighting, couple pulse grid, live hero, live monitor, full-screen metric detail, glass material, motion spec |
| `ui/challenge` | 4 | 1,123 | Challenges screen, components, view model |
| `ui/trends` | 2 | 794 | Trends screen and view model |
| `ui/hub` | 2 | 808 | Couple Hub screen and view model |
| `ui/settings` | 5 | 2,561 | Settings (screen, Veri building blocks, couple hero, pure rules in `SettingsModel`) and the privacy transparency screen |
| `ui/healthconnect` | 4 | 1,021 | Health Connect screen, `HealthConnectViewModel` (828 lines), `PartnerToday` |
| `ui/glass` | 3 | 940 | Backdrop recorder and AGSL lens engine |
| `ui/components` | 18 | 4,924 | Shared widgets: activity ring, ambient video, charts, switches, nudges, mesh gradient |
| `ui/theme` | 12 | 1,723 | Palette, type, shapes, spacing, haptics, motion and glass tokens, theme reveal |
| `ui/navigation`, `ui/network` | 3 | 412 | Destinations and the floating dock shell, connectivity view model |
| `ui/update` | 3 | 786 | `UpdateUiState` and the `HoldToCharge` rules (ticks, curve, copy), `AppUpdateViewModel`, `HoldToChargeUpdateOverlay` |

## 5. Data layer

### Room (`HealthDatabase`, version 4)

| Table | Key | Content |
| :-- | :-- | :-- |
| `health_metrics` | `{metricType}_{timestamp}` | Raw normalized samples (steps, heart rate, active minutes, calories) with a `syncedToRemote` flag |
| `health_daily_aggregates` | `dateStr` (`YYYY-MM-DD`, local time) | My daily steps, active minutes, calories, average heart rate and SpO₂ |
| `partner_daily_aggregates` | `{partnerId}_{dateStr}` | Partner daily totals (older table) |
| `partnerDaily` | `{partnerId}_{dateStr}` | Partner daily totals read by the dashboard, trends and metric detail |
| `coupleChallenges` | challenge id | Challenge definition, both progress values, winner |

Migrations `1→2`, `2→3` and `3→4` are handwritten. `exportSchema = false`, so no schema JSON is kept and migration coverage depends on the tests (`HealthDaoTest`, `HealthDaoPartnerTest`).

### DataStore

`CoupleFitPreferencesDataStore` holds the two names and birthdays, the paired date, relationship type, profile photo URI, the FCM token, the five per-metric sharing switches (steps, workouts, calories on by default; heart rate and SpO₂ off), last sync time and date, the linked-confirmation flag, the Health Connect changes token, the unused Samsung bridge flag (`SET-FAKE-03`), and the update snooze (`update_snoozed_version`, `update_snoozed_until`, written by `AppUpdateRepository`). The cached couple id, partner id, partner name and partner birthday live separately in the SharedPreferences file `couplefit_session_cache`, written by `FirebaseAuthManager` and cleared on sign-out.

### Health ingestion

- `HealthConnectManager.syncViaChangesApi` reads incrementally through the Changes API (steps, heart rate, total calories, oxygen saturation) and uses **aggregate queries** so phone and watch steps are de-duplicated.
- The permission set requested is steps, heart rate, total and active calories, distance, exercise, power, speed, sleep and oxygen saturation, all `READ_*`, plus background reads (`HealthConnectManager.kt:93-102`, manifest). Only steps, heart rate, total calories and oxygen saturation are actually read; the other six record types are requested but unused (`HC-PERM-01`).
- `HardwareStepSensorManager` is the fallback when Health Connect has no steps. It keeps a day offset and baseline so a reboot never lowers the day's total (`STEP-BH-01`), and `HealthConnectViewModel` stores `max(existing, hardware)`.
- Alpha **never writes** health data (ADR-002 in [MEMORY.md](MEMORY.md)).

## 6. Firestore data model

Rules are in `firestore.rules`; the full permission table is in [SECURITY.md](SECURITY.md).

| Path | Content | Written by |
| :-- | :-- | :-- |
| `users/{uid}` | Profile: name, `coupleId`, `partnerId`, `status`, FCM token, birthday | Owner. Link fields only to values the couple backs after the write. |
| `users/{uid}/sharedView/{date}` | Privacy-filtered daily view for the partner | Owner |
| `invites/{code}` | 6-digit code, `createdBy`, `coupleId`, `status`, `expiresAt` | Creator; redeemer only inside a redemption |
| `couples/{coupleId}` | `members` (max 2), `status` (`INVITING`, `LINKED`, `UNLINKED`, `CANCELLED`), `inviteCode`, member names and birthdays, sync diagnostics | Membership only through the invite protocol |
| `couples/{id}/daily/{uid}_{date}` | Steps, active minutes, calories, heart rate, SpO₂ (only metrics the owner shares) | Owner, linked members only |
| `couples/{id}/challenges/{id}` | `STEPS_RACE`, `TOTAL_STEPS` or `ACTIVE_MINUTES_STREAK`, goal, dates, winner | Members create; never updated by clients |
| `couples/{id}/milestones/{id}` | Awarded milestones | Server only (`allow write: if false`) |
| `couples/{id}/nudges/{id}` | `PENDING` to `SEEN` cheers | Sender creates; recipient marks `SEEN` |
| `rateLimits/{key}` | Redeem and nudge limiter state | Cloud Functions only (Admin SDK) |

Indexes (`firestore.indexes.json`): `nudges (senderUid, status, createdAt desc)`, `invites (createdBy, status)`, and collection-group overrides on `daily.userId` and `nudges.senderUid`.

## 7. Sync pipeline

1. **Ingest.** Health Connect changes (and the step sensor) land in Room.
2. **Foreground sync.** `HealthConnectViewModel` syncs when the dashboard opens or resumes (`onDashboardResumed`, which also restarts the Room observation if the date rolled over past midnight) and on pull-to-refresh.
3. **Background sync.** `CoupleFitApplication` enqueues the unique periodic work `CoupleFitSyncWorker`: every 6 hours, network required, battery not low. `SyncWorker.enqueueImmediateSync` adds a one-time request with exponential backoff.
4. **`SyncWorker.doWork`.** Pull Health Connect changes, then (if paired with a real partner) `uploadMyDailyAggregate`, then `syncPartnerDailyFromRemote`, then refresh the widget. Up to three retries, then failure.
5. **Upload payload.** Only metrics the user shares are written. A metric switched off is written as `FieldValue.delete()` and `revokeSharedMetric` backfills the user's past daily docs (`SHARE-BH-01`).
6. **Partner data is today-only.** A partner record counts as "today" only if it is dated today. An older one is shown as "Last synced <date>" and a missing value as "—", never as zero (`PartnerToday.kt`, `UI-STALE-01`).
7. **Challenge scoring.** `ChallengeScoring` is a Kotlin port of the server's `scoreChallenge`. Progress is derived from both partners' daily docs and is never written by a client.

## 8. Pairing architecture

One six-digit code can arrive four ways. `InviteCodes.parse` is the only parser, so every path accepts exactly the same forms: a bare 6-digit code, `https://couplefit.app/invite/{code}`, `couplefit://invite/{code}`, or either link with `?code=`.

| Path | Mechanism |
| :-- | :-- |
| Type or paste | `EnterCodeScreen` |
| Link | Android App Link and custom scheme into `MainActivity.handleDeepLink`. A link **prefills only**; the user must tap "Pair with this code" (`PAIR-BH-04`). |
| QR | Inviter shows and shares a QR of the invite link (`QrCodes.bitmap`, shared through the FileProvider's `cache/shared/` path). Joiner scans with Google Code Scanner or picks an image (bounded ZXing decode). |
| NFC | The inviter's `PairingApduService` (host card emulation, AID `F0434F55504C45464954`, `requireDeviceUnlock`) answers `SELECT` with the code only while the invite screen is started. The joiner's `TapToPairScreen` reads it in reader mode and redeems. The result APDU is a hint only. |

**The redeem transaction (Spark).** One Firestore transaction per action; each write is valid only together with the others (`getAfter` / `existsAfter` in the rules):

- **Create invite:** `invites/{code}` (`PENDING`, expires within 25 h) + `couples/{id}` (`members == [me]`, `INVITING`) + my profile pointer. Older pending invites become `REPLACED`. Refused if I am already paired.
- **Redeem:** invite `PENDING → REDEEMED by me`, couple `[creator] → [creator, me]` and `LINKED`, both profiles point at each other. Refused if expired, my own code, or either user is already paired.
- **Unlink:** clear my pointers, clear my partner's pointer back to me, couple `LINKED → UNLINKED`.

With functions deployed, `createInvite`, `redeemInvite` and `unlinkCouple` do the same on the server and add a 10-per-hour redeem limiter. The client calls the callable first (30 s timeout) and switches to the in-app transaction only on a bare 404.

**Completion and feedback.** `AuthViewModel.completeLink` is the single idempotent place that finishes a link. It sets `pairingFeedback = Success(viaNfc)` only when the previous step was `InvitePartner` or `EnterCode`, so an app restart never replays the animation. `MainActivity` draws `PairingFeedbackOverlay` above everything and blinks the torch once on NFC successes. `AuthFlowStep` is `SignIn → InvitePartner | EnterCode → LinkedConfirmation → Dashboard`.

## 9. Cloud Functions (`functions/src/index.ts`)

| Function | Trigger | Purpose |
| :-- | :-- | :-- |
| `createInvite` | Callable | Mint a 6-digit code (`crypto.randomInt`), valid 24 h |
| `redeemInvite` | Callable | Validate and link two accounts (max 2); limiter `rateLimits/redeem_{uid}`, 10 per hour |
| `unlinkCouple` | Callable | Dissolve the pairing for both partners |
| `deleteUserData` | Callable | Erase the user's data, including collection-group nudges and daily docs |
| `onDailyAggregateUpdated` | Firestore write | Milestones (10k steps, goals, streaks), once per day |
| `onNudgeCreated` | Firestore write | FCM push to the partner with a transactional per-sender cooldown |
| `evaluateChallengesScheduled` | Hourly cron | Score active challenges, declare winners |
| `evaluateChallengesNow` | Callable | On-demand evaluation of the caller's couple only |

Tests: `functions/test/{rules,scoring,nudges_and_milestones}.test.ts`, run with `npm test` (and `npm run test:rules` under the Firestore emulator).

## 10. UI architecture

- **Shell.** `MainActivity` switches on `AuthFlowStep`. After pairing it hosts `CoupleFitNavigationSuite`: four top-level destinations (`Today`, `Challenges`, `HealthTrends`, `CoupleHub`) plus `Settings`, `HealthConnect` and `ChallengeDetail`. A floating glass dock sits over full-bleed content, and lists reserve 96 dp at the bottom plus the gesture-bar inset.
- **Ambient background.** `VeriAmbientBackground` draws Cobalt Shift behind navigation. A background coroutine samples `cobaltLight` at 12 intervals per second of the loop. Each redraw interpolates the vertex colours of a 16 × 40 mesh at the current display time. Reduce motion uses the opening frame.
- **Veri kit** (`ui/veri`). Aura (colour-field) cards, cream pill buttons, `VeriSegmented`, dot-matrix numerals, the tick-ruler sync dial, live hero (You / Us / Partner), live monitor strip, and a full-screen metric detail with a seven-day two-person graph. Motion is specified once in `VeriMotion` (see [DESIGN.md](DESIGN.md)).
- **Glass.** `Modifier.veriGlass` paints the material (tint, sheen, glint, inner edge, specular rim) on every API level. When an `AuraCard(glassBackdrop = true)` provides `LocalVeriBackdrop`, it also samples the backdrop through `ui/glass`: saturation ×1.6, an 8 dp blur and, on API 33+, an AGSL rounded-rect lens with chromatic dispersion. Without a backdrop, below API 31, or with glass switched off in Settings, it stays painted. The engine compiles its shaders once per node.
- **Adaptive layout.** Compact and medium widths use one centred column. At 840 dp and wider, `DashboardAdaptiveScreen` splits into master and detail panes. Reading containers use `readableMeasure`.
- **Home-screen widget.** `CoupleFitAppWidget` (Glance) reads Room only and has a poke action that sends a nudge. `SyncWorker` refreshes it.
- **Nudges on Spark.** The app listens for `PENDING` nudges addressed to the user, shows a toast and a notification with a heartbeat haptic, and marks them `SEEN`. With functions, FCM also reaches a closed app.
- **Update prompt.** `MainActivity` hosts `AppUpdateViewModel` above every auth step and draws `HoldToChargeUpdateOverlay` (a dialog window) when it offers an update. The overlay owns only gesture and motion state; `UpdateUiState` comes from the view model, except `Charging`, which the overlay derives from the finger. The release flow is in §12.

## 11. Dependency injection and platform services

- Hilt modules: `DatabaseModule` (Room and DAO), `FirebaseModule` (Firebase singletons), `NetworkModule` (connectivity observer), `RepositoryModule` (binds the four repository interfaces). `SyncWorker` is a `@HiltWorker`, and the default WorkManager initializer is removed in the manifest so Hilt creates workers.
- Notification channels `channel_nudges` and `channel_milestones` (`NotificationHelper`). Remote Config carries challenge goals and flags (`RemoteConfigManager`). Crashlytics collection is off in debug builds.

## 12. Build, CI and release

```powershell
.\gradlew.bat testDebugUnitTest               # 293 tests in 48 suites
.\gradlew.bat compileDebugAndroidTestKotlin   # instrumented tests compile
.\gradlew.bat lintDebug                       # 0 errors, 179 warnings at v2.0.3
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease                 # R8 + resource shrinking, about 8 min
```

- **CI** (`.github/workflows/android.yml`, runs on push and PR to `main` or `master`): JDK 17 Temurin, Gradle setup, the Firebase config from the `GOOGLE_SERVICES_JSON` secret or the placeholder, then `lintDebug`, `testDebugUnitTest`, `assembleDebug`, `assembleRelease -x uploadCrashlyticsMappingFileRelease`, and artifact uploads. First green run: 2026-12-02, about 12 minutes.
- **Signing.** `assembleRelease` signs only if `keystore.properties` exists in the repo root; otherwise it produces an unsigned APK and never falls back to a debug key. CI artifacts are therefore unsigned. See [SECURITY.md](SECURITY.md).
- **Release steps** are in `.agents/skills/alpha-release/SKILL.md`.
- **In-app updates** (release builds only; a debug build never checks, because its key cannot update a release install):
  1. **Check.** Once per launch, `AppUpdateRepository.checkForUpdate` reads `https://api.github.com/repos/Akashdeepsahu12/Alpha/releases/latest`. It offers the release only if it is not a draft or pre-release, its tag (`vX.Y.Z`) is numerically newer than `BuildConfig.VERSION_NAME`, and it has an `.apk` asset under this repository's `releases/download/` path. `isMandatory` is `VERSION_CODE < update_min_version_code` (Remote Config, default 0). "Remind me later" snoozes that version for 24 h; a mandatory update ignores the snooze and has no dismiss.
  2. **Download.** A full hold starts the download into `cacheDir/updates/alpha-update.apk`. It is capped at the announced size and 200 MB, and checked against the asset's `sha256` digest when GitHub provides one.
  3. **Verify.** `PackageManager.getPackageArchiveInfo` must show the same package, a higher `versionCode`, and the same signing certificates as the installed app. A failed check deletes the file.
  4. **Install.** The system installer opens through the FileProvider (`ACTION_VIEW`, `REQUEST_INSTALL_PACKAGES`), and Android asks the user to allow installs from Alpha the first time.

  Releases are published on GitHub with the APK attached from v2.1.0, the first build that has the updater, so the first offer comes with the release after it. See [SECURITY.md](SECURITY.md) §5 and §7.

## 13. Drift and debt found in this analysis

Each item was checked in the code on 2026-12-04. They are tracked in [TASKS.md](TASKS.md).

| Finding | Evidence |
| :-- | :-- |
| `firebase/functions/index.js` is an 880-line Node 18 copy of the functions that is not deployed, yet `SecurityContractTest.firebaseFunctions_containRequiredServerSideHandlers` asserts against it (`requestPartnerLink`, `acceptPartnerLink`, `onCriticalAlertCreated`) instead of `functions/src/index.ts` | `firebase.json` deploys `functions/`; test line 85 |
| Samsung leftovers: a manifest permission `com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY`, `<queries>` entries, and a Settings "Samsung Health Bridge" switch that stores a flag nothing reads, then says telemetry is bridged. Also `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` is declared but no `.kt` file requests it (Phase 52 had removed both) | `AndroidManifest.xml:18-24`; `SettingsScreen.kt:1040`, `AuthViewModel.kt:82,105` (`MAN-PERM-01`, `SET-FAKE-03`) |
| `dev.chrisbanes.haze:haze` and `haze-materials` 1.3.1 are declared (as string literals, outside the catalog) but nothing imports them | `app/build.gradle.kts`; only a comment in `LiquidGlassEngine.kt:87` mentions Haze |
| App-wide backdrop refraction is not wired: no `LocalAppBackdrop` provider exists. Refraction works only inside `AuraCard(glassBackdrop = true)` | `GLASS-01`, `GLASS-06` in [MEMORY.md](MEMORY.md) |
| Large files: `HealthConnectViewModel` 828 lines, `FirebaseAuthManager` 708, `CoupleHubScreen` 642, `CoupleLinkManager` 624, `HealthTrendsScreen` 607, `SettingsScreen` 1,152 (Phase 84 moved the building blocks, hero and rules into three new files) | line counts above |
| Pre-Veri tokens remain next to the Veri palette (`SystemRed…`, `GlassTokens`, `LiquiGlassTokens`, `InterFontFamily` aliasing Helvetica Neue) | `ui/theme` |
| `HealthConnectSyncWorker` is kept only so upgraded installs can cancel the old `HealthConnectPeriodicSync` work | `DEAD-01` note in [MEMORY.md](MEMORY.md) |
| `allowBackup="true"` and both backup rule files include the whole `sharedpref` domain, so `couplefit_session_cache` (couple id, partner id, partner name and birthday) and SDK preference files go to cloud backup. Room and DataStore files are not included. | `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `data_extraction_rules.xml` (`BACKUP-01`) |
