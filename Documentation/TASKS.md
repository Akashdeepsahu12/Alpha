# Tasks

> The single live backlog for Alpha. Last verified against the code on 2026-12-04 (HEAD `f438170`, v2.0.3).
> Context: [PLAN.md](PLAN.md) (roadmap), [SECURITY.md](SECURITY.md) (risks), [EVALS.md](EVALS.md) (how to verify), [MEMORY.md](MEMORY.md) (why things are the way they are).

**How to use this file.** Pick from the top. Keep one row per item. When an item is done, move it to §6 with the date and the commit. Never leave a finished item here. Items marked **(ask)** change something people can see, so batch them into one question to the owner before building.

Priority: **P1** security or data correctness, **P2** correctness, privacy or release, **P3** polish and hygiene.

## 1. Security and privacy

| ID | Pri | Issue | Proposed fix |
| :-- | :-- | :-- | :-- |
| `SPK-01` / `PAIR-SEC-01` | P1 | On the Spark plan the redeem path has no per-user attempt limit, so a 6-digit code can be guessed one lookup at a time during its 24 h life. Closed-app pushes are also unavailable. | Move to Blaze and deploy `functions/` (the server limiter allows 10 attempts per hour). This is the owner's decision (cost). Until then the risk is accepted and documented. |
| `PAIR-BH-06` | P2 | Ex-partner data stays in Room after unlink. | Clear `partnerDaily`, `partner_daily_aggregates` and partner DataStore fields when `unlinkPartner` succeeds. |
| `SHARE-BH-02` | P2 | Past-day values a user stopped sharing stay on the partner's device, because the partner refreshes only today and yesterday. | The partner reconciles the Trends window against the server, or the sharer writes a per-field revoked marker that the partner applies. |
| `SHARE-BH-03` | P2 | A failed `revokeSharedMetric` (offline, a missing doc in a batch) is logged and never retried. | Persist pending revoke fields in DataStore and drain them in `SyncWorker`. |
| `AUTH-LOG-01` | P2 | `FirebaseAuthManager` logs the signed-in email with `Timber.d` (debug builds only). | Drop or mask the email. |
| `PAIR-LOG-01` | P2 | `CoupleLinkManager` logs invite document paths that contain the code. | Log a hash or the last two digits. |
| `PAIR-BH-07` | P2 **(ask)** | A deep link that arrives while the user is typing replaces the typed digits. NFC tap-to-pair has no confirm step. | Keep the typed digits or show a confirm dialog. Optionally confirm NFC codes. |
| `HC-PERM-01` | P3 | The app requests 10 Health Connect read permissions plus background read (`HealthConnectManager.kt:93-102`, manifest). Active calories, distance, exercise sessions, power, speed and sleep are requested but never read anywhere in `app/src/main`; only steps, heart rate, total calories and SpO₂ are. | Request only what the app reads, or read what it asks for. Change `HealthConnectManager.kt` and the manifest together, and update the privacy screen. |
| `BACKUP-01` | P3 | `android:allowBackup="true"`, and both `backup_rules.xml` and `data_extraction_rules.xml` include the entire `sharedpref` domain. That backs up `couplefit_session_cache` (couple id, partner id, partner name and birthday) and every SDK preference file. Room and DataStore files are not backed up. | Include only the files that should survive a restore (probably none), or set `allowBackup="false"`. After a restore on a new phone, the cached partner identity should not outlive the sign-in. |
| `MAN-PERM-01` (was `MAN-SAMSUNG-01`) | P2 | The manifest declares Samsung leftovers that nothing uses, and one restricted permission that is used. (1) `com.samsung.android.providers.context.permission.WRITE_USE_APP_FEATURE_SURVEY` and the Samsung `<queries>`, left from the removed Samsung Health integration. (2) `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, which Google Play restricts. Settings' Background sync "Allow" and `HealthSyncIntentHelper` start `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (this row used to say nothing requests it; that was already wrong before Phase 84). (3) Phase 52 had removed both (1) and (2); they came back later. | Remove (1). For (2), the owner decides: keep it and justify it for Play, or remove it and let "Allow" open the system battery list (the code already falls back to it). Then re-run `SecurityContractTest` and `Phase6PrivacyAndReadinessTest`, and extend the latter so it fails if the manifest gains a permission that is not on an allow-list. |
| `DEL-ACCT-01` | P2 | "Delete my account" (`AuthViewModel.deleteUserData`) deletes the user's Firestore documents and signs out, but the Firebase Auth user and this phone's Room and DataStore data stay. Phase 84 made the Settings note say only that ("Erases your cloud data and signs you out"); the dialog already said "purge ... from Firestore". | Delete the Auth user (needs a recent sign-in) and clear Room and DataStore after the cloud delete succeeds. Then the note and the button can promise more. |
| `SET-SEC-01` | P3 | From the Phase 84 security review, all older than Phase 84: the couple ID goes to the clipboard without `EXTRA_IS_SENSITIVE` (Android 13+ shows it in the clipboard preview); "Privacy policy" starts `ACTION_VIEW` with no handler guard (a crash on a phone with no browser); Settings has no `FLAG_SECURE`, and the redesign shows the email in the header at all times. | Mark the clip sensitive and catch `ActivityNotFoundException`. The owner decides on `FLAG_SECURE` and the header email; record it in [SECURITY.md](SECURITY.md). |

