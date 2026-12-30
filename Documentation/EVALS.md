# Evals

> How Alpha is judged. Alpha has no ML model, so "evals" here means quality gates, the test inventory, edge-case inputs, device verification and review rubrics.
> The Trends review is dated 2026-12-30. The Challenges review is dated 2026-12-29. The full branch review is dated 2026-12-28. Older results retain their original release context. Related: [TASKS.md](TASKS.md) (gaps), [SECURITY.md](SECURITY.md), [DESIGN.md](DESIGN.md).

## 1. Gates (a change is not done until these hold)

| # | Gate | Command (PowerShell, repo root) | Latest recorded evidence |
| :-- | :-- | :-- | :-- |
| 1 | Unit tests | `.\gradlew.bat testDebugUnitTest` | **298 tests, 48 suites, 0 failures, 0 skipped** (2026-12-30) |
| 2 | Instrumented tests compile | `.\gradlew.bat compileDebugAndroidTestKotlin` | Passed on 2026-12-30. See the focused runtime checks below. |
| 3 | Lint | `.\gradlew.bat lintDebug` | 0 errors and 153 warnings on 2026-12-30. |
| 4 | APK builds | `.\gradlew.bat assembleDebug` | Debug and Android test APKs built. Release and signing checks were outside this run. |
| 5 | Functions and rules | Run the local commands below | TypeScript compiled. All 42 tests passed with the Firestore emulator. Node 26.13.1 was available, the target runtime is Node 22. |
| 6 | Device check for anything visible | Use a separate test AVD for instrumented tests. Protect the paired `emulator-5554` installation (see [MEMORY.md](MEMORY.md)). | ARTEMIS captured sign-in on December 30. See the isolated Compose checks below. |
| 7 | CI | `.github/workflows/android.yml` | Pushes and PRs targeting main or master. No CI run requested. |

Rules: never remove or skip a test to get green. Fix the code to match the contract. Record what was **not** verified next to what was.

### Trends and launch · 2026-12-30

The Pixel 10 Pro AVD (`emulator-5554`, API 37) needed a cold boot after Quick Boot stalled. APKs were updated in place with ADB. The first instrumentation process timed out during startup. The final run passed 13 tests in 86 seconds, covering four launch cases, three Trends checks, two Challenges checks and four compact navigation checks. The tests used isolated state. They exercised tap, drag, arrow keys, accessible progress, absent days, individual totals, the Health Connect callback and the dock tint after a theme switch.

ARTEMIS captured the UI hierarchy and screenshot using its UIAutomator2 fallback with cloud OCR disabled. Alpha opened at sign-in. Local evidence is in the ignored `build/trends-preview/` folder. The week and month screenshots use Compose fixtures. No sign-in, guest entry, pairing change or live challenge creation was performed. Real partner data, physical haptics, TalkBack speech and the complete instrumentation suite remain unverified.

### Challenges · 2026-12-29

The debug and instrumentation APKs built with JDK 17. All 296 unit tests passed across 48 suites. Three focused Compose tests passed on `emulator-5554` using in-place APK installs and isolated state. They cover real and empty archive layouts, explicit ties, both scores, tab selection, four presets, confirmation and adjusting a streak to 14 days.

ADB and Compose screenshots and semantics trees replaced unavailable ARTEMIS. The race invitation, active scores, results and setup were checked across dark and light themes. The active card fits at 200% text with the rings hidden. The shared dock clips long labels at this scale (`DOCK-TEXT-01`). The emulator showed sign-in. No sign-in, pairing changes or live challenge writes were performed. Physical haptic feel and a full instrumentation rerun remain unverified.

### Local review · 2026-12-28

The first offline Android pass reused cached tasks. Removing Haze changed dependency resolution and required fetching Compose test and tooling artifacts. The subsequent run executed 69 Gradle tasks. After resource cleanup the final offline run completed 90 tasks, including 30 executed and 60 up to date. JUnit XML reports 296 passing tests in 48 suites. The two new contracts cover read-only health access and resuming step sharing. No coverage percentage was measured.

