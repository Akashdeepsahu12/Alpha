# Memory

> Decisions, lessons and gotchas that the code alone does not explain. Read this before changing anything structural.
> Related: [ARCHITECTURE.md](ARCHITECTURE.md) (how it is built), [DESIGN.md](DESIGN.md), [SECURITY.md](SECURITY.md), [TASKS.md](TASKS.md).
> This file is the project's long-term memory. Add a decision when it would surprise a newcomer, and delete one when it is reversed.
> Retired documents are recoverable with `git show f438170:Documentation/<file>.md`. List them with `git ls-tree -r --name-only f438170 Documentation`.

## 1. Architecture decision records

The original decisions date from October 2026. The status column reflects the 2026-12-28 working tree, including changes since 2.2.0.

| ADR | Decision | Alpha status |
| :-- | :-- | :-- |
| **001** | **Use Health Connect for health records.** Avoid direct integrations with vendor SDKs. | Room supplies local history. The hardware sensor can fill missing steps. `HealthSyncIntentHelper` uses package visibility to open Samsung Health or Google Fit as a feeder app. |
| **002** | **Read-only health access and user-controlled sharing.** Never request health `WRITE_*` permissions. | The runtime request covers ten read types, four of which the app consumes. Background access is declared separately (`HC-PERM-01`). Review consent gaps in [Security §4](SECURITY.md#4-authentication-and-sessions). |
| **003** | **Four tabs and a floating dock.** Today, Challenges, Trends, Couple Hub. Content renders full-bleed with 96 dp bottom padding. The dock floats at bottom centre. | **Holds.** The Trends medication schedule is gone (`MED-01`). |
| **004** | **Optical glass without container blur.** Never apply `RenderEffect` to a container with text. Glass is a layered painted material (shadow, tint, curvature, specular rim). Glass is for passive surfaces. Interactive calls to action are solid. | **Principle holds; the recipe changed.** Veri uses `veriGlass` (painted) with optional backdrop-only sampling, 30 dp cards, Paper and Ink solids. |
| **005** | **One global ambient video** hoisted to the root, pausing on stop. | **Superseded.** `VeriAmbientBackground` paints the shared background. The palette now uses Cobalt Bloom. |
| **006** | **Spring physics and heartbeat haptics.** `BounceClick` (instant press, snappy release) and a two-pulse "lub-dub" haptic used only for intimate gestures (cheers, pairing success). | **Holds** (`BounceClick.kt`, `CoupleFitHaptics.kt`). The pill celebration part is dead code (`MED-01`). |
| **007** | **Adaptive layout.** A single centred dashboard column below 840 dp, then master-detail. | `readableMeasure` defaults to 620 dp. The dashboard and Settings use 640 dp explicitly. |
| **008** | **Bilateral single-canvas chart with touch-slop gating.** Both people on one canvas, and vertical scrolling is never consumed by the chart. No third-party chart library. | **Holds** (`InteractiveChart.kt`, `VeriMetricDetail.kt`). Colours are now Jade and Magenta. |
| **009** | **Relational presence over surveillance.** No live GPS. Warm microcopy. A "rest day" that protects streaks. | **Philosophy holds.** The rest-day toggle is not in the code (no match for it in `app/src/main`). |
| **010** | **Simplicity first, surgical changes, formal pruning, goal-driven verification.** | **Holds.** It is why dead code was removed on 2026-11-19 and why dead switches were hidden in v2.0.3. |

### Rejected alternatives (do not reopen without new facts)

| Idea | Why it lost |
| :-- | :-- |
| Samsung Health SDK, Google Fit REST, a hybrid multi-SDK switcher | Vendor lock-in, a retired API, and about 400 lines of accidental complexity |
| `RenderEffect` blur on a card container | Blurs every child, so numbers turn to mush. Also 12 to 18% frame drops on mid-range chips. |
| Flat opaque dark cards | Reverts the look the project exists for |
| Lottie or a GLSL shader loop for the background | Heavier on CPU or battery than a hardware-decoded video |
| Third-party chart library | 4 MB or more, does not match the glass style, awkward haptics |
| A rigid 600 dp two-pane split | Crushes the master pane on a portrait foldable |
| Live location sharing | Battery, privacy and monitoring anxiety |
| "Leave dead code, storage is cheap" and big-bang rewrites | Rot, and regressions in verified flows |

## 2. Alpha-era decisions

| ID | Decision | Why |
| :-- | :-- | :-- |
| **AD-01** | **Spark first.** Maintain direct Firestore paths for pairing, unlinking, cleanup, scoring and nudges. Cloud Functions are optional. | The recorded setup uses Spark. A server-side attempt limit only covers traffic sent to the callable. Review the direct rules before relying on it. |
| **AD-02** | **Pairing uses one atomic Firestore write set.** The app writes the invite, couple and profile pointers together. The rules use `getAfter` and `existsAfter`. Signed-in users can look up individual codes and list their own invites. | A half-written link can leave one person unable to pair. The two-member limit applies per couple. |
| **AD-03** | **Validate every invite input.** `InviteCodes.parse` handles links, QR and gallery payloads. `NfcInvite.parseCodeResponse` validates the NFC response. `redeemCode` normalizes typed digits. | Keep all entry points aligned with the six-digit redemption contract. |
| **AD-04** | **A deep link only prefills.** The user taps to confirm (`codeNeedsConfirmation`). | A hostile link must not pair someone silently (`PAIR-BH-04`, closed `PAIR-SEC-02`). |
| **AD-05** | **NFC uses host card emulation** (AID `F0434F55504C45464954`, `requireDeviceUnlock`). The inviter answers only while the invite screen is started. The result APDU is a hint only. The celebration and the torch fire only after Firestore confirms. | Never celebrate a pairing that did not happen. `AuthViewModel.completeLink` is idempotent so a replay is harmless. |
| **AD-06** | **Partner data is today-only.** An older record reads "Last synced <date>". A missing value reads "—". | v2.0.3 showed a week-old 5,928 steps as "Together today". |
| **AD-07** | **No switches that lie.** A control is hidden until it works end to end. | v2.0.3 hid a sync schedule, notification and units switches, a biometric lock and a data export that did nothing. |
| **AD-08** | **Clients never write challenge progress or milestones.** Progress is derived from both people's daily docs (`ChallengeScoring`). Milestones are server-only. | A client could otherwise award itself a win. |
| **AD-09** | **A reboot can never lower the day's steps.** The step sensor keeps a day offset and baseline. The stored value is `max(existing, hardware)`. | `STEP-BH-01`: the counter resets to 0 on boot. |
| **AD-10** | **Revocation should also remove past values.** `revokeSharedMetric` attempts a backfill over the current couple's daily documents. | Failed revocations need durable retries and the partner's local cache needs reconciliation (`SHARE-BH-02`, `SHARE-BH-03`). |
| **AD-11** | **Veri identity.** You are Jade, your partner is Magenta, together is Lime. Hierarchy comes from size and cream versus grey, not weight. One reveal spec (`VeriMotion`). | One recognisable system across every screen. See [DESIGN.md](DESIGN.md). |
| **AD-12** | **Releases are signed with Alpha's own key, kept outside the repo** (`~/.couplefit/couplefit-release.jks`, `keystore.properties` gitignored). A build never falls back to a debug key. | In v2.0.1 a new dev machine changed the debug key and broke Google sign-in. |
| **AD-13** | **README art is generated** from `.github/readme/src/*.mjs`, with text outlined to vector paths. | GitHub cannot load web fonts. Hand-edited SVGs drift from the source. |
| **AD-14** | **A minimal document set** (2026-12-04): AGENTS, CLAUDE, GEMINI, Cursor rules, Copilot instructions, SKILL, README, PRD, ARCHITECTURE, DESIGN, PLAN, TASKS, MEMORY, PROMPTS, EVALS, SECURITY. About 180 phase plans, reports and release notes were removed. This overrode the old "never delete a Markdown file" rule at the owner's explicit request. | The sprawl was out of date and unreadable. History is in git. |
| **AD-15** | **Settings uses a couple hero and four sliding tabs** (Phase 84, 2026-12-04). The hero is solid Jade, plates use icon tiles and sharing pips retain metric colours. The tab container uses `SpringPhysical`. Older syncs show their date. | The owner chose the direction. Preserve the layout tests. Treat deletion copy as a separate contract that requires evidence for every store. |
| **AD-16** | **Alpha updates itself from GitHub Releases, behind a hold-to-charge prompt** (2026-12-09). Release builds read the latest release of `Akashdeepsahu12/Alpha`, download its attached APK, and install it through Android's installer only if its signing certificates equal the installed app's. Debug builds never check. The prompt's spec asked for a cyan and violet "power" palette with gradient text; it was mapped onto Veri instead: a Jade-to-Lime ring with a Lime tip, Jade and Lime glow fields, a plain Paper headline, the 30 dp card, and only `AnimationTokens` springs (the spec's StiffnessLow pop became `SpringNavigation`). | Alpha ships outside Google Play, so nothing else updates it. The owner chose "Component + update source" and "Veri palette". The signature check, not GitHub, is the trust boundary, so a compromised repository cannot push an installable APK. |
| **AD-17** | **Path launcher icon** (2026-12-17). The chosen G5 mark replaced the cream tile. The original decision removed in-app logos. | The earlier bar-chart concept and two-dot face were rejected. The later launch treatment below is a deliberate exception. |
| **AD-18** | **Skippable Path introduction** (working tree reviewed 2026-12-28). `AlphaLaunch` draws the Path for 2,110 ms, then hands off over 200 ms. Reduce Motion fades for 160 ms. | `MainActivity` bypasses the introduction for pending invites, restored state and disabled system animations. Preserve direct entry and accessibility when editing the launch sequence. |

