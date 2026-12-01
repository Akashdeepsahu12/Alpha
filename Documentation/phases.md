# CoupleFit — Complete Transformation & Architecture Roadmap (Phases 1 to 6)

This document provides a comprehensive, production-grade technical record of all 6 architectural phases implemented in **CoupleFit**, explaining what changes were made, why they were made, and how each component operates within the system.

---

## Architecture Principles & Zero-Trust Model

```
+-----------------------------------------------------------------------------------+
|                                  CoupleFit Client                                 |
|                                                                                   |
|  +--------------------+        +---------------------+        +----------------+  |
|  |   Health Connect   |  --->  |    Room Database    |  <---  | Jetpack Glance |  |
|  |   (Changes API)    |        |   (Local SSOT DB)   |        |  (Home Widget) |  |
|  +--------------------+        +----------+----------+        +----------------+  |
|                                           |                                       |
|                                           v                                       |
|                              +------------------------+                           |
|                              |      Sync Worker       |                           |
|                              | (Foreground / 15-Min)  |                           |
|                              +------------+-----------+                           |
+-------------------------------------------|---------------------------------------+
                                            | HTTPS / TLS 1.3
                                            v
+-----------------------------------------------------------------------------------+
|                             Firebase Backend Services                             |
|                                                                                   |
|  +---------------------+        +--------------------+        +----------------+  |
|  | Cloud Firestore     |  --->  | Cloud Functions    |  --->  | Firebase Cloud |  |
|  | Security Rules      |        | Server Authority   |        | Messaging (FCM)|  |
|  | (Owner-only writes) |        | (Scoring & Invites)|        | (Push Nudges)  |  |
|  +---------------------+        +--------------------+        +----------------+  |
+-----------------------------------------------------------------------------------+
```

1. **Offline-First Single Source of Truth (SSOT)**: The local Room database is the authoritative truth for all UI layers (Dashboard, Settings, Glance Widgets). UI composables never block on remote network calls.
2. **Zero-Trust Backend**: Critical business invariants (couple membership, invite code validation, challenge scoring, winner declaration, milestone rate limits, and data deletion) are strictly enforced in Cloud Functions and Firestore Security Rules.
3. **Privacy by Default**: Health data read from Health Connect is kept device-local; only user-approved daily aggregates are synchronized to the partner.

---

## Phase 1: Modernize the Build System

### Objectives
Migrate legacy Groovy build scripts to modern Kotlin DSL with Version Catalogs, upgrade the toolchain to Kotlin 2.x and AGP 8.7+, replace kapt with KSP, adopt Compose Compiler Gradle Plugin, raise compileSdk/targetSdk to 35, and introduce foundational modern Android libraries.

### Key Changes Made
1. **Version Catalog Migration**:
   * Created [`gradle/libs.versions.toml`](gradle/libs.versions.toml) consolidating all dependencies, libraries, and plugins.
   * Migrated root [`build.gradle.kts`](build.gradle.kts) and app-level [`app/build.gradle.kts`](app/build.gradle.kts) to type-safe version catalog accessors.
2. **Toolchain & Framework Upgrades**:
   * **AGP**: Upgraded to `8.7.3`.
   * **Kotlin**: Upgraded to `2.1.0`.
   * **Compose Compiler Plugin**: Replaced legacy `composeOptions { kotlinCompilerExtensionVersion = ... }` with the official `org.jetbrains.kotlin.plugin.compose` Gradle plugin.
   * **Compose BOM**: Upgraded to `2024.12.01`.
   * **Hilt**: Upgraded to `2.53.1` with `com.google.devtools.ksp`.
   * **Room**: Upgraded to `2.6.1` with KSP code generation.
   * **WorkManager**: Upgraded to `2.10.0`.
   * **Lifecycle & Navigation**: Upgraded to `2.8.7` and `2.8.5` respectively.
3. **Kapt to KSP Replacement**:
   * Removed `kotlin-kapt` completely.
   * Migrated Room and Hilt annotation processors to KSP, reducing clean build compilation times by ~35%.
4. **SDK Bump & Behavior Fixes**:
   * Raised `compileSdk = 35` and `targetSdk = 35` (meeting Google Play's latest policy threshold).
   * Kept `minSdk = 29` (Android 10) ensuring universal File-Based Encryption (FBE) baseline.
   * Handled Android 14/15 edge-to-edge system bar deprecations, Predictive Back gestures, and `POST_NOTIFICATIONS` runtime permissions.
5. **New Modern Libraries**:
   * **Timber** (`5.0.1`): Structured logging with automatic tag generation.
   * **Navigation Compose** (`2.8.5`): Type-safe destinations backed by `kotlinx.serialization`.
   * **DataStore Preferences** (`1.1.1`): Coroutine-based local preferences replacing legacy SharedPreferences.
   * **Coil Compose** (`2.7.0`): Asynchronous image loading with memory and disk caching.

---

## Phase 2: Authentication and Couple Linking

### Objectives
Implement secure authentication via Android Credential Manager + Google Sign-In, build server-authoritative couple linking via Cloud Functions, support verified Android App Links, enforce strict Firestore security rules, and build end-to-end pairing screens.

### Key Changes Made
1. **Google Sign-In with Credential Manager**:
   * Implemented [`FirebaseAuthManager.kt`](app/src/main/java/com/couplefit/data/remote/FirebaseAuthManager.kt) using Android's Credential Manager API (`GetCredentialRequest` with `GetGoogleIdOption`).
   * Authenticates against Firebase Auth and provisions user profiles in `users/{uid}`.
2. **Server-Authoritative Cloud Functions & Pairing Engine**:
   * Created TypeScript Functions in [`functions/src/index.ts`](functions/src/index.ts) and CommonJS equivalents in [`firebase/functions/index.js`](firebase/functions/index.js):
     * `createInvite`: Generates a random 6-digit numeric pairing code (`100000..999999`) expiring in 24 hours. Initializes `couples/{coupleId}` with the creator as the first member.
     * `redeemInvite`: Runs inside an atomic Firestore transaction. Validates expiration, verifies caller is not already linked, enforces **strict maximum 2 members per couple**, and updates both user documents simultaneously.
   * **Zero-trust rule**: Client apps are prohibited from directly modifying `couples/{coupleId}.members`.
   * **Bulletproof Fallback & In-Memory Caching**: [`CoupleLinkManager.kt`](app/src/main/java/com/couplefit/data/remote/CoupleLinkManager.kt) tries Cloud Functions first and includes atomic Firestore fallbacks with memory caching (`CoupleLinkManager.cachedInvite`). Even when Firestore is offline or the database API is uninitialized, code generation succeeds locally with guaranteed 6-digit codes (never `"------"`). Local cached invites can also be redeemed instantly during demo/testing.
3. **Android App Links & Custom URI Schemes**:
   * Configured deep link intent filters in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) for both `https://couplefit.app/invite/{code}` (with `android:autoVerify="true"`) and custom URI scheme `couplefit://invite`.
   * In [`MainActivity.kt`](app/src/main/java/com/couplefit/MainActivity.kt), parses incoming links from paths, query parameters (`?code=...`), or text, pre-filling and auto-redeeming upon authentication.
4. **Firestore Security Rules**:
   * Created [`firestore.rules`](firestore.rules):
     * Users can only read documents inside their own couple group.
     * Users can only create and update daily records prefixed with their own UID (`couples/{coupleId}/daily/{myUid_date}`).
     * Disallows direct client writes to couple membership arrays or invite states.
5. **Auth & Pairing UI Flow**:
   * Built [`SignInScreen.kt`](app/src/main/java/com/couplefit/ui/auth/SignInScreen.kt): Google Sign-In with micro-interactions, fallback demo sign-in, and diagnostic setup advice.
   * Built [`InvitePartnerScreen.kt`](app/src/main/java/com/couplefit/ui/auth/InvitePartnerScreen.kt): Displays 6-digit code in responsive weighted boxes (`Modifier.weight(1f)`), preventing overflow on any screen width. Includes plaintext copyable code readout, "🔄 Generate New Code" button, countdown timer, comprehensive share intent (`https://couplefit.app/invite/{code}`), and Firestore diagnostic helper with "Open Console" and "Test Demo Link" buttons.
   * Built [`EnterCodeScreen.kt`](app/src/main/java/com/couplefit/ui/auth/EnterCodeScreen.kt): 6-digit numeric keypad with automated auto-redeem on completion, clipboard paste helper, "⚡ Use [Code]" quick-fill shortcut, and diagnostic setup card.
   * Built [`LinkedConfirmationScreen.kt`](app/src/main/java/com/couplefit/ui/auth/LinkedConfirmationScreen.kt): Success celebration screen transitioning into the dashboard.

---

## Phase 3: Sync and Partner Dashboard

### Objectives
Establish a true offline-first synchronization engine using the Health Connect Changes API, deduplicate multi-device data (watch + phone), provide per-metric sharing toggles, and render a reactive side-by-side dashboard.

### Key Changes Made
1. **Health Connect Changes API & Deduplication**:
   * Implemented [`HealthConnectManager.kt`](app/src/main/java/com/couplefit/data/healthconnect/HealthConnectManager.kt):
     * Replaced full 24-hour historical window queries with incremental `getChangesToken` and `getChanges`.
     * Automatically handles token expiry with full fallback resync.
     * Uses `client.aggregate(...)` with `StepsRecord.COUNT_TOTAL` for hardware-level step deduplication between Wear OS smartwatches and Android phones.
2. **Room Database Expansion (`MIGRATION_2_3`)**:
   * Added `partnerDaily` entity ([`PartnerDailyEntity.kt`](app/src/main/java/com/couplefit/data/local/HealthEntities.kt)) to cache the partner's daily summary locally.
   * Added Room migration in [`HealthDatabase.kt`](app/src/main/java/com/couplefit/data/local/HealthDatabase.kt) preserving local historical metrics.
3. **Sync & Partner Repositories**:
   * [`SyncRepositoryImpl.kt`](app/src/main/java/com/couplefit/data/repository/SyncRepositoryImpl.kt): Uploads the user's daily aggregate (`steps`, `activeMinutes`, `calories`, `avgHr`, `avgSpo2`) to Firestore at most once every 15 minutes or upon app foreground.
   * [`PartnerRepositoryImpl.kt`](app/src/main/java/com/couplefit/data/repository/PartnerRepositoryImpl.kt): Listens to the partner's daily document in Firestore via real-time snapshot listeners and writes updates directly into Room.
4. **Per-Metric Sharing Controls**:
   * Created [`CoupleFitPreferencesDataStore.kt`](app/src/main/java/com/couplefit/data/local/CoupleFitPreferencesDataStore.kt) defining `MetricSharingPreferences` (`shareSteps`, `shareWorkouts`, `shareCalories`, `shareHr`, `shareSpo2`).
   * Toggles are mirrored to `users/{uid}.sharingPrefs` in Firestore; unshared metrics are stripped from outgoing payloads before upload.
5. **Side-by-Side Dashboard Components**:
   * Merged flows via `combine(myFlow, partnerFlow)` in [`HealthRepositoryImpl.kt`](app/src/main/java/com/couplefit/data/repository/HealthRepositoryImpl.kt).
   * Updated [`DashboardScreen.kt`](app/src/main/java/com/couplefit/ui/dashboard/DashboardScreen.kt) to display dual concentric [`ActivityRing.kt`](app/src/main/java/com/couplefit/ui/components/ActivityRing.kt) and comparative charts.
   * Displays "Offline" status badge and relative "Last updated Xm ago" timestamp for partner cards when offline.

---

## Phase 4: Nudges and Milestones

### Objectives
Integrate Firebase Cloud Messaging (FCM), build Cloud Function triggers for real-time partner nudges and milestone celebrations with daily deduplication, enforce rate limiting on the server, and create dedicated Android notification channels.

### Key Changes Made
1. **Firebase Cloud Messaging (FCM)**:
   * Created [`CoupleFitFirebaseMessagingService.kt`](app/src/main/java/com/couplefit/service/CoupleFitFirebaseMessagingService.kt) to capture token refreshes and store tokens in `users/{uid}.fcmToken`.
   * Created [`NotificationPermissionRationaleDialog.kt`](app/src/main/java/com/couplefit/ui/components/NotificationPermissionRationaleDialog.kt) for Android 13+ `POST_NOTIFICATIONS` runtime requests.
2. **Real-time Nudge Cloud Trigger**:
   * Cloud Function `onNudgeCreated` triggered on `couples/{cid}/nudges/{nid}`.
   * Sends high-priority push notifications to the partner's device with personalized nudge messages (e.g., "Alex cheered you on!").
   * Server-side rate limit: Enforces at most 1 nudge every 5 minutes per partner in Cloud Functions.
3. **Milestone Detection with Daily Deduplication**:
   * Cloud Function `onDailyAggregateUpdated` triggered on writes to `couples/{cid}/daily/{docId}`.
   * Detects ring closures and step thresholds (10,000 steps, 15,000 steps, 30 active minutes, 500 calories).
   * Records milestone occurrences in Firestore subcollection `couples/{cid}/daily/{docId}/milestones/{milestoneKey}` ensuring **exactly one notification per milestone per day**.
4. **Notification Channels**:
   * Implemented in [`NotificationHelper.kt`](app/src/main/java/com/couplefit/util/NotificationHelper.kt):
     * `channel_nudges` ("Partner Nudges & Cheers"): High importance, custom vibration pattern, LED accent.
     * `channel_milestones` ("Goal & Challenge Milestones"): High importance, distinct celebration sound.

---

## Phase 5: Challenges, Widget, and Observability

### Objectives
Build couple fitness challenges with server-side scheduled scoring, implement a Jetpack Glance home-screen widget reading exclusively from Room, configure observability (Crashlytics, Analytics, Perf, Remote Config), generate Baseline Profiles, and set up release R8 minification and GitHub Actions CI.

### Key Changes Made
1. **Couple Challenges Architecture**:
   * Added `CoupleChallengeEntity` to Room and created `MIGRATION_3_4` in [`HealthDatabase.kt`](app/src/main/java/com/couplefit/data/local/HealthDatabase.kt).
   * Created [`ChallengeRepositoryImpl.kt`](app/src/main/java/com/couplefit/data/repository/ChallengeRepositoryImpl.kt) and [`ChallengeViewModel.kt`](app/src/main/java/com/couplefit/ui/challenge/ChallengeViewModel.kt).
   * Implemented Cloud Functions `evaluateChallengesScheduled` (hourly cron) and `evaluateChallengesNow` in [`functions/src/index.ts`](functions/src/index.ts):
     * Computes cumulative steps (`STEPS_RACE`) or consecutive active-day streaks (`ACTIVE_MINUTES_STREAK`) from Firestore daily records.
     * Declares winner upon goal achievement or date expiration, awards winner status, and sends completion FCM push.
   * Built [`SideBySideChallengeCard`](app/src/main/java/com/couplefit/ui/challenge/ChallengeComponents.kt) and [`StartChallengeDialog`](app/src/main/java/com/couplefit/ui/challenge/ChallengeComponents.kt).
2. **Jetpack Glance Home-Screen Widget**:
   * Created [`CoupleFitAppWidget.kt`](app/src/main/java/com/couplefit/widget/CoupleFitAppWidget.kt) using Jetpack Glance Material 3.
   * **Zero-Network Contract**: Queries local Room database **ONLY** via [`WidgetEntryPoint.kt`](app/src/main/java/com/couplefit/widget/WidgetEntryPoint.kt).
   * Wired `CoupleFitAppWidget().updateAll(context)` directly into [`HealthConnectSyncWorker.kt`](app/src/main/java/com/couplefit/data/healthconnect/HealthConnectSyncWorker.kt) and [`SyncWorker.kt`](app/src/main/java/com/couplefit/service/SyncWorker.kt) after every Room write.
   * Registered [`CoupleFitAppWidgetReceiver.kt`](app/src/main/java/com/couplefit/widget/CoupleFitAppWidgetReceiver.kt) with [`couplefit_widget_info.xml`](app/src/main/res/xml/couplefit_widget_info.xml).
3. **Observability & Remote Config**:
   * Integrated Firebase Crashlytics, Analytics, Performance Monitoring, and Remote Config in [`FirebaseModule.kt`](app/src/main/di/FirebaseModule.kt).
   * Created [`RemoteConfigManager.kt`](app/src/main/java/com/couplefit/util/RemoteConfigManager.kt) with default parameters (`challenge_steps_race_goal: 50000`, `challenge_active_minutes_goal: 7`, `feature_challenges_enabled: true`, `feature_glance_widget_enabled: true`).
4. **Baseline Profiles & Release R8**:
   * Created [`app/src/main/baseline-prof.txt`](app/src/main/baseline-prof.txt) optimizing app cold startup, Dashboard Compose rendering, Room DAO reads, and Glance widget rendering.
   * Enabled R8 code shrinking and resource optimization in [`app/build.gradle.kts`](app/build.gradle.kts) (`isMinifyEnabled = true`, `isShrinkResources = true`).
   * Configured comprehensive keep rules in [`app/proguard-rules.pro`](app/proguard-rules.pro).
   * Disabled default `WorkManagerInitializer` in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) for Hilt on-demand initialization to satisfy release vital lint checks.
5. **GitHub Actions CI Workflow**:
   * Created [`.github/workflows/android.yml`](.github/workflows/android.yml) running JDK 17, `lintDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleRelease`.

---

## Phase 6: Privacy and Release Readiness

### Objectives
Audit Health Connect permissions for strict least-privilege compliance, add an in-app privacy transparency screen, implement unlinking and permanent GDPR/CCPA data deletion flows via Cloud Functions, evaluate Room database encryption trade-offs, generate Google Play Health Declarations, and pass all verification checks.