The design guide and seven Archify views passed Diagram Design’s self-check and geometry checks. Chrome rendered the four wireframes and seven diagrams. All 20 CodeBread stages linked to source ranges. The TypeScript scoring link and a Hilt provider opened in the source viewer. Call links remain inferred. The diorama received file events, incremented its pulse count and paused. A limited local credential-pattern scan of the working tree and index found no matches. This scan does not establish the absence of secrets.

The isolated AlphaAudit emulator on API 37 reached sign-in offline. A screenshot and UI Automator hierarchy showed both Google and guest entry points. The paired installation was untouched. No live sign-in, sharing, NFC or cross-device delivery was exercised.

The first two instrumentation attempts timed out during process startup before any assertions ran. After verifying both APKs on the emulator, all eight launch and DAO tests passed. The subsequent full run included those eight. **51 of 69 passed, 18 failed, none ignored.** A System UI dialog took focus during part of the run.

| Suite | Passed | Failed | First run evidence |
| :-- | --: | --: | :-- |
| Launch, Health DAO, both Settings suites, pairing visuals and update overlay | 43 | 0 | All six suites passed on this AVD. |
| CardSortConvergenceComposeUiTest | 2 | 2 | Hilt host and challenge preview visibility |
| DashboardComposeUiTest | 2 | 1 | Challenge card visibility |
| MedicationDuePillComposeUiTest | 0 | 3 | Dose visibility and touch injection |
| NavigationComposeUiTest | 4 | 12 | Hilt host, design tokens, visibility and input |

After dismissing the dialog, the four affected suites ran again. **The same 18 tests failed out of 26**, so focus alone does not explain the failures. The counts below group each test by its first failure.

- Four tests used a plain ComponentActivity where the screen required Hilt. These paths did not reach their assertions.
- Five expected different design values for the specular tint, synchrony accent or bezel width.
- Three medication tests ran at 23:19 local time, outside the one-hour windows around 08:00, 13:00 and 22:00. The component was hidden and the tests could not find its controls. The dashboard still disables this feature.
- Six other tests failed on card or navigation visibility and semantics. For example, the preview uses “Active challenge” while the test requests “ACTIVE CHALLENGE”. The compact dock describes each tab and selection state while the test searches for “Challenges, Duels and Leaderboards”.

