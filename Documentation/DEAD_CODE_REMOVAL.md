# Dead Code Removal: Non-UI Layer

## 1. Summary

| | |
| :--- | :--- |
| Date | 2026-11-19 |
| Branch | `alpha` (uncommitted working-tree change on top of `e170747`) |
| Code diff (`git diff --shortstat`, before the doc edits) | `19 files changed, 564 deletions(-)`, 0 insertions |
| Files deleted | 2: `service/NotificationSystem.kt`, `domain/usecase/GetCoupleDailySnapshotsUseCase.kt` (and the now-empty `domain/usecase/` directory) |
| Scope | `data/`, `domain/`, `di/`, `service/`, `util/` under `app/src/main/java/com/couplefit/` |
| Not touched | No UI/frontend (`ui/**`, `widget/**`, `MainActivity`), test (`app/src/test`, `app/src/androidTest`, `functions/test`), resource (`res/**`), Gradle, manifest or Cloud Functions file. |
| Behaviour | Runtime behaviour unchanged. Every removed symbol had zero callers, or was called only by other dead code removed in the same change (`readSteps` ← `diagnoseHealthConnect`; `syncDailyAggregate`/`observePartnerDailyAggregate` ← `syncWithPartner`, which nothing calls), and no constructor, Room entity, DataStore key name, Remote Config default, Health Connect permission or Firestore path still in use was changed. |

The work ran in two gated passes: A1 (leaf removals) and A2 (the `syncWithPartner` cascade). Each pass had to build green before the next one started.

## 2. Removed

How each item was confirmed dead: `grep -rnw <symbol> app/src` found 0 hits outside the declaration itself, or only hits inside other dead code removed in the same change (the cascade items above). That search covers `main`, `test`, `androidTest` and `AndroidManifest.xml`. No ProGuard rule mentions any removed symbol. The leftover grep in §5 repeats this check after the edits.

### `service/NotificationSystem.kt` (file deleted, -75)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `NotificationSystem` (`@Singleton @Inject`) | Class | Never injected, so Hilt never built it. Its channel IDs `critical_alerts_channel` and `reminders_channel` appear nowhere else. Superseded by `util/NotificationHelper` (`channel_nudges`, `channel_milestones`). | None at runtime. The class was never created, so its `init` never made any channels. One unused Hilt binding is gone. |

### `domain/usecase/GetCoupleDailySnapshotsUseCase.kt` (file deleted, -22; empty `domain/usecase/` removed)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `GetCoupleDailySnapshotsUseCase` | Class | Never injected or constructed. | None at runtime. The repository methods it wrapped (`getMyDailySnapshot`, `getPartnerDailySnapshot`) stay, because `HealthRepositoryImplTest` tests them. |

### `data/model/Models.kt` (-102)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `AuthProvider`, `User`, `ConnectionStatus`, `Couple` | enum / data classes | 0 references. Session and auth models live in `AuthModels.kt`. | None at runtime. They are not Room entities and not Firestore `toObject` targets. |
| `WorkoutSession`, `VitalType`, `VitalReading`, `AlertType`, `CriticalAlert`, `ECGReading`, `StressReading`, `BiometricType`, `BiometricReading`, `CycleLog`, `ReminderStatus`, `Reminder`, plus the `// SENSITIVE DATA` and `// HIGH PRIVACY DATA` comments | enum / data classes | 0 references. | None at runtime. This also removes unused data shapes for sensitive data (ECG, menstrual cycle) that no code stores or syncs. `HealthSnapshot`, `SharingPreferences`, `Challenge*`, `Milestone*` and `import java.util.Date` are kept. |