## 2. Correctness and reliability

| ID | Pri | Issue | Proposed fix |
| :-- | :-- | :-- | :-- |
| `TEST-CONTRACT-01` | P2 | `SecurityContractTest.firebaseFunctions_containRequiredServerSideHandlers` asserts handler names (`requestPartnerLink`, `acceptPartnerLink`, `onCriticalAlertCreated`) in the legacy `firebase/functions/index.js`, which is not deployed, instead of `functions/src/index.ts`. The test passes while guarding nothing. | Point the test at `functions/src/index.ts` and the real 8 function names. Then delete `firebase/functions/`. |
| `AUTH-CO-01` | P2 | The inner `catch (e: Exception)` around `GetSignInWithGoogleOption` also catches `CancellationException` and starts the fallback request. | Rethrow `CancellationException` first. |
| `CO-CANCEL-02` | P2 | `HealthConnectViewModel`'s `catch (e: Exception)` around `deletePartnerDailyData` swallows `CancellationException`. | Rethrow it first. |
| `AUTH-UX-01` | P3 **(ask)** | Backing out of the Google account picker shows an error card with the raw text `[16] Cancelled by user.` | Show nothing for a user cancel in `AuthViewModel.signInWithGoogle`. |
| `UI-FLASH-01` | P3 **(ask)** | At cold start the banner says "Health Permissions Required" until the first permission check finishes, even when all are granted. | Hold the banner until the first check completes, or start from an "unknown" state. |
| `PAIR-NAV-01` | P3 **(ask)** | On the pairing page the back chip goes to sign-in although the user is still signed in. The session collector can bounce them back. | For a signed-in, unpaired account, replace the chip with "Signed in as … · Sign out", or hide it. |
| `BH-DEFER` | P3 | 26 further Bug Hunter findings were confirmed in the Phase 82 scan and deferred (collector leaks, misleading UI, widget). | Re-run the scan, then triage. See `.bug-hunter/` output if present. |
| `BUILD-SCHEMA-01` | P3 | Room is `exportSchema = false`, so migrations 1 to 4 have no schema JSON to test against. | Turn on schema export and add a migration test for the next version bump. |
| `DEAD-01` | P3 | `HealthConnectSyncWorker` remains only to let old installs cancel the `HealthConnectPeriodicSync` work. | Remove it after one more release that cancels the work on startup. |
| `NAV-RESET-01` | P2 | A configuration change such as a font-size change sends the app back to Today (seen in the Phase 84 font-scale check). | Keep the navigation state across configuration changes. |
| `SET-PHOTO-01` | P2 | The profile photo picked in Settings is stored as a picker `content://` URI without `takePersistableUriPermission`, so it may not load after a restart. Older than Phase 84. | Take a persistable permission, or copy the image into app storage, when the picker returns. |
| `SYNC-LABEL-01` | P3 | The Today screen's "Synced <time>" pill shows only a time when the last sync was on an earlier day ([DESIGN.md](DESIGN.md) §1 wants "Last synced <date>"). Settings' hero does it right since Phase 84 (`settingsSyncLabel`). | Use the same rule in the live pill. |