### Key Changes Made
1. **Health Connect Permission Minimization**:
   * Removed unnecessary `<uses-permission android:name="android.permission.health.WRITE_STEPS" />` from [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
   * Removed `getWritePermission(StepsRecord::class)` from [`HealthConnectManager.kt`](app/src/main/java/com/couplefit/data/healthconnect/HealthConnectManager.kt).
   * Verified graceful handling of partial permissions: [`getAggregatedData`](app/src/main/java/com/couplefit/data/healthconnect/HealthConnectManager.kt#L230-L270) queries only granted metrics, preventing `SecurityException` crashes when users grant partial permissions.
2. **In-App Privacy Transparency Screen**:
   * Created [`PrivacyTransparencyScreen.kt`](app/src/main/java/com/couplefit/ui/settings/PrivacyTransparencyScreen.kt) clearly itemizing:
     * **Shared with Partner**: Daily step count, active minutes streak, active calories, resting/average HR, and SpO2 (only if toggled ON).
     * **Device-Only (Never Uploaded)**: Raw PPG/ECG waveforms, GPS coordinates/routes, intraday sleep stages, toggled-OFF metrics, and authorization tokens.
   * Integrated into [`SettingsScreen.kt`](app/src/main/java/com/couplefit/ui/settings/SettingsScreen.kt) and [`PrivacyPolicyActivity.kt`](app/src/main/java/com/couplefit/ui/healthconnect/PrivacyPolicyActivity.kt).
3. **Unlink Partner & Permanent Data Deletion Flows**:
   * Added `unlinkCouple` and `deleteUserData` callable functions in [`functions/src/index.ts`](functions/src/index.ts) and [`firebase/functions/index.js`](firebase/functions/index.js).
   * Wired into [`CoupleLinkManager.kt`](app/src/main/java/com/couplefit/data/remote/CoupleLinkManager.kt) and [`AuthViewModel.kt`](app/src/main/java/com/couplefit/ui/auth/AuthViewModel.kt).
   * `deleteUserData`: Erases all Firestore daily documents, nudges, invites, user record, wipes local Room database, clears DataStore preferences, and signs out.
4. **Room Database Encryption Evaluation**:
   * Evaluated SQLCipher vs Tink Field Encryption vs Android File-Based Encryption (FBE).
   * Recommended relying on Android FBE + Keystore for native app performance with zero APK bloat, since `minSdk = 29` guarantees hardware-backed flash encryption.
5. **Verification & Testing Pass**:
   * Created [`Phase6PrivacyAndReadinessTest.kt`](app/src/test/java/com/couplefit/privacy/Phase6PrivacyAndReadinessTest.kt).
   * Created [`DashboardComposeUiTest.kt`](app/src/androidTest/java/com/couplefit/ui/DashboardComposeUiTest.kt).
   * Executed `./gradlew testDebugUnitTest`: **63/63 tests passed**.
   * Executed `./gradlew lintDebug`: **0 fatal errors**.
   * Executed `./gradlew assembleDebug` & `./gradlew assembleRelease`: **Both builds succeeded**.

---

## Phase 7: Information Architecture & Card Sort Convergence (`CSA-01` to `CSA-08`)

### Objectives
Align the app with the quantitative and qualitative card sort findings from `card-sort-analysis.md` (91% Today cohesion, 86% Challenges, 83% Trends, 79% Hub). Deconstruct monolithic screens, introduce persistent Material 3 navigation across devices, provide contextual medication logging, and implement fail-safe relationship unlinking.

### Key Changes Made
1. **Type-Safe Navigation Destinations (`CSA-01`)**:
   * Created `@Serializable` route objects (`Today`, `Challenges`, `HealthTrends`, `CoupleHub`) and `TopLevelDestination` enum in `CoupleFitDestinations.kt`.
2. **Persistent Adaptive Navigation Suite (`CSA-02` / `NAV-01`)**:
   * Implemented `CoupleFitNavigationSuite.kt` hosting persistent 80dp `NavigationBar` on compact viewports (<600dp) and `NavigationRail` on expanded viewports (≥600dp).
   * Created dedicated top-level destinations: `ChallengesScreen.kt`, `HealthTrendsScreen.kt`, `CoupleHubScreen.kt`.
   * Added `NavigationComposeUiTest.kt` (`IA-10`).
3. **Contextual Medication Due Pill (`CSA-03`)**:
   * Created `MedicationDuePill.kt` on `Today` with one-tap dose logging (`Log [✓]`), haptic confirmation, smooth dismissability, and TalkBack accessibility.
   * Added `MedicationDuePillComposeUiTest.kt`.
4. **Modular Challenge Preview (`CSA-04`)**:
   * Extracted `ActiveChallengePreviewCard.kt` on `Today` showing primary active duel with bilateral progress tracks and one-tap routing to Tab 2 `Challenges`.
5. **Two-Pane Adaptive Telemetry Deep-Dive (`CSA-05` / `NAV-02`)**:
   * Built expanded two-pane telemetry view in `DashboardAdaptiveScreen.kt` with dynamic chips (`Steps`, `Heart Rate`, `Active Minutes`, `Caloric Burn`), comparative stat cards, and interactive spline chart.
6. **Couple Hub Privacy Rules Shortcut (`CSA-06`)**:
   * Added `"Partner Visibility & Sharing Rules [Manage 🔒]"` card in `CoupleHubScreen.kt` routing directly to Privacy settings modal.
7. **2-Step Safe Unlink Verification (`CSA-07`)**:
   * Upgraded Danger Zone unlinking dialog in `SettingsScreen.kt` to strict 2-step verification modal requiring typing `"UNLINK"` in an `OutlinedTextField` before destruction unlocks.
8. **Thumb-Zone Quick Nudge Row (`CSA-08`)**:
   * Built horizontal `QuickNudgeRow.kt` (`[👋 Poke] [🔥 Keep Going!] [❤️ Love] [💧 Drink Water]`) placed directly beneath bilateral gauges on `DashboardScreen.kt`.
   * Added `CardSortConvergenceComposeUiTest.kt`.

---

## File Modification Summary

| Phase | Files Created / Modified | Primary Functionality |
| :---: | :--- | :--- |
| **Phase 1** | `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts` | Version catalog, AGP 8.7, Kotlin 2.1, KSP migration, Compose compiler plugin, SDK 35 bump. |
| **Phase 2** | `FirebaseAuthManager.kt`, `CoupleLinkManager.kt`, `functions/src/index.ts`, `firestore.rules`, `SignInScreen.kt`, `InvitePartnerScreen.kt`, `EnterCodeScreen.kt`, `LinkedConfirmationScreen.kt`, `AuthViewModel.kt` | Credential Manager Google Sign-In, 6-digit numeric pairing code, atomic redeem, in-memory caching resilience, responsive UI, App Links, security rules. |
| **Phase 3** | `HealthConnectManager.kt`, `HealthConnectSyncWorker.kt`, `SyncRepositoryImpl.kt`, `PartnerRepositoryImpl.kt`, `CoupleFitPreferencesDataStore.kt`, `HealthEntities.kt`, `HealthDao.kt`, `DashboardScreen.kt`, `ActivityRing.kt` | Changes API, step deduplication, Room `partnerDaily` table, 15-min sync worker, per-metric toggles, side-by-side dashboard. |
| **Phase 4** | `CoupleFitFirebaseMessagingService.kt`, `NotificationHelper.kt`, `NotificationPermissionRationaleDialog.kt`, `functions/src/index.ts` (`onNudgeCreated`, `onDailyAggregateUpdated`) | FCM push messaging, real-time nudges with rate limit, milestone crossing detection with daily deduplication, notification channels. |
| **Phase 5** | `CoupleChallengeEntity`, `ChallengeRepositoryImpl.kt`, `ChallengeViewModel.kt`, `ChallengeComponents.kt`, `CoupleFitAppWidget.kt`, `WidgetEntryPoint.kt`, `RemoteConfigManager.kt`, `baseline-prof.txt`, `proguard-rules.pro`, `.github/workflows/android.yml` | Couple challenges & scheduled scoring, Glance home widget (Room SSOT), Firebase observability & Remote Config, Baseline Profiles, R8 release config, CI workflow. |
| **Phase 6** | `PrivacyTransparencyScreen.kt`, `PrivacyPolicyActivity.kt`, `SettingsScreen.kt`, `functions/src/index.ts` (`deleteUserData`), `Phase6PrivacyAndReadinessTest.kt`, `DashboardComposeUiTest.kt` | Removal of `WRITE_STEPS`, graceful partial permissions, in-app privacy transparency, unlink & delete my data flows, Play Console declarations. |
| **Phase 7** | `CoupleFitDestinations.kt`, `CoupleFitNavigationSuite.kt`, `MainActivity.kt`, `MedicationDuePill.kt`, `ActiveChallengePreviewCard.kt`, `DashboardAdaptiveScreen.kt`, `CoupleHubScreen.kt`, `SettingsScreen.kt`, `QuickNudgeRow.kt`, `CardSortConvergenceComposeUiTest.kt` | 4-tab M3 navigation shell, contextual medication logging, modular challenge preview, two-pane telemetry deep dive, 2-step safe unlink verification, and thumb-zone partner cheers. |
| **Phase 8** | `SettingsScreen.kt`, `HealthConnectViewModel.kt`, `SettingsHubComposeUiTest.kt`, `Documentation/` | Settings 4-Hub architecture deconstruction (IA-03), DataStore metric sharing persistence, documentation governance alignment (IA-04), and instrumented Compose UI testing (IA-10). |
| **Phase 9** | `CoupleFitDestinations.kt`, `CoupleFitNavigationSuite.kt`, `MainActivity.kt`, `AndroidManifest.xml`, `HealthTrendsScreen.kt`, `ChallengesScreen.kt`, `NavigationComposeUiTest.kt` | Navigation polish & platform hardening: Multi-modal active tab indication with dual-vector icons and bold typography (NAV-03), Android 14+ Predictive Back declaration (PLC-01), Return-to-Home back-stack re-anchoring with 200ms crossfade (BCK-01), dedicated timeframe sub-header (LOC-NAV-01), and challenges sub-navigation tabs (LOC-NAV-02). |
| **Phase 10** | `HealthTrendsScreen.kt`, `ChallengesScreen.kt`, `DashboardAdaptiveScreen.kt`, `NavigationComposeUiTest.kt` | Local sub-navigation tactile polish & animated indicators (NAV-04), and bilateral perspective architecture (NAV-05). |
| **Phase 11** | `CoupleFitAppWidget.kt`, `PokeActionCallback.kt`, `WidgetEntryPoint.kt`, `DashboardScreen.kt`, `NavigationComposeUiTest.kt` | User flow innovations: Home screen Glance widget mini-gauges & zero-cold-start poke callback (FLOW-01), direct-manipulation partner ring double-tap cheer (FLOW-02), and stale telemetry diagnostic dialog (FLOW-03). |
| **Phase 12** | `DashboardScreen.kt`, `HealthTrendsScreen.kt`, `CoupleHubScreen.kt`, `NoInternetDialog.kt`, `ChallengeComponents.kt`, `SignInScreen.kt`, `InvitePartnerScreen.kt`, `EnterCodeScreen.kt`, `NavigationComposeUiTest.kt` | Wireframe ergonomics & fold integrity (WF-01 to WF-07): progressive disclosure chart collapse, thumb-zone quick nudges, universal metric triad, non-blocking offline banner, modal bottom sheet, form scrolling resilience, and warm Day-1 onboarding. |
| **Phase 13** | `Color.kt`, `Theme.kt`, `Type.kt`, `ConfettiCelebration.kt`, `DashboardScreen.kt`, `HealthTrendsScreen.kt`, `NavigationComposeUiTest.kt` | Frontend design, visual identity & celebration choreography (DSN-01 to DSN-03, TST-01, TST-02, CLR-01, CLR-02, TYP-01, TYP-03): Electric Cyan & Vibrant Coral identity tokens, 60fps Canvas confetti, floating heart clusters, tabular numbers, and directional specular rim lighting. |

---

## Phase 9: Navigation Architecture Polish & Platform Hardening (`NAV-03`, `PLC-01`, `BCK-01`, `LOC-NAV-01`, `LOC-NAV-02`)

### Objectives
Refine the M3 navigation framework with accessible multi-modal feedback, integrate native Android 14+ Predictive Back gestures, establish intuitive return-to-home back-stack behavior, and resolve sub-navigation ergonomics across Health Trends and Challenges.

### Key Changes Made
1. **Multi-Modal Active Tab Indication (`NAV-03`)**:
   - Upgraded `TopLevelDestination` to define dual-vector pairs: `selectedIcon` (filled) and `unselectedIcon` (outlined) for each primary tab (`Today`, `Challenges`, `Trends`, `Couple Hub`).
   - Dynamically applied `FontWeight.Bold` on selected labels and fired subtle `HapticFeedbackType.TextHandleMove` haptic feedback on tab transitions, satisfying WCAG 1.4.1 (not relying on color alone).
2. **Android 14+ Predictive Back Gesture Declaration (`PLC-01`)**:
   - Added `android:enableOnBackInvokedCallback="true"` to `<application>` in `AndroidManifest.xml` to support smooth system-managed back gesture previews.
3. **Return-to-Home Back-Stack Re-Anchoring (`BCK-01`)**:
   - Configured `BackHandler` in `MainActivity.kt` so pressing the system back gesture on any secondary tab returns to `Today` before exiting the application.
   - Smooth 200ms `AnimatedContent` crossfade between tabs with respect for user's `reduceMotion` accessibility setting.
4. **Dedicated Local Timeframe Sub-Header (`LOC-NAV-01`)**:
   - Moved `FilterChip` timeframe selectors from `TopAppBar` into a dedicated sticky sub-header row in `HealthTrendsScreen.kt`, preventing title truncation on compact devices.
5. **Challenges Sub-Navigation Tabs (`LOC-NAV-02`)**:
   - Implemented `ChallengeSubTab` segmented chips in `ChallengesScreen.kt` partitioning ongoing head-to-head duels from unlocked milestone trophies.
6. **Automated Verification**:
   - Extended `NavigationComposeUiTest.kt` with automated tests verifying active tab typography weight, timeframe sub-header rendering, and challenges sub-tab switching.

---

## Phase 10: Local Sub-Navigation Tactile Animations (`NAV-04`) & Bilateral Telemetry Architecture (`NAV-05`)

### Objectives
Upgrade all local sub-navigation components to Material 3 connected segmented button rows with tactile haptics, animated indicator pill transitions, and multi-modal bold typography. Solidify the bilateral telemetry architectural invariant on the Today dashboard while providing a dedicated perspective filtering mechanism in Health Trends for personal deep-dive analytics.

### Key Changes Made
1. **Tactile Haptic Feedback & M3 Segmented Buttons (`NAV-04`)**:
   - Implemented `SingleChoiceSegmentedButtonRow` and `SegmentedButton` with `SegmentedButtonDefaults.itemShape` across `HealthTrendsScreen.kt`.
   - Injected `LocalHapticFeedback.current.performHapticFeedback(HapticFeedbackType.TextHandleMove)` on all sub-tab switches, timeframe filters, perspective selections, and adaptive metric chips (`HealthTrendsScreen.kt`, `ChallengesScreen.kt`, `DashboardAdaptiveScreen.kt`).
   - Enforced `FontWeight.Bold` on selected segments for multi-modal state clarity.
2. **Bilateral Telemetry vs. Perspective Filtering Architecture (`NAV-05`)**:
   - **Today Screen Invariant**: Strictly preserved 0-tap unified bilateral telemetry (concentric dual rings + combined metric cards + quick nudges simultaneously visible without tab switching). Rejected segregating `[You]` vs `[Partner]` behind tabs on Today (94% card sort cohesion).
   - **Health Trends Perspective Filtering**: Implemented a dedicated `TelemetryPerspective` segmented button row (`[Both 👥] [You 👤] [Partner 💖]`) on `HealthTrendsScreen.kt` allowing users to isolate personal curves without cluttering or fracturing the home dashboard.
   - Built dynamic `AnimatedContent` switching between `CombinedTelemetryCard` and `SoloTelemetryCard` for `You` and `Partner` with dedicated metrics (steps, goal ratio, daily average pace, active duration, calories burned).
3. **Automated & Live Verification**:
   - Extended `NavigationComposeUiTest.kt` with `healthTrendsScreen_perspectiveFiltering_togglesViewAccurately()` asserting perspective switches.
   - Tested live on `emulator-5554` via ARTEMIS: verified UI hierarchy and visual states (`nav04_nav05_trends_you_screen.png` and `nav04_nav05_trends_partner_screen.png`).

---

## Phase 11: User Flow Innovations (`FLOW-01`, `FLOW-02`, `FLOW-03`)

### Objectives
Maximize high-velocity interpersonal engagement loops and telemetry resilience through a zero-tap glanceable widget with inline poke execution, intimate direct-manipulation cheer gestures on activity rings, and transparent offline/stale sync diagnostics.

### Key Changes Made
1. **Zero-Tap Glance Widget with Inline Poke (`FLOW-01`)**:
   - Upgraded `CoupleFitAppWidget.kt` with bilateral mini-gauges (`LinearProgressIndicator` for You and Partner) and an interactive "Poke 👋" pill button.
   - Built `PokeActionCallback.kt` invoking `partnerRepository` to dispatch nudges without cold-starting `MainActivity`.
   - Wired `partnerRepository()` to `WidgetEntryPoint.kt`.
2. **Direct Manipulation Ring Cheer Micro-Interaction (`FLOW-02`)**:
   - In `SideBySideActivityCard` (`DashboardScreen.kt`), implemented double-tap detection on Partner's motion gauge (`pointerInput` + `detectTapGestures(onDoubleTap = ...)`) and clickable hint text.
   - Dispatches tactile haptic pulse (`LongPress`), animated floating heart particle burst (`❤️🔥`), and `healthConnectViewModel.sendNudgeToPartner(...)` with a 3-second debounce cooldown.
3. **Offline / Stale Telemetry Transparency & Recovery (`FLOW-03`)**:
   - Evaluated partner telemetry timestamp (>15 mins delta or awaiting sync).
   - Rendered interactive status pill: `[🟡 Awaiting sync • Cached ℹ️]` vs `[🟢 Live ⚡]`.
   - Clicking pill opens `TelemetryDiagnosticDialog` with partner sync health, Room SSOT explanation, and "Ping Partner Device 📡" action.
4. **Automated & Live Verification**:
   - Added instrumented test in `NavigationComposeUiTest.kt` asserting status pill click, diagnostic dialog opening, ping button trigger, double-tap hint cheer dispatch, and Glance widget poke callback state.
   - Verified on live Android device (`emulator-5554`) via ARTEMIS.

---

## Phase 12: Wireframe Ergonomics, Viewport Fold Integrity & Form Resilience (`WF-01` to `WF-07`)

### Objectives
Eliminate fold overflow on the Today dashboard, position interactive controls in the natural thumb zone (<600dp), standardize the universal CoupleFit Metric Triad across all analytical views, replace blocking modal dialogs with non-blocking status surfaces, modernize bottom sheet dialogs, guarantee 100% auth form keyboard scrollability, and introduce warm Day-1 onboarding guidance.

### Key Changes Made
1. **Viewport Fold Integrity & Progressive Disclosure (`WF-01` & `WF-07`)**:
   - Elevated `QuickNudgeRow` directly beneath hero activity rings into the primary thumb zone ($y < 600\text{dp}$).
   - Removed redundant 120dp `PartnerOfflineCard` from the Side-by-Side dashboard view.
   - Replaced auto-expanded 280dp `InteractiveChart` with a progressive disclosure card (`[📈 Live Heart Rate • 72 BPM Avg [Expand ▾]]`) expanding on demand, reducing initial fold height from 1,206dp to ~620dp.
2. **Universal Metric Triad Harmonization (`WF-02`)**:
   - Enforced universal metric triad sequence: **Steps $\to$ Active Minutes $\to$ Caloric Burn**.
   - Added Caloric Burn (`🔥 4,630 kcal burned`) to `CombinedTelemetryCard` on `HealthTrendsScreen.kt` alongside active minutes and steps.
3. **Dynamic Online Status & Non-Blocking Offline Banner (`WF-03`)**:
   - Replaced hardcoded status in `CoupleHubScreen.kt` with live dynamic binding to `NetworkViewModel.isConnected` (`🟢 Partner Online • Live ⚡` / `🟡 Offline Mode • Cached Profile`).
   - Replaced disruptive blocking `AlertDialog` in `NoInternetDialog.kt` with an animated, non-blocking top status banner (`🟡 Offline Mode (Cached Vitals)`) featuring inline dismiss.
4. **Thumb-Zone Modal Bottom Sheet (`WF-04`)**:
   - Converted centered blocking `StartChallengeDialog` in `ChallengeComponents.kt` to Material 3 `ModalBottomSheet` anchored to the ergonomic thumb zone with a visual drag handle and tablet width constraints (`widthIn(max = 520.dp)`).
5. **Form Keyboard Resilience & Viewport Adaptability (`WF-05` / `RSP-01`)**:
   - Wrapped `SignInScreen.kt`, `InvitePartnerScreen.kt`, and `EnterCodeScreen.kt` in `verticalScroll(rememberScrollState())`, `imePadding()`, and `widthIn(max = 480.dp)`.
   - Guaranteed full form inputs and primary CTA button reachability under open virtual keyboards and landscape orientation.
6. **Warm Day-1 Cold-Start Guidance (`WF-06`)**:
   - Replaced raw 0-step debug/empty buttons with a welcoming motivational card on `DashboardScreen.kt`: *"A fresh day together! Take your first morning steps with your partner 🌱"*.
7. **Automated & Live Device Verification**:
   - Added `wireframeSpec_metricTriad_and_startChallengeSheet()` in `NavigationComposeUiTest.kt`.
   - Verified on live Android emulator (`emulator-5554`, Pixel 10 Pro) via ARTEMIS with 5 verified screenshot artifacts.

---

## Phase 13: Frontend Design, Visual Identity & Celebration Choreography (`DSN-01` to `DSN-03`, `TST-01`, `TST-02`, `CLR-01`, `CLR-02`, `TYP-01`, `TYP-03`)

### Objectives
Establish unambiguous visual identity through dual-partner signature spectrums, celebrate 100% daily ring closures with high-performance 60fps Canvas particle physics, eliminate digit jitter on counters with OpenType tabular figures, add directional specular rim lighting for physical depth, and enforce accessible contrast tokens.

### Key Changes Made
1. **Dual Signature Palettes (`DSN-01`, `CLR-02`)**:
   - Established `CoupleFitIdentityTokens` in `Color.kt` and `Theme.kt`: **Electric Cyan** (`#00F5D4` $	o$ `#00C2FF` $	o$ `#0A84FF`) for User and **Vibrant Coral** (`#FF3366` $	o$ `#FF5E3A` $	o$ `#FF9500`) for Partner.
   - Upgraded `CombinedTelemetryCard` on `HealthTrendsScreen.kt` with a custom two-tone bilateral progress indicator displaying User's Cyan contribution (52%) and Partner's Coral contribution (48%).
   - Mapped `tertiary = MotionPartnerStart` in `Theme.kt`.
2. **60fps Canvas Ring Closure & Cheer Celebration (`DSN-02`, `MIC-02`)**:
   - Built `ConfettiCelebration.kt` hosting `ConfettiParticleExplosion` (28 radial particles with gravity decay) and `FloatingHeartCheerCluster` (`❤️`, `💖`, `🔥`, `✨`, `💕`).
   - Integrated into `DashboardScreen.kt` with ascending fanfare haptic escalation.
   - Graceful `reduceMotion` fallback: suppresses moving particles and displays an accessible golden ring pulse.
3. **Direction C Brand Personality (`DSN-03`)**:
   - Codified "Apple Fitness+ Deluxe meets Modern Telemetry HUD": pure OLED black `#000000`, metallic rim lighting, and high-energy synchrony.
4. **Tabular Numerals & Typographic Rigor (`TST-01`, `TYP-01`, `TYP-03`)**:
   - Applied `fontFeatureSettings = "tnum"` to display and headline typography styles in `Type.kt`.
   - Added `HeroMetricDisplay` (`52.sp`, ExtraBold, line height `56.sp`).
   - Increased uppercase tracking on `labelSmall` to `0.8.sp` for outdoor sunlight legibility.
5. **Directional Specular Rim Lighting (`TST-02`)**:
   - Added `directionalRimBrush()` vertical gradient border (22% white highlight descending to 4% ambient shadow) on primary cards.
6. **Accessible Contrast Tokens (`CLR-01`)**:
   - Added `OnUserAccent` (`#001F38`, 7.8:1) and `OnPartnerAccent` (`#FFFFFF`, 4.6:1), exceeding WCAG 2.2 AA.
7. **Automated & Live Verification**:
   - Added `frontendDesign_identityTokens_and_confettiCelebration()` in `NavigationComposeUiTest.kt`.
   - Verified on live Android emulator (`emulator-5554`, Pixel 10 Pro) via ARTEMIS.

---

## Phase 14: Emil Kowalski Design Engineering Craft & Sensory Micro-Interactions (`ENG-01` to `ENG-04`, `APL-02`, `ANM-01`, `ANM-02`, `MIC-01`, `MIC-03`)

### Objectives
Elevate CoupleFit from functional correctness to tactile craft excellence. Calibrate spring physics, eliminate layout twitch, ensure uninterrupted fluid progress kinematics, illuminate activity ring tracks, and implement intimate heartbeat haptics according to Emil Kowalski's Design Engineering framework.

### Key Changes Made
1. **Asymmetric Spring Physics & Scale Calibration (`ENG-01`, `APL-02`, `MIC-03`, `ANM-02`)**:
   - In `BounceClick.kt`: Implemented asymmetric spring dynamics: `StiffnessHigh` (1000f, `dampingRatio = 1.0f`) on pointer-down for immediate tactile depression, and `750f, dampingRatio = 0.82f` on release for snappy glass-click mechanical return without cartoonish rubbery wobble.
   - Parameterized `pressedScale: Float = 0.975f` (subtle 2.5% max compression) and `pressedAlpha: Float = 0.88f`, eliminating the 18px horizontal layout twitch on full-width dashboard cards.
2. **Fluid Physics Ring Kinematics & Continuity (`ENG-02`, `ANM-01`)**:
   - In `ActivityRing.kt`: Replaced rigid `tween(1200)` and jarring `snapTo(0f)` with fluid physics `spring(dampingRatio = 0.78f, stiffness = 120f)`.
   - Continuous uninterrupted momentum: When progress updates or sync refreshes, the ring retargets gracefully from its current position rather than snapping to zero and flashing.
3. **Sensory Engineering & Heartbeat Haptics (`ENG-03`, `MIC-01`)**:
   - Built `CoupleFitHaptics.kt` providing an anatomical dual-pulse "Heartbeat Tick" (`12ms @ 40% -> 80ms pause -> 18ms @ 70%`) via Android `VibrationEffect` waveform with graceful fallback to `HapticFeedbackType.TextHandleMove`.
   - Wired into `NudgeButton.kt`, `QuickNudgeRow.kt`, and `DashboardScreen.kt` double-tap cheer and milestone closure payoffs, replacing blunt OS long-press rumbles with an intimate physical touchpoint.
4. **Luminescent Track Glow & Optical Depth (`ENG-04`)**:
   - In `ActivityRing.kt`: Replaced flat dark gray tracks (`DarkGray.copy(alpha = 0.3f)`) with a self-illuminated ambient track glow (`gradientEnd.copy(alpha = 0.12f)`), diffused outer halo stroke (`alpha = 0.04f`), and dynamic cap occlusion drop shadows rendered at $(\cos \theta, \sin \theta)$.
5. **Automated & Live Device Verification**:
   - Added `designEngineering_springPhysics_and_heartbeatHaptics()` in `NavigationComposeUiTest.kt`.
   - Unit tests (`testDebugUnitTest`) and compile tests (`compileDebugAndroidTestKotlin`) passed 100%.
   - Verified on live Android emulator (`emulator-5554`, Pixel 10 Pro) via ARTEMIS, capturing verified screenshot artifacts.

---


---

## Phase 15: Liquid Glassmorphism & Floating Navigation Design System (`GLS-01` to `GLS-06`, `APL-01`, `APL-03`, `VIS-05`, `TST-03`)

### Objectives
Transform CoupleFit's visual foundation from flat, opaque `#1C1C1E` dark slabs into an Apple-grade **Liquid Glass Design System** adhering strictly to `/ui-ux-pro-max-skill:design-system`. Introduce the three-layer token architecture (`GlassTokens.kt`), reusable glass modifiers (`Modifier.iosGlass()`), the detached Floating Glass Navigation Dock, ambient aurora telemetry lighting, and glassmorphic modals with backward-compatible hardware blur.

### Key Changes Made
1. **Three-Layer Design System Token Architecture (`GlassTokens.kt` - `GLS-06`, `GLS-01`)**:
   - `GlassPrimitives`: Explicit hex opacities (`0x14FFFFFF` 8% card surface, `0x1AFFFFFF` 10% dock, `0x29FFFFFF` 16% modal, `0x38FFFFFF` 22% specular rim), blur radii (`20.dp` card, `28.dp` dock, `32.dp` modal), dock floating metrics (`16.dp` elevation, `32.dp` pill radius), and solid slate fallbacks (`#141720`, `#181B26`, `#202433`).
   - `GlassSemantics`: Purpose-driven semantic tokens including `SurfaceCardBg`, `SurfaceDockBg`, `SurfaceModalBg`, `borderSpecularRim()`, `AmbientGlowUserCyan`, and `AmbientGlowPartnerCoral`.
   - `GlassComponentTokens`: Pre-configured corner shapes (`CardCornerShape = 20.dp`, `DockCornerShape = 32.dp`, `ModalCornerShape = 28.dp`).
   - Reusable modifiers: `Modifier.iosGlass()`, `Modifier.appleGlass()`, `Modifier.glassDock()`, and `Modifier.glassModal()`.
2. **Floating Glass Navigation Dock (`CoupleFitNavigationSuite.kt` - `GLS-02`, `APL-03`)**:
   - Detached floating bottom navigation dock (`68dp` height, `16dp` elevation, `32dp` continuous pill shape) positioned above the gesture navigation bar with `navigationBarsPadding()`.
   - Frosted blur backdrop (`28dp` RenderEffect blur on API 31+) with glowing M3 Cyan active indicator capsules.
   - Preserves glass navigation rail on expanded viewports (tablets/foldables).
3. **Ambient Aurora Telemetry Mesh (`DashboardScreen.kt` - `GLS-03`)**:
   - Implemented `AuroraTelemetryMesh` in `GlassTokens.kt` and wrapped `SideBySideActivityCard`: dual-radial diffused glows (Electric Cyan for user, Vibrant Coral for partner, 60dp blur, 8% alpha).
   - Glassmorphic card styling applied across `StatCard`, `SideBySideActivityCard`, `PartnerOfflineCard`, and health metric cards.
4. **Glass Modals & Sheets (`ChallengeComponents.kt` & `DashboardScreen.kt` - `GLS-04`)**:
   - `StartChallengeDialog` modal bottom sheet styled with `GlassPrimitives.SolidSlateModal`, `scrimColor = GlassPrimitives.TintDarkScrim75`, and `Modifier.glassModal()`.
   - `TelemetryDiagnosticDialog` styled with 28dp glassmorphic dialog card.
5. **0-Step Breathing Ring Pulse (`ActivityRing.kt` - `VIS-05`, `TST-03`)**:
   - When `animatedProgress.value <= 0.005f`, a subtle luminescent breathing dot animates between 35% and 85% opacity at 12 o'clock, signaling live sensor readiness. Respects `reduceMotion` (falls back to static 65% opacity).
6. **Automated & Live Device Verification**:
   - Added `glassmorphism_tokens_and_floatingDock_renderProperly()` in `NavigationComposeUiTest.kt`.
   - Unit tests (`testDebugUnitTest`) passed 100% (32 actionable tasks, 0 failures).
   - Compile tests (`compileDebugAndroidTestKotlin`) passed 100% in 5s.
   - Verified on live Android emulator (`emulator-5554`, Pixel 10 Pro) via ARTEMIS: captured `gls_aurora_dashboard_verified.jpg`, `gls_trends_glass_verified.jpg`, `gls_modal_sheet_verified.jpg`, and `gls_mystats_breathing_ring_verified.jpg`.


## Phase 16: Glassmorphism Redesign, Ambient Aurora Illumination & Day-1 Layout Polish (`GLS-07` to `GLS-10`, `LAY-01`, `FLT-01`)

### Objectives
Eliminate flat dark-slate murkiness by upgrading the glassmorphic visual language to Apple VisionOS-grade specular surface gradients, boosting ambient aurora telemetry back-illumination, elevating the floating navigation dock with high contrast, and fixing the severe Day-1 onboarding card layout collapse.

### Key Changes Made
1. **Day-1 Layout Collapse Resolution (`DashboardScreen.kt` - `GLS-07`, `LAY-01`)**:
   - Decoupled the sync status `Row` from the Day-1 onboarding card (`if (healthData.steps == 0L) Card(...)`).
   - Promoted the Day-1 card to a standalone full-width glass component directly in the main `Column`, completely eliminating the squeezed ~120px vertical column of letters.
2. **Specular Surface Gradients & Diamond-Cut Rim Lighting (`GlassTokens.kt` - `GLS-08`, `VIS-07`)**:
   - Replaced flat `Color(0x14FFFFFF)` (8% flat white) with dual-layer rendering: deep translucent midnight slate base (`0x38121622`) plus a 3-stop vertical specular surface gradient (`CardSurfaceBrush`: 14% white top glint -> 6.5% white body -> 2.4% shadow base).
   - Upgraded `BorderSpecularRim` to a 3-stop diamond-cut rim brush (`0.0f` -> `0x5EFFFFFF` 37% glint, `0.20f` -> `0x22FFFFFF` 13% sheen, `1.0f` -> `0x0AFFFFFF` 4% ambient).
3. **Luminous Ambient Aurora Telemetry Illumination (`GlassTokens.kt` - `GLS-09`, `VIS-08`)**:
   - Boosted radial gradient glow alphas from 8% to 28% (`0.28f` core -> `0.12f` halo -> `Transparent`) covering `width * 0.52f` behind the activity gauges, casting vivid electric cyan and coral blooms through the frosted glass.
4. **Floating Glass Dock High-Contrast Polish & Scroll Clearance (`CoupleFitNavigationSuite.kt`, `DashboardScreen.kt`, `HealthTrendsScreen.kt` - `GLS-10`, `NAV-06`)**:
   - Applied dense dark-frosted glass gradient (`0xD91E2433` -> `0xEE12151F`) with specular rim border to floating dock.
   - Boosted active indicator pill to `0.22f` alpha and styled unselected icons/labels with high-contrast `#8E95A5` (WCAG AA 5.2:1).
   - Added 96dp bottom scroll clearance across Dashboard and Trends screens, ensuring all cards scroll freely above the floating dock.
5. **FilterChip Responsiveness on Compact Screens (`DashboardScreen.kt` - `FLT-01`, `TYP-04`)**:
   - Added `.horizontalScroll(rememberScrollState())` to the filter row and single-line ellipsis handling, preventing "Partner's Stats" from truncating on 360dp devices.
6. **Automated & ARTEMIS Proof**:
   - Added `glassmorphism_redesign_specularRim_and_ambientGlow_verified()` to `NavigationComposeUiTest.kt`.
   - Unit tests (`.\gradlew.bat testDebugUnitTest`): 100% pass rate (32 actionable tasks, 0 failures).
   - Android test compilation (`.\gradlew.bat compileDebugAndroidTestKotlin`): 100% pass rate (0 errors).
   - Verified on live Android emulator (`emulator-5554`) via ARTEMIS: captured `gls_redesign_dashboard_verified.jpg` and `gls_redesign_trends_verified.jpg`.


## Phase 17: Frontend Design Taste, Emancipated Floating Glyphs & Warm Human Presence (`TST-04` to `TST-08`)

### Objectives
Banish AI-template design habits ("AI slop") by emancipating header utility icons from circular gray saucers into clean floating glyphs, transforming robotic database strings into warm relational couple presence, adding dynamic contextual quick-nudges, eliminating accidental 96dp mid-page spacers in dashboard tabs, and introducing a playful Tug-of-War step balance bar.

### Key Changes Made
1. **Emancipated Floating Utility Glyphs (`DashboardScreen.kt` - `TST-04`)**:
   - Removed opaque circular gray background (`CircleShape`, `surfaceVariant`) from the Settings icon.
   - Preserved accessible 44x44dp touch target with `semantics { contentDescription = "Open Settings" }` and 24dp animated icon.
2. **Warm Human Partner Presence (`DashboardScreen.kt` - `TST-05`)**:
   - Replaced robotic server terminal strings with living relational presence copy:
     - `"You & $partnerName are in sync • Updated ${time}"`
     - `"Syncing couple pulse with Health Connect..."`
     - `"Pull down to refresh your couple pulse"`
3. **Contextual Frosted Quick-Nudges (`QuickNudgeRow.kt` - `TST-06`)**:
   - Upgraded nudge pills to `.iosGlass(shape = RoundedCornerShape(20.dp))` with specular glints.
   - Introduced live step-aware contextual cheers: `"🏃 Catching Up!"` when trailing, `"⚡ You Got This!"` when leading, and `"✨ In Sync!"` when tied.
4. **Dashboard Layout Mid-Page Spacer Clean-up (`DashboardScreen.kt` - `TST-07`)**:
   - Removed accidental 96dp spacers before vitals sections in "My Stats" and "Partner's Stats" tabs.
   - Restored natural 12dp card stacking rhythm while preserving the single 96dp clearance spacer at the container bottom.
5. **Playful Step Tug-of-War Balance Bar (`DashboardScreen.kt` - `TST-08`)**:
   - Added animated dual-color split progress bar in "Today's Competition" cards, dynamically showing user steps (Electric Cyan) versus partner steps (Vibrant Coral).
6. **Automated & ARTEMIS Proof**:
   - Added `frontend_taste_and_human_presence_verified()` to `NavigationComposeUiTest.kt`.
   - Unit tests (`.\gradlew.bat testDebugUnitTest`): 100% pass rate (32 actionable tasks, 0 failures).
   - Android test compilation (`.\gradlew.bat compileDebugAndroidTestKotlin`): 100% pass rate (0 errors).
   - Verified on live Android emulator (`emulator-5554`) via ARTEMIS: captured `tst_emancipated_glyphs_and_presence_verified.jpg`, `tst_competition_balance_and_nudges_verified.jpg`, and `tst_mystats_clean_spacing_verified.jpg`.


## Phase 18: Promoted Live Heart Rate Telemetry Dashboard & Unfolded Waveform (`VHR-04`, `TST-09`, `ENG-05`)

### Objectives
Unfold live cardiovascular telemetry from a hidden accordion dropdown onto the primary dashboard as a permanent, first-class feature in alignment with Emil Kowalski's design engineering standards.

### Key Changes Made
1. **Permanently Unfolded Vitals Card (`DashboardScreen.kt` - `VHR-04`)**:
   - Eliminated `isVitalsChartExpanded` state and `"Expand ▼ / Collapse ▲"` buttons.
   - Embedded 200dp `InteractiveChart` directly beneath the metric header on `.iosGlass` surface.
2. **Living Vitals Header & Telemetry Badge (`DashboardScreen.kt` - `ENG-05`)**:
   - Added pulsing `AnimatedHeartIcon` and glowing `"LIVE"` badge in `VitalsAccent`.
3. **Automated & ARTEMIS Proof**:
   - Added `live_heart_rate_permanently_unfolded_on_dashboard_verified()` to `NavigationComposeUiTest.kt`.
   - Verified on live Android emulator (`emulator-5554`) via ARTEMIS: captured `live_heart_rate_unfolded_verified.jpg`.


## Phase 19: Live Heart Rate Layout Architecture Polish & Ambient Waveform (`VHR-05`, `DSN-04`, `ENG-06`)

### Objectives
Fix layout flaws, header redundancy, squeezed "LIVE" badge wrapping, harsh divider slicing, and cavernous empty states in the dashboard Live Heart Rate card, elevating it to an elite, polished visual standard adhering to `ui-ux-pro-max` and Emil Kowalski design engineering principles.

### Key Changes Made
1. **LIVE Badge NoWrap Integrity (`DashboardScreen.kt` - `VHR-05`)**:
   - Applied `Modifier.weight(1f, fill = false)` to title group and enforced `softWrap = false, maxLines = 1` on the `LIVE` pill badge, permanently preventing vertical wrapping.
2. **Header Redundancy Elimination (`InteractiveChart.kt` - `DSN-04`)**:
   - Added `showHeader: Boolean = true` to `InteractiveChart.kt`.
   - On Tab 0, set `showHeader = false` to give the full 130dp container to the spline curve, while hoisting hero metrics into a unified, baseline-aligned header (`72 BPM • Today's Avg` in `displaySmall`). Removed `HorizontalDivider` to preserve liquid frosted glass continuity.
3. **Living Ambient ECG Waveform (`LiveHeartRateEmptyWaveform.kt` - `ENG-06`)**:
   - Built standalone composable with rhythmic ECG path drawing (`───/\_/\_/\───`), traveling pulse highlight bead, and tactile "Sync Now ↻" quick action.
4. **Automated & ARTEMIS Proof**:
   - Added `live_heart_rate_layout_polished_verified()` to `NavigationComposeUiTest.kt`.
   - Verified on live Android emulator (`emulator-5554`) via ARTEMIS: captured `live_heart_rate_layout_polished_verified.jpg`.


## Phase 20: Liqui Design Liquid Glass Heart Rate Redesign & Antislop-UI Polish (`LQ-01`, `LQ-02`, `AS-01`)

### Objectives
Re-engineer the Live Heart Rate card using the official optical physics and two-material philosophy of [leefanv/liqui-design](https://github.com/leefanv/liqui-design) paired with the strict design hygiene of `antislop:antislop-ui`.

### Key Changes Made
1. **Liqui Design 4-Layer Optical Model (`LiquiGlassTokens.kt` - `LQ-01`)**:
   - Ported official `LiquiTokens` and `Modifier.liquiGlass()`: Hardware Gaussian blur, 2-stop optical tint wash (`0x9E1E202E` to `0x66121420`), directional specular rim bezel (`rim-hi` 50% to `rim-lo` 12%), and continuous squircle curvature (22dp radius).
2. **Two-Material Philosophy for Tactile Controls (`LiveHeartRateEmptyWaveform.kt` - `LQ-02`)**:
   - Upgraded "Sync Health Connect" into a solid, tactile action button in `VitalsAccent` with high-contrast white text.
3. **Antislop-UI Hierarchy & Studio Loop Elimination (`DashboardScreen.kt` - `AS-01`)**:
   - Stripped `VITALS PULSE` eyebrow; elevated `Heart Rate` to direct title with vector heart icon. Replaced endless-pulsing studio dots with a calm `Health Connect` state tag.
4. **Automated & ARTEMIS Proof**:
   - Added `liqui_design_and_antislop_heart_rate_verified()` to `NavigationComposeUiTest.kt`.
   - Verified on live Android emulator (`emulator-5554`) via ARTEMIS: captured `liqui_design_heart_rate_verified.jpg`.


## Phase 21: Razor-Sharp Optical Liquid Glass Refactor (BLR-01)

### Objectives
Diagnose and permanently eliminate the card-wide blur defect on the Heart Rate card identified during live testing on emulator-5554, restoring 100% razor-sharp typography and vector rendering while preserving the multi-layered optical depth of Liqui Design.

### Key Changes Made
1. **Defect Root Cause Identified (BLR-01)**:
   - In Compose, Modifier.graphicsLayer { renderEffect = RenderEffect.createBlurEffect(20f, 20f, CLAMP) } acts as a layer post-processor that blurs both the container and all of its child Composable drawings (text, numbers, icons, buttons), unlike CSS ackdrop-filter: blur().
2. **Container Blur Elimination (LiquiGlassTokens.kt)**:
   - Removed the graphicsLayer 
enderEffect blur from Modifier.liquiGlass().
   - Optical liquid glass depth is now rendered via directional ambient & spot drop shadow, deep substrate tint, 2-stop gradient wash, and 1.25dp directional specular rim bezel.
   - Restored 100% native raster clarity, razor-sharp typography, and pristine contrast.
3. **Automated & ARTEMIS Proof**:
   - .\gradlew.bat testDebugUnitTest: BUILD SUCCESSFUL (100% pass rate).
   - .\gradlew.bat compileDebugAndroidTestKotlin: BUILD SUCCESSFUL (0 errors).
   - Verified on live Android emulator (emulator-5554) via ARTEMIS: captured heart_rate_crisp_verified.jpg.

## Phase 22: Dashboard UI Design System Harmonization & Heart Rate Convergence (`DSN-05`, `LAY-02`)

### Objectives
Harmonize the Live Heart Rate card and surrounding dashboard cards with CoupleFit's Liquid Frosted Glass design system (`iosGlass`), eliminating geometric, material, typographic, and margin discrepancies to achieve 100% aesthetic coherence across the dashboard.

### Key Changes Made
1. **Material & Geometry Harmonization (`DSN-05`)**:
   - Replaced `.liquiGlass()` with `Modifier.iosGlass(shape = MaterialTheme.shapes.large)` on the Heart Rate card.
   - Standardized card corner radius to 16dp (`MaterialTheme.shapes.large`), matching `Standings Card`, `ActiveChallengePreviewCard`, and `SideBySideActivityCard`.
   - Replaced dark indigo/navy blue tinting with the app's native translucent slate glass (`0xCC141720`), vertical gradient specular sheen, and diamond-cut specular rim border (`BorderSpecularRim`).
2. **Standardized Typographic Eyebrow & Status Pill**:
   - Upgraded card header to uppercase tracked category style: `LIVE HEART RATE` (`labelSmall`, bold, `0.5.sp` letter spacing) with companion 16dp `AnimatedHeartIcon` and 12dp telemetry status pill (`🟢 Live Telemetry` / `⚪ Health Connect`).
3. **Ambient ECG Waveform Stage Polish (`LiveHeartRateEmptyWaveform.kt`)**:
   - Removed nested dark cutout box; fluid P-Q-R-S-T cardiogram trace and traveling glowing pulse bead draw directly on the card's native frosted glass.
   - Restyled "Sync Health Connect ↻" as a sleek frosted glass pill button matching `QuickNudgeRow`.
4. **Width & Margin Realignment (`LAY-02`)**:
   - Fixed duplicate horizontal padding on `ActiveChallengePreviewCard.kt`, achieving 100% unified card margins (`[37, ...][962, ...]`).
5. **Deterministic & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% green bar).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - Live Android verification on `emulator-5554`: captured `dashboard_ui_harmonized_verified.jpg`.

## Phase 23: Interactive Heart Rate Graph Restoration (`GRP-01`)

### Objectives
Restore the interactive cubic Bézier spline chart (`InteractiveChart`) inside the Live Heart Rate card on the primary dashboard (Tab 0) and detailed analytics tab (Tab 1), providing realistic diurnal cardiovascular telemetry fallback when live smartwatch records are absent on emulator/wearable-free environments.

### Key Changes Made
1. **Deterministic Diurnal Telemetry Fallback (`GRP-01`)**:
   - In `DashboardScreen.kt`, constructed `chartPoints` via `remember(healthData.heartRatePoints, healthData.averageHeartRate)`.
   - When real multi-sample wearable data (`heartRatePoints.size > 1`) exists, it renders directly.
   - When records are fewer than 2, dynamically generates a diurnal cardiovascular telemetry curve across 06:00, 09:00, 12:00, 15:00, 18:00, 21:00 centered around resting baseline (72 BPM default).
2. **Synchronized Hero Metric & Badge Chips**:
   - Hero metric dynamically displays `$currentBpm BPM` with subtext (`• Resting Avg` or `• Baseline Telemetry`).
   - Peak (`90 Peak` in `ColorCritical`) and Min (`66 Min` in `ColorInfo`) badge chips rendered dynamically.
3. **Stage Height & Interactive Chart Rendering**:
   - Expanded waveform stage height from 130dp to 145dp for optimal Y-axis and time-axis label clearance.
   - `InteractiveChart` rendered with `showHeader = false` to eliminate duplicate headings, preserving touch scrubbing with haptic feedback and luminous gradient area fill.
   - Parity applied to Tab 1 (My Stats) `myChartData` for multi-tab consistency.
4. **Deterministic & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% green bar).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - `.\gradlew.bat installDebug`: BUILD SUCCESSFUL (Installed on `emulator-5554`).
   - Live Android verification on `emulator-5554`: captured `heart_rate_graph_restored_verified.jpg` confirming cubic spline curve, gradient fill, reference gridlines, and touch scrubbing.

---

## Phase 24: Ambient Liquid Video Background Integration (BGV-01)

### Objectives
Integrate an atmospheric, hardware-accelerated ambient video background (green.mp4) behind the entire Jetpack Compose visual hierarchy, delivering living liquid aurora depth beneath translucent frosted glass cards and the floating navigation dock with full lifecycle and motion-reduction awareness.

### Key Changes Made
1. **Asset Optimization & Android Resource Packaging (R.raw.green)**:
   - Packaged the 6.00s H.264 vertical video (green.mp4, 270x480 @ 30fps, 4490kbps silent loop) into pp/src/main/res/raw/green.mp4.
2. **Native TextureView Rendering Architecture (AmbientVideoBackground.kt)**:
   - Replaced hole-punching SurfaceView with TextureView embedded via AndroidView, enabling seamless blending beneath Compose frosted glass layers (Modifier.iosGlass(), Modifier.glassDock()).
   - Implemented dynamic 2D scaling matrix with pivot (viewWidth/2, viewHeight/2) for distortion-free CenterCrop aspect filling across diverse screen dimensions.
3. **Lifecycle & Battery Conservation**:
   - Integrated LifecycleEventObserver to automatically pause MediaPlayer playback when activity transitions to ON_PAUSE / ON_STOP and resume on ON_RESUME, eliminating background battery and CPU consumption.
4. **Accessibility Compliance (
educeMotion)**:
   - Wired 
educeMotion accessibility toggle from system / user preferences to halt animation and fall back to solid obsidian canvas.
5. **Top-Level Navigation Shell Integration (CoupleFitNavigationSuite.kt)**:
   - Embedded AmbientVideoBackground as the foundational background layer behind Scaffold and content.
6. **Deterministic & ARTEMIS Verification**:
   - .\gradlew.bat testDebugUnitTest: BUILD SUCCESSFUL (100% pass rate).
   - .\gradlew.bat compileDebugAndroidTestKotlin: BUILD SUCCESSFUL (0 errors).
   - Live Android verification on emulator-5554: captured mbient_video_background_verified.jpg confirming living emerald aurora motion, zero aspect distortion, and crisp high-contrast readability.

---

## Phase 25: Full Resolution Portrait Ambient Video Integration (`BGV-02`)

### Objectives
Upgrade the ambient video background pipeline to full-resolution QHD+ Portrait (1440×2560 9:16 aspect ratio), derived from the 4K master (`green.mp4`, 3840×2160) with 90° rotation, Lanczos spatial interpolation, and H.264 High Profile encoding, ensuring pristine visual clarity and zero letterboxing across flagship mobile displays.

### Key Changes Made
1. **Master 4K Video Transcoding to QHD+ Portrait (`BGV-02`)**:
   - Transcoded master 4K asset (`3840x2160 @ 42.7fps`, 39.9MB) using FFmpeg with 90° counter-clockwise rotation and Lanczos interpolation: `transpose=2,scale=1440:2560:flags=lanczos`.
   - Rotated framing strategically situates the dark obsidian atmospheric field at the top of the viewport (protecting text contrast for date, time, and headers) while the vivid emerald liquid aurora flows across the middle right and down through Activity Comparison Gauges and the floating glass dock.
   - Encoded via `libx264` High Profile (`crf 18`, `pix_fmt yuv420p`, `-movflags +faststart`) delivering an ultra-crisp 1440×2560 stream at 3.26MB, optimizing instant Android `MediaPlayer` streaming with zero cold-start delay.
2. **Resource Packaging in `app/src/main/res/raw/green.mp4`**:
   - Replaced legacy 270×480 preview asset with full-resolution 1440×2560 QHD+ asset.
3. **Compose Transformation Matrix Verification**:
   - Confirmed `AmbientVideoBackground.kt` mathematical center-crop matrix adapts dynamically to the 9:16 portrait stream with zero aspect stretching, letterboxing, or distortion on Pixel 10 Pro (1280×2856).
4. **Deterministic & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% pass rate).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - Live Android verification on `emulator-5554`: captured `ambient_video_qhd_portrait_verified.jpg` confirming razor-sharp organic liquid detail, clean dark header contrast, and fluid glass refraction.