### `data/local/CoupleFitPreferencesDataStore.kt` (-50)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `getUserName()`, `getPartnerName()` | suspend fun | 0 callers. ViewModels collect `userNameFlow` / `partnerNameFlow` directly (both kept). | None at runtime. |
| `fcmTokenFlow`, `getFcmToken()` | val / suspend fun | 0 callers. | None at runtime. `KEY_FCM_TOKEN` is kept: `saveFcmToken` and `mirrorFcmTokenToFirestore` still write it. |
| `// App Preferences` block: `isDarkTheme`, `setDarkTheme`, `isReduceMotion`, `setReduceMotion`, `isLiquidGlassEnabled`, `setLiquidGlassEnabled` | val / suspend fun | 0 callers. Theme, motion and glass settings live in SharedPreferences `couplefit_prefs` inside `MainActivity`, not in DataStore. The `isDarkTheme` hits in `MainActivity` and the UI are local variables and parameters with the same name, not this property. | None at runtime. |
| `isLinkedConfirmationShown` | val | 0 readers. `setLinkedConfirmationShown` is kept (`AuthViewModel` calls it). | None at runtime. |
| `KEY_DARK_THEME`, `KEY_REDUCE_MOTION`, `KEY_LIQUID_GLASS`, `KEY_BIOMETRIC_LOCK` | `Preferences.Key` constants | Used only by the removed block. `KEY_BIOMETRIC_LOCK` had 0 references. | Removing a key constant does not touch stored data. Any existing values in `couplefit_user_prefs` stay on disk, unread. No migration is needed. |

### `data/healthconnect/HealthConnectManager.kt` (-80)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `hasReadPermissions()` and its KDoc | suspend fun | 0 callers. The app uses `hasAllPermissions`, `hasAnyPermissions` and `getGrantedPermissions`. | None at runtime. |
| `readSteps()` | suspend fun | Its only caller was `diagnoseHealthConnect`. Sync reads steps through the aggregate query (`getAggregatedData`). | None at runtime. |
| `readHeartRatePoints()` | suspend fun | 0 callers. `readHeartRatePointsRaw` (used by `syncViaChangesApi`) is kept. | None at runtime. |
| `diagnoseHealthConnect()` | suspend fun | 0 callers. It only wrote log lines. | None at runtime. |
| `import com.couplefit.ui.components.ChartDataPoint` | import | Used only by `readHeartRatePoints`. | Removes a data→UI layer import. |

`readPermissions` / `permissions` are unchanged, so the Health Connect permission set stays read-only and identical. The `internal constructor(context, testClient)` is kept.

### `data/local/HealthDao.kt` (-7)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `@Transaction updateLocalAfterRemoteSync()` and its comment | DAO default method | 0 callers. `markAsSynced`, the method it wrapped, is kept (tests use it). | Room schema and identity hash unchanged: this is a DAO method, not an entity. `exportSchema = false`, the DB version is unchanged, and the generated `HealthDao_Impl` just loses one wrapper. |
| `import androidx.room.Transaction` | import | Left unused by the deletion above. | None. |

### `data/remote/FirebaseSyncManager.kt` (-89: A1 -5, A2 -84)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `observePartnerSnapshot()` (A1) | fun | 0 callers. The body was an `emptyFlow()` stub. | None at runtime. |
| `syncDailyAggregate()` (A2) | fun | Its only caller was `HealthRepositoryImpl.syncWithPartner(partnerId, date, prefs)`, removed in the same cascade. | None at runtime. It was never reached. |
| `observePartnerDailyAggregate()` (A2) | fun | Its only caller was the same `syncWithPartner` overload. It listened on the legacy `users/{partnerId}/sharedView/{date}` path. Live partner sync is `PartnerRepositoryImpl.listenToPartnerDaily` on `couples/{coupleId}/daily`. | None at runtime. No listener was ever attached. |
| Imports `java.util.Date` (A1); `HealthDailyAggregateEntity`, `PartnerDailyAggregateEntity`, `awaitClose`, `Flow`, `callbackFlow`, `emptyFlow` (A2) | imports | Left unused by the deletions above. | None. |