## 3. Gotchas

**Build and environment**

- Use `.\gradlew.bat` in PowerShell. `cmd /c gradlew.bat` fails with "not recognized".
- Keep local JDK paths out of version control. CI selects JDK 17 using setup-java.
- `assembleRelease` takes about 8 minutes. In CI it skips `uploadCrashlyticsMappingFileRelease`.
- Builds need `app/google-services.json`. CI uses `.github/ci/google-services.placeholder.json` unless the `GOOGLE_SERVICES_JSON` secret is set.
- Pin the Firebase CLI: `npx firebase-tools@13.35.1`.
- Deploy rules and indexes with the Firebase CLI. The `getAfter` rules do nothing until deployed.

**Google sign-in**

- `[16] Account reauth failed` means the signing key's SHA-1 is not registered for the Firebase app. It is not a code bug.
- Historical key fingerprints and registration commands are in [Security §8](SECURITY.md#8-google-sign-in-runbook). Check the current signing report against Firebase before diagnosing a credential failure.
- Upgrading from v2.0.1 to anything newer needs an uninstall because the signing key changed.

**Emulator and devices**

- `emulator-5554` is the `Pixel_10_Pro` AVD. It is signed in as TaleOrbit and paired with AkashDeep Sahu. **Never unlink that pair without an explicit yes.** Test unpaired flows with a second account (`UI-VER-02`).
- `Pixel_10_Pro` always fast-boots from its `default_boot` snapshot, and the restore rolls its disk back to that snapshot. `adb emu kill` stops it without saving the snapshot, while a graceful shutdown (closing the window) saves it. On 2026-12-04 an `emu kill` and a restart brought back the 2026-12-02 install, and the app opened on "Invite your partner" (`EMU-STATE-01`). Do not stop it unless the owner agrees, and never with `emu kill`.
- `alpha_api35` is a separate AVD for instrumented tests. `connectedDebugAndroidTest` uninstalls the app after the run, so never point it at `emulator-5554`. Start `alpha_api35` with `-port 5556`, then run with `ANDROID_SERIAL=emulator-5556` and `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`. Its "Explore the demo" session used to reach Settings with no account and no Firebase writes; that link was removed on 2026-12-16 (`DEMO-01`), so use "Start as guest" (anonymous Firebase sign-in) and Settings → Pair with partner to reach the invite screen.
- Keep an emulator launched from an agent shell in a tracked background task with a long timeout. A detached child may stop when the task ends.
- "Instrumentation run failed due to Process crashed" with 0 tests, plus `ANR in com.couplefit ... failed to complete startup` in logcat, means a starved emulator, not an app bug. Look for a host process hogging the CPU: a stopped background task can leave its `grep` running.
- `MainActivity` reads the system animation scale. At zero it bypasses the Path intro and requests reduced motion. Test this independently of the app preference.
- The emulator has no NFC and no torch, so those paths need two real phones (`PAIR-VER-01`).
- AGSL refraction needs API 33. Guard it in a way lint can see (`LINT-API-01`).

**Code patterns that bit us**

- A `catch (e: Exception)` in suspend code swallows `CancellationException`. Rethrow it first (`AUTH-CO-01`, `CO-CANCEL-02`).
- A Flow collector started in a long-lived scope without cancellation leaks (`TRENDS-LEAK-01`, `VITALS-LEAK-01`).
- A test with a hard-coded date rots. `Phase70TelemetryConvergenceTest` used a fixed pairing date. Make dates relative to now.
- Do not draw or allocate in a draw pass every frame (the shader and `drawSensorDial` cases).
- A UI test that asserts a label drifts silently. `NavigationComposeUiTest` still expects "Trophies & Vault" (`TEST-STALE-02`).
- Rules change twice: in `firestore.rules` and in the Kotlin transaction that must satisfy them. Change both and run `SecurityContractTest` and the functions rules tests.
- `clearAndSetSemantics` children stay in the unmerged test tree, though TalkBack and the merged tree drop them. To test that a child is hidden, assert on the merged parent; for example, no `StateDescription` leaks into a switch row.
- Compose's `Spring.StiffnessMedium` is 1500 and `DampingRatioMediumBouncy` is 0.5 (the `AnimationTokens` KDoc says 400 and 0.7). MediumBouncy overshoots about 16%, so never resize a container on `SpringNavigation`.
- Shared Veri pieces must take light-theme colours from the `ColorScheme`, not fixed cream or `Muted`: the light page is cream too. Measure both schemes in `TextColorContrastTest`.
- A debug build never shows the update prompt (its key cannot update a release install). See the prompt through `HoldToChargeUpdateOverlayComposeUiTest`, which saves a frame per state to `<external files>/update-overlay/` on the device.
- A progress callback from an IO thread can land after the job was cancelled. Write state from it only if the state is still the one it reports on (`AppUpdateViewModel`). Closing a connection to unblock a cancelled read surfaces as an `IOException`, so call `ensureActive()` before mapping a failure to an error.

**Process**

- "Push to main" means `git push alpha-repo alpha:main` (the `Akashdeepsahu12/Alpha` repository).
- Batch visible UI changes into one question to the owner. Small safe fixes just go.
- `firebase.json` selects `functions/`. Keep the Android export contract aligned with `functions/src/index.ts`. The TypeScript build includes both `src/` and `test/`, so the entry point is `lib/src/index.js`.
- A debug sample must never write to Health Connect. Avoid pairing debug fixtures with a real partner. Persisted Room totals can reach a later sync even when a test action itself does not upload them.