No assertions were removed or skipped. See [verification tasks](TASKS.md#5-verification-release-ci-and-dependencies) for the test host, design and UI work.

### Cobalt Shift verification · 2026-12-22

The Gradle 8.14.9 wrapper built a separate debug preview (`com.couplefit.cobaltcheck`) with temporary Firebase settings. A read-only Pixel 10 Pro emulator on API 37 displayed the sign-in screen. The paired installation was left untouched. This check did not exercise authentication or live sync.

With GPU acceleration, Android reported 183 of 237 frames as janky in a ten-second sample after the lighting optimization. The median frame time was 81 ms. This measures the entire sign-in screen under emulator load. It does not isolate rendering cost or establish performance on a phone. Track follow-up under `PERF-COBALT-01` in [TASKS.md](TASKS.md).

To repeat the visual check, compare the lower-left light at the start, the bright right edge around 3.3 seconds and the dark interval around 4.7 seconds. Watch the transition at eight seconds. Verify both themes and enable Reduce Motion to check that the background and grain stop.

## 2. Unit-test inventory (296 tests, 48 suites)

| Area | Suites (tests) | What they protect |
| :-- | :-- | :-- |
| **Pairing** | `InviteCodesTest` (8), `NfcInviteTest` (12), `QrCodesTest` (4), `AuthViewModelPairingTest` (23), `AuthFlowStateTest` (7), `FirebaseAuthManagerLinkResolverTest` (5), `CoupleLinkManagerSparkTest` (5), `CoupleLinkingSecurityTest` (5) | One strict parser for every input, the NFC APDU protocol, QR encode and decode, the idempotent `completeLink`, the Spark in-app transaction |
| **Security and privacy** | `SecurityContractTest` (7), `Phase6PrivacyAndReadinessTest` (4) | Read-only Health Connect, rules and function contracts. Source checks cover eight TypeScript exports and the steps-only action. Use emulator tests to check Firestore behavior. |
| **Sign-in** | `FirebaseAuthManagerSignInErrorTest` (7) | The message shown for each Google error code |
| **Sync and repositories** | `SyncRepositoryTest` (10), `PartnerRepositoryTest` (11), `HealthRepositoryImplTest` (3), `FirebaseSyncManagerTest` (4), `HealthConnectChangesTest` (3), `BackgroundSyncWorkerTest` (3), `UserDrivenForegroundSyncTest` (3), `Phase74SyncDiagnosticsTest` (15), `PartnerTelemetrySyncTest` (5) | Changes API, upload payloads, revoke, worker retries, diagnostics, partner pulls |
| **Room** | `HealthDaoPartnerTest` (5) | Partner aggregate queries |
| **Honest data** | `PartnerTodayTest` (8), `Phase70TelemetryConvergenceTest` (3), `Phase71PartnerNameSyncTest` (6), `Phase72BirthdayResolutionTest` (4), `DashboardUiStateTest` (2), `HealthDashboardUiStateTest` (4) | Today-only partner data, "—" instead of zero, name and birthday resolution |
| **Challenges and nudges** | `ChallengeScoringTest` (4), `Phase5ChallengesAndObservabilityTest` (5), `Phase4NudgeAndMilestoneTest` (7) | Scoring port matches the server, nudge and milestone rules |
| **Design system** | `VeriMotionBlurTest` (3), `VeriGlassTest` (3), `DotMatrixGlyphTest` (2), `AdaptiveTypographyTest` (4), `ReadableMeasureArchitectureTest` (3), `TextColorContrastTest` (15), `TactileMotionArchitectureTest` (5), `ExpoGlassEffectTest` (5), `MeshGradientTest` (4), `AmbientVideoRegistryTest` (5), `Phase69FeatureRefinementTest` (6), `Phase73AppIconSuiteTest` (5) | Reveal blur maths, glass tokens, type scale, contrast, motion tokens, video registry, icon suite |
| **Settings (Phase 84)** | `SettingsModelTest` (10), plus 7 of the `TextColorContrastTest` cases | Tab order and slide direction, the sharing flags, the sync label ("Synced <time>" today, "Last synced <date>" before, dates relative to now), the tab resize without bounce, the two-row tab bar at large text, the hero's ink core under its text, and the contrast of what Settings draws in both themes (danger red, Delete words, off switch track, tab capsule, label and rim, the title's lead word) |
| **In-app update** | `AppUpdateFeedTest` (10), `HoldToChargeTest` (5), `AppUpdateViewModelTest` (14) | Only a newer, non-draft release with an APK under this repository's `releases/download/` path is offered (numeric version compare, path tricks, size, digest, release-notes link); the haptic tick spacing, the accelerating charge curve, whole percents and each state's copy; launch check, snooze, mandatory, charge to download to ready, errors, a cleared cache, no re-download once ready, and a late progress tick after "Remind me later" |
| **Cobalt Shift** | `CobaltLightTest` (2) | Light values and slope at the loop boundary, opening wash and moving highlight. These tests do not measure device frame rate. |
| **Build** | `BuildVerificationTest` (3) | Version and configuration sanity |

Test names use the old `PhaseNN` prefix for historical reasons. Rename a suite only when it is rewritten.

### Instrumented tests (`app/src/androidTest`, 69 tests in 10 files)

`AlphaLaunchTest`, `HealthDaoTest`, `PairingVisualsComposeUiTest`, `CardSortConvergenceComposeUiTest`, `DashboardComposeUiTest`, `MedicationDuePillComposeUiTest`, `NavigationComposeUiTest`, `SettingsHubComposeUiTest`, `SettingsComponentsUiTest`, `HoldToChargeUpdateOverlayComposeUiTest`.

`HoldToChargeUpdateOverlayComposeUiTest` (14) ran 14 of 14 on `alpha_api35` on 2026-12-09. It covers:

- a full hold, with the badge not moving under the finger; an early release; a quick tap that turns the subtitle Lime;
- TalkBack's action, the Enter key, and a second charge after an error;
- each state's copy and spoken state;
- the mandatory variant;
- measured text contrast (logged under the `UpdateContrast` tag).

It saves a frame per state to `<external files>/update-overlay/`.