`prepareDailyAggregatePayload`, `syncHealthSnapshot` and `uploadPayload` are kept (`FirebaseSyncManagerTest` uses them).

### `domain/repository/HealthRepository.kt` (-3) and `data/repository/HealthRepositoryImpl.kt` (-63), both A2

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `syncWithPartner()` and `syncWithPartner(partnerId, date, prefs)` (interface methods, overrides and KDoc) | suspend fun | 0 callers in main, test and androidTest. Real sync calls `SyncRepository.uploadMyDailyAggregate` / `syncOnAppForeground` and `PartnerRepository.syncPartnerDailyFromRemote` directly, from `SyncWorker` and `HealthConnectViewModel`. | None at runtime. They were never called. |
| `scope = CoroutineScope(Dispatchers.IO)` | private val | Used only by `syncWithPartner`. | Removes a never-cancelled scope field that was created with each instance and never used. |
| Imports `SharingPreferences`, `CoroutineScope`, `Dispatchers`, `launch` | imports | Left unused by the deletions above. `Date` is kept (`formatDate` and the snapshot functions use it). | None. |

The constructor is unchanged (see §4 for the parameters that are now unused).

### `util/RemoteConfigManager.kt` (-21)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `dailyStepGoal`, `dailyActiveMinutesGoal`, `dailyCaloriesGoal`, `isChallengesEnabled`, `isGlanceWidgetEnabled`, `isNudgesEnabled`, `nudgeCooldownSeconds` | val getters | 0 references. Only `stepsRaceGoal` and `activeMinutesStreakGoal` are read (`ChallengeViewModel`). | None at runtime. These were getters only. Every `KEY_*` constant and `DEFAULTS` is kept, so `setDefaultsAsync(DEFAULTS)` sends the same map, and the Remote Config template is untouched. |

### `util/NotificationHelper.kt` (-4)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `NOTIFICATION_ID_NUDGE`, `NOTIFICATION_ID_MILESTONE` | private const | 0 references. Both `notify(...)` calls pass a local `notificationId`. | None at runtime. |
| `import com.couplefit.R` | import | Unused. The only resource references are fully qualified `android.R.drawable.*`. | None. |

### `di/FirebaseModule.kt` (-15)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `provideFirebaseAnalytics`, `provideFirebaseCrashlytics`, `provideFirebasePerformance` | `@Provides @Singleton` | No injection site for `FirebaseAnalytics`, `FirebaseCrashlytics` or `FirebasePerformance` anywhere. | Hilt never called these providers, because nothing injected them. Analytics and Crashlytics are still started in `CoupleFitApplication.onCreate` with `getInstance()`. Performance still starts from its own SDK registrar. The Gradle dependencies are unchanged. |

### `domain/repository/SyncRepository.kt` (-6) and `data/repository/SyncRepositoryImpl.kt` (-10)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `getMyDailyAggregateFlow`, `getMyDailyAggregate` (interface methods and overrides) | fun / suspend fun | 0 callers. `BackgroundSyncWorkerTest` mocks `SyncRepository` but never stubs these. | None at runtime. |
| Imports `HealthDailyAggregateEntity`, `Flow` (both files) | imports | Left unused by the deletions above. | None. |

### `domain/repository/PartnerRepository.kt` (-5) and `data/repository/PartnerRepositoryImpl.kt` (-7)

| Symbol | Kind | Why it was dead | Impact |
| :--- | :--- | :--- | :--- |
| `savePartnerDaily` (interface method with KDoc, and its override) | suspend fun | 0 callers. The repository writes through `healthDao.insertPartnerDaily` internally. | None at runtime. |
| Imports `com.google.firebase.Timestamp`, `SetOptions`, `withTimeoutOrNull` | unused imports | `Timestamp` is only used fully qualified (`is com.google.firebase.Timestamp`). The other two have no use at all. | None. |

### Imports only