## 3. Features and product

| ID | Pri | Item | Notes |
| :-- | :-- | :-- | :-- |
| `SET-84-ASK` | P3 **(ask)** | Owner decisions left by the Phase 84 reviews: (1) the spec lists a "Pair with partner" row on the not-paired Couple tab, but only the hero offers pairing today; (2) the Dark theme switch shows no "Saved" (the spec says after any change); (3) about 12 row subtitles were reworded beyond the spec's copy table; (4) whether to remove the Samsung switch now (`SET-FAKE-03`). | Asked on 2026-12-04 with the Phase 84 results. Each is a small change in `SettingsScreen.kt`. |
| `SET-FAKE-02` | P2 **(ask)** | Build the hidden settings: notification preferences, imperial units, biometric app lock, JSON data export, sync cadence | Each needs a persisted preference and a real consumer, then restore its control. Biometric lock needs `androidx.biometric` and a lock gate. |
| `SET-FAKE-03` | P2 | The "Samsung Health Bridge" switch in Settings stores a flag that nothing reads, then tells the user telemetry is bridged. | Remove the switch and the flag (`SettingsScreen.kt`, `AuthViewModel.kt`). It breaks the "no switches that lie" principle. Phase 84 kept it (no settings added or removed) and reworded its subtitle to "Galaxy Watch data through Samsung Health", the same claim as before. |
| `TROPHY-01` | P2 **(ask)** | No trophy system. The vault shows an empty state. | Derive trophies from finished challenges (first win, streaks). |
| `MED-01` | P3 | Medication tracking has no data model. The fake rows were removed, but `MedicationDuePill` is still compiled: `DashboardScreen.kt:336` guards it with a constant `medicationTrackingConnected = false`, and an instrumented test (`MedicationDuePillComposeUiTest`) still covers it. | Either build a real schedule and log, or delete the pill, the guard, the hard-coded "Vitamin D3 08:00 AM" values and the test. |
| `PAIR-LINK-01` | P3 | `InviteCodes.parse` rejects links with extra query parameters such as `utm_*`. | Decide whether to ignore unknown parameters while still requiring the 6-digit code. |

## 4. Accessibility, performance and UI polish