See the December 28 review above for the full run and retry. At v2.0.3 only `PairingVisualsComposeUiTest` (6 of 6) was run on the emulator. Phase 84 ran `SettingsHubComposeUiTest` and `SettingsComponentsUiTest` (15 of 15) on `alpha_api35`, with `ANDROID_SERIAL=emulator-5556` and `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`. `NavigationComposeUiTest` is known to fail on a device (`TEST-STALE-02`), and `MedicationDuePillComposeUiTest` covers dead code (`MED-01`).

### Functions tests (`functions/test`)

`rules.test.ts` (Firestore rules, emulator), `scoring.test.ts`, `nudges_and_milestones.test.ts`. From the repository root with Node 22 and a local Firebase CLI, run the following. Plain `npm test` from `functions/` skips the rules suite without a Firestore emulator.

```powershell
npm ci --prefix functions
npm --prefix functions run build
firebase emulators:exec --project alpha-rules-test --only firestore "npm --prefix functions test"
```

The emulator provides isolated fixtures. The contract tests for nudges and milestones include local replicas and do not establish end-to-end delivery.

## 3. Edge cases every change must keep passing

**Invite input** (`InviteCodes.parse`)

| Input | Expected |
| :-- | :-- |
| `123456`, or `  042042\n` (surrounding whitespace is trimmed) | Accepted. A leading zero parses, but real codes never start with 0 (the rules require `^[1-9][0-9]{5}$`), so it is simply not found. |
| `https://couplefit.app/invite/123456`, `couplefit://invite/123456`, each with or without a trailing slash, and either host with `?code=123456` | Accepted |
| `12345`, `1234567`, and the same wrong lengths inside a link | Rejected |
| `Your code is 123456`, `123456 call me`, `12 34 56` | Rejected. Free text containing digits must never auto-redeem. |
| `https://evil.example/invite/123456`, `https://couplefit.app.evil.example/…`, `http://couplefit.app/…`, `https://couplefit.app/other/123456`, `otherapp://invite/123456` | Rejected |
| A link with `utm_*` extras | Rejected today (`PAIR-LINK-01`) |
| A QR whose text is not a code | Rejected, no crash |
| An oversized or hostile gallery image | Bounded decode, no crash |

**Partner data states**

| State | Must show |
| :-- | :-- |
| Partner synced today | The value |
| Partner synced on an earlier date | "Last synced <date>", never added to today's total |
| Partner never synced or metric not shared | "—", never 0 |
| Heart rate missing | "—", never "0 bpm" |
| Date rolls over past midnight while the app is open | Observation restarts on the new day |

**Sync and steps**

| Case | Must happen |
| :-- | :-- |
| Phone and watch both report steps | Counted once (aggregate query) |
| Device reboots | The day's steps never go down |
| Health Connect has no steps | The step sensor fallback is used |
| No network | UI still renders from Room, upload retried later |
| A metric is switched off | It is deleted from past daily docs, not just future ones |

**Pairing transaction**

| Case | Must happen |
| :-- | :-- |
| Redeem your own code | Refused |
| Redeem an expired or already redeemed code | Refused |
| Either person already paired | Refused |
| Third member | Refused by rules |
| App killed after pairing, then restarted | No second celebration, no torch |
| Deep link while typing | Prefill only; confirm required (`PAIR-BH-07` tracks the typed-digits case) |

**In-app update**

| Case | Must happen |
| :-- | :-- |
| Latest release is the same version, older, a draft or a pre-release | Nothing is offered |
| `v2.0.10` against `2.0.9` | Offered (numbers, not text) |
| APK URL outside `github.com/Akashdeepsahu12/Alpha/releases/download/`, or with `..`, `%`, `//`, a query, a fragment, user info or a port | Not offered |
| APK whose signing certificates differ from the installed app's, or whose `versionCode` is not higher | Deleted after download; the user is told it wasn't a genuine Alpha update |
| Download larger than announced, or cut short | Deleted; "The download stopped…", hold to retry |
| "Remind me later" mid-download | The download stops, the file is deleted, and the prompt stays hidden for 24 h even if a progress tick lands late |
| Mandatory release | No "Remind me later", Back does nothing, the release notes stay reachable |
| Android cleared the cache before "Install" | "The download was cleared…", hold to download again |
| Debug build | Never checks |

## 4. Device verification script (emulator or phone)