| File | Removed import | Evidence | Impact |
| :--- | :--- | :--- | :--- |
| `data/model/AuthModels.kt` | `java.util.Date` | No `Date` in the file. | None. |
| `data/local/HealthEntities.kt` | `java.time.Instant` | `Instant` appears only inside a `//` comment. | None. |
| `data/healthconnect/HealthConnectSyncWorker.kt` | `java.time.Instant`, `java.time.temporal.ChronoUnit` | Neither is used in the file. | None. The class itself stays (see §4). |

## 3. Kept after verification

None. A1 and A2 both built and tested green on the first attempt. Nothing had to be restored, and no test or UI file had to change.

## 4. Found but intentionally NOT removed

**Used only by tests** (kept because tests reference them, and the rule is never remove tests):
- `Models.kt`: `Challenge`, `ChallengeType`, `ChallengeStatus`, `Milestone`, `MilestoneType` (SecurityContractTest).
- `FirebaseSyncManager`: `syncHealthSnapshot`, `uploadPayload` (FirebaseSyncManagerTest).
- `HealthDao`: `metricExists`, `getMetrics`, `getUnsyncedMetrics`, `insertPartnerAggregates`, `getPartnerDailyAggregate`, `getPartnerDailyAggregatesHistoryFlow`, `deletePartnerData`, `insertChallenge`, `getChallenge`, `deleteCoupleChallenges`, `markAsSynced`, `insertPartnerAggregate` (FakeHealthDao / HealthDaoTest).
- `DashboardModels`: `stepsDifference`, `myActiveMinutes`, `myAvgHr` (PartnerRepositoryTest).
- `clearPartnerDaily` (PartnerRepositoryTest).
- `HealthRepository`: `getMyDailySnapshot`, `getPartnerDailySnapshot` (HealthRepositoryImplTest).
- `HealthConnectManager` internal test constructor.
- Cloud Functions: `nextRateWindow`, `nudgeCooldownRemaining`, `generateInviteCode`, `scoreChallenge` (scoring.test.ts).

**UI/frontend layer** (not touched, per instruction):
- Composables: `AnimatedGradientBackground` (`ui/components/AnimatedGradientBackground.kt`), `AnimatedChevronIcon` (`ui/components/AnimatedIcons.kt`), `HealthConnectScreen` (`ui/healthconnect/HealthConnectScreen.kt`), private `MedicationRow` (`ui/trends/HealthTrendsScreen.kt`).
- Glass helpers: `LocalRefractionBackdrop`, `glassContentColor()`, `Modifier.liquidGlass` (`ui/glass/LiquidGlass.kt`); `Modifier.liquidRefractionLens` (`ui/glass/LiquidGlassEngine.kt`); `Modifier.appleGlass`, `Modifier.glassModal` (`ui/theme/GlassTokens.kt`); `Modifier.liquiCard` (`ui/theme/LiquiGlassTokens.kt`); `directionalRimBrush()` (`ui/theme/Color.kt`).
- `object AnimationTokens` (`ui/theme/AnimationTokens.kt`).
- `InterFontFamily`, `MaterialTheme.screenTitle`, `MaterialTheme.heroMetricDisplay` (`ui/theme/Type.kt`).
- 27 unused colour tokens in `ui/theme/Color.kt`: `SystemOrangeDark`, `SystemGreenLight`, `SystemGreenDark`, `SystemBlueDark`, `SystemYellowDark`, `SystemPurpleDark`, `SystemYellow`, `SystemPurple`, `ColorWarning`, `BackgroundLight`, `SurfaceDark`*, `SurfaceLight`*, `SeparatorLight`, `SeparatorDark`, `TextTertiaryDark`*, `TextPrimaryLight`*, `TextTertiaryLight`*, `LabelSecondaryLight`, `LabelSecondaryDark`, `StepsGradientStart`/`End`, `ExerciseGradientStart`/`End`, `CaloriesGradientStart`/`End`, `VitalsGradientMidDark`, `VitalsGradientMidLight`. (* referenced only by `TextColorContrastTest`.) `SystemYellow` and `SystemPurple` (the unsuffixed aliases) were found by the planner's declaration scan (scratch output, not committed).
- Test-only UI symbols: `MeshPoint` (MeshGradientTest), `toDashboardUiState` (DashboardUiStateTest, PartnerTelemetrySyncTest).
- `HealthConnectViewModel` injects `healthRepository` but never uses it.