| ID | Pri | Issue | Proposed fix |
| :-- | :-- | :-- | :-- |
| `A11Y-BH-01` | P2 | `VeriPillButton` drops the Button role and the disabled state when disabled or loading. Its spinner has no state description. | Add `semantics { role; disabled(); stateDescription }`. |
| `PAIR-A11Y-01` | P3 | `VeriSegmented` segments are 44 dp, below the 48 dp target. | Raise to 48 dp and confirm the selected role sits on the node TalkBack focuses. |
| `SET-A11Y-84` | P3 | Phase 84 review leftovers (minor): plate labels put `heading()` on a non-merging Row, so jump-by-heading may skip them; `VeriBackChip` still scales and glows under Reduce motion; the "Allow" pill is 44 dp tall (spec 48); in the two-row tab bar the inactive row's capsule slides toward its first tab while it fades; the Copy chip inside the merged Couple ID row is unchecked with TalkBack, and "Copy" to "Copied" is not announced; the icon-tile pop peaks near 1.09 instead of the planned 1.18; at 200% text the footer's `AlphaMark` clips "alpha" to "alph" (its text scales with the font in a fixed 40 dp tile). | `semantics(mergeDescendants = true) { heading() }`; a `reduceMotion` parameter on `VeriBackChip`; `heightIn(min = 48.dp)`; keep the last valid index while deselected; check with TalkBack and add a polite live region; tile kick 15; size `AlphaMark`'s text in dp (the sign-in mark has the same issue). |
| `SET-PERF-84` | P3 | Phase 84 Kotlin review leftovers: showing "Saved" recomposes the whole page; the icon-tile colour fade recomposes one tile per frame; switch rows write their touch origin to state on every scroll frame; the heartbeat light keeps animating while the hero is scrolled off; returning from the transparency screen replays the line draw-in and resets the scroll (an older pattern); `syncTimeFormatter` is not keyed on configuration. | Fix when next in the file, measuring first. |
| `SET-DIALOG-A11Y-01` | P3 **(ask)** | The unlink and delete confirmation dialogs (Material `AlertDialog`, unchanged by Phase 84) draw their confirm buttons as white on iOS red: 3.4:1 dark, 3.5:1 light. | Use `dangerFillColor` and `onDangerFillColor`, as the Settings plates do. |
| `VERI-LIGHT-02` | P3 | `VeriTextAction`'s lead and `VeriNoticeCard`'s body still use `VeriPalette.Muted`, 2.8:1 on the light page. | Use `onSurfaceVariant`, as `VeriLeadTitle` does since Phase 84. |
| `PAIR-A11Y-02` | P3 | `VeriPillButton` does not expose a disabled state to TalkBack. | Apply disabled semantics when `enabled = false` (overlaps `A11Y-BH-01`). |
| `PAIR-A11Y-03` | P3 | The Invite and Enter-code titles lack `heading()`. | Mark both as headings. |
| `PAIR-A11Y-04` | P3 | The caret blink and the waiting pill ignore reduce motion. | Gate them on the same flag as the pairing overlay. |
| `PAIR-A11Y-05` | P3 | Paper text on the jade invite card is low contrast. | Re-check against 4.5:1. Use Ink or a darker surface. |
| `A11Y-TILE-01` | P3 | The lavender edge of the partner tile gives white text about 2.2:1 near the label. Trends' "Permission needed" row has no action. | Darken the edge or inset the label. Make the status row open the permission request. |
| `PAIR-PERF-01` | P3 | `drawSensorDial` allocates paths and brushes every frame (shared by the sync and NFC dials). | Hoist them out of the draw pass. |
| `GLASS-06` / `AGSL-01` | P3 | Backdrop refraction works only inside `AuraCard(glassBackdrop = true)`. No app-wide `LocalAppBackdrop` provider exists. AGSL shader reuse was fixed only in part. | Provide one app-level backdrop and have the dock and cards sample it. Measure frame time first. |
| `THEME-DEBT-01` | P3 | Pre-Veri tokens remain: `SystemRed…`, `GlassTokens`, `LiquiGlassTokens`. Comments in `Color.kt` still quote the retired hex values (`#00F5D4`, `#FF3366`), and the `AnimationTokens` KDoc gives `StiffnessMedium` as 400 and `DampingRatioMediumBouncy` as 0.7 (they are 1500 and 0.5). | Delete unused tokens and fix the comments. |
| `SIZE-01` | P3 | Large files: `HealthConnectViewModel` 834 lines, `FirebaseAuthManager` 708, `CoupleHubScreen` 642, `CoupleLinkManager` 624, `HealthTrendsScreen` 607, `SettingsScreen` 1,210 (Phase 84 moved its building blocks, hero and rules into three new files). | Split by responsibility when next touched, not as a standalone refactor. |
| `DEMO-01` | P3 **(ask)** | "Explore the demo" was removed from sign-in and the invite screen on 2026-12-16 at the owner's request. `AuthViewModel.enterDemoDashboard()` and its two tests in `AuthViewModelPairingTest` now have no UI caller. | The owner decides: delete the function and its tests, or give demo mode a new entry point. |

## 5. Verification, release, CI and dependencies