1. **Cold start** signed in and paired: Today shows, no overlap with the dock, the banner is correct (known flash `UI-FLASH-01`).
2. **Today:** toggle You, Together, Partner. Partner tile reads "Last synced <date>" for old data.
3. **Metric detail:** open each card, scrub the graph, then scroll vertically. Scrolling must not scrub.
4. **Challenges:** create each of the three types. A finished duel appears with its result.
5. **Couple Hub:** the sharing rows match Settings. Turn heart rate on and off.
6. **Trends** shows the current Health Connect state and last sync. Compare Day goals, Week and Month daily readings, and Year monthly totals. Check a measured zero and a missing day separately, then change the perspective and adjust the chart by touch and keyboard.
7. **Settings:** the hero names the partner and the last sync ("Synced <time>" today, "Last synced <date>" before). The four tabs slide, and every visible control works. "Saved" shows after a change even when the page is scrolled. In light theme the selected tab, "Your" and the danger reds read clearly. Switch partner and Unlink ask first (`UNLINK`); do not run them on the shared emulator pair without the owner's yes.
8. **Reduce motion** and **glass off:** the screens still read well.
9. **Font scale 200%** and **TalkBack:** no clipping, every control has a label.
10. **Widget:** add it, sync, and confirm both rings update with the network off.
11. **Pairing screens** with an unpaired account: invite, QR share, scan, gallery, enter code (`UI-VER-02`).
12. **NFC and torch** on two real phones (`PAIR-VER-01`).
13. **In-app update** with a release build and a published newer release (`UPD-VER-01`). Check:
    - the prompt shows at launch;
    - a quick tap teaches the hold; holding charges with ticks, then downloads;
    - "Install" opens Android's installer, and the app updates with its data kept;
    - "Remind me later" hides it until tomorrow;
    - TalkBack double-tap starts it;
    - Reduce motion keeps it usable.

Use ARTEMIS where available (`mobile_get_device_state(view_type="hierarchy")` to inspect the UI tree and bounds, `view_type="screenshot"` for layout and clipping). Save screenshots outside the repo or under `Documentation/assets/` only if the owner wants them kept.

## 5. What has and has not been verified (v2.0.3)

| Verified | Not verified |
| :-- | :-- |
| 244 unit tests green. Instrumented tests compile. | A physical phone |
| This APK installed over v2.0.2 on the emulator, opened signed in, pair intact | TalkBack speech |
| Partner tile shows "Last synced Nov 14". Settings reads "Alpha v2.0.3". | Pairing page after a real unlink (the emulator pair was kept) |
| Google sign-in from a fresh install on the emulator (v2.0.2) | Two-phone NFC and torch (`PAIR-VER-01`) |
| `PairingVisualsComposeUiTest` 6 of 6 on the emulator | Functions tests, and anything on the Blaze plan |
| `apksigner` shows one signer (`CN=CoupleFit Release`, SHA-1 `A1:0D:…:5F:C0`). `aapt2` shows `versionCode 5`, `versionName 2.0.3`. | Performance numbers (none recorded) |

### In-app update (2026-12-09)

| Verified | Not verified |
| :-- | :-- |
| 290 unit tests green in 47 suites. `lintDebug` 0 errors, 179 warnings (unchanged). The instrumented tests compile. | The real flow end to end: v2.1.0 is the first build with the updater, so it needs the next Release, and debug builds never check (`UPD-VER-01`) |
| `HoldToChargeUpdateOverlayComposeUiTest` 14 of 14 on `alpha_api35`. The quick-tap and retry tests were rewritten after the Kotlin review found they could pass without the behaviour. | The `PackageManager` signature check and the installer hand-off on a device (no unit test can reach them) |
| Measured contrast on the card: pill 4.55, subtitle 5.2, "Remind me later" 4.7, release notes 12.8, chips 8.1, error 5.2, badge at full charge 9.0, "Install" on Lime 15.4 (all :1). The pill was 3.99:1 until its glass got a charcoal base. | TalkBack speech, Switch Access, and a hardware keyboard on a real device (semantics and key events are tested; speech is not) |
| Frames of every state, reviewed. They caught the card growing a line mid-hold (fixed: the subtitle keeps two lines, now pinned by a test) and a hard edge where the ring's glow starts (fixed: it fades in). | A physical phone, haptic feel, and the Android 12+ blur behind the dialog (the frames capture the dialog window only) |
| Code, security, Kotlin and accessibility reviews; findings fixed, or listed in `UPD-FOLLOW-01` | `emulator-5554` (not started: the overlay cannot appear in a debug build) |