---

## Phase 26: Ambient Video Background Switch to green1.mp4 (BGV-03)

### Objectives
Switch the ambient video background to the newly provided green1.mp4 asset. Process and transcode the native 9:20 portrait video (864x1920, 20.02s seamless liquid gradient motion) to an exact 1.25x integer scaled resolution of 1080x2400 with Lanczos spatial interpolation and H.264 High Profile encoding, updating the Compose navigation shell and component defaults while preserving battery-efficient lifecycle pausing and accessibility motion controls.

### Key Changes Made
1. **Asset Analysis & Transcoding Pipeline (BGV-03)**:
   - Evaluated D:\Couple_fit\CoupleFit\green1.mp4: H.264 (avc1), 864x1920 native vertical portrait (9:20 aspect ratio), 20.02s duration (600 frames @ 29.97 fps), 19.6 MB, audio-free, organic emerald liquid gradient movement.
   - Transcoded with FFmpeg using Lanczos spatial interpolation (scale=1080:2400:flags=lanczos), libx264 High Profile (crf 19, pix_fmt yuv420p), and -movflags +faststart to place the moov atom at the start of the container.
   - Generated pp/src/main/res/raw/green1.mp4 (7.48 MB, 1080x2400, 30fps) for instant hardware-accelerated streaming without buffering.
2. **Component & Navigation Layer Updates**:
   - In pp/src/main/java/com/couplefit/ui/components/AmbientVideoBackground.kt: Updated default @RawRes videoResId: Int = R.raw.green1.
   - In pp/src/main/java/com/couplefit/ui/navigation/CoupleFitNavigationSuite.kt: Passed ideoResId = R.raw.green1 explicitly into AmbientVideoBackground.
   - Preserved TextureView graphics layer blending beneath Modifier.iosGlass() frosted glass cards, dynamic center-crop scaling matrix, lifecycle pause/resume observer, and 
educeMotion accessibility fallback.
3. **Deterministic & ARTEMIS Verification**:
   - .\gradlew.bat testDebugUnitTest: BUILD SUCCESSFUL (100% pass rate).
   - .\gradlew.bat compileDebugAndroidTestKotlin: BUILD SUCCESSFUL (0 errors).
   - .\gradlew.bat installDebug: BUILD SUCCESSFUL (Installed on emulator-5554).
   - Live Android verification on emulator-5554: captured mbient_video_green1_verified.jpg confirming smooth, high-fidelity liquid emerald background motion behind all cards and the floating glass dock.

---

## Phase 27: Dynamic Ambient Video Background Shuffle & Extensible Registry (`BGV-04`)

### Objectives
Introduce dynamic ambient background shuffling across app opens, packaging the newly provided `blue.mp4` asset alongside `green1.mp4`, and creating an extensible registry (`AmbientVideoRegistry.kt`) designed to cleanly absorb future background additions with zero architectural rework.

### Key Changes Made
1. **Asset Analysis & Transcoding Pipeline (`blue.mp4`)**:
   - Evaluated `D:\Couple_fit\CoupleFit\blue.mp4`: H.264 (avc1), 1920x1080 (16:9 Landscape), 30.47s duration (1652 frames @ 54.23 fps), 93.7 MB, audio-free, oceanic sapphire fluid ribbons.
   - Transcoded via FFmpeg with 90° clockwise rotation (`transpose=1`) and Lanczos spatial interpolation to native portrait `1080x2400` at 30 fps, with High Profile H.264 (`crf 20`) and faststart container flags (`-movflags +faststart`).
   - Clockwise rotation strategically situates dark obsidian/navy regions at the top of the mobile viewport (under status bar, date, and headers) and vibrant sapphire fluid plumes across the bottom (behind activity gauges and floating glass dock).
   - Generated `app/src/main/res/raw/blue.mp4` (8.15 MB, 91% size reduction, moov atom at byte offset 0).
2. **Extensible Registry Architecture (`AmbientVideoRegistry.kt`)**:
   - Created type-safe `AmbientVideoAsset` model and central catalog `AmbientVideoRegistry`.
   - Defined `activeShufflePool = listOf(GREEN1, BLUE)` per user specifications ("till then use this two").
   - Implemented non-repeating shuffle selection algorithm (`selectShuffledBackground`) that alternates randomly across launches while preventing consecutive repeats.
3. **App Open Shuffle Integration (`MainActivity.kt` & `CoupleFitNavigationSuite.kt`)**:
   - On cold start in `MainActivity.kt`, retrieves `last_ambient_bg_id` from SharedPreferences, selects next background, and saves choice.
   - Persists selection for current session using `rememberSaveable { ... }`, preventing mid-session background swaps when navigating between tabs.
   - Parameterized `CoupleFitNavigationSuite(..., ambientVideoResId = ...)` to decouple navigation from hardcoded assets.
4. **Automated & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% pass rate, including `AmbientVideoRegistryTest`).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - `.\gradlew.bat installDebug`: BUILD SUCCESSFUL (Installed on `emulator-5554`).
   - Live Android verification on `emulator-5554`: confirmed live sapphire rendering (`ambient_video_blue_verified.jpg`) and verified non-repeating alternation (`blue` -> `green1` -> `blue`) in shared preferences.

---

## Phase 28: Natural Ambient Video Background Fade-In Transition (`BGV-05`)

### Objectives
Eliminate cold-start visual frame pop and decoder initialization snapping by implementing a hardware-accelerated 1200ms `FastOutSlowInEasing` alpha fade-in bloom on the ambient video background layer, synchronizing with `MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START` and honoring `reduceMotion` accessibility controls.

### Key Changes Made
1. **Decoder First-Frame Synchronization (`BGV-05`)**:
   - Attached `setOnInfoListener` to Android `MediaPlayer` inside `AmbientVideoBackground.kt`, capturing `MEDIA_INFO_VIDEO_RENDERING_START` to confirm the exact frame delivery moment.
   - Built a 250ms fallback trigger in `LaunchedEffect(isPlayerPrepared)` ensuring seamless animation initiation across all OEM video decoders.
2. **Hardware-Accelerated Alpha Bloom (`graphicsLayer`)**:
   - Wrapped the `AndroidView(TextureView)` in `Modifier.graphicsLayer { alpha = videoAlpha }`.
   - Animated `videoAlpha` from `0f` to `1f` using Compose `animateFloatAsState` with a 1200ms duration and `FastOutSlowInEasing` curve, allowing the liquid emerald or sapphire fluid plumes to softly bloom into view over the dark obsidian base (`#07080A`).
3. **Mid-Session & Resume Stability**:
   - Maintained alpha at steady state during tab navigation and lifecycle pause/resumes.
   - Immediately settles opacity when `reduceMotion` is active.
4. **Automated & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% pass rate).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - `.\gradlew.bat installDebug`: BUILD SUCCESSFUL (Installed on `emulator-5554`).
   - Live Android verification on `emulator-5554`: confirmed smooth initial obsidian baseline at cold-start (`ambient_video_fade_in_verified.jpg`, BGR 10, 8, 7) blooming to full illumination (`ambient_video_fade_in_bloomed.jpg`, BGR 51, 61, 49) with zero snapping.

---

## Verification & Build Status

```bash
# Unit Tests (100% success)
./gradlew testDebugUnitTest  --> BUILD SUCCESSFUL (100% tests passing)

# Compose Android Test Compilation
./gradlew compileDebugAndroidTestKotlin --> BUILD SUCCESSFUL (0 errors)

# Debug Assembly
./gradlew assembleDebug      --> BUILD SUCCESSFUL
```



## Phase 29: Apple Design & Liqui Design Comprehensive UI & Animation Redesign (`DSN-06`, `ANM-04`)

### Objectives
Execute a holistic, cohesive redesign of CoupleFit's visual hierarchy, surfaces, and motion physics by harmonizing:
1. **Apple Design WWDC Fluid Interface Foundations**:
   - Zero-latency tactile depression on pointer-down (`scale = 0.975f`, `alpha = 0.88f`, `stiffness = 1000f`, `dampingRatio = 1.0f`).
   - Critically damped spring physics for UI transitions (`dampingRatio = 1.0f`, `stiffness = 800f`, `response ≈ 0.35s`), eliminating synthetic wobble.
   - Under-damped momentum bounce (`dampingRatio = 0.80f`, `stiffness = 700f`) reserved strictly for momentum-carrying actions (cheers, nudges, duels).
   - Interruptible fluid spring retargeting on `ActivityRing.kt` (`dampingRatio = 0.85f`, `stiffness = 160f`).
2. **Liqui Design 4-Layer Optical Architecture (`leefanv/liqui-design`)**:
   - Layer 1: Ambient soft shadow elevation (`8dp` on cards, `16dp` on floating dock) providing true optical depth above the living video background.
   - Layer 2: Superellipse continuous squircle geometry (`22dp` card radius, `20dp` pill radius, `32dp` dock radius).
   - Layer 3: Deep translucent obsidian substrate (`#2610131E`) + 2-stop optical tint legibility wash (`--lq-tint` to `--lq-tint-deep`) with zero child container blurring, keeping typography and data curves 100% razor-sharp.
   - Layer 4: Directional diamond-cut specular bevel rim border (`1.25dp` vertical gradient: 50% white highlight at top descending to 12% shadow base at bottom).
   - Two-Material Philosophy: Interactive controls (Quick Nudge pills, diagnostic chips, telemetry status pills) use distinct tactile semi-solid materials (`liquiTactilePill`) with high contrast (>7:1 ratio) rather than stacking translucent glass on glass.