| ID | Pri | Item | Notes |
| :-- | :-- | :-- | :-- |
| `PAIR-VER-01` | P1 | Two-phone NFC tap and the torch blink have never run on real hardware. The emulator has no NFC and no flash. | Test with two NFC phones, one running the inviter flow and one the joiner flow. |
| `UI-VER-02` | P2 | The sign-in, invite, QR, NFC and enter-code screens were not re-checked on a device after v2.0.3, because the emulator is paired and the owner kept the pair. | Use a second, unpaired test account. Do not unlink the emulator pair without asking. 2026-12-16: sign-in, the invite screen (Code and QR tabs) and the Scan QR launch were checked on `alpha_api35` (signed in as TaleOrbit, which Firestore already treats as unpaired). NFC and the Enter code screen are still unchecked. |
| `EMU-STATE-01` | P2 **(ask)** | On 2026-12-04 `Pixel_10_Pro` was stopped for the Phase 84 instrumented runs and restarted. It fast-booted from its `default_boot` snapshot, which rolled its disk back to the 2026-12-02 install. With today's build installed (data kept), the app opens on "Invite your partner" with a fresh code while online: it treats this account as unpaired. No pairing action was taken. | The owner checks from the partner's phone whether the TaleOrbit and AkashDeep Sahu pair still exists, then decides whether to re-pair the emulator. Until then, run no pairing flow on it. |
| `QA-01` | P2 | The ARTEMIS harness runs only on a machine that has it installed, and no two-device live pairing test has been run since the rules deploy. | Re-run on a machine with the harness. |
| `TEST-STALE-02` | P2 | `NavigationComposeUiTest` asserts "Trophies & Vault" but the control now reads "Trophies". It compiles but would fail on a device. | Update the assertion. Verify by running the instrumented class on the emulator. |
| `REL-ABOUT-01` | P3 | The repository About box (description and topics) is empty. Left over from `REL-GH-01`. | Set them on github.com or with `gh repo edit`, with the owner's wording. |
| `UPD-VER-01` | P2 | The in-app update has never run end to end. v2.1.0 is the first build that has the updater, so no installed build has yet seen a newer Release, and a debug build never checks. The overlay is verified only in instrumented tests on `alpha_api35`. | With the next release: install release v2.1.0, publish the newer signed Release with its APK, then check the prompt, hold, download, the "Install unknown apps" step, the installer, and that data survives. Also check that a release signed with another key is refused. |
| `UPD-FOLLOW-01` | P3 | Left over from the 2026-12-09 reviews of the update prompt: (1) the installer intent is implicit `ACTION_VIEW` and the APK is not re-verified at install time (`R-16`); (2) the 1.5 s hold ignores the system "Touch & hold delay" setting; (3) the subtitle copy's "•" and "…" are read aloud by TalkBack; (4) TalkBack reads the badge before the headline; (5) a double tap on "Install" opens the installer twice; (6) check with Layout Inspector whether the ring's `drawWithCache` rebuilds on each percent; (7) `SecurityContractTest` does not pin `REQUEST_INSTALL_PACKAGES` or the `updates/` FileProvider path. | (1) Resolve the system installer and `setPackage` it. (2) Scale by `ViewConfiguration.getLongPressTimeout()`. (3) Spoken copy without symbols (the visible copy is the owner's spec). (4) `traversalIndex` on the headline. (5) Ignore a second tap for a second. (6) Measure first. (7) Fold into `MAN-PERM-01`'s allow-list test. |
| `AUTH-SHA-04` | P3 | CI's release artifact is unsigned because the runner has no `keystore.properties`. | Add the keystore and passwords as GitHub secrets and write the file in the workflow, or keep releases built locally (current practice). |
| `CI-SECRET-01` | P3 | CI uses a placeholder Firebase config, so CI-built APKs cannot reach Firebase. | Add `GOOGLE_SERVICES_JSON` as a repository secret if CI APKs should work. |
| `DEP-AUTH-01` | P3 | Credential Manager 1.3.0, `googleid` 1.1.1 and Firebase BoM 33.5.1 are behind (1.6.0, 1.2.1, 35.2.0). BoM 34+ drops the `-ktx` artifacts. | A separate upgrade phase with a full test run. |
| `DEP-HAZE-01` | P3 | `dev.chrisbanes.haze:haze` and `haze-materials` 1.3.1 are declared in `app/build.gradle.kts` but nothing imports them. | Remove both lines. |
| `LINT-WARN-01` | P3 | `lintDebug` reports 179 warnings (0 errors). | Triage by category. Fix or record a lint baseline. |
| `DOC-README-09` | P3 | `architecture.svg` is still the hand-made legacy diagram, outlined in place by `retype.mjs`. | Rebuild it in the generator, as `pairing.svg` was. |
| `DOC-README-10` | P3 | The README art was checked in Chromium only. | Spot-check Safari and Firefox. |

## 6. Recently resolved (kept short)

| ID | Resolved | How |
| :-- | :-- | :-- |
| `INVITE-UI-01` | 2026-12-16 | Owner's pairing clean-up. Sign-in lost "Got an invite from your partner?" and "Just looking?". The invite card now has copy and new-code icons in its top-right corner. "Share QR code" and "Share invite link" became one "Share invite" (QR image plus link and code; text only if the image can't be written). An "Enter code" button replaces the text links, and on the QR tab it becomes "Scan QR code", which prefills Enter code for a confirm tap. Removed: "Partner already entered it?" (the 3.5 s poll still runs), the "Generate a new code" and "Copy code" buttons, "Got a code instead?" and "Just looking?". Review fixes: the corner icons are Paper on an Ink disc (3:1 on both the Jade edge and the aura core), TalkBack hears the name once, and `regenerateInviteCode()` ignores a second tap while a code is minting (new unit test). |
| `REL-GH-01` | 2026-12-10 | GitHub Releases are published per tag with the signed APK attached, starting with v2.1.0, using the GitHub CLI (`gh release create`). The README download buttons link to the Release asset. The About box is `REL-ABOUT-01`. |
| `UPD-01` | 2026-12-09 | In-app updates: a GitHub Releases source with a signing-certificate check, and the "hold to charge" update prompt in the Veri palette (AD-16). Unit tests (feed, rules, view model) and 14 instrumented tests on `alpha_api35`, including measured text contrast. Code, security, Kotlin and accessibility reviews were run and their findings fixed or listed in `UPD-FOLLOW-01`. Shipped in v2.1.0. The end-to-end check waits on the next release (`UPD-VER-01`). |
| `SET-REDESIGN-84` | 2026-12-04 | Phase 84 Settings redesign: couple hero, sliding four-tab bar, Veri plates with icon tiles, rise-and-slide motion with a full Reduce-motion path, "Saved" pinned while scrolling. Light-theme contrast fixed in the shared Veri pieces. Built and verified; shipped in v2.1.0. Open points: `SET-84-ASK`. |
| `DOC-CONSOLIDATE-01` | 2026-12-04 | About 180 documents in `Documentation/` replaced by the set listed in the README. History stays in git at `f438170`. |
| `CI-VERIFY-01` | 2026-12-02 | First green CI run (46774641125) in about 12 minutes. |
| `UI-STALE-01`, `UI-HONEST-02` to `04`, `SET-FAKE-01`, `SET-PAIR-01/02` | 2026-12-02 | v2.0.3: honest partner data, real past duels, no dead switches, a working switch-partner path. |
| `AUTH-SHA-01` to `03`, `AUTH-SHA-05` | 2026-12-02 | v2.0.2: every signing key registered, a dedicated release key, a clear message when Google refuses. |
| `PAIR-SEC-02` | 2026-11-25 | Fixed by `PAIR-BH-04` (a deep link only prefills; the user confirms). |
| `PAIR-BH-01` to `05`, `SHARE-BH-01`, `STEP-BH-01` | 2026-11-25 | Phase 82. |

## 7. Working agreements for the backlog

- Every fix needs a test, or a written reason it cannot have one.
- Check anything visible on the emulator (`emulator-5554`) and record what was and was not verified.
- Do not unlink the emulator's TaleOrbit pairing without an explicit yes from the owner.
- "Push to main" means `git push alpha-repo alpha:main`.
- Keep this file, [PLAN.md](PLAN.md) and [MEMORY.md](MEMORY.md) in step in the same change.