**Deliberately kept for safety:**
- `HealthConnectSyncWorker`: 0 code references, but commit `a4cbf8c` enqueued the unique periodic work `"HealthConnectPeriodicSync"` with `KEEP`, and `f7c7e4e` removed the scheduling without calling `cancelUniqueWork`. On upgraded installs WorkManager still runs it by class name every 15 minutes, so deleting the class would turn a working sync into failing jobs. Safe path: ship `cancelUniqueWork("HealthConnectPeriodicSync")` first, then delete the class in a later release. Already tracked in `triage.md` as `WRK-01`.
- `CoupleLinkManager.cachedInvite`: written but never read, and it sits in live pairing code.
- Unused parameters, where removal means changing a signature: `SyncRepositoryImpl` `context`; `SyncResult.Success.uploadedMetrics`; `SharingPreferences.shareCycle` / `shareMedications`; the `HealthRepositoryImpl` constructor properties left unused after A2 (`firebaseSyncManager`, `authManager`, `syncRepository`, `partnerRepository`); the `data` parameter of `index.ts` `createInvite` / `unlinkCouple` / `deleteUserData` / `evaluateChallengesNow`.
- `FirebaseAuthManager` duplicate instance/companion wrappers (FirebaseAuthManager.kt ~L174–175): not dead. Calls inside the class resolve to these instance members, so deleting them would re-route live sign-in calls to the companion versions. That is a refactor of auth code, not a deletion, so it is out of scope here.
- Gradle dependencies with no code usage: `haze`, `haze-materials`, `compose.ui.text.google.fonts` (+ `res/values/font_certs.xml`), `glance.material3`. Removing a dependency can change the manifest merge and the APK. `profileinstaller` is live through the manifest merge.
- Cloud Functions: nothing dead. `tsconfig` has `noUnusedLocals: true`, and every export is a deployed trigger.

## 5. Verification