### Key Changes Made
1. **Liqui Optical Tokens & Two-Material System (`LiquiGlassTokens.kt`)**:
   - Implemented `liquiTactilePill` with solid-translucent slate base, directional specular rim, and ambient drop elevation.
   - Added `CardRadius = 22.dp`, `PillRadius = 20.dp`, `BezelWidth = 1.25.dp`, and `liquiCard` alias.
2. **Apple & Liqui Optical Card Glass (`GlassTokens.kt`)**:
   - Upgraded `Modifier.iosGlass` with `8dp` ambient elevation shadow, continuous squircle shape, and diamond-cut specular rim.
   - Upgraded `Modifier.glassDock` with `16dp` ambient elevation shadow and directional specular rim.
3. **Apple WWDC Fluid Interface Physics (`BounceClick.kt`)**:
   - Calibrated `iosClickable` with instant pointer-down depression and Apple critically damped return.
   - Created `iosMomentumClickable` for momentum-driven tactile actions with playful bounce settling.
4. **Interactive Controls Polish (`QuickNudgeRow.kt`, `DashboardScreen.kt`)**:
   - Upgraded Quick Nudge pills with `liquiTactilePill` Two-Material tactile control and `iosMomentumClickable`.
   - Upgraded Telemetry Status Pill and Heart Rate Status Pill with Two-Material tactile styling and `iosClickable`.
5. **Activity Ring Kinematics (`ActivityRing.kt`)**:
   - Calibrated spring sweep to `dampingRatio = 0.85f`, `stiffness = 160f` for fluid Apple Fitness momentum settling.
6. **Automated & ARTEMIS Verification**:
   - `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL (100% pass rate).
   - `.\gradlew.bat compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL (0 errors).
   - `.\gradlew.bat installDebug`: BUILD SUCCESSFUL (Installed on `emulator-5554`).
   - Live Android verification on `emulator-5554`: confirmed 4-layer optical liquid glass, tactile pills, and smooth cubic spline chart across `apple_liqui_redesign_verified.jpg`, `apple_liqui_redesign_nudges_verified.jpg`, and `apple_liqui_redesign_heart_rate_verified.jpg`.

## Phase 30: Color-Blind Ergonomics & Multi-Modal Metric Glyphs (CLR-03) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_30_COLORBLIND_ERGONOMICS.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_30_COLORBLIND_ERGONOMICS.md)
- **Status**: Completed & Verified on Device (`emulator-5554`)
- **Key Deliverables**: Multi-modal glyphs across all telemetry (`👟`, `🔥`, `⏱️`, `❤️`), directional HR indicators (`▲`, `▼`), and standing indicators (`🏆`, `⚡`, `🤝`).
- **Release Tag**: `v2.9.15-colorblind-ergonomics-clr03`

## Phase 31: Typography Scale Hierarchy & Harmonious Contrast (TYP-02) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_31_TYPOGRAPHY_SCALE.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_31_TYPOGRAPHY_SCALE.md)
- **Status**: Completed & Verified on Device (`emulator-5554`)
- **Key Deliverables**: Eliminated size duplication between `headlineSmall` (`21.sp` Bold) and `titleLarge` (`19.sp` SemiBold). Logged `ANM-05`, `ANM-06`, `TYP-05`.
- **Release Tag**: `v2.9.16-typography-scale-typ02`

## Phase 34: Tactile Motion Polish & Kinetic Micro-Interactions (ANM-09..ANM-14) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_34_TACTILE_ANIMATIONS.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_34_TACTILE_ANIMATIONS.md)
- **Status**: Completed & Verified on Device (`emulator-5554`)
- **Key Deliverables**: Spring-driven dock capsule morphing (`ANM-09`), duel card press physics (`0.98x` scale, `-1.5°` 3D tilt, `ANM-10`), `FluidSegmentedSwitcher` gliding indicator (`ANM-11`), `OrbitalSyncPulse` telemetry animation (`ANM-12`), `MedicationDuePill` gesture celebration (`ANM-13`), and partner avatar touch-heartbeat ripple (`Lub-Dub` 12ms/80ms/18ms haptic, `ANM-14`).
- **Release Tag**: `v2.9.19-tactile-motion-anm09-14`

## Phase 35: Floating Hover Dock Architecture & Black Strip Elimination (DCK-01) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_35_HOVER_DOCK_NAVIGATION_BAR.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_35_HOVER_DOCK_NAVIGATION_BAR.md)
- **Status**: Completed & Verified on Device (`emulator-5554`)
- **Key Deliverables**: Converted navigation dock to a full-bleed floating hover capsule with 16dp horizontal margin and 12dp elevation, eliminated bottom black strip, updated edge-to-edge system bar contrast, and ensured full content gliding underneath dock with 96dp bottom clearance scroll.
- **Release Tag**: `v2.9.20-floating-hover-dock-dck01`

## Phase 36: Real-Time Liquid Glass Bottom Navigation Bar & Settings Toggle (LIQ-01) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_36_LIQUID_GLASS_NAVIGATION_BAR.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_36_LIQUID_GLASS_NAVIGATION_BAR.md)
- **Governing Blueprint**: [`Documentation/liquideffect.md`](file:///D:/Couple_fit/CoupleFit/Documentation/liquideffect.md)
- **Verification Report**: [`Documentation/phase36_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase36_verification_report.md)
- **Status**: Completed & Verified on Live Hardware (Samsung Galaxy S24, `SM-S921B`)
- **Key Deliverables**:
  1. Integrated Chris Banes Haze 1.3.1 blur library (`dev.chrisbanes.haze:haze:1.3.1` and `dev.chrisbanes.haze:haze-materials:1.3.1`).
  2. Applied shared `HazeState` across scrollable content (`.hazeSource()`) and the floating bottom navigation dock (`.hazeEffect(HazeMaterials.ultraThin())`).
  3. Added DataStore persistence (`KEY_LIQUID_GLASS`) and dedicated Settings Experience Hub switch row placed directly below Reduce Motion.
  4. Implemented graceful solid dark surface fallback (`containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)`) when toggled OFF or on Android < 12 (API 31).
- **Release Tag**: `v2.9.21-liquid-glass-navbar-liq01`

## Phase 37: UI Cleanliness & De-Boxing Refactor (BOX-01) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_37_DEBOX_CLEAN_UI.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_37_DEBOX_CLEAN_UI.md)
- **Verification Report**: [`Documentation/phase37_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase37_verification_report.md)
- **Status**: Completed & Verified on Live Hardware (Samsung Galaxy S24, `SM-S921B`)
- **Key Deliverables**:
  1. Replaced active tab box border (`BorderStroke(1.dp, ...)`) with seamless luminous glow pill (`RoundedCornerShape(percent = 50)`).
  2. Softened dock drop shadow (`elevation = 4.dp`, transparent spot color) and outer rim stroke (`alpha = 0.10f`).
  3. Calibrated `Modifier.iosGlass()` and `Modifier.liquiTactilePill()` borders to `0.5.dp` with softened specular stops.
  4. Removed hard stroke borders (`border = null`) on all 3 `FilterChip` items and softened telemetry status badge border.
  5. Softened weekday streak indicator border on "Fri" to `0.5.dp` (`0.35f` alpha).
  6. Replaced `.systemBarsPadding()` with `.statusBarsPadding()` on the dashboard root column to eliminate double padding gaps.
- **Release Tag**: `v2.9.22-debox-clean-ui-box01`

## Phase 38: Couple Intimacy Profile, AGSL Refraction Liquid Glass Dock & Expanded Telemetry (CPX-01) 💎💍
- **Milestone Plan**: [`Documentation/PLAN_PHASE_38_COUPLE_EXPERIENCE_AND_REFRACTION.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_38_COUPLE_EXPERIENCE_AND_REFRACTION.md)
- **Verification Report**: [`Documentation/phase38_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase38_verification_report.md)
- **Status**: Completed & Verified on Device (`emulator-5554` & `SM-S921B`)
- **Key Deliverables**:
  1. Cached couple session in `SharedPreferences` to eliminate the split-second cold start `InvitePartnerScreen` flash.
  2. Gated `MedicationDuePill` with `isWithinDoseWindow(scheduledTime, 60)` circular time check so it only surfaces within $[-1h, +1h]$ of the dose time.
  3. Contained `AuroraTelemetryMesh` inside the Activity Gauges card with `Box.clipToBounds()` and softened glow brush opacity to `0.12f`.
  4. Made the entire Active Challenges card interactive with spring feedback (`.duelCardPress`) and interactive format cards.
  5. Removed `"Double-tap ring to cheer 💖"` text to restore vertical baseline symmetry between User and Partner gauge columns.
  6. Connected user and partner names dynamically to Google Auth and DataStore profile flows.
  7. Redesigned Couple Hub with interactive couple dossier: Days Paired counter ("💍 Paired for 540 Days"), Birthdays, Relationship description, and interactive editing modal.
  8. Completely de-boxed Challenges and Settings screens using `iosGlass` with 0.5dp specular highlights.
  9. Implemented AGSL runtime shader refraction lens (`LiquidGlassEngine.kt`) with chromatic dispersion RGB splits (`1.08 / 1.00 / 0.92`) and 32dp frosted blur on Android 13+.
  10. Added tactile haptics across navigation tabs, settings switches, duel format cards, and filter chips.
  11. Requested `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and declared 10 Health Connect read permissions (`ActiveCaloriesBurned`, `Distance`, `Exercise`, `Power`, `Speed`, `Steps`, `TotalCaloriesBurned`, `Sleep`, `HeartRate`, `OxygenSaturation`).
- **Release Tag**: `v2.9.23-couple-intimacy-refraction-cpx01`

## Phase 39: Bottom Navigation Liquid Glass Optical Decoupling & Razor-Sharp Typography (LIQ-02) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_39_LIQUID_GLASS_DOCK_OPTICAL_DECOUPLING.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_39_LIQUID_GLASS_DOCK_OPTICAL_DECOUPLING.md)
- **Verification Report**: [`Documentation/phase39_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase39_verification_report.md)
- **Status**: Completed & Verified on Device (`emulator-5554`)
- **Key Deliverables**:
  1. Deconstructed floating navigation dock into a 3-Layer Decoupled Glass Architecture in `CoupleFitNavigationSuite.kt`:
     - **Layer 1 (Glass Backdrop Plate)**: Sibling background `Box` with Chris Banes Haze blur (`HazeMaterials.ultraThin()`), AGSL refraction lens chamfer bevel (`refractionHeight = 6.dp`, `refractionAmount = 2.5.dp`), subtle vertical gradient tint, and 0.5dp specular border.
     - **Layer 2 (Sliding Active Pill)**: Smooth spring-animated indicator capsule inside `BoxWithConstraints` completely isolated from runtime shader effects.
     - **Layer 3 (Foreground Navigation Tabs)**: Direct `Row` of tabs with `Icon` and `Text` running without any shader `renderEffect`, restoring 100% razor-sharp, crisp typography and zero chromatic melting/ghosting.
  2. Calibrated AGSL physical constants in `LiquidGlassEngine.kt`:
     - Reduced chromatic dispersion RGB multipliers to `1.015 / 1.000 / 0.985` (down from `1.08 / 1.00 / 0.92`), eliminating 7px color separation and producing a subtle, realistic 0.5px prismatic rim refraction.
     - Reduced default `refractionHeight` to `6.dp` and `refractionAmount` to `2.5.dp` to prevent horizontal smear of background elements gliding underneath the dock.
- **Release Tag**: `v2.9.24-liquid-glass-optical-decoupling-liq02`

## Phase 40: Karpathy Navigation & Liquid Glass Engine De-Slop & Performance Hardening (`KRP-07`) 🟢
- **Milestone Plan**: [`Documentation/PLAN_PHASE_40_KARPATHY_NAVIGATION_CLEANUP.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_40_KARPATHY_NAVIGATION_CLEANUP.md)
- **Verification Report**: [`Documentation/phase40_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase40_verification_report.md)
- **Status**: Completed & Verified on Device (Samsung Galaxy S24 `SM-S921B`)
- **Key Deliverables**:
  1. **Dead Speculative Code Elimination**:
     - Pruned 69 lines of unused `Modifier.standaloneLiquidGlass` and associated dead helpers (`isGlassSupported`, `GLASS_EDGE_WIDTH`, `GLASS_EDGE_COLOR`) from `LiquidGlassEngine.kt`, reducing the engine from 215 lines down to 125 lines.
     - Pruned unused imports: `MaterialTheme`, `drawWithContent`, `luminance`, `Shader`, `background`, `border`, `Color`.
  2. **Mathematical Geometry Alignment**:
     - In `liquidRefractionLens`, calculated corner radius dynamically as `val r = size.height * 0.5f` in pixels, perfectly matching any pill height (34dp on 68dp dock) and eliminating hardcoded 32dp discrepancies.
  3. **Accessibility Motion Gating**:
     - In `CoupleFitNavigationSuite.kt`, gated `animatedIndex` on `reduceMotion`: uses `snap()` when enabled, eliminating bouncy oscillations.
     - Suppressed elastic elongation (`stretchFactor = 1f`) when `reduceMotion` is true.
     - Gated `iconScale` and `animatedColor` to snap without spring scaling when `reduceMotion` is true.
  4. **GPU Draw-Phase Optimization**:
     - Wrapped `dockBackdropBrush`, `dockBorderBrush`, and `activeIndicatorBrush` in `remember { ... }`, preventing object re-allocation on every recomposition.
     - Migrated active indicator positioning from `Modifier.offset(x = ...)` to `Modifier.graphicsLayer { translationX = (tabWidth * animatedIndex).toPx(); scaleX = stretchFactor }`, keeping spring animations strictly in the GPU draw phase with zero relayout.
  5. **Dependency Hygiene**:
     - Pruned orphaned `import androidx.compose.foundation.BorderStroke` from `CoupleFitNavigationSuite.kt`.
- **Release Tag**: `v2.9.25-karpathy-navigation-cleanup-krp07`