### Phase 84 Settings redesign (2026-12-04, committed 2026-12-09)

| Verified | Not verified |
| :-- | :-- |
| 261 unit tests green in 44 suites; `lintDebug` 0 errors, 179 warnings; instrumented tests compile | A physical phone |
| `SettingsHubComposeUiTest` and `SettingsComponentsUiTest`, 15 of 15 on `alpha_api35`. The two new checks were each seen failing first (the one-stop check against a deliberately removed `clearAndSetSemantics`). | TalkBack speech (the semantics are tested; speech is not) |
| On `alpha_api35`, in a local demo session: dark and light Settings, the tab capsule, the lead word, the danger reds, the off switch tracks, and "Saved" pinned while scrolled at 200 % text | Settings on `emulator-5554` after the fix pass: after a restart from its quick-boot snapshot the app opens on "Invite your partner" (`EMU-STATE-01`) |
| The first Phase 84 build on `emulator-5554`, before the fix pass: all four tabs, the scroll reset, "Saved", Reduce motion, 130 % and 200 % text | The heartbeat line's 320 ms draw-in frame by frame (this app's Compose animations ignore `animator_duration_scale`) |
| The signed release build installed over v2.0.3 with app data kept | The not-paired hero with a real unpaired account (seen only in the demo session); NFC and torch |

## 6. Review rubrics

**Accessibility** (WCAG 2.2 AA; owner: the `a11y-architect` role)

| Check | Pass |
| :-- | :-- |
| Targets | 44 × 44 dp minimum (48 dp preferred), 8 dp gaps |
| Contrast | 4.5:1 body, 3:1 large text and graphics |
| TalkBack | Role, state and a spoken summary on every control. Headings marked. Live regions for sync and pairing results. |
| Colour | Never the only signal |
| Motion | Reduce-motion honoured everywhere, including blink and pulse |
| Text size | 200% without clipping |

**Motion** (the `motion-reviewer` role uses tiers S, A, B, C, F; this is the project's reading)

| Tier | Meaning |
| :-- | :-- |
| S | Follows `VeriMotion` exactly, holds 60 fps on a mid-range device, full reduce-motion fallback |
| A | Follows the spec, minor frame drops in one place |
| B | Deviates from the spec or lacks a reduce-motion path |
| C | Janky, or allocates in the draw pass |
| F | Blocks input, hides content or breaks under reduce motion |

**Code** (roles `kotlin-reviewer`, `code-reviewer`, `security-reviewer`, `performance-optimizer`): coroutines and Flow lifecycle, Compose state hoisting and recomposition, Room queries, Health Connect stays read-only, rules and Kotlin transaction change together, no allocation or shader build per frame, no `catch (Exception)` that swallows cancellation.

**Visual:** compare against [DESIGN.md](DESIGN.md): tokens only, `AuraCard` and `veriGlass`, You Jade, Partner Magenta, Together Lime, text sharp on glass.

## 7. Performance budgets

No frame-time, startup or battery measurement is recorded in the repository for v2.0.3. Set a baseline before optimising.

| Metric | Target | How to measure |
| :-- | :-- | :-- |
| Frame rate through reveal, glass and scroll | 60 fps, no jank on a mid-range phone | `adb shell dumpsys gfxinfo com.couplefit framestats`, or Android Studio profiler |
| Startup | Set after the first measurement | `adb shell am start -W com.couplefit/.MainActivity` |
| Background cost | Sync every 6 hours only, with a network and battery not low | WorkManager inspector |
| APK size | About 36 MB (37,885,801 bytes at v2.1.0; 37,737,981 at v2.0.3) | `release/Alpha-v2.1.0.apk` |

## 8. Recording a verification run

When closing an item in [TASKS.md](TASKS.md), write in the commit message or the task note: the command or flow run, the device (`emulator-5554` or a model), the build (version or commit), the result, and what was not checked. A task is not "resolved" without evidence (test output, a screenshot, or an `apksigner` or `aapt2` line for a release).