| Check | Command | Result |
| :--- | :--- | :--- |
| Baseline (before edits) | `testDebugUnitTest compileDebugAndroidTestKotlin` | `BUILD SUCCESSFUL in 1m 59s`, 41/41 tasks up to date. The cached results summed to 34 suites, **159 tests, 0 failures, 0 errors** |
| After A1 | `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin --console=plain` | `BUILD SUCCESSFUL in 2m 16s`. 159 tests, 0 failures, 0 errors, 0 skipped. All 18 compiler warnings are older ones in untouched files |
| Final (after A2) | `.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug --console=plain` | `BUILD SUCCESSFUL in 1m 3s`, `60 actionable tasks: 17 executed, 43 up-to-date`. `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `:app:testDebugUnitTest`, `:app:packageDebug` and `:app:assembleDebug` all ran. `app-debug.apk` was rebuilt |
| Unit test totals | Sum of `app/build/test-results/testDebugUnitTest/*.xml` (all 34 files rewritten 20:14) | **34 suites, 159 tests, 0 failures, 0 errors, 0 skipped**, the same as the baseline |
| Leftover grep | `grep -rnw -E "NotificationSystem\|GetCoupleDailySnapshotsUseCase\|observePartnerSnapshot\|updateLocalAfterRemoteSync\|hasReadPermissions\|readHeartRatePoints\|diagnoseHealthConnect\|readSteps\|getFcmToken\|fcmTokenFlow\|getUserName\|getPartnerName\|isLinkedConfirmationShown\|setDarkTheme\|isReduceMotion\|setReduceMotion\|isLiquidGlassEnabled\|setLiquidGlassEnabled\|KEY_BIOMETRIC_LOCK\|KEY_DARK_THEME\|KEY_REDUCE_MOTION\|KEY_LIQUID_GLASS\|dailyStepGoal\|isNudgesEnabled\|nudgeCooldownSeconds\|savePartnerDaily\|getMyDailyAggregate\|getMyDailyAggregateFlow\|provideFirebaseAnalytics\|provideFirebaseCrashlytics\|provideFirebasePerformance\|WorkoutSession\|CycleLog\|ECGReading\|syncWithPartner\|syncDailyAggregate\|observePartnerDailyAggregate" app/src` (the full 37-symbol list) | **0 hits** (grep exit 1) |
| Diff contents | `git diff --numstat` | 0 added lines: every change is a deletion |
| Forbidden paths | `git status --short` filtered for `ui/`, `widget/`, `MainActivity`, `res/`, `build.gradle`, `functions/`, `app/src/test`, `app/src/androidTest`, `AndroidManifest` | none |
| Smoke launch | Emulator `alpha_api35` (Android 15): `adb install -r app-debug.apk`, monkey launch, `adb exec-out screencap`, `dumpsys activity`, `logcat` | **Pass.** Welcome screen rendered ([screenshot](assets/dead-code-removal-smoke.png)); "Explore the demo" opened Today's Pulse with "Synced" status ([screenshot](assets/dead-code-removal-smoke-demo.png)); then Challenges, Trends, Couple Hub, Today and Settings were opened. Same process id throughout (no restart), `MainActivity` stayed resumed, and logcat had 0 `FATAL EXCEPTION` / `E AndroidRuntime` lines. ARTEMIS MCP tools were not available in this session, so adb was used for the same checks. |

`git diff --stat` (code only, before the doc edits):

```
 .../data/healthconnect/HealthConnectManager.kt     |  80 ----------------
 .../data/healthconnect/HealthConnectSyncWorker.kt  |   2 -
 .../data/local/CoupleFitPreferencesDataStore.kt    |  50 ----------
 .../java/com/couplefit/data/local/HealthDao.kt     |   7 --
 .../com/couplefit/data/local/HealthEntities.kt     |   1 -
 .../java/com/couplefit/data/model/AuthModels.kt    |   2 -
 .../main/java/com/couplefit/data/model/Models.kt   | 102 ---------------------
 .../couplefit/data/remote/FirebaseSyncManager.kt   |  89 ------------------
 .../data/repository/HealthRepositoryImpl.kt        |  63 -------------
 .../data/repository/PartnerRepositoryImpl.kt       |   7 --
 .../data/repository/SyncRepositoryImpl.kt          |  10 --
 .../main/java/com/couplefit/di/FirebaseModule.kt   |  15 ---
 .../domain/repository/HealthRepository.kt          |   3 -
 .../domain/repository/PartnerRepository.kt         |   5 -
 .../couplefit/domain/repository/SyncRepository.kt  |   6 --
 .../usecase/GetCoupleDailySnapshotsUseCase.kt      |  22 -----
 .../com/couplefit/service/NotificationSystem.kt    |  75 ---------------
 .../java/com/couplefit/util/NotificationHelper.kt  |   4 -
 .../java/com/couplefit/util/RemoteConfigManager.kt |  21 -----
 19 files changed, 564 deletions(-)
```

The doc changes add `Documentation/DEAD_CODE_REMOVAL.md` (new), one section in `Documentation/Fixinglist.md` and one row in `Documentation/INDEX.md`.

Not done:
- Runtime check on a device or emulator: none was attached.
- ARTEMIS run: not available here.

## 6. How to roll back

- **Before commit:** `git restore -- app/src/main/java/com/couplefit` brings back every edited file and both deleted files. For a single file, use `git checkout -- <path>`.
- **After commit:** `git revert <sha>`.