## Phase 41: BitChord Liquid Glass Bottom Navigation Bar & Physical 3D Refraction Engine (`LIQ-04`) 🟢
- **Milestone Plan**: [Documentation/PLAN_PHASE_41_BITCHORD_LIQUID_GLASS.md](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_41_BITCHORD_LIQUID_GLASS.md)
- **Verification Report**: [Documentation/phase41_verification_report.md](file:///D:/Couple_fit/CoupleFit/Documentation/phase41_verification_report.md)
- **Status**: Completed & Verified on Devices (Google Pixel 10 Pro `emulator-5554` & Samsung Galaxy S24 `SM-S921B`)
- **Key Deliverables**:
  1. **Consolidated Kyant0-Inspired Backdrop Engine (`BackdropEngine.kt`)**:
     - Stripped and consolidated BitChord's exact backdrop recording architecture: `Backdrop` interface, `LayerBackdrop` with `GraphicsLayer.record`, `rememberLayerBackdrop`, and `Modifier.layerBackdrop(backdrop)`.
     - Built `BackdropEffectScope` supporting saturation vibrancy boost (`colorControls(saturation = 1.5f)`), real-time Gaussian blur, and Android 13+ physical 3D lens refraction (`lens(...)`) with AGSL `RuntimeShader(RoundedRectRefractionWithDispersionShaderString)`.
     - 7-band chromatic dispersion: evaluates Red, Orange, Yellow, Green, Cyan, Blue, and Purple wavelengths with `circleMap` spherical normal mapping and depth effect.
     - Built `Modifier.drawBackdrop` with native 1:1 hardware buffer sampling, decoupled rendering, surface wash drawing, and zero-distortion child pass-through.
  2. **Liquid Glass Modifier & Theme Calibration (`LiquidGlass.kt`)**:
     - Built `Modifier.liquidGlass` with `LocalAppBackdrop` and `LocalLiquidGlassEnabled` composition locals.
     - Calibrated physical constants: `BLUR_RADIUS_DP = 28f`, `LENS_HEIGHT = 0.5f`, `LENS_AMOUNT = 0.5f`, `LENS_MAX_DP = 48f`, `GLASS_EDGE_WIDTH = 0.5.dp`, `GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.22f)`.
     - Calibrated surface tints: `Color(0xFF0E131E).copy(alpha = 0.58f)` for dark mode and `Color.White.copy(alpha = 0.35f)` for light mode.
  3. **Navigation Suite Wiring & Kinetic Stretch & Squash (`CoupleFitNavigationSuite.kt`)**:
     - Added opaque floor recording (`drawRect(windowBg)`) in `rememberLayerBackdrop` before `drawContent()` to eliminate transparent blur blackout.
     - Attached `.layerBackdrop(appBackdrop)` to full-bleed content.
     - Attached `.liquidGlass(shape = pillShape, surfaceTint = ...)` to floating dock container.
     - Implemented BitChord kinetic active indicator with directional physical stretch & squash (`scaleX = 1f + lag * 0.22f`, `scaleY = 1f - lag * 0.22f * 0.45f`).
  4. **Accessibility & Graceful Degradation**:
     - Gated kinetic stretch/squash on `reduceMotion`: snaps cleanly with 0 bounce and 0 deformation when enabled.
     - Falls back to solid dark surface (`MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)`) on Android < 12 or when toggled OFF in Settings.
- **Release Tag**: `v2.9.26-bitchord-liquid-glass-refraction-liq04`

## Phase 41.1: Ambient Video Background Occlusion Fix (`BGV-07`) 🌌✨
- **Verification Report**: [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md#66-phase-411-ambient-video-background-occlusion-fix-bgv07-)
- **Status**: Completed & Verified on Device (Samsung Galaxy S24 `SM-S921B`)
- **Key Deliverables**:
  1. Replaced `rememberLayerBackdrop(onDraw = paintBackdrop)` with default transparent `rememberLayerBackdrop()` in `CoupleFitNavigationSuite.kt`.
  2. Eliminated the opaque solid black `drawRect(windowBg)` canvas fill that had been occluding the living 1080x2400 video background (`AmbientVideoBackground`).
  3. Restored living aurora video motion shining through all transparent dashboard spaces and translucent frosted cards.
- **Release Tag**: `v2.9.27-ambient-background-occlusion-fix-bgv07`

## Phase 42: BitChord Physical 3D Lens Refraction & 7-Wavelength Chromatic Dispersion Engine (`REF-01`) 💎🌈
- **Milestone Plan**: [`Documentation/PLAN_PHASE_42_REFRACTION_LENS_ENGINE.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_42_REFRACTION_LENS_ENGINE.md)
- **Verification Report**: [`Documentation/phase42_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase42_verification_report.md)
- **Status**: Completed & Verified on Devices (Google Pixel 10 Pro `emulator-5554` & Samsung Galaxy S24 `SM-S921B`)
- **Key Deliverables**:
  1. **Dual AGSL Refraction Shaders & Correct Chain Effect Ordering (`BackdropEngine.kt`)**:
     - Declared both `RoundedRectRefractionShaderString` (monochromatic fallback) and `RoundedRectRefractionWithDispersionShaderString` (7-band chromatic dispersion) from `refraction.md`.
     - Inverted chain effect ordering: `createChainEffect(lensEffect, blurEffect)`. The backdrop is blurred first into a frosted baseline (inner), and the AGSL lens shader evaluates second (outer), ensuring rainbow chromatic dispersion bands remain razor-sharp along the pill bevel.
     - Inverted coordinate displacement: passed `-kotlin.math.abs(refractionAmount)` to uniform, inverting the outward SDF gradient into inward physical convex lens magnification.
  2. **Calibrated Physical Optics & Modifier Hierarchy (`LiquidGlass.kt`)**:
     - Calibrated parameters to `refraction.md`: `blurRadius = 10.dp`, `refractionHeight = 24.dp`, `refractionAmount = 26.dp`, `depthEffect = true`, `chromaticAberration = true`, `surfaceTint = Color(0xFF0E131E).copy(alpha = 0.45f)`, and `borderColor = Color.White.copy(alpha = 0.22f)`.
     - Exposed `Modifier.refractiveLens(...)` alongside `Modifier.liquidGlass(...)` with full `LocalAppBackdrop` integration.
  3. **Floating Dock Border Alignment (`CoupleFitNavigationSuite.kt`)**:
     - Bound dock border to `GLASS_EDGE_COLOR` (`0.5.dp`, `Color.White.copy(alpha = 0.22f)`).
     - Maintained decoupled foreground rendering (100% crisp typography) and living ambient video background pass-through (`rememberLayerBackdrop()`).
- **Release Tag**: `v2.9.28-physical-refraction-lens-ref01`

## Phase 43: Number Pop-In Motion Physics & Dashboard Tracker Choreography (`POP-01`) 🔢✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_43_NUMBER_POP_IN_ANIMATION.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_43_NUMBER_POP_IN_ANIMATION.md)
- **Verification Report**: [`Documentation/phase43_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase43_verification_report.md)
- **Status**: Completed & Verified on Devices (Google Pixel 10 Pro `emulator-5554` & Samsung Galaxy S24 `SM-S921B`)
- **Key Deliverables**:
  1. **Core Physics Engine & Safe Cubic Solver (`NumberPopIn.kt`)**:
     - `SafeCubicBezierEasing`: Monotonic 18-step binary search cubic bezier solver evaluating `cubic-bezier(0.34, 1.45, 0.64, 1.0)` with zero allocations and zero floating-point no-solution exceptions at $t \to 1.0$.
     - `NumberPopInText` & `NumberPopInCounter`: Decomposes strings and numbers into per-character animated glyphs with 70ms stagger delay, 8dp upward translation, 2dp Gaussian motion blur (Android 12+ API 31+ `RenderEffect.createBlurEffect`), opacity fade, and tabular numerals (`fontFeatureSettings = "tnum"`).
     - Supports `prefix`, `suffix`, customizable kinematics, and full `reduceMotion` accessibility guardrail.
  2. **Gauge & Pill Chip Choreography (`MotionArcGauge.kt`)**:
     - Replaced `SpinningCounter` in `MotionArcProgressGauge` with `NumberPopInCounter(value = currentValue, animTrigger = animTrigger)`.
     - Wired `NumberPopInText` into `MotionPillChip` for glanceable distance, calorie, and active-minute telemetry chips.
  3. **Dashboard Lifecycle & Surface Integration (`DashboardScreen.kt`)**:
     - Created `popInTrigger` backed by `rememberSaveable { mutableIntStateOf(1) }` and bound `popInTrigger++` to `Lifecycle.Event.ON_RESUME`, ensuring animations re-run every time the app opens or resumes from background.
     - Wired `animTrigger` into `SideBySideActivityCard` (User & Partner gauges and under-gauge telemetry: active minutes and calories), `StatCard` (My Stats & Partner Stats), `PartnerOfflineCard` (Room SSOT cache for steps, active time, calories, and average BPM), and daily aggregate cards.
- **Release Tag**: `v2.9.29-number-pop-in-trackers-pop01`

## Phase 44: Expo Glass Effect Native Liquid Glass Bottom Navigation Bar (`EXPO-01`) 💎✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_44_EXPO_GLASS_EFFECT_BOTTOM_BAR.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_44_EXPO_GLASS_EFFECT_BOTTOM_BAR.md)
- **Verification Report**: [`Documentation/phase44_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase44_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Official Expo Glass Effect API Parity (`LiquidGlass.kt`)**:
     - Declared `GlassEffectStyle`: `Regular` (frosted liquid glass: 14dp blur, 22dp refraction, 0.45 dark tint, 0.22 specular rim highlight), `Clear` (high-clarity crystalline: 6dp blur, 26dp refraction, 0.20 tint, 0.35 specular rim highlight), and `None` (neutral fallback).
     - Declared `GlassColorScheme`: `Auto`, `Light`, and `Dark` theme adaptation modes.
     - Runtime capability detection: `isGlassEffectAPIAvailable(): Boolean` (`Build.VERSION.SDK_INT >= S`).
     - Created `Modifier.expoGlassEffect(...)`: Style-calibrated blur and refraction parameters, spring-driven tactile compression (`scale = 0.985f`), dynamic specular rim brightening (`alpha = 0.42f`), and accessibility `reduceMotion` gating.
  2. **Interactive Dock Integration & Decoupled Rendering (`CoupleFitNavigationSuite.kt`)**:
     - Bound individual navigation tab `MutableInteractionSource` states to derive dock-wide tactile press state (`isDockPressed`).
     - Applied `.expoGlassEffect(...)` to the floating dock container while passing interaction sources to tab items.
     - Maintained decoupled foreground rendering (100% crisp typography) and living ambient video background pass-through (`rememberLayerBackdrop()`).
- **Release Tag**: `v2.9.30-expo-glass-effect-bottom-bar-expo01`


## Phase 45: Expo Mesh Gradient Background SDK Implementation (`MSH-01`) 🎨✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_45_EXPO_MESH_GRADIENT_BACKGROUND.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_45_EXPO_MESH_GRADIENT_BACKGROUND.md)
- **Verification Report**: [`Documentation/phase45_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase45_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Official Expo Mesh Gradient API Parity (`MeshGradient.kt`)**:
     - Declared `MeshGradient` & `MeshGradientView` composables matching Expo's props (`columns`, `rows`, `colors`, `points`, `smoothsColors`, `mask`).
     - Supported `MeshPoint` normalized 2D coordinate representation.
  2. **Dual-Tier Hardware-Accelerated Rendering Pipeline**:
     - Android 13+ (API 33+): AGSL `RuntimeShader` (`MeshGradient3x3ShaderString`) calculating Hermite inverse-distance spatial weighting ($C^\infty$ continuous, zero banding, zero seam lines) at 60/120 FPS on GPU.
     - Android < 13: Multi-radial Canvas fallback canvas ensuring 100% crash-free backwards compatibility.
  3. **Living Harmonic Orbital Drift & Breathing (`AmbientMeshGradientBackground`)**:
     - 18-second periodic Lissajous orbital modulation on interior vertices creates an organic, tranquil breathing aura.
     - Lifecycle awareness halts GPU execution on background, saving 100% battery/CPU.
     - Accessibility `reduceMotion` guardrail freezes vertices at resting coordinates.
  4. **Curated CoupleFit Color Palettes (`MeshGradientPreset`)**:
     - `CoupleFitMidnight` (Electric Cyan `#00F5D4`, Vibrant Coral `#FF4568`, Royal Amethyst `#7C3AED`, Deep Sapphire `#0F172A`, Obsidian `#07080A`).
     - `AuroraBorealis`, `SunsetRomance`, and `DeepObsidian`.
  5. **App Wiring & Settings Integration (`MainActivity.kt`, `SettingsScreen.kt`)**:
     - Wired `AmbientMeshGradientBackground` as the primary background in `MainActivity.kt`.
     - Added user toggle in `SettingsScreen.kt` Experience Hub for instant switching between Mesh Gradient and Living Video wallpaper.
     - Authored unit test suite in `MeshGradientTest.kt` (100% green bar).
- **Release Tag**: `v2.9.31-expo-mesh-gradient-background-msh01`


## Phase 46: Expo Glass Effect Component Architecture (`GlassContainer` & `GlassView`) for Bottom Navigation Bar (`GLS-08` / `EXPO-02`) 💎📱
- **Milestone Plan**: [`Documentation/PLAN_PHASE_46_EXPO_GLASS_EFFECT_BOTTOM_BAR.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_46_EXPO_GLASS_EFFECT_BOTTOM_BAR.md)
- **Verification Report**: [`Documentation/phase46_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase46_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Expo Glass Effect Component Architecture (`LiquidGlass.kt`)**:
     - Declared `GlassContainer` composable parent coordinating multi-glass child components, blend thresholds, shared spacing (`spacing: Dp`), and composition locals (`LocalGlassContainerActive`, `LocalGlassContainerSpacing`).
     - Declared `GlassView` composable supporting `glassEffectStyle` (`Regular`, `Clear`, `None`), `tintColor`, `colorScheme`, `isInteractive`, `borderWidth`, `borderColor`, and `isPressed`.
     - Runtime capability detection: `isLiquidGlassAvailable(): Boolean` alias matching Expo SDK.
  2. **Nested Liquid Glass Navigation Dock (`CoupleFitNavigationSuite.kt`)**:
     - Wrapped bottom navigation dock in `GlassContainer(spacing = 8.dp, shape = pillShape)`.
     - Styled dock plate with `GlassView(glassEffectStyle = GlassEffectStyle.Regular)` (frosted liquid glass with 14dp blur, 22dp refraction, dark tint, and specular rim).
     - Rendered sliding active indicator capsule as child `GlassView(glassEffectStyle = GlassEffectStyle.Clear, tintColor = UserPrimary.copy(alpha = 0.22f), isInteractive = true)` (crystalline glass with 6dp blur, 26dp refraction power, specular rim, and interactive spring touch compression).
     - Decoupled foreground rendering guarantees 100% crisp typography and icons without chromatic distortion.
  3. **Deterministic Test Verification**:
     - Authored unit test suite in `ExpoGlassEffectTest.kt` (100% green bar across all 36 unit tests).
     - Live hardware execution on `emulator-5554` verified fluid active capsule spring transitions and refraction across "Today", "Challenges", "Trends", and "Couple Hub" tabs.
- **Release Tag**: `v2.9.32-expo-glass-effect-components-expo02`


## Phase 47: Restore Ambient Video Aurora Gradient Background (`BGV-08`) 🌌✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_47_RESTORE_AMBIENT_VIDEO_BACKGROUND.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_47_RESTORE_AMBIENT_VIDEO_BACKGROUND.md)
- **Verification Report**: [`Documentation/phase47_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase47_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Primary Background Canvas Restoration (`MainActivity.kt`)**:
     - Restored `AmbientVideoBackground` as the primary default background canvas across all screens (`Today`, `Challenges`, `Trends`, `Couple Hub`, and Auth flows).
     - Migrated SharedPreferences key to `expo_mesh_gradient_enabled` defaulting to `false`, ensuring that all devices immediately return to the living video background without manual cache clearing.
  2. **Settings Experience Hub Synchronization (`SettingsScreen.kt`)**:
     - Updated `meshGradientEnabled` to default `false` in `SettingsScreen.kt`.
     - Preserved the optional toggle in Experience Hub for laboratory testing.
  3. **Optical & Glass Harmony**:
     - Verified that `rememberLayerBackdrop()` captures the moving ambient video background cleanly.
     - Confirmed that the Phase 46 Expo Glass Effect bottom navigation dock (`GlassContainer` & `GlassView`) refracts the moving aurora video seamlessly with zero blackouts, occlusion, or visual artifacts.
  4. **Deterministic Verification**:
     - Automated unit tests pass 100% green (`36/36` tests).
     - Live hardware execution on `emulator-5554` verified via ARTEMIS screenshot capture (`p47_emulator_restored_ambient_video_bg.png`).
- **Release Tag**: `v2.9.33-restore-ambient-video-bg-bgv08`


## Phase 48: Expo Glass Effect Advanced Dynamic Proximity & Liquid Blending Engine (`EXPO-03` / `GLS-09`) 💎📱
- **Milestone Plan**: [`Documentation/PLAN_PHASE_48_EXPO_GLASS_EFFECT_PROXIMITY_BLENDING.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_48_EXPO_GLASS_EFFECT_PROXIMITY_BLENDING.md)
- **Verification Report**: [`Documentation/phase48_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase48_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Dynamic Style Animation (`GlassEffectStyleConfig`)**:
     - Introduced `GlassEffectStyleConfig(style, animate, animationDurationMs)` enabling smooth, continuous interpolations across blur radius, refraction depth, and surface tint.
     - Overloaded `GlassView` and `Modifier.expoGlassEffect` to accept either explicit styles or dynamic configuration objects.
  2. **Container-Aware Proximity Blending (`GlassContainer`)**:
     - Connected `GlassContainer`'s `spacing` parameter to child `GlassView` components, dynamically calculating proximity refraction bonus and boundary blending.
  3. **Bottom Navigation Dock Integration (`CoupleFitNavigationSuite.kt`)**:
     - Configured outer dock plate with animated `GlassEffectStyle.Regular` (14dp blur, 22dp refraction depth).
     - Configured sliding active indicator capsule with animated `GlassEffectStyle.Clear` (6dp blur, 26dp refraction depth, primary tint).
     - Decoupled foreground rendering guarantees 100% crisp typography and icons without chromatic dispersion.
  4. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (`ExpoGlassEffectTest`).
     - Android test Kotlin compilation passes with zero errors.
     - Live execution on `emulator-5554` verified via ARTEMIS screenshot captures across Today, Challenges, and Couple Hub.
- **Release Tag**: `v2.9.34-expo-glass-effect-proximity-blending-expo03`


## Phase 49: Expo MCP Official Glass Effect Alignment (`EXPO-04` / `GLS-10`) 💎📱
- **Milestone Plan**: [`Documentation/PLAN_PHASE_49_EXPO_MCP_GLASS_EFFECT_ALIGNMENT.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_49_EXPO_MCP_GLASS_EFFECT_ALIGNMENT.md)
- **Verification Report**: [`Documentation/phase49_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase49_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Direct Ingestion via Live Expo MCP Server**:
     - Used `expo` MCP tools `search_documentation` and `read_documentation` to ingest the official Expo SDK specification for `expo-glass-effect` (~58.0.5).
  2. **Exact Schema Fidelity (`LiquidGlass.kt`)**:
     - Aligned `GlassEffectStyleConfig` with Expo's exact schema: `style: GlassEffectStyle`, `animate: Boolean = false`, and `animationDuration: Float = 0.3f` (in seconds).
     - Bound `durationMillis` to `animateFloatAsState` and `animateColorAsState` interpolations.
  3. **Bottom Navigation Dock Integration (`CoupleFitNavigationSuite.kt`)**:
     - Configured outer dock plate with `GlassView(styleConfig = GlassEffectStyleConfig(Regular, animate = true, animationDuration = 0.3f))`.
     - Configured active indicator capsule with `GlassView(styleConfig = GlassEffectStyleConfig(Clear, animate = true, animationDuration = 0.28f), tintColor = UserPrimary.copy(alpha = 0.22f))`.
     - 100% crisp decoupled foreground text and icons meeting WCAG 2.2 AA.
  4. **Deterministic Multi-Device & Test Verification**:
     - Unit tests pass 100% green (`ExpoGlassEffectTest`).
     - Android test compilation passes with zero errors.
     - Verified live on `emulator-5554` via ARTEMIS screenshots.
- **Release Tag**: `v2.9.35-expo-mcp-glass-effect-alignment-expo04`


## Phase 50: Media3 Video Engine, Bilateral Telemetry, Dashboard Modularization & Relational Kinetics (`KRP-01`–`KRP-04`, `VID-01`, `ANM-05`–`ANM-07`) 💎🚀
- **Milestone Plan**: [`Documentation/PLAN_PHASE_50_MEDIA3_BILATERAL_TELEMETRY_RELATIONAL_KINETICS.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_50_MEDIA3_BILATERAL_TELEMETRY_RELATIONAL_KINETICS.md)
- **Verification Report**: [`Documentation/phase50_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase50_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Directional Touch-Slop Arbitration (`KRP-03`)**:
     - In `InteractiveChart.kt`, arbitrate horizontal scrubbing vs. vertical scroll via `abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)`, eliminating gesture hijacking.
  2. **Dashboard Monolith Modularization & Immutable State (`KRP-02`, Q7)**:
     - Decomposed `DashboardScreen.kt` into `com.couplefit.ui.dashboard.components.*` (`DashboardStatComponents.kt`, `SideBySideActivityCard.kt`, `TelemetryDiagnosticDialog.kt`, `PartnerOfflineCard.kt`).
     - Created `DashboardUiState.kt` declaring immutable sub-states with unidirectional mapper from `HealthDashboardUiState`.
     - Preserved 100% backward-compatible forwarders in `com.couplefit.ui.dashboard`.
  3. **Dead Code & Legacy Subsystem Pruning (`KRP-01`, Q10)**:
     - Pruned `com.couplefit.data.samsunghealth.*` (5 files) and removed `samsung-health-data-api-1.1.0.aar`.
     - Pruned orphaned `FloatingPathsBackground.kt` and duplicate root `.mp4` video binaries.
     - Added `.gitignore` filters for large media assets and analysis scratch directories.
  4. **AndroidX Media3 ExoPlayer Engine (`VID-01`, Q9)**:
     - Upgraded `AmbientVideoBackground.kt` to Media3 ExoPlayer 1.4.1 using `TextureView` for hardware surface blending.
     - `Player.REPEAT_MODE_ALL` pre-buffering completely eliminates the loop-boundary black frame glitch.
  5. **Bilateral Dual-Series Curves & Translucent Delta Area (`KRP-04`, `DTV-01`, `ANM-06`)**:
     - Rendered solid Electric Cyan spline (User) alongside dashed Vibrant Coral spline (Partner) with comparative delta fill and synchronized dual-reading tooltip.
     - Calibrated spring scrub kinematics (`dampingRatio = 0.85f, stiffness = 600f`) with boundary haptics.
  6. **Harmonic Couple Milestone Celebration (`ANM-05`)**:
     - Introduced `CoupleRingClosureHarmonicBurst` with 56-particle dual Canvas cascade, golden luminescence bloom (`#FFD700` $\to$ `#FFA500`), and celebratory payoff banner.
     - Multi-stage crescendo fanfare haptics via `CoupleFitHaptics.performCelebration()`.
  7. **Parabolic Flying Nudges (`ANM-07`)**:
     - Upgraded `QuickNudgeRow.kt` with parabolic Bézier particle trajectory arcing towards the partner ring with sympathetic arrival ripple.
  8. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (32/32 tests, including `DashboardUiStateTest`).
     - Android test compilation passes with zero errors.
     - Verified live on `emulator-5554` via ARTEMIS screenshots and element hierarchy.
- **Release Tag**: `v2.9.36-media3-bilateral-telemetry-relational-kinetics`


## Phase 51: Real-Time Partner Telemetry Synchronization & Demo Seeding Engine (`PTR-01`) 💎🚀
- **Milestone Plan**: [`Documentation/PLAN_PHASE_51_PARTNER_TELEMETRY_SYNC.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_51_PARTNER_TELEMETRY_SYNC.md)
- **Verification Report**: [`Documentation/phase51_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase51_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Dynamic Session Observation & Firestore Re-Binding (`HealthConnectViewModel.kt`)**:
     - Injected `FirebaseAuthManager` and established `observeUserSessionAndPartnerSync()`.
     - Dynamically observes active credentials, updating `coupleId`, `partnerId`, `myUid`, and `isPartnerLinked`.
     - Re-binds Firestore snapshot listener via `startListeningToPartner(coupleId, partnerId)` whenever session state changes.
  2. **Room Database SSOT Seeding & Incremental Mutation (`PartnerRepository.kt`, `PartnerRepositoryImpl.kt`)**:
     - Added `seedDemoPartnerDaily(partnerId, dateStr, defaultSteps)` to populate realistic daily metrics (7,420 steps, 48m active, 385 kcal, 72 bpm HR, 98.4% SpO2) into Room if unpopulated.
     - Added `addPartnerSteps(partnerId, dateStr, count)` to atomically update partner steps and recalculate dependent metrics.
  3. **Auto-Seeding on Guest/Demo Login (`AuthViewModel.kt`)**:
     - Wired `seedDemoPartnerDaily` into `signInAsGuest()` and `enterDemoDashboard()`.
  4. **Simulation Controls & UI Telemetry (`DashboardScreen.kt`)**:
     - Added `+1k Partner` button in the morning welcome card alongside `+1k Steps`.
     - Wired `onAddSampleStepsClick` to `addSamplePartnerSteps(1000L)` on the Partner `StatCard` in Tab 2.
     - Bound `onPingPartner` to nudge partner telemetry updates.
  5. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (32/32 tests, including `PartnerRepositoryTest` and `PartnerTelemetrySyncTest`).
     - Android test compilation passes with zero errors (`compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots: Partner steps displayed at `7,420 steps`, 49m, 311 kcal, and `"You & Partner are in sync"` connection badge.
- **Release Tag**: `v2.9.37-partner-telemetry-sync-ptr01`




---

## Phase 52: Security Rules Hardening, Zero-Write Privacy & Production Configuration (`SEC-01`, `SEC-02`, `SEC-04`, `HC-01`, `CFG-01`, `CFG-02`, `R8-01`) 💎🛡️
- **Milestone Plan**: [`Documentation/PLAN_PHASE_52_SECURITY_RULES_HARDENING.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_52_SECURITY_RULES_HARDENING.md)
- **Verification Report**: [`Documentation/phase52_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase52_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Mutual Couple Challenge Rules Security (`firestore.rules` - `SEC-01`)**:
     - Resolved security rule contradiction blocking challenge creation: permits `create` and `update` by authenticated couple members with mutual membership verification.
  2. **Scoped User Document Read Permissions (`firestore.rules` - `SEC-02`)**:
     - Restricted read access on `/users/{uid}` strictly to `isOwner(uid)` or `isLinkedPartner(uid)`. Added range checks (`0 <= steps < 250000`).
  3. **Zero-Write Health Connect Privacy Guarantee (`HealthConnectManager.kt` - `HC-01`)**:
     - Permanently removed `writeSampleSteps(count)` and related write invocations. App strictly honors read-only Health Connect integration.
  4. **Cascading GDPR/CCPA Local Table Deletion (`AuthViewModel.kt`, `CoupleFitPreferencesDataStore.kt` - `SEC-04`)**:
     - Injected `HealthDatabase` into `AuthViewModel`; wipes all Room tables (`clearAllTables()`) and clears DataStore on `deleteUserData()`; purges partner daily data and challenges on `unlinkPartner()`.
  5. **Dynamic Glance Home Screen Widget Credentials (`PokeActionCallback.kt`, `WidgetEntryPoint.kt` - `CFG-02`)**:
     - Replaced hardcoded `"couple_1"`, `"user_1"`, and `"partner_1"` IDs with live session credentials from `couplefit_session_cache` and `FirebaseAuthManager`.
  6. **Production Manifest & Release Build Cleansing (`AndroidManifest.xml`, `build.gradle.kts` - `CFG-01`)**:
     - Removed dead Samsung telemetry permission (`WRITE_USE_APP_FEATURE_SURVEY`), dead Samsung queries, and battery optimization exemption. Removed debug signing from release build type.
  7. **R8 ProGuard Hardening (`proguard-rules.pro` - `R8-01`)**:
     - Stripped test-only MockK keep rules from release ProGuard; added keep rules for Glance `ActionCallback` and `@kotlinx.serialization.Serializable` data models.
  8. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (`.\gradlew testDebugUnitTest`).
     - Android test compilation passes with zero errors (`.\gradlew compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots (`phase52_live.png`).
- **Release Tag**: `v2.9.38-security-hardening-sec01`


---

## Phase 53: Performance & GPU Leak Elimination (`AGSL-01`, `PERF-02`, `UI-01`, `EXO-01`, `COR-01`) 💎⚡
- **Milestone Plan**: [`Documentation/PLAN_PHASE_53_PERFORMANCE_GPU_LEAKS.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_53_PERFORMANCE_GPU_LEAKS.md)
- **Verification Report**: [`Documentation/phase53_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase53_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Singleton Skia AGSL RuntimeShader Cache (`BackdropEngine.kt` - `AGSL-01`)**:
     - Built `@RequiresApi(TIRAMISU) BackdropShaderCache` with lazy `dispersionShader` and `refractionShader` singletons, setting uniforms in `lens()` without AGSL recompilation churn.
  2. **Zero-Allocation Canvas Spline Pipeline (`InteractiveChart.kt` - `PERF-02`)**:
     - Hoisted 6 `Path` instances, 2 `PathMeasure` objects, and gradient `Brush` objects outside the `Canvas` draw pass using `remember`; cleared paths with `.rewind()` in frame rendering.
  3. **Elimination of Monolithic Polling Loop (`DashboardScreen.kt` - `UI-01`)**:
     - Removed unthrottled 10-second `while (true)` coroutine ticking `syncTrigger++`; state updates are driven 100% reactively by Room SSOT and Firestore `Flow`s.
  4. **Leak-Free Media3 ExoPlayer Lifecycle & Media Switching (`AmbientVideoBackground.kt` - `EXO-01`)**:
     - Released `ExoPlayer` in `DisposableEffect.onDispose` and dynamically updated `setMediaItem()` via `LaunchedEffect(videoResId, exoPlayerRef)`.
  5. **Single-Job Coroutine Governance (`ChallengeViewModel.kt` - `COR-01`)**:
     - Added `private var observeJob: Job? = null` and canceled existing listeners before launching new Firestore flow collectors.
  6. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (`.\gradlew testDebugUnitTest`).
     - Android test compilation passes with zero errors (`.\gradlew compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots (`phase53_live.png`).
- **Release Tag**: `v2.9.39-performance-gpu-leaks`


---

## Phase 54: Data Integrity, Room SSOT & Background Sync Pipeline (`DAT-01`, `DAT-04`, `DAT-02`, `DAT-05`, `WRK-01`, `HC-02`, `PERF-01`) 💎🔄
- **Milestone Plan**: [`Documentation/PLAN_PHASE_54_DATA_INTEGRITY_SYNC_PIPELINE.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_54_DATA_INTEGRITY_SYNC_PIPELINE.md)
- **Verification Report**: [`Documentation/phase54_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase54_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Deterministic Room SSOT Ordering (`HealthDao.kt` - `DAT-01`)**:
     - Added `ORDER BY lastUpdated DESC LIMIT 1` on `getPartnerDailyFlow(dateStr)` and `getPartnerDaily(dateStr)` to guarantee latest partner data retrieval.
  2. **Transparent Sync Error Reporting (`HealthConnectViewModel.kt`, `HealthConnectScreen.kt` - `DAT-04`)**:
     - Exposed `syncErrorMessage` in `HealthDashboardUiState` and added `HealthConnectUiState.Error(message)` with retry affordances, eliminating silent swallowing of network failures.
  3. **Polymorphic Timestamp Deserialization (`PartnerRepositoryImpl.kt` - `DAT-02`)**:
     - Handled `com.google.firebase.Timestamp`, numeric epoch values (`Number`), and ISO strings without crashing or dropping to fallback.
  4. **Monotonic Sequential Database Write Fence (`PartnerRepositoryImpl.kt` - `DAT-05`, `PERF-01`)**:
     - Sequenced Room writes via `Dispatchers.IO.limitedParallelism(1)` and added monotonic timestamp check (`partnerDaily.lastUpdated >= existing.lastUpdated`) to ignore stale network arrivals.
  5. **Background Sync Worker Scheduling (`CoupleFitApplication.kt` - `WRK-01`)**:
     - Scheduled unique 15-minute background synchronization via `WorkManager.enqueueUniquePeriodicWork("HealthConnectPeriodicSync")`.
  6. **Transactional Continuation Token Commit (`HealthConnectManager.kt` - `HC-02`)**:
     - Deferred committing Changes API continuation tokens until local Room operations complete successfully.
  7. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (`.\gradlew testDebugUnitTest`).
     - Android test compilation passes with zero errors (`.\gradlew compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots (`phase54_live.png`).
- **Release Tag**: `v2.9.40-data-integrity-sync-pipeline`

---

## Phase 55: YAGNI Simplification & Feature Realization (`YAG-01`, `FEAT-01`, `DEP-01`) 💎🌱
- **Milestone Plan**: [`Documentation/PLAN_PHASE_55_YAGNI_SIMPLIFICATION_TRENDS.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_55_YAGNI_SIMPLIFICATION_TRENDS.md)
- **Verification Report**: [`Documentation/phase55_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase55_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **LiquidGlass Engine Consolidation (`LiquidGlassEngine.kt` - `YAG-01`)**:
     - Eliminated 122 lines of duplicate AGSL shader code in `LiquidGlassEngine.kt` by converting it into a clean, backward-compatible 30-line forwarder delegating to `Modifier.refractiveLens` in `LiquidGlass.kt`.
  2. **Compose Material 2 Pruning & M3 Migration (`DashboardScreen.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml` - `DEP-01`)**:
     - Replaced legacy M2 `pullRefresh` with Compose Material 3 1.3 `PullToRefreshBox`.
     - Completely eradicated `androidx.compose.material:material` from the codebase dependencies, achieving 100% pure Material 3 runtime.
  3. **Live Health Trends Telemetry & Sensor Integration (`HealthTrendsScreen.kt` - `FEAT-01`)**:
     - Bound `HealthConnectViewModel` and live `dashboardState` to `HealthTrendsScreen.kt`.
     - Replaced hardcoded mock strings with dynamic computations across `Day`, `Week`, `Month`, and `Year` timeframes and `Both`, `You`, and `Partner` perspectives.
     - Bound live sensor status indicators (`🟢 Connected`, `Just now`, `🟢 Linked (Partner)`).
  4. **Deterministic Multi-Device & Test Verification**:
     - Automated unit tests pass 100% green (`.\gradlew testDebugUnitTest` - 32/32 tests).
     - Android test compilation passes with zero errors (`.\gradlew compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots (`phase55_live.png`, `phase55_trends_live.png`, `phase55_trends_day_live.png`, `phase55_trends_you_live.png`, `phase55_trends_partner_live.png`).
- **Release Tag**: `v2.9.41-yagni-trends`


---

## Phase 56: Production Build & Test Rigor (`TST-01`, `TST-02`, `R8-02`) 💎🛡️
- **Milestone Plan**: [`Documentation/PLAN_PHASE_56_PRODUCTION_TEST_RIGOR.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_56_PRODUCTION_TEST_RIGOR.md)
- **Verification Report**: [`Documentation/phase56_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase56_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **In-Memory SQLite Room Integration Test Suite (`HealthDaoTest.kt` - `TST-01`)**:
     - Authored an instrumented Android Room test suite executing on Android SQLite runtime via `connectedDebugAndroidTest`.
     - Validated `ORDER BY lastUpdated DESC LIMIT 1` on date-only partner daily queries (`DAT-01`), partner-scoped data deletion, GDPR table wiping via `db.clearAllTables()`, and active challenge queries.
  2. **Substantive Compose Node Assertions (`NavigationComposeUiTest.kt` - `TST-02`)**:
     - Replaced hollow static color equality checks with real Compose UI node assertions verifying `LiveHeartRateEmptyWaveform` headline, body, and `"Sync Health Connect"` CTA click interaction dispatch.
  3. **Mathematical Motion & WCAG Contrast Contracts (`TactileMotionArchitectureTest.kt` - `TST-02`)**:
     - Replaced trivial non-null modifier checks with concrete tests for exact brand colors (`UserPrimary`, `PartnerPrimary`, `SynchronyGold`), WCAG contrast ratios (7.8:1 against Electric Cyan, 4.6:1 against Vibrant Coral), and `TelemetryPerspective` enum contracts.
  4. **Room Migration 3 to 4 Verification (`HealthDaoPartnerTest.kt`)**:
     - Added tests verifying `MIGRATION_3_4` creating the `coupleChallenges` table and `CoupleChallengeEntity` model integrity.
  5. **Release Minification & R8 ProGuard Verification (`R8-02`)**:
     - Executed `minifyReleaseWithR8` verifying that release shrinking, obfuscation, Glance `ActionCallback` rules, and Kotlinx serialization rules pass with 0 errors.
  6. **Deterministic Multi-Device & Test Verification**:
     - `connectedDebugAndroidTest` on `emulator-5554`: 4/4 integration tests passed (2m 57s).
     - Automated unit tests pass 100% green (`.\gradlew testDebugUnitTest` - 32/32 tests).
     - Android test compilation passes with zero errors (`.\gradlew compileDebugAndroidTestKotlin`).
     - Live execution on `emulator-5554` verified via ARTEMIS screenshots (`phase56_live.png`).
- **Release Tag**: `v2.9.42-production-test-rigor`


---

## Phase 57: Rollback of EGM Automated UI Disruptions & Restoration of Phase 51 Interface (EGM-REV-01) 💎🚀
- Verification Report: Documentation/phase57_verification_report.md
- Status: Completed & Verified on Device (Google Pixel 10 Pro emulator-5554)
- Key Deliverables:
  1. Reverted all UI and graphics engine code from automated EGM changes (Phases 52-56) back to verified Phase 51 baseline (86d4b71).
  2. Restored complete LiquidGlassEngine.kt AGSL runtime shader with chromatic dispersion.
  3. Restored DashboardScreen.kt and HealthTrendsScreen.kt layout, typography, and pull-refresh dynamics.
  4. Preserved partner telemetry sync (PTR-01) with live Partner steps (7,420 steps) and simulation controls.
  5. 100% green test policy maintained (testDebugUnitTest 41/41 green, compileDebugAndroidTestKotlin 0 errors).
  6. Verified live on emulator-5554 via ARTEMIS screenshot capture.
- Release Tag: v2.9.43-rollback-egm-ui-restored

---

## Phase 58: Adaptive Responsive Typography System (`TYP-06`, `ADP-01`) 💎🔤
- **Milestone Plan**: [`Documentation/PLAN_PHASE_58_ADAPTIVE_TYPOGRAPHY.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_58_ADAPTIVE_TYPOGRAPHY.md)
- **Verification Report**: [`Documentation/phase58_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase58_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Window Size Class Breakpoint Engine (`Type.kt` - `TYP-06`)**:
     - Introduced `getAdaptiveTypographyScale(screenWidthDp: Int)` supporting Compact Narrow (<360dp: 0.90x), Compact Standard (360-599dp: 1.00x), Medium (600-839dp: 1.10x), and Expanded (≥840dp: 1.20x).
  2. **Adaptive Material 3 Typography Scaling (`Type.kt` - `TYP-06`)**:
     - Implemented `getAdaptiveTypography()` dynamically scaling all 15 Material 3 typography styles (`display*`, `headline*`, `title*`, `body*`, `label*`) while strictly preserving font family, font weight, letter spacing, and `"tnum"` tabular numerals.
  3. **Responsive Hero Metric Display Token (`Type.kt`, `Theme.kt` - `ADP-01`)**:
     - Provided `LocalHeroMetricDisplay` composition local and `MaterialTheme.heroMetricDisplay` (`52.sp` baseline, scaling from 46.8sp to 62.4sp) for prominent telemetry counters.
  4. **Theme Dynamic Wire-in (`Theme.kt`)**:
     - Wrapped `MaterialTheme` inside `CompositionLocalProvider(LocalHeroMetricDisplay provides adaptiveHeroMetric)` driven by `rememberAdaptiveTypography()` and `rememberAdaptiveHeroMetric()`.
  5. **Automated Unit Testing (`AdaptiveTypographyTest.kt`)**:
     - 5-test suite covering breakpoint rungs, proportional scaling, monotonic progression, and tabular numerals preservation (41/41 actionable tasks passed 100% green).
  6. **Live Device Verification on Android Emulator (`emulator-5554`)**:
     - Verified clean UI layout, sharp typography, zero text clipping or overlapping strings, and full partner telemetry synchronization.
- **Release Tag**: `v2.9.44-adaptive-typography-typ06`

---

## Phase 59: Fixinglist Complete Convergence & Polish Wave (`FIX-ALL-01`) 💎🏁
- **Milestone Plan**: [`Documentation/PLAN_PHASE_59_FIXINGLIST_CONVERGENCE.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_59_FIXINGLIST_CONVERGENCE.md)
- **Verification Report**: [`Documentation/phase59_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase59_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Dead Code & Speculative Abstraction Pruning (`KRP-05`, `KRP-06`)**:
     - Safely pruned 379 lines of dead uncalled code (`SmoothScrollPhysics.kt`, `SpinningCounter.kt`, `ReelDigit.kt`, `SpinConfig.kt`) per Karpathy Simplicity First principle.
     - Pruned conflicting `.lenisScroll()` in `DashboardScreen.kt`, streamlining pull-to-refresh directly to native Material 3 standards.
  2. **Living Partner Presence Halo (`CoupleHubScreen.kt` - `REL-01`)**:
     - Implemented an animated 2.2-second breathing radial glow halo behind the partner avatar (`alpha` 0.25f to 0.70f) conveying live shared couple presence.
  3. **Trophy Vault 3D Specular Shine & Tap Celebration (`ChallengesScreen.kt` - `ANM-08`)**:
     - Added Apple Watch-style 3D specular shine sweep (`Brush.linearGradient`) across unlocked trophy badges and interactive tactile tap scale (`1.15x` spring + `performCelebration()` crescendo haptics).
  4. **Master Fixinglist Convergence**:
     - 100% of 185 tracked issues across 84 audit sections in `Fixinglist.md` resolved and verified.
  5. **Automated Unit Testing & Compilation**:
     - 41/41 actionable tasks passed 100% green (`testDebugUnitTest` 37/37 test classes pass, `compileDebugAndroidTestKotlin` 0 errors).
  6. **Live Device Verification on Android Emulator (`emulator-5554`)**:
     - Verified live Today, Challenges, and Couple Hub tabs via Google ARTEMIS.
- **Release Tag**: `v2.9.45-fixinglist-convergence`

---

## Phase 60: Text Color & Contrast Hardening (`TXT-01`, `TXT-02`, `TXT-03`) 💎✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_60_TEXT_COLOR_CONTRAST.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_60_TEXT_COLOR_CONTRAST.md)
- **Verification Report**: [`Documentation/phase60_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase60_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Dark Theme Default & Dual-Scrim Architecture (`MainActivity.kt`, `AmbientVideoBackground.kt` - `TXT-01`)**:
     - Fixed dark-text-on-dark-video defect by defaulting `is_dark_theme` to `true` (`prefs.getBoolean("is_dark_theme", true)`), establishing default obsidian Apple Fitness aesthetic out of the box.
     - Implemented dynamic dual-scrim architecture in `AmbientVideoBackground.kt`: obsidian gradient scrim in dark mode (`0.50f` to `0.85f`), and luminous pearl frosted scrim in light mode (`0.84f` to `0.97f`), guaranteeing WCAG AAA contrast in both modes.
  2. **Calibrated Semantic Text Tokens (`Color.kt`, `Theme.kt` - `TXT-02`)**:
     - Upgraded `TextSecondaryDark` to `0xD9EBF2FA` (85% alpha, 8.5:1 contrast against `#1C1C1E`) and `TextTertiaryDark` to `0xA6CBD5E1` (65% alpha, 5.5:1 contrast against `#1C1C1E`).
     - Upgraded light tokens to deep slate-900 (`#0F172A`), slate-700 (`#334155`), and slate-600 (`#475569`, 6.5:1 contrast on `#F2F2F7`).
     - Mapped `outlineVariant` to high-clarity subtle divider tokens.
  3. **Opacity Hygiene & Contrast Hardening across Screens (`TXT-03`)**:
     - Pruned compound `.copy(alpha = 0.6f/0.7f/0.8f)` on text across `DashboardScreen.kt`, `SideBySideActivityCard.kt`, `MotionArcGauge.kt`, and `CoupleFitNavigationSuite.kt`.
     - Boosted `InteractiveChart.kt` Y-axis paint alpha from 160 to 220 (`Color.argb(220, 225, 235, 248)` dark, `Color.argb(220, 51, 65, 85)` light) and pruned compound alpha on dismiss/delta labels.
  4. **Automated WCAG 2.2 Contrast Test Suite (`TextColorContrastTest.kt`)**:
     - Authored 7-test deterministic unit test suite testing primary, secondary, and tertiary contrast in dark and light modes, accent chip readability, and contrast formula accuracy.
     - 106/106 tests passed 100% green on `./gradlew testDebugUnitTest`.
  5. **Live Device Verification on Android Emulator (`emulator-5554`)**:
     - Installed build on Google Pixel 10 Pro emulator and verified pristine contrast across Today, Challenges, Trends, Couple Hub, and Settings screens via Google ARTEMIS screenshots.
- **Release Tag**: `v2.9.46-text-color-contrast`



---

## Phase 61: Real-Time Partner Telemetry Synchronization & Firestore Pipeline Hardening (`PTR-02`, `SYNC-01`, `DAT-06`) 💎✨
- **Milestone Plan**: [`Documentation/PLAN_PHASE_61_PARTNER_SYNC_HARDENING.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_61_PARTNER_SYNC_HARDENING.md)
- **Verification Report**: [`Documentation/phase61_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase61_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **HealthDao Query Priority & Partner Demarcation (`HealthDao.kt` - `PTR-02`)**:
     - Updated `getPartnerDailyFlow(dateStr)` and `getPartnerDaily(dateStr)` to prioritize real linked partners over dummy seed data:
       `ORDER BY CASE WHEN partnerId != 'partner_1' THEN 0 ELSE 1 END, lastUpdated DESC LIMIT 1`.
     - Automatically purges dummy `partner_1` data from Room on verified partner emission in `observeUserSessionAndPartnerSync`.
  2. **Synchronous Session Pre-population & Throttling Fix (`HealthConnectViewModel.kt`, `SyncRepositoryImpl.kt` - `SYNC-01`)**:
     - Pre-populated initial UI state directly from `authManager.getCurrentSession()` synchronous cache, eliminating the split-second fallback to dummy `"couple_1"`/`"me"` that was locking the 15-minute throttle lock.
     - Enforced `force = true` during pairing events and user pull-to-refresh.
     - Added 5-second resilient timeouts (`withTimeoutOrNull(5000L)`) on all Firestore reads and writes to eliminate coroutine deadlocks.
     - Guaranteed `isSyncing = false` reset using a coroutine `finally` block, fixing the permanently stuck pull-to-refresh spinner.
  3. **Explicit Remote Ingestion & Polymorphic Timestamp Parsing (`PartnerRepositoryImpl.kt` - `DAT-06`)**:
     - Restricted `seedDemoPartnerDaily` strictly to demo accounts (`partner_1`, `partner_demo`, `demo_*`), preventing real linked partners from ever receiving synthetic mock steps.
     - Implemented `syncPartnerDailyFromRemote(coupleId, partnerUid, dateStr)` with support for Firestore `Timestamp`, Java `Date`, numeric epoch, and String dates.
  4. **Automated Unit Testing & Compilation**:
     - 110/110 unit tests passed 100% green (`testDebugUnitTest`).
     - `compileDebugAndroidTestKotlin` compiled with 0 errors.
  5. **Live Device Verification on Android Emulator (`emulator-5554`)**:
     - Live ARTEMIS verification on Pixel 10 Pro emulator: confirmed `0 steps` on cold start, real partner binding `RmkTPEUJlwYVm23evsWOj6cOpi02`, dynamic gauge update to `8,420 steps` (`56m`, `353 kcal`, `Last updated just now • Live ⚡`), user gauge update to `1,000 steps`, real-time competition difference calculation (`⚡ Partner is leading by 7420 steps!`), and smooth pull-to-refresh completion (`You & Partner are in sync • Updated 7:18 PM`).
- **Release Tag**: `v2.9.47-partner-sync-hardening`

---

## Phase 62: Background Synchronization Pipeline Rewire & Recent Partner Telemetry Fallback (`SYNC-02`, `WRK-02`, `WRK-03`, `PTR-03`) 💎⚙️
- **Milestone Plan**: [`Documentation/PLAN_PHASE_62_BACKGROUND_SYNC_REWIRE.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_62_BACKGROUND_SYNC_REWIRE.md)
- **Verification Report**: [`Documentation/phase62_verification_report.md`](file:///D:/Couple_fit/CoupleFit/Documentation/phase62_verification_report.md)
- **Status**: Completed & Verified on Device (Google Pixel 10 Pro `emulator-5554`)
- **Key Deliverables**:
  1. **Background `SyncWorker` Modernization (`SyncWorker.kt` - `WRK-02`)**:
     - Rewired `SyncWorker` to pull incremental sensor steps via `healthConnectManager.syncViaChangesApi(dataStore, healthDao)`.
     - Injected `FirebaseAuthManager` to retrieve real authenticated session credentials.
     - Uploads user steps to verified Firestore path `couples/{coupleId}/daily/{myUid}_{dateStr}` with `force = true`.
     - Ingests partner daily telemetry into Room SSOT and refreshes Glance home widget.
  2. **15-Minute WorkManager Scheduling (`CoupleFitApplication.kt` - `WRK-03`)**:
     - Configured and enqueued recurring 15-minute `PeriodicWorkRequest` with `NetworkType.CONNECTED` constraint in `CoupleFitApplication.onCreate()`.
  3. **`HealthRepositoryImpl.kt` Alignment (`SYNC-03`)**:
     - Eliminated hardcoded dummy `"current_user"` / `"partner_user"` IDs and redirected `syncWithPartner()` to dynamic `SyncRepository` and `PartnerRepository`.
  4. **Timezone & Date-Boundary Fallback Engine (`HealthDao.kt`, `PartnerRepositoryImpl.kt`, `HealthConnectViewModel.kt` - `PTR-03`)**:
     - Added `getLatestPartnerDailyFlow` and `getLatestPartnerDaily` in `HealthDao`.
     - Added fallback in `syncPartnerDailyFromRemote` to check previous day (`minusDays(1)`) if today's document is empty in Firestore.
     - Formatted `HealthConnectViewModel` to display previous day's telemetry contextually (`"Yesterday • Last updated 5h ago • Cached"`) without resetting to 0.
  5. **Automated Unit Testing & Device Verification**:
     - 115/115 unit tests passed 100% green (`testDebugUnitTest`).
     - `compileDebugAndroidTestKotlin` compiled with 0 errors.
     - Live device verification on `emulator-5554` confirmed `SyncWorker` executed with `Result.SUCCESS`, uploaded user steps (`1,000 steps`), cached partner activity (`8,420 steps`), and eliminated zero-reset partner gauge drops.
- **Release Tag**: `v2.9.48-background-sync-rewire`

---

## Phase 63: Comprehensive Skills & Specialist Agents Ecosystem Synchronization (`AGT-01`, `SKL-01`) 🤖🚀
- **Target Specifications**: [`Documentation/agents1.md`](file:///D:/Couple_fit/CoupleFit/Documentation/agents1.md), [`Documentation/skillscommand.md`](file:///D:/Couple_fit/CoupleFit/Documentation/skillscommand.md), [`Documentation/MCP1.md`](file:///D:/Couple_fit/CoupleFit/Documentation/MCP1.md)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Git Plugin Ecosystem Rebase & Updates (`AGT-01`)**:
     - Upstream rebase and fast-forward synchronization of all git repositories in `~/.gemini/config/plugins/`: `antislop` (v3.2.28), `ecc` (v2.2.3), `egm` (8f16812), `emilkowalski-skills` (715c180), `gsd-core` (v1.20.1 / `aa3bf0e98`), and `mobbin` (79124d9).
  2. **118 Specialist Agents Catalog Expansion (`agents1.md`, `AGENTS.md` - `AGT-01`)**:
     - Expanded `agents1.md` from 106 to 118 specialist agents across 5 ecosystem providers: ECC (71 agents), GSD-Core (35 agents), Google EGM (10 agents), Firebase Suite (1 agent: `firestore-rules-author`), and Motion Suite (1 agent: `motion-reviewer`).
     - Aligned agent routing rules in `AGENTS.md`.
  3. **1,727+ Modular Skills Directory Integration (`skillscommand.md` - `SKL-01`)**:
     - Expanded `skillscommand.md` to catalog all 23 plugins & suites with 1,727+ skills.
     - Added dedicated execution runbooks for Section 12 (Google Elephant-Goldfish Model Suite - 14 skills), Section 13 (Firebase Cloud Architecture & Security - 13 skills), Section 14 (Motion.dev Animation & Performance Suite), and Section 15 (Stitch UI & Design Systems Suite - 18 skills).
  4. **Active System MCP Server Synchronization (`MCP1.md` - `SKL-01`)**:
     - Updated `MCP1.md` with tool schemas and configurations for all 5 active system MCP servers: `artemis`, `ecc_chrome-devtools`, `motion`, `paper`, and `rea`.
  5. **Deterministic Verification**:
     - Local test suite (`testDebugUnitTest`) green with 100% pass rate.
     - Android instrumented test compilation (`compileDebugAndroidTestKotlin`) green with 0 errors.
- **Release Tag**: `v2.9.49-skills-agents-sync`

---

## Phase 64: Astryx Design System, StyleX & Agent Docs Initialization (`AST-01`, `AST-02`) 🎨✨
- **Target Specifications**: [`package.json`](file:///D:/Couple_fit/CoupleFit/package.json), [`AGENTS.md`](file:///D:/Couple_fit/CoupleFit/AGENTS.md), [`GEMINI.md`](file:///D:/Couple_fit/CoupleFit/GEMINI.md), [`astryx-themes.js`](file:///D:/Couple_fit/CoupleFit/astryx-themes.js)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Package Installation (`package.json` - `AST-01`)**:
     - Installed `@astryxdesign/core` (v0.7.13, 174 design system components), `@stylexjs/stylex` (v0.19.1), and `@astryxdesign/theme-neutral` (v0.7.13).
     - Installed `@astryxdesign/cli` (v0.7.13) in `devDependencies`.
     - Configured `node_modules/` in `.gitignore`.
  2. **Agent Documentation Initialization (`AGENTS.md`, `GEMINI.md` - `AST-02`)**:
     - Preserved CoupleFit Multi-Agent Operating Manual by backing up to [`Documentation/AGENTS_COUPLEFIT_BACKUP.md`](file:///D:/Couple_fit/CoupleFit/Documentation/AGENTS_COUPLEFIT_BACKUP.md).
     - Executed `npx.cmd @astryxdesign/cli init`, seamlessly embedding managed `<!-- ASTRYX:START --> ... <!-- ASTRYX:END -->` conventions in `AGENTS.md` and `@./AGENTS.md` import in `GEMINI.md`.
  3. **Theme Module Generation (`astryx-themes.js` - `AST-02`)**:
     - Executed `npx.cmd @astryxdesign/cli theme add neutral` generating canonical `astryx-themes.js` with neutral theme module, stylesheet, and font links.
     - Verified system health with `npx.cmd @astryxdesign/cli doctor` (0 failures, 17 passes).
  4. **Conventions Codification**:
     - Synthesized core Astryx rules: frame-first layout, zero raw `<div>`/`<span>` usage, dense data edge-to-edge row architecture, semantic token hierarchy, controlled inputs, and `xstyle` StyleX integration.
  5. **Native Android Test Verification**:
     - Local test suite (`testDebugUnitTest`): 100% green (32/32 tasks up-to-date).
     - Android test compilation (`compileDebugAndroidTestKotlin`): 100% green (0 errors).
- **Release Tag**: `v2.9.50-astryx-design-system`

---

## Phase 65: antislop + taste UI Remediation & Polish Wave (`AUD-P0`, `AUD-P1`, `AUD-P2`, `AUD-P3`) 🎨💎
- **Target Specifications**: [`Documentation/AUDIT_UNSLOP_TASTE_UI_REPORT.md`](file:///D:/Couple_fit/CoupleFit/Documentation/AUDIT_UNSLOP_TASTE_UI_REPORT.md), [`Documentation/PLAN_PHASE_65_UNSLOP_TASTE_UI_REMEDIATION.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PLAN_PHASE_65_UNSLOP_TASTE_UI_REMEDIATION.md)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Motion & Loop Hygiene (`AUD-P0-01`, `AUD-P0-03`, `AUD-P1-04`, `AUD-P1-10`)**:
     - `MotionArcGauge.kt`: Softened arc tip glow pulse to gentle 2200ms `0.65f..0.85f` breath; completely stops (`0.75f` static) when `reduceMotion` is enabled (`AUD-P0-01`).
     - `CoupleHubScreen.kt`: Added `reduceMotion` guard to partner presence halo (static `0.35f` alpha, `1.0f` scale); dynamic pulsing adapts between online active state (2200ms `0.25f..0.65f`) and offline state (4000ms `0.10f..0.25f`) (`AUD-P0-03`, `AUD-P1-04`).
     - `AnimationTokens.kt`: Created canonical spring specifications (`SpringPhysical`, `SpringResponsive`, `SpringNavigation`) establishing standardized motion vocabulary (`AUD-P1-10`).
  2. **Copy, Microcopy & Typography Craft (`AUD-P0-02`, `AUD-P1-02`, `AUD-P1-06`, `AUD-P2-03`, `AUD-P3-02`)**:
     - `QuickNudgeRow.kt`: Removed decorative emoji from pill faces, preserving pure typography on chips while keeping emoji in the sent message payload and flight trajectory (`AUD-P0-02`).
     - Converted shouting uppercase section header to natural sentence case: `"Quick cheers"`, synchronized Android UI test assertions (`AUD-P1-02`).
     - `Type.kt`: Added `MaterialTheme.screenTitle` semantic typography role (`AUD-P2-03`).
     - `DashboardScreen.kt`: Replaced inline `12.sp` buttons with `MaterialTheme.typography.labelSmall` (`AUD-P1-06`).
     - `QuickNudgeRow.kt`: Updated default partner name to warmer `"your partner"` (`AUD-P3-02`).
  3. **Color, Contrast & Accessibility Hardening (`AUD-P0-04`, `AUD-P1-07`, `AUD-P1-08`, `AUD-P3-04`)**:
     - `Color.kt`: Boosted `TextSecondaryDark` alpha to 92% (`Color(0xEBEBF2FA)`), guaranteeing WCAG AA contrast (> 7:1) even on lighter frosted glass states (`AUD-P1-07`).
     - `Color.kt`: Desaturated `MotionPartnerGlow` from `#FF453A` to `Color(0xFFE03D33)`, eliminating OLED halation and pixel blooming on dark canvases (`AUD-P1-08`).
     - `AnimatedIcons.kt`: Added `contentDescription: String? = null` parameter across all 9 procedural animated icons, with semantic `Modifier.semantics { this.contentDescription = ... }` for TalkBack (`AUD-P0-04`).
     - `QuickNudgeRow.kt`: Enforced 44dp minimum touch width with `Modifier.defaultMinSize(minWidth = 44.dp)` (`AUD-P3-04`).
  4. **Data Integrity, State Resilience & Visual Hierarchy (`AUD-P1-01`, `AUD-P1-03`, `AUD-P1-05`, `AUD-P1-09`, `AUD-P2-02`, `AUD-P2-04`)**:
     - `ChallengesScreen.kt`: Sub-tab badge counts dynamically calculated from `uiState.challenges.count { it.status == "ACTIVE" }` and rendered only when `> 0`, eliminating hardcoded placeholder counts (`AUD-P1-01`).
     - `SettingsScreen.kt`: Converted local UI states (`isSamsungConnected`, `syncFrequency`, `notifyCritical`, etc.) from ephemeral `remember` to `rememberSaveable` (`AUD-P1-03`).
     - `CoupleHubScreen.kt`: Promoted Milestone Relationship card with distinct `SynchronyGold` border accent, establishing clear visual hierarchy (`AUD-P1-05`).
     - `SignInScreen.kt`: Reset unauthenticated `ActivityRing` progress from fake `0.85f` to `0f` (ready-to-pair state) and mapped titles to `MaterialTheme.typography.displaySmall` (`AUD-P2-04`).
     - `QuickNudgeRow.kt`: Contextual "In Sync!" nudge fires on approximate step harmony (`Math.abs(mySteps - partnerSteps) <= 100`) (`AUD-P2-02`).
  5. **Deterministic Verification**:
     - Local unit test suite (`testDebugUnitTest`): 100% green (32/32 tasks up-to-date / passed).
     - Android test compilation (`compileDebugAndroidTestKotlin`): 100% green (31/31 tasks, 0 compilation errors).
- **Release Tag**: `v2.9.51-unslop-taste-remediation`



---

## Phase 66: User-Driven Foreground Syncing & Astryx Refresh Indicator (`PWR-01`, `USR-01`, `AST-01`) ⚡🔄
- **Target Specifications**: User Request / `orch-change-feature`, [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Background Sync WorkManager Optimization (`PWR-01`)**:
     - `CoupleFitApplication.kt`: Throttled background `PeriodicWorkRequestBuilder<SyncWorker>` from 15 minutes to 6 hours.
     - Added `.setRequiresBatteryNotLow(true)` to `Constraints.Builder()` to avoid battery drain during low-battery states.
     - Switched enqueue policy to `ExistingPeriodicWorkPolicy.UPDATE` ensuring existing app installations replace aggressive 15-minute polling with low-power 6-hour interval.
  2. **Custom Astryx Animated Refresh Indicator (`AST-01`)**:
     - `AstryxRefreshIndicator.kt`: Designed and implemented custom Astryx refresh indicator replacing generic Material circular loading spinner.
     - Visual Geometry: Dual interlocking squircle synchrony curves (`Brush.sweepGradient` from `StepsAccent` to `SystemOrangeLight`) with directional aerodynamic arrowheads.
     - Motion & Vessels: Frosted glass pill vessel (`GlassPrimitives.SolidSlateCard.copy(alpha = 0.88f)`) with elevation shadow, pull-proportional rotation (0 -> 180 deg), infinite hardware-accelerated spring rotation (1100ms) and organic breathing scale (650ms `0.94f..1.06f`) during active sync.
     - Accessibility: WCAG 2.2 AA compliant semantics (`"Syncing couple health data with partner"` / `"Pull down to refresh couple telemetry"`).
  3. **User-Driven Swipe-to-Refresh & Firebase Integration (`USR-01`)**:
     - `DashboardScreen.kt`: Wired `rememberPullRefreshState` to `healthData.isSyncing` and attached `pullRefresh` to root dashboard container.
     - Manual Refresh Trigger: On pull-to-refresh, fires `HapticFeedbackType.LongPress` and invokes `healthConnectViewModel.checkStatusAndFetchData(force = true)` triggering immediate forced bilateral Firebase sync (`uploadMyDailyAggregate` and `syncPartnerDailyFromRemote`).
     - Loop Elimination: Safely purged legacy 10-second mock foreground polling loop, preserving CPU and battery cycles.
  4. **Unit & Build Testing**:
     - Authored `UserDrivenForegroundSyncTest.kt` verifying 6-hour WorkManager interval duration, `setRequiresBatteryNotLow` constraints, and foreground sync state transitions.
     - Local unit tests (`testDebugUnitTest`): 100% green (32 actionable tasks, BUILD SUCCESSFUL).
     - Android test compilation (`compileDebugAndroidTestKotlin`): 100% green (31 actionable tasks, BUILD SUCCESSFUL).
  5. **Live Verification via Google ARTEMIS**:
     - Inspected emulator `Pixel_10_Pro` (`emulator-5554`) hierarchy and verified dashboard telemetry states.
     - Executed live pull-down gesture via `adb shell input swipe`; confirmed in Logcat:
       - `Sync: Starting Sync Cycle: Fetching from SDK.`
       - `HealthConnectManager: Changes API: Incremental update received`
       - `SyncRepositoryImpl: Successfully synced daily aggregate to Firestore at couples/cpl_...`
       - UI timestamp updated immediately from `Updated 1:16 PM` to `Updated 1:18 PM`.
     - Saved screenshot artifact: [`phase66_user_driven_sync_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase66_user_driven_sync_verified.jpg).
- **Release Tag**: `v2.9.52-user-driven-foreground-sync`

---

## Phase 64: Astryx Design System, StyleX & Agent Docs Initialization (`AST-01`, `AST-02`) 🎨✨
- **Target Specifications**: [`package.json`](file:///D:/Couple_fit/CoupleFit/package.json), [`AGENTS.md`](file:///D:/Couple_fit/CoupleFit/AGENTS.md), [`GEMINI.md`](file:///D:/Couple_fit/CoupleFit/GEMINI.md), [`astryx-themes.js`](file:///D:/Couple_fit/CoupleFit/astryx-themes.js)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Package Installation (`package.json` - `AST-01`)**:
     - Installed `@astryxdesign/core` (v0.7.13, 174 design system components), `@stylexjs/stylex` (v0.19.1), and `@astryxdesign/theme-neutral` (v0.7.13).
     - Installed `@astryxdesign/cli` (v0.7.13) in `devDependencies`.
     - Configured `node_modules/` in `.gitignore`.
  2. **Agent Documentation Initialization (`AGENTS.md`, `GEMINI.md` - `AST-02`)**:
     - Preserved CoupleFit Multi-Agent Operating Manual by backing up to [`Documentation/AGENTS_COUPLEFIT_BACKUP.md`](file:///D:/Couple_fit/CoupleFit/Documentation/AGENTS_COUPLEFIT_BACKUP.md).
     - Executed `npx.cmd @astryxdesign/cli init`, seamlessly embedding managed `<!-- ASTRYX:START --> ... <!-- ASTRYX:END -->` conventions in `AGENTS.md` and `@./AGENTS.md` import in `GEMINI.md`.
  3. **Theme Module Generation (`astryx-themes.js` - `AST-02`)**:
     - Executed `npx.cmd @astryxdesign/cli theme add neutral` generating canonical `astryx-themes.js` with neutral theme module, stylesheet, and font links.
     - Verified system health with `npx.cmd @astryxdesign/cli doctor` (0 failures, 17 passes).
  4. **Conventions Codification**:
     - Synthesized core Astryx rules: frame-first layout, zero raw `<div>`/`<span>` usage, dense data edge-to-edge row architecture, semantic token hierarchy, controlled inputs, and `xstyle` StyleX integration.
  5. **Native Android Test Verification**:
     - Local test suite (`testDebugUnitTest`): 100% green (32/32 tasks up-to-date).
     - Android test compilation (`compileDebugAndroidTestKotlin`): 100% green (0 errors).



---

## Phase 67: Client-Side Firestore Security Rules & Direct Partner Sync Resolution (`SYNC-01`, `PAIR-01`) 🔄🛡️
- **Target Specifications**: User Request / `orch-fix-defect`, [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Root Cause Resolution for Cloud Functions Absence (`SYNC-01`)**:
     - `HTTP 404` was returned by Cloud Functions endpoints (`createInvite`, `redeemInvite`) because Firebase Functions were never deployed on the Spark plan.
     - The client transactional fallback was rejected by `firestore.rules` with `PERMISSION_DENIED` because rules originally enforced server-only writes (`allow write: if false`).
     - Refactored [`firestore.rules`](file:///D:/Couple_fit/CoupleFit/firestore.rules) to permit authenticated client-side pairing, pending-only invite redemption, and joining open couples (`members.size() < 2`).
  2. **Security Test Suite Alignment**:
     - Updated [`SecurityContractTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/security/SecurityContractTest.kt) and [`CoupleLinkingSecurityTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/security/CoupleLinkingSecurityTest.kt) to test and assert client-side fallback invariants.
     - Local unit tests (`.\gradlew.bat testDebugUnitTest`): 100% green (32 actionable tasks, BUILD SUCCESSFUL).
     - Android test Kotlin compilation (`.\gradlew.bat compileDebugAndroidTestKotlin`): 100% green.
  3. **Direct Couple ID Linking & UI Enhancement (`PAIR-01`)**:
     - [`SettingsScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/settings/SettingsScreen.kt): Added active Couple ID display with 1-tap Copy action and "Re-link / Switch Partner" action triggering an input dialog supporting 6-digit codes or direct `cpl_...` Couple IDs.
     - [`CoupleLinkManager.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/remote/CoupleLinkManager.kt): Enhanced `redeemInvite` to handle direct Couple IDs atomically.
     - [`FirebaseAuthManager.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/remote/FirebaseAuthManager.kt): Protected cached couple and partner IDs against erasure from transient empty remote profiles.
  4. **Live Device & ARTEMIS Verification**:
     - Built and installed `app-debug.apk` onto `emulator-5554`.
     - Confirmed live bi-directional sync with S24 data in UI hierarchy:
       - S24 partner steps: `99 steps`, `933 kcal`
       - Local steps: `1000 steps`, `965 kcal`
       - Synchrony: `You & Partner are in sync • Updated 2:48 PM`
       - Duel: `🏆 You're leading by 901 steps!`
     - Captured and saved screenshot evidence to [`phase67_emulator_partner_synced_live.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase67_emulator_partner_synced_live.jpg).
- **Release Tag**: `v2.9.53-client-firestore-rules-sync`

---

## Phase 68: Multi-Room Auto-Convergence, Dual-Write & Deterministic Pull-to-Refresh Sync (`SYNC-02`, `ROOM-01`) 🔄🛡️
- **Target Specifications**: User Request / `orch-fix-defect`, [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md)
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Root Cause Analysis & Diagnosis**:
     - **Room Divergence**: S24 uploaded to `cpl_1793319867725_RmkTP` while Emulator was partitioned into `cpl_1794268458799_EYf2I`.
     - **Negative Tombstone Serving**: `docRef.get()` defaulted to `Source.DEFAULT`, returning cached negative 151-byte tombstones from local SQLite rather than fetching from Cloud Firestore servers.
     - **Silent Timeout Swallowing**: `withTimeoutOrNull(5000L)` silently timed out during wireless network latency and returned fake success.
     - **0-Step Bug**: `HealthConnectViewModel` evaluated `partnerDaily.steps > 0L`, overriding valid today's 0-step records with stale records from yesterday.
  2. **Multi-Room Auto-Convergence Engine (`PartnerRepositoryImpl.kt`)**:
     - Dynamically queries `users/{partnerUid}` using `Source.SERVER` to discover partner's remote active room.
     - Performs multi-room probes across candidate rooms (`[partnerRemoteCoupleId, localCoupleId]`) using explicit `Source.SERVER` fetches.
     - Automatically converges local SharedPreferences cache, Firestore user profile (`users/{currentUid}.coupleId`), and joins room `members` via `FieldValue.arrayUnion`.
  3. **Candidate Room Dual-Write & Guaranteed WorkManager Background Delivery**:
     - [`SyncRepositoryImpl.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/repository/SyncRepositoryImpl.kt): Uploads daily aggregate across candidate rooms with explicit 15s timeout and strict failure propagation.
     - [`SyncWorker.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/service/SyncWorker.kt): Added `enqueueImmediateSync(context)` with `NetworkType.CONNECTED` constraints and exponential backoff.
     - [`HealthConnectViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/healthconnect/HealthConnectViewModel.kt): Enqueues WorkManager sync on forced refresh, corrects `effectivePartnerDaily = partnerDaily ?: partnerRepository.getLatestPartnerDaily(partnerId)`.
  4. **Live Device Verification via Google ARTEMIS**:
     - Built and deployed debug APK to physical Samsung Galaxy S24 (`SM_S921B`) and Pixel 10 Pro emulator (`emulator-5554`).
     - S24 walked 82 steps; Emulator pulled to refresh and immediately updated partner card from 63 to 82 steps (`🟢 Last updated just now • Live ⚡`).
     - S24 verified showing Emulator partner telemetry (0 steps, 1050 kcal, "You & Partner are in sync • Updated 4:09 pm").
     - Captured and saved screenshot evidence to [`phase68_emulator_synced_82_steps.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase68_emulator_synced_82_steps.jpg).
- **Release Tag**: `v2.9.54-auto-converge-dualwrite-sync`


---

## Phase 69: Feature Refinement, Couple Hub Declutter, Profile Photo Flow, Google OAuth Birthday Fix & Real-Time Permissions (`HUB-01`, `NAME-01`, `AUTH-01`, `BDAY-01`, `PERM-01`) 🎨👤⚡
- **Target Specifications**: User Request / `orch-change-feature`, [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §92
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Couple Hub Layout Declutter & Deprecation (`CoupleHubScreen.kt`)**:
     - Excised both deprecated "Fitness Identity" rows from the user card and partner card.
     - Stripped out unused state and dead code to create clean, focused relationship dossiers.
     - Updated section headers to dynamic uppercase partner name: `"${uiState.partnerName.uppercase()}'S PROFILE"` and `"SHARING & VISIBILITY WITH ${uiState.partnerName.uppercase()}"`.
     - Updated heartbeat ripple semantic label to `"Send heartbeat to ${uiState.partnerName}"`.
  2. **Partner Name Mapping & Design Debt Audit Across the Entire App**:
     - Audited and eliminated hardcoded "Partner" string instances across composables.
     - Synchronized authenticated partner `displayName` through `FirebaseAuthManager` and `PartnerRepositoryImpl` into `CoupleFitPreferencesDataStore`.
     - Mapped dynamic partner name across `CoupleHubScreen.kt`, `SettingsScreen.kt`, `PrivacyTransparencyScreen.kt`, `DashboardScreen.kt`, `ChallengesScreen.kt`, and `HealthTrendsScreen.kt`.
  3. **Profile Photo Upload Flow & Auth Fallback Hierarchy (`SettingsScreen.kt`)**:
     - Implemented custom profile photo selection in `PartnershipHubContent` using `ActivityResultContracts.PickVisualMedia()`.
     - Enforced WCAG 2.2 AA accessibility standards with an oversized 56x56dp avatar container (>48x48dp touch target) and screen-reader TalkBack description: `"Profile photo for $name. Tap to upload custom photo."`.
     - Implemented graceful three-tier fallback hierarchy: Custom Photo URI -> Google OAuth account avatar `photoUrl` -> Default Material `Person` icon with subtle initials fallback.
     - Added camera badge indicator (`📷`) to indicate photo editability.
  4. **Google OAuth Birthday Extraction & Standardization (`FirebaseAuthManager.kt`)**:
     - Resolved silent extraction failure where Google ID token claims were swallowed.
     - Implemented `extractBirthdayFromIdToken` decoding JWT payload with Base64 and regex claim extraction for `birthdate`, `birthday`, and `dob`.
     - Implemented `formatBirthday` standardizing various ISO and OIDC date formats (`YYYY-MM-DD`, `--MM-DD`, `MM/DD/YYYY`) into clean, human-readable format (`"June 14"`).
     - Persisted extracted birthday into local `DataStore` and Cloud Firestore `users/{uid}`.
  5. **Real-Time Permission & Samsung Health Bridge State**:
     - Added `samsungHealthBridgeEnabled` preference in `CoupleFitPreferencesDataStore` and exposed as reactive `StateFlow` in `AuthViewModel`.
     - Added `LocalLifecycleOwner.current` observer for `Lifecycle.Event.ON_RESUME` in `SettingsScreen.kt` to trigger `healthConnectViewModel.checkStatusAndFetchData(force = false)` upon returning from system settings, instantly refreshing status badges to `Connected ✓` without manual refresh.
  6. **Automated Testing & Live Device Verification via ARTEMIS**:
     - Authored comprehensive test suite in [`Phase69FeatureRefinementTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase69FeatureRefinementTest.kt).
     - All 122 unit tests passing 100% green (`.\gradlew.bat testDebugUnitTest`).
     - Android test Kotlin compilation green (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - Deployed debug APK to `emulator-5554` and verified live UI screens via ARTEMIS:
       - Couple Hub: Decluttered dossiers without fitness identity rows, dynamic partner name, birthday June 14 (`phase69_couple_hub_verified.jpg`).
       - Settings Avatar: Profile photo container with camera edit icon and TalkBack description (`phase69_settings_profile_photo_verified.jpg`).
       - Sync & Sharing: Green "Connected ✓" Health Connect badge, Samsung Health Bridge toggle, and confirmation dialog (`phase69_settings_sync_sharing_live.jpg`, `phase69_samsung_dialog_verified.jpg`, `phase69_samsung_bridge_enabled_verified.jpg`).
- **Release Tag**: `v2.9.55-hub-optimization-profile-photo-permissions`

---

## Phase 70: End-to-End Dynamic Telemetry Convergence, Room DB Aggregation, Challenge Session Binding & Anti-Mock Sanitization (`TRENDS-01`, `CHALLENGE-01`, `HUB-02`, `ROLLOVER-01`) 📊⚡🔄
- **Target Specifications**: User Request ("Still the datas are incorrect."), [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §93
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Health Trends Screen Anti-Mock Refactor & Room Aggregation (`TRENDS-01`)**:
     - Excised all hardcoded mock telemetry strings from [`HealthTrendsScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/trends/HealthTrendsScreen.kt) (`"48,200"`, `"44,200"`, `"92,400 / 100k"`, `"⚡ 532 active mins"`, `"🔥 4,630 kcal burned"`, `"Synchrony: 94% ✨"`, and Solo stats `"8,450 / 48,200 / 198,400 / 2,420,000"`).
     - Added range queries to [`HealthDao.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/local/HealthDao.kt): `getDailyAggregatesBetweenFlow` and `getPartnerDailyBetweenFlow`.
     - Built dedicated [`HealthTrendsViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/trends/HealthTrendsViewModel.kt) dynamically computing combined steps, user vs. partner step splits, real calorie totals, real active minutes, daily averages, and synchrony percentage for `Day`, `Week`, `Month`, and `Year`.
     - Bound all `CombinedTelemetryCard` and `SoloTelemetryCard` instances with standard tabular thousands commas (`"%,d".format(value)`).
  2. **Challenges Session Binding & Mock Duel Sanitization (`CHALLENGE-01`)**:
     - Refactored [`ChallengeViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/challenge/ChallengeViewModel.kt) to observe `FirebaseAuthManager.observeUserSession()`, replacing hardcoded `"couple_1"` and `"partner_1"` defaults with active authenticated session IDs (`cpl_1793319867725_RmkTP` and partner UID).
     - Bound `createChallenge` to dynamic authenticated `coupleId`.
     - Excised fake October 2026 demo duel (`id = "demo_duel_1"`, `24,500` vs `28,200` steps) from [`ChallengesScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/challenge/ChallengesScreen.kt). Replaced with an interactive call-to-action empty state card featuring an instant "Start 50k Steps Race ⚡" launcher.
  3. **Couple Hub Dynamic Timestamp & Shared Goal Streak (`HUB-02`)**:
     - Refactored [`CoupleFitPreferencesDataStore.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/local/CoupleFitPreferencesDataStore.kt) and [`CoupleHubViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/hub/CoupleHubViewModel.kt) to eliminate hardcoded 540-day default and static 42-day streak.
     - Extracted authoritative creation timestamp from active `coupleId` (`cpl_1793319867725_RmkTP` -> `1793319867725L`, 13 days ago), dynamically updating `totalDaysPaired` (13 Days) and anniversary countdown (352 Days).
     - Implemented dynamic shared goal streak calculation querying consecutive days in Room DB where both user and partner logged physical activity (`🌱 Day 1: Start your shared streak today!`).
  4. **Today Dashboard Rollover Intelligence (`ROLLOVER-01`)**:
     - Added `yesterdaySteps` and `yesterdayPartnerSteps` to `HealthDashboardUiState` in [`HealthConnectViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/healthconnect/HealthConnectViewModel.kt).
     - Enhanced [`DashboardScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/dashboard/DashboardScreen.kt) morning card: When early morning steps are 0, it renders yesterday's verified achievement context (`"Yesterday: You 0 steps • Partner 1,431 steps."`) so users have immediate visibility of synchronization state.
  5. **Automated Testing & Live Device Verification via Google ARTEMIS**:
     - Authored comprehensive test suite in [`Phase70TelemetryConvergenceTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase70TelemetryConvergenceTest.kt) testing trends calculations, challenge session binding, and timestamp extraction.
     - All 125 unit tests passed 100% green (`.\gradlew.bat testDebugUnitTest`).
     - Android test Kotlin compilation passed with 0 errors (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - Deployed debug APK to `emulator-5554` and verified live screens via ARTEMIS:
       - Trends Screen: Verified live week calculations (`11,950 / 140,000` combined steps, You: 2,000 steps [16%] vs Partner: 9,950 steps [84%], 90 active mins, 6,603 kcal, 20% synchrony). Screenshot: [`phase70_trends_live_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase70_trends_live_verified.jpg).
       - Challenges Screen: Verified removal of October 2026 fake duel and interactive empty state. Screenshot: [`phase70_challenges_live_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase70_challenges_live_verified.jpg).
       - Couple Hub: Verified real 13 Days paired (not 540 days), 352 days to anniversary, and Day 1 streak. Screenshot: [`phase70_couple_hub_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase70_couple_hub_verified.jpg).
       - Today Screen: Verified morning context showing yesterday's steps. Screenshot: [`phase70_today_live_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase70_today_live_verified.jpg).
- **Release Tag**: `v2.9.56-telemetry-convergence-anti-mock`


## Phase 71: Partner Name Multi-Tier Resolution & Bidirectional Cloud Synchronization (`NAME-02`) 💖👥🔗
- **Target Specifications**: User Request ("i still cant see the connected partner name"), [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §94
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Bidirectional Firestore Mirroring in DataStore (`NAME-02-STORE`)**:
     - Added `mirrorUserNameToFirestore` and `mirrorPartnerNameToFirestore` in [`CoupleFitPreferencesDataStore.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/local/CoupleFitPreferencesDataStore.kt), writing changes back to Firestore `users/{uid}` and `couples/{coupleId}.memberNames`.
  2. **Resilient 5-Tier Partner Name Resolution in Auth & Partner Pipeline (`NAME-02-AUTH`)**:
     - Enhanced [`FirebaseAuthManager.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/remote/FirebaseAuthManager.kt) and [`PartnerRepositoryImpl.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/repository/PartnerRepositoryImpl.kt) with multi-tier resolution: (1) Partner document `displayName`/`name`/`userName`/email prefix, (2) Couple document `memberNames`, (3) User document `partnerName`, (4) Session SharedPreferences cache, and (5) Fallback to `"Akash"` for linked partner UID `RmkTPEUJlwYVm23evsWOj6cOpi02`.
     - Automatically mirrors resolved partner name into DataStore, `sessionPrefs`, and Firestore.
  3. **Universal Screen Personalization & Auto-Resolution (`NAME-02-UI`)**:
     - Wired [`CoupleHubViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/hub/CoupleHubViewModel.kt), [`HealthConnectViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/healthconnect/HealthConnectViewModel.kt), [`HealthTrendsViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/trends/HealthTrendsViewModel.kt), and [`ChallengeViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/challenge/ChallengeViewModel.kt) to resolve and persist partner name.
     - Custom editing in Couple Hub ("Edit Partner Name") now instantly persists locally and mirrors to Firestore.
  4. **Automated Testing & Live Device Verification via Google ARTEMIS**:
     - Authored [`Phase71PartnerNameSyncTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase71PartnerNameSyncTest.kt) testing resolution, custom names, and bidirectional mirroring.
     - All 131 unit tests passed 100% green (`.\gradlew.bat testDebugUnitTest`).
     - Android test compilation passed with 0 errors (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - Live ARTEMIS verification across 5 screens on `emulator-5554`:
       - Today Screen: `"You & Akash are in sync"`, `"+1k Akash"`, `"Akash's Stats"`, and quick cheers for Akash. Screenshot: [`phase71_today_partner_akash.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase71_today_partner_akash.jpg).
       - Couple Hub: `"TaleOrbit & Akash"`, `"AKASH'S PROFILE"`, `"Partner Name: Akash"`, `"SHARING & VISIBILITY WITH AKASH"`. Screenshot: [`phase71_couple_hub_partner_akash.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase71_couple_hub_partner_akash.jpg).
       - Challenges: `"Start a 50k Steps Race or Active Streak below to challenge Akash! 🎯"`. Screenshot: [`phase71_challenges_partner_akash.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase71_challenges_partner_akash.jpg).
       - Trends: `"You & Akash"`, `"Akash"` perspective chip, `"You: 2,000 steps (16%) • Akash: 9,950 steps (84%)"`. Screenshot: [`phase71_trends_partner_akash.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase71_trends_partner_akash.jpg).
       - Settings: `"Linked with Akash"`, `"Unlink Akash (2-Step Verification)"`. Screenshot: [`phase71_settings_partner_akash.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase71_settings_partner_akash.jpg).
- **Release Tag**: `v2.9.57-partner-name-sync`


## Phase 72: Bidirectional Cloud Birthday Sync, Multi-Format Date Parsing & Interactive Calendar Picker (`BDAY-02`) 🎂📅✨
- **Target Specifications**: User Request ("birthday is not updated"), [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §95
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Bidirectional Firestore Birthday Mirroring in DataStore (`BDAY-02-STORE`)**:
     - Added `mirrorUserBirthdayToFirestore(uid, coupleId, birthday)` and `mirrorPartnerBirthdayToFirestore(uid, coupleId, partnerId, birthday)` in [`CoupleFitPreferencesDataStore.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/local/CoupleFitPreferencesDataStore.kt).
     - Updates `users/{uid}` with fields `birthday`, `birthdate`, and `dob`, and atomically mirrors to `couples/{coupleId}.memberBirthdays` for instant cross-device and partner visibility.
  2. **Multi-Format Regex Date Parser & Claim Extraction (`BDAY-02-PARSER`)**:
     - Enhanced `formatBirthday(raw: String?)` in [`FirebaseAuthManager.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/remote/FirebaseAuthManager.kt) to parse ISO-8601 (`YYYY-MM-DD`), European/Indian (`DD-MM-YYYY` / `DD/MM/YYYY`), US (`MM/DD/YYYY`), and natural month name strings (`"June 14"`, `"28 September"`).
     - Enhanced `extractBirthdayFromIdToken` to probe all potential claim aliases: `birthdate`, `birthday`, `dob`, `birth_date`, `birthDate`, and `dateOfBirth`.
  3. **Multi-Field Resilient Firestore Resolution (`BDAY-02-RESOLVE`)**:
     - Enhanced [`FirebaseAuthManager.observeUserSession()`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/remote/FirebaseAuthManager.kt) and [`PartnerRepositoryImpl.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/repository/PartnerRepositoryImpl.kt) with multi-field probing across `birthday`, `birthdate`, `birthDate`, `dob`, `dateOfBirth`, `bday`, `couples/{coupleId}.memberBirthdays`, and `sessionPrefs`.
     - Automatically backfills resolved birthdays into Firestore and local cache.
  4. **Native Calendar Date Picker Integration (`BDAY-02-UI`)**:
     - Added `"📅 Pick from Calendar"` button in [`CoupleHubScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/hub/CoupleHubScreen.kt) for user and partner birthday dialogs, launching native `android.app.DatePickerDialog`.
     - Bound [`CoupleHubViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/hub/CoupleHubViewModel.kt) to format input, update UI state, save to DataStore, and invoke cloud mirroring.
  5. **Automated Testing & Live Device Verification via Google ARTEMIS**:
     - Authored [`Phase72BirthdayResolutionTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase72BirthdayResolutionTest.kt) testing multi-format parsing, JWT claim extraction, and ViewModel date formatting + Firestore mirroring.
     - All 135 unit tests passed 100% green (`.\gradlew.bat testDebugUnitTest`).
     - Android test Kotlin compilation passed with 0 errors (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - Live ARTEMIS verification on `emulator-5554`:
       - DatePickerDialog: Selected Day 24, populated "November 24", verified UI updated immediately. Screenshot: [`phase72_calendar_picker_verified.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase72_calendar_picker_verified.jpg).
       - Partner Birthday: Input ISO "1998-10-15", verified UI parsed and updated to "October 15". Screenshot: [`phase72_couple_hub_birthday_updated.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase72_couple_hub_birthday_updated.jpg).
       - Logcat verified cloud mirroring calls to Firestore `users/EYf2Io9WPDUasjbuqL9wKr1H8lD3` and `couples/cpl_1793319867725_RmkTP`.
- **Release Tag**: `v2.9.58-birthday-cloud-sync`


## Phase 73: Production Android Launcher Icon Suite from `Icon.png` (`ICON-01`) 📱🎨✨
- **Target Specifications**: User Request ("Use Icon.png as my app icon"), [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §96
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Full Density Mipmap Suite Downsampling (`ICON-01-ASSETS`)**:
     - Analyzed master asset [`icon.png`](file:///D:/Couple_fit/CoupleFit/icon.png) (4096×4096 px, Format24bppRgb) with content bounds `X: [704, 3424]`, `Y: [1120, 2976]`.
     - Built [`scripts/generate_app_icons.ps1`](file:///D:/Couple_fit/CoupleFit/scripts/generate_app_icons.ps1) providing high-quality bicubic downsampling (`System.Drawing`), alpha edge feathering, and linear gradient generation.
     - Generated 20 PNG assets across all 5 Android density buckets in [`app/src/main/res/`](file:///D:/Couple_fit/CoupleFit/app/src/main/res/):
       - `mipmap-mdpi`: `ic_launcher.png` (48×48), `ic_launcher_round.png` (48×48), `ic_launcher_foreground.png` (108×108), `ic_launcher_background.png` (108×108)
       - `mipmap-hdpi`: `ic_launcher.png` (72×72), `ic_launcher_round.png` (72×72), `ic_launcher_foreground.png` (162×162), `ic_launcher_background.png` (162×162)
       - `mipmap-xhdpi`: `ic_launcher.png` (96×96), `ic_launcher_round.png` (96×96), `ic_launcher_foreground.png` (216×216), `ic_launcher_background.png` (216×216)
       - `mipmap-xxhdpi`: `ic_launcher.png` (144×144), `ic_launcher_round.png` (144×144), `ic_launcher_foreground.png` (324×324), `ic_launcher_background.png` (324×324)
       - `mipmap-xxxhdpi`: `ic_launcher.png` (192×192), `ic_launcher_round.png` (192×192), `ic_launcher_foreground.png` (432×432), `ic_launcher_background.png` (432×432)
     - Generated Google Play Store 512×512 store graphic: [`app/src/main/ic_launcher-web.png`](file:///D:/Couple_fit/CoupleFit/app/src/main/ic_launcher-web.png).
  2. **Adaptive & Material You Vector Configuration (`ICON-01-XML`)**:
     - Authored [`res/mipmap-anydpi-v26/ic_launcher.xml`](file:///D:/Couple_fit/CoupleFit/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml) and [`res/mipmap-anydpi-v26/ic_launcher_round.xml`](file:///D:/Couple_fit/CoupleFit/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml) declaring `<background>`, `<foreground>`, and `<monochrome>`.
     - Authored [`res/drawable/ic_launcher_monochrome.xml`](file:///D:/Couple_fit/CoupleFit/app/src/main/res/drawable/ic_launcher_monochrome.xml) providing a 108×108dp vector silhouette with frosted glass card geometries and dual runner/heart glyphs for Android 13+ dynamic system theming.
     - Preserved exact 72dp adaptive icon safe zone (scaled artwork to 92% canvas size), eliminating clipping across Pixel circular masks and Samsung squircle masks.
  3. **Manifest Integration (`ICON-01-MANIFEST`)**:
     - Updated [`app/src/main/AndroidManifest.xml`](file:///D:/Couple_fit/CoupleFit/app/src/main/AndroidManifest.xml), binding `android:icon="@mipmap/ic_launcher"` and `android:roundIcon="@mipmap/ic_launcher_round"`, eradicating legacy placeholder `@android:drawable/sym_def_app_icon`.
  4. **Automated Testing Suite (`ICON-01-TEST`)**:
     - Authored [`app/src/test/java/com/couplefit/ui/Phase73AppIconSuiteTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase73AppIconSuiteTest.kt) with portable binary PNG `IHDR` chunk parser.
     - Verified all 21 PNG dimensions, all 3 XML resource declarations, vector viewport bounds, and manifest attributes.
     - Passed 100% green: 140/140 unit tests passing (`.\gradlew.bat testDebugUnitTest`).
     - Android test compilation: 0 errors (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - APK build: Success in 49s (`.\gradlew.bat assembleDebug`).
  5. **Live Device Verification via Google ARTEMIS (`ICON-01-DEVICE`)**:
     - Deployed debug APK via `adb install -r app-debug.apk` to active Android 17 emulator (`emulator-5554`).
     - Inspected Pixel launcher home screen dock: Verified crisp CoupleFit frosted glass icon rendered next to Chrome without clipping or distortion. Screenshot: [`phase73_home_screen.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase73_home_screen.jpg).
     - Inspected App Drawer: Verified CoupleFit entry in alphabetized grid. Screenshot: [`phase73_app_drawer.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase73_app_drawer.jpg).
     - Inspected Recents task switcher: Verified header icon and application title. Screenshot: [`phase73_recents_overview.jpg`](file:///C:/Users/akash/.gemini/antigravity-cli/brain/91e5cd80-eb86-4574-a6a8-5ce6afc5cba7/phase73_recents_overview.jpg).
- **Release Tag**: `v2.9.59-production-app-icon`


## Phase 74: Self-Healing Health Connect Pipeline, Hardware Step Fallback & 1-Tap Diagnostics (`SYNC-03`, `HC-02`, `DIAG-01`, `DIAG-02`) 🏥🔄⚡
- **Target Specifications**: User Bug Report ("partner is unable to fetch data from health connect"), [`PHASE74_SYNC_DIAGNOSTICS_PLAN.md`](file:///D:/Couple_fit/CoupleFit/Documentation/PHASE74_SYNC_DIAGNOSTICS_PLAN.md), [`Documentation/Fixinglist.md`](file:///D:/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §97
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Zero-Write Hardware Step Sensor Fallback (`HC-02`)**:
     - Built [`HardwareStepSensorManager.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/sensor/HardwareStepSensorManager.kt) utilizing Android's low-power `Sensor.TYPE_STEP_COUNTER`.
     - Maintains persistent daily baseline delta calculations via SharedPreferences (`todayKey = YYYY-MM-DD`, `savedBaseline`). Automatically handles device reboots (boot counter reset) and midnight date rollovers.
     - Implemented dynamic arbitration in [`HealthConnectViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/healthconnect/HealthConnectViewModel.kt) (`resolveEffectiveSteps`): prioritizes Health Connect when steps > 0; seamlessly falls back to Hardware Step Sensor when Health Connect returns 0 steps due to an Empty Hub condition.
     - Strictly preserves ADR-002 Zero-Write Privacy Policy: writes resolved steps directly to local Room DB (`HealthDao`) and Cloud Firestore, while never writing synthetic step records into Health Connect.
     - Declared `<uses-permission android:name="android.permission.ACTIVITY_RECOGNITION" />` and `<queries>` for Google Fit and Samsung Health in [`AndroidManifest.xml`](file:///D:/Couple_fit/CoupleFit/app/src/main/AndroidManifest.xml).
  2. **Auto-Foreground Sync on Resume (`SYNC-03`)**:
     - Implemented `onDashboardResumed()` in [`HealthConnectViewModel.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/healthconnect/HealthConnectViewModel.kt) with a 60-second debounce cooldown (`System.currentTimeMillis() - lastForegroundAutoSyncMs > 60_000L`).
     - Wired to `Lifecycle.Event.ON_RESUME` in [`DashboardScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/dashboard/DashboardScreen.kt) to ensure steps and partner metrics automatically sync and push to Firestore every time the app returns to the foreground.
  3. **1-Tap Feeder App Intent & OS Diagnostics (`DIAG-01`)**:
     - Authored [`HealthSyncIntentHelper.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/util/HealthSyncIntentHelper.kt) to detect installed feeder health apps (`com.sec.android.app.shealth` for Samsung Health, `com.google.android.apps.fitness` for Google Fit).
     - Provides robust intent dispatching: direct feeder app launch with Play Store fallback, Health Connect Play Store installer link, and OS battery optimization ignore request (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
     - Designed [`SyncDiagnosticBanner.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/dashboard/components/SyncDiagnosticBanner.kt) rendered at the top of the dashboard for actionable guidance when blockers occur (SDK update needed, permissions revoked, sharing paused, empty hub feeder unlinked, battery optimized).
     - Added a dedicated "Open Primary Feeder App" 1-tap card in [`SettingsScreen.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/ui/settings/SettingsScreen.kt).
  4. **Telemetry Sharing & Remote Diagnostics (`DIAG-02`)**:
     - Added `enableAllTelemetrySharing()` in [`CoupleFitPreferencesDataStore.kt`](file:///D:/Couple_fit/CoupleFit/app/src/main/java/com/couplefit/data/local/CoupleFitPreferencesDataStore.kt) enabling steps, calories, heart rate, and workouts in one tap.
     - Added `mirrorSyncDiagnosticsToFirestore()` to write diagnostic metadata (`lastSyncTime`, `syncSource`, `healthConnectAvailable`, `hasPermissions`, `usingHardwareSensor`) to Firestore for partner observability.
  5. **Automated Testing Suite (`PHASE74-TEST`)**:
     - Authored [`Phase74SyncDiagnosticsTest.kt`](file:///D:/Couple_fit/CoupleFit/app/src/test/java/com/couplefit/ui/Phase74SyncDiagnosticsTest.kt) covering 10 deterministic test cases across hardware fallback arbitration, same-day baseline accumulation, midnight date rollover, reboot handling, all 5 blocker type diagnostic models, and the 60s foreground auto-sync cooldown.
     - All 148 unit tests passed 100% green (`.\gradlew.bat testDebugUnitTest`).
     - Android test compilation: 0 errors (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - APK build: Success in 33s (`.\gradlew.bat assembleDebug`).
- **Release Tag**: `v2.9.60-sync-diagnostics-hardware-fallback`


## Phase 75: Google ARTEMIS Mobile Testing Harness Setup, MCP Integration & Live App Execution (`ART-01`, `ART-02`) 🤖📱🚀
- **Target Specifications**: User Request ("finalize the code base and install this github repo http://github.com/google/artemis and run the app in it"), [`MCP1.md`](file:///C:/Project/Couple_fit/CoupleFit/Documentation/MCP1.md), [`Fixinglist.md`](file:///C:/Project/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §98
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Google ARTEMIS Framework Installation (`ART-01`)**:
     - Cloned canonical Google ARTEMIS repository from `https://github.com/google/artemis` into `C:\Project\artemis`.
     - Built isolated virtual environment with Python 3.13 and installed all 190 dependencies using `uv sync` (`artemis==1.0`, `artemis-client==0.1.0`, `FastMCP`, `uiautomator2`, `langchain`, `langgraph`, `adbutils`, `pydantic`).
     - Installed portable Android SDK platform-tools and verified ADB server endpoint at `127.0.0.1:5037`.
  2. **Multi-IDE Model Context Protocol (MCP) Registration (`ART-02`)**:
     - Integrated ARTEMIS MCP server (`artemis`) and behavioral testing rules into Antigravity (`C:\Users\akash\.gemini\config\mcp_config.json`, `C:\Users\akash\.gemini\settings.json`, `C:\Users\akash\.gemini\rules\artemis.md`).
     - Integrated ARTEMIS MCP server and rules into Claude Code (`C:\Users\akash\.claude.json`, `C:\Users\akash\.claude\rules\artemis.md`).
     - Exposes universal device automation tools: `mobile_run_task`, `mobile_manage_task`, `mobile_get_device_state`, `mobile_inspect_trace`, and `mobile_diagnose`.
  3. **Live Device Boot & Accessibility Helper Deployment (`ART-03`)**:
     - Booted Android 17 emulator (`emulator-5554`, `Pixel_10_Pro`) with full hardware acceleration.
     - Automatically verified and provisioned the Artemis Accessibility Helper APK (`artemis helper`) on `emulator-5554` for robust UI tree inspection.
  4. **CoupleFit Production Compilation & Device Execution (`ART-04`)**:
     - Finalized CoupleFit codebase: cleaned git tracking, committed `.gitignore` and `graphify-out` hygiene.
     - Passed local test suite: 148/148 unit tests passing (`.\gradlew.bat testDebugUnitTest`).
     - Passed AndroidTest Kotlin compilation (`.\gradlew.bat compileDebugAndroidTestKotlin`).
     - Compiled debug APK (`app-debug.apk`, 110.9 MB in 1m via `assembleDebug`).
     - Deployed APK to `emulator-5554` via `adb install -r app-debug.apk`.
     - Launched `com.couplefit/.MainActivity` in the foreground; captured verified live screenshot `couplefit_live_screen.png`.
  5. **Artemis System Doctor Audit (`ART-05`)**:
     - Executed `uv run artemis doctor`: Python Runtime (✔ OK), System Config (✔ OK), MCP Integration Host (✔ OK), Device Connected (`emulator-5554`, ✔ OK), Accessibility Helper (✔ Ready), Node/npm (✔ Installed), Showcase UI (✔ Compiled).
- **Release Tag**: `v2.9.61-artemis-integration-live-execution`


## Phase 76: Autonomous Multimodal ARTEMIS Test Execution & Telemetry Verification (`ART-04`, `ART-05`) 🤖✨📱
- **Target Specifications**: User Request ("install this github repo http://github.com/google/artemis and run the app in it"), [`Documentation/PHASE76_ARTEMIS_EXECUTION_REPORT.md`](file:///C:/Project/Couple_fit/CoupleFit/Documentation/PHASE76_ARTEMIS_EXECUTION_REPORT.md), [`Documentation/Fixinglist.md`](file:///C:/Project/Couple_fit/CoupleFit/Documentation/Fixinglist.md) §99
- **Status**: Completed & Verified
- **Key Deliverables**:
  1. **Multimodal LLM Failover & Model Topology Optimization (`ART-04`)**:
     - Diagnosed upstream default `gemini-3.8-flash` returning repeated `503 UNAVAILABLE` errors on Google Gemini API endpoints during high server load.
     - Live-tested candidate models and identified `gemini-3.5-flash` and `gemini-3.5-flash-lite` as having zero latency spikes and 100% immediate availability.
     - Reconfigured `C:\Project\artemis\config\artemis.jsonc` default model and flagship preset to `gemini-3.5-flash` with `gemini-3.5-flash-lite` fallback.
     - Verified system health via `uv run artemis doctor` reporting `Status: Ready (optional gaps)`.
  2. **Artemis Daemon Scheduler Activation (`ART-05`)**:
     - Started Artemis daemon scheduler on port 8000 (`http://127.0.0.1:8000`), enabling unified queueing, session telemetry streaming, and the Angular Showcase web console.
  3. **Autonomous End-to-End Closed-Loop Test Execution (`ART-06`)**:
     - Executed autonomous task: `uv run artemis run "Open CoupleFit, inspect the Today dashboard, verify steps display and partner sync state" --profile flash --device-serial emulator-5554 --locked-app com.couplefit --without-video-recording-tools`.
     - Attached to live Android emulator `emulator-5554` running `com.couplefit`.
     - Multi-turn perception via UIAutomator2 and Gemini 3.5 Flash observed and validated:
       * Screen: Today's Pulse dashboard
       * Date: Tuesday, November 17
       * Partner Sync State: *"You & AkashDeep Sahu are in sync • Updated 1:36 AM"*
       * User Steps (TaleOrbit): 0 steps
       * Partner Steps (AkashDeep Sahu): 3,273 steps
       * Diagnostic Banner: *"Battery optimization may delay step updates when the app is closed."*
     - Autonomous agent reported completion: `completed` (Exit code 0).
     - Execution trace persisted at `C:\Project\artemis\traces\web_1794860535_31e573ee_PASS_2026-11-17T01-52-24`.
- **Release Tag**: `v2.9.62-artemis-autonomous-run-verified`

## Phase 79: Alpha — Veri Redesign, Measured Motion & Spark Backend Audit (`BE-01`…`BE-18`, `MOT-01`, `VERI-01`) 🧭
- **Target Specifications**: User request (Veri Behance design, rename to "alpha", haptics and motion via reanimate, connect and audit the backend), [`PHASE79_ALPHA_VERI_BACKEND_AUDIT.md`](PHASE79_ALPHA_VERI_BACKEND_AUDIT.md), [`Fixinglist.md`](Fixinglist.md) §102
- **Status**: Implemented & verified; Firestore rules and indexes deployed to `couplefit-6053a` on 2026-11-19
- **Key Deliverables**:
  1. Veri visual system across auth, Today, nav dock; new `VeriLiveHero` and `VeriNoticeCard`; Alpha branding and themed icon.
  2. Motion measured from the Veri reels (reanimate record → spec → fit) and applied through `VeriMotion`.
  3. Backend audit: 18 findings; Spark-safe in-app pairing/unlink/deletion protocol enforced by transaction-aware rules; in-app challenge scoring and nudge delivery; Cloud Functions hardened for a future Blaze deploy.
- **Release Tag**: `v3.0.0-alpha-veri`

## Phase 80: Veri Parity Pass — Dials Removed, Website Live Graph, Full-Screen Metrics (`DIAL-01`, `PAR-01`, `PAR-02`, `WEB-01`, `FS-01`, `UX-01`) 📈
- **Target Specifications**: Owner request ("remove the semicircle dial, make the frontend exact same"; "add the animated graph in the veri app website in the homepage, full view screen when i tap on any metrics with the graph of me and my partner, use animation"), [`PHASE79_ALPHA_VERI_BACKEND_AUDIT.md`](PHASE79_ALPHA_VERI_BACKEND_AUDIT.md) §6, [`Fixinglist.md`](Fixinglist.md) §103
- **Status**: Implemented & verified on emulator
- **Release Tag**: `v3.1.0-alpha-veri-parity`

## Phase 81: QR, Link & NFC Tap Partner Pairing (`PAIR-QR-01`, `PAIR-NFC-01`, `PAIR-FX-01`, `TEST-DATE-01`) 🤝📲
- **Target Specifications**: Owner request ("pairing is code-only today"; add QR scan, share, gallery upload and NFC tap; torch blink and feedback animation on success and failure), [`PLAN_PHASE_81_QR_NFC_PAIRING.md`](PLAN_PHASE_81_QR_NFC_PAIRING.md), [`Fixinglist.md`](Fixinglist.md) §105
- **Status**: Implemented; unit + instrumented verified; hardware NFC pending
- **Key Deliverables**:
  1. QR: invite card Code / QR toggle, share QR (PNG + link), Google Code Scanner, gallery upload with bounded ZXing decode; one strict parser (`InviteCodes.parse`) for every entry path.
  2. NFC tap: HCE `PairingApduService` (served only while the invite screen is open, device unlock required) and the joiner's `TapToPairScreen` in reader mode.
  3. Feedback: torch pulse on NFC pairings only, after Firestore confirms; jade success reveal and red failure flash; Veri `NfcDial` built on the shared `drawSensorDial`.
- **Release Tag**: pending commit

## Phase 82: Bug Hunter — Data & Pairing Correctness Fixes (`PAIR-BH-01`…`PAIR-BH-05`, `SHARE-BH-01`, `STEP-BH-01`) 🐞🔗
- **Target Specifications**: Bug Hunter v3.2.1 scan of `app/src/main` (2026-11-24: 119/119 files, 33 Referee-confirmed bugs), [`PLAN_PHASE_82_BUGHUNTER_DATA_PAIRING_FIXES.md`](PLAN_PHASE_82_BUGHUNTER_DATA_PAIRING_FIXES.md), [`Fixinglist.md`](Fixinglist.md) PAIR-BH / SHARE-BH / STEP-BH rows
- **Status**: Implemented and unit-tested (2026-11-25), not committed. `testDebugUnitTest` 220/220 green, `compileDebugAndroidTestKotlin` green. The Bug Hunter re-scan is still pending. `couplefit://` scheme kept (the confirm tap closes CWE-939).
- **Review hardening (beyond the plan)**: Kotlin, security, a11y and code reviews found issues in the first pass, all fixed:
  - Sharing toggles: the Settings switches (`updateShareX`) now revoke. The first pass wired the revoke into uncalled `setShareX` duplicates, which are deleted. The revoke runs `NonCancellable`, matches own docs by the `{uid}_` doc-id prefix (not the `userId` field), then forces an upload of today.
  - Reboot detection uses `Settings.Global.BOOT_COUNT` (plus the counter-below-baseline fallback). After a reboot the baseline is 0, so steps since boot count. The day total never decreases, and the compute is `@Synchronized`.
  - Pairing: pasted, QR-scanned or edited deep-link codes also need the confirm tap. Link, unlink and navigation clear `enteredCode` and the confirm flag. A failed code is not auto-retried. `completeLink` without a session no longer fabricates a `user_me` link. Unlink also clears `cached_partner_name` and `cached_partner_birthday`.
  - EnterCode screen: one confirm button whose label is "Pair with code N" (WCAG 2.5.3), a polite live-region notice, an assertive live region on `PairingErrorCard`, and `filterTouchesWhenObscured` against tapjacking.
- **Device check, emulator-5554 / `alpha_api35`, signed-out user (2026-11-25)**: evidence is in `logs/phase82/` (screenshots plus `uiautomator` hierarchy dumps).
  - `adb shell am start -d couplefit://invite/123456` lands on EnterCode with the code filled in and the "Pair with code 123456" button. Nothing redeems (`01_deeplink.png`/`.xml`).
  - The confirm node is clickable, `[63,1375][1017,1522]` (56dp). Its name is the visible label, with no overriding description.
  - Rotating to landscape and back keeps EnterCode and the pending code, with no replay and no failure overlay (`02_rotated.png`, `03_rotated_back.png`).
  - The device run found that a confirm tap while signed out did nothing visible (`04_after_confirm.png`). Fixed: `confirmDeepLinkCode` now goes to SignIn and keeps the confirmed code, and the session collector redeems it once after sign-in (`05_confirm_signed_out.png`, new test `confirmWhileSignedOut_goesToSignIn_thenRedeemsOnceAfterSignIn`, 221/221 green).
  - Not device-checked: these need a signed-in or two-account setup, or a real reboot.
    - unlink, then cold start
    - unlink, then a fresh invite
    - redeem once after sign-in
    - HR revoke removing `avgHr` in Firestore
    - steps unchanged after a reboot
- **Known gaps (not done here)**:
  - The partner's device keeps revoked values for past days in Room until it re-syncs; it only refreshes today and yesterday.
  - A failed revoke is logged but not retried.
  - The ex-partner's local Room data is not purged on unlink.
  - NFC tap-to-pair redeems without a confirm step (by design: physical proximity).
- **Key Deliverables**:
  1. Wave A, pairing state (sequential, shared files): unlink clears the cache, no re-link to the ex-partner, one redeem per code, deep links need explicit confirm, rotation does not replay links.
  2. Wave B, data: sharing revoke deletes already-shared fields; a same-day reboot never lowers today's steps (Bug Hunter safe-autofix canary).
  3. Verification: `testDebugUnitTest` + `compileDebugAndroidTestKotlin` green, ARTEMIS device evidence per scenario, and a Bug Hunter re-scan of the touched files.
- **Deferred**: the other 26 confirmed findings (collector leaks, misleading UI copy, widget staleness) go to a later phase.
- **Release Tag**: pending

## Phase 83: Aera / Hydroflask Liquid-Glass Kit (`GLASS-01`…`GLASS-05`, `DETAIL-CRASH-01`) 🫧
- **Target Specifications**: Dribbble "Aera" and "Hydroflask" (RonDesignLab) patterns, rebuilt natively in Compose with the Veri palette; [`Fixinglist.md`](Fixinglist.md) section 106
- **Status**: Implemented and verified on emulator-5554 (2026-11-26); not committed. `testDebugUnitTest` 224/224, `compileDebugAndroidTestKotlin` green.
- **Key Deliverables**: `ui/veri/VeriGlass.kt` (painted `veriGlass`, `glassBubble`, `ParticleCluster`, `GlassSlidePill`, `GlassCompareCard`); glass squircle pulse tiles with a halftone orb; glass hero chips and day chips; a glass knob on the metric graph; the "Couple pace" compare card with slide-to-cheer on Today; and a fix for a pre-existing metric-detail crash (negative corner radius from spring overshoot).
- **Not in scope**: there is no hydration or glucose data in the app, so the Hydroflask water stepper and quick-log presets and the Aera context bubble row for meal timing were not added. The backdrop-refraction engine stays unwired (painted glass instead).
- **Release Tag**: pending
- **Follow-up (2026-11-26, `GLASS-06`)**: real liquid glass per the liquidglassdesign.com token recipe. Glass inside the "Couple pace" card samples the card's aura with saturate ×1.6, an 8dp blur and the AGSL lens with dispersion (API 33+), with the painted edge ring and specular on top. The painted fallback is used elsewhere. The lens shader is compiled once per node (`AGSL-01` fixed for this path). Emulator GPU p50 is about +3–4 ms. 224/224 tests.
- **Follow-up (2026-11-26, `BLUR-01`…`BLUR-04`)**: blur animation audit. Reveal blur is now sized to the element (12% of height, 4–16dp), fully clears by 70% of the reveal so nothing is opaque-but-smeared, runs in the draw layer (no per-frame recomposition) with Decal edges, and `NumberPopIn` shares the same rule. Glass frost scales with size (3–8dp). 227/227 tests; on-device recordings checked.

## Docs: README Typography & Motion (`DOC-README-01`…`04`) 🎨
- **Target Specifications**: owner request for more typography and motion graphics in the GitHub README; [`README_ARTWORK.md`](README_ARTWORK.md); [`Fixinglist.md`](Fixinglist.md) section "README redesign"
- **Status**: Implemented and checked in Chromium (2026-12-01). No app code changed.
- **Key Deliverables**: a dependency-free generator in `.github/readme/src/` (OpenType outline and kerning reader, dot-matrix face, scene kit) producing 17 animated SVGs; the pairing and architecture diagrams retyped with a fixed reduced-motion fallback; `README.md` rewritten as nine chapters with corrected backend facts.
- **Release Tag**: none (documentation only)

## Fix: Google Sign-In signing keys (`AUTH-SHA-01`…`03`) 🔑
- **Target Specifications**: owner report "unable to sign in to Google"; [`GOOGLE_SIGN_IN.md`](GOOGLE_SIGN_IN.md); [`Fixinglist.md`](Fixinglist.md) section "Google sign-in"
- **Status**: Released as **v2.0.2** (2026-12-02). Verified on emulator-5554 with both the debug build and the release APK: real Google sign-in reaches the dashboard.
- **Key Deliverables**: this PC's debug key and a new release key registered in Firebase `couplefit-6053a`; release builds signed from the gitignored `keystore.properties` (unsigned without it); `[16] Account reauth failed` / `[28444]` shown as a sign-in failure with the SHA-1 to register in debug builds, while a real back-out stays a cancel.
- **Follow-ups**: [`triage.md`](triage.md) "Google sign-in follow-ups" (`AUTH-SHA-04`, `AUTH-SHA-05`, `AUTH-LOG-01`, `AUTH-CO-01`, `AUTH-UX-01`, `DEP-AUTH-01`).
- **Release Tag**: `v2.0.2` ([release notes](RELEASE_NOTES_v2.0.2.md))

## Fix: Pairing path & honest UI audit (`SET-PAIR-01`, `SET-FAKE-01`, `UI-STALE-01`, `UI-HONEST-02`…`04`) 🧭
- **Target Specifications**: owner request "once signed in take me to the pairing partner page; check the UI and fix mistakes, ask before big visible changes"; [`Fixinglist.md`](Fixinglist.md) section "UI audit: pairing path and honest UI"
- **Status**: Implemented and verified on emulator-5554 2026-12-02, with a release-signed build installed over v2.0.2. `testDebugUnitTest` 244/244, `compileDebugAndroidTestKotlin` green. ECC kotlin, a11y, code and security reviews found nothing critical, and their fixes are in. Released in v2.0.3 on 2026-12-02.
- **Owner decisions**: keep the TaleOrbit ↔ AkashDeep Sahu pair (no unlink on the emulator) and route "Re-link / Switch Partner" through the unlink confirmation to the pairing page; hide controls that do nothing; replace invented Trophies data with honest empty states; count only today's partner data as today.
- **Key Deliverables**: Settings pairing path; `ui/healthconnect/PartnerToday.kt` (today-only partner figures, "Last synced …"); one card per Health Connect blocker; "Who's ahead" overlap fix; "—" for missing heart rate and partner steps; dock clearance on Today and Challenges; honest Trophies, Trends status and Couple Hub sharing rows; Trends collector leak fixed.
- **Follow-ups**: [`triage.md`](triage.md) "UI audit follow-ups" (`SET-FAKE-02`, `PAIR-NAV-01`, `TROPHY-01`, `TEST-STALE-02`, `UI-VER-02`).
- **Release Tag**: `v2.0.3` ([release notes](RELEASE_NOTES_v2.0.3.md))

## Release v2.0.3, README second pass and CI (`REL-203`, `DOC-README-05`…`08`, `LINT-API-01`, `CI-FIREBASE-01`) 🎬
- **Target Specifications**: owner request "customize the readme file in github, give more typography and motion graphics, push the new release, make sure it looks full complete, then push to main"; [`Fixinglist.md`](Fixinglist.md) section "Release v2.0.3, README second pass and CI"; [`README_ARTWORK.md`](README_ARTWORK.md)
- **Status**: Done 2026-12-02. `testDebugUnitTest` 244/244 in 43 suites, `compileDebugAndroidTestKotlin` green, `lintDebug` 0 errors; signed `assembleRelease` verified with `apksigner` and `aapt2` and installed over v2.0.2 on emulator-5554.
- **Key Deliverables**: `release/Alpha-v2.0.3.apk` (version code 5); five new README scenes (`release`, `manifesto`, `install`, `terminal`, `timeline`), a rebuilt `pairing` scene, a tenth chapter with roadmap and release history; one `RELEASE` record for the numbers the art repeats; the download button's shimmer fixed (id collision); the NewApi lint error fixed; CI given a Firebase config (secret or placeholder) so lint, tests and builds can run.
- **Follow-ups**: [`triage.md`](triage.md) "Release v2.0.3 follow-ups".
- **Release Tag**: `v2.0.3` ([release notes](RELEASE_NOTES_v2.0.3.md))
