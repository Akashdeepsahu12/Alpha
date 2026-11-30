# Phase 82 — Bug Hunter: Data & Pairing Correctness Fixes

**Source**: Bug Hunter v3.2.1 scan of `app/src/main` (2026-11-24, scan-only, 119/119 files, 33 Referee-confirmed bugs).
**Scope of this phase**: the 7 data-integrity and pairing bugs. The remaining 26 confirmed findings (collector leaks, misleading UI, widget) are deferred to a later phase.
**Machine artifacts**: `.bug-hunter/scan-report.json`, `.bug-hunter/report.md`, `.bug-hunter/fix-plan.json`, `.bug-hunter/fix-strategy.json` / `.md`.
**Status**: Implemented and unit-tested 2026-11-25: 220/220 `testDebugUnitTest`, and `compileDebugAndroidTestKotlin` is green. Device (ARTEMIS) verification and the Bug Hunter re-scan are pending. Review-driven changes beyond this plan are listed in `phases.md` under Phase 82. The deviations are:
- `revokeSharedMetric(coupleId, myUid, field)` matches own docs by the `{uid}_` doc-id prefix.
- Reboot detection uses `BOOT_COUNT`, and the post-reboot baseline is 0.
- Pasted and QR-scanned codes also need the confirm tap.

## Bug Hunter classification

Bug Hunter's planner (confidence gate 75, canary size 2) put **only CHUNK-4-3** in the `safe-autofix` canary. It marked the other six `architectural-remediation` (report-only). The planner does this mechanically: any finding citing three or more cross-referenced files counts as "architectural". All seven are still Referee-confirmed `REAL_BUG`s. The practical effect is that the six must be implemented as reviewed changes, not by the unattended Fixer, which is how this plan treats them.

| ID | Bug Hunter ID | Severity / conf. | Planner stage |
|---|---|---|---|
| PAIR-BH-01 | CHUNK-1-1 | Medium / 88 | report-only |
| PAIR-BH-02 | CHUNK-1-2 | Medium / 82 | report-only |
| PAIR-BH-03 | CHUNK-1-3 | Medium / 78 | report-only |
| PAIR-BH-04 | CHUNK-1-4 | Medium / 76 (security, CWE-939) | report-only |
| PAIR-BH-05 | CHUNK-3-1 | Medium / 85 | report-only |
| SHARE-BH-01 | CHUNK-2-1 | Medium / 88 (privacy, CWE-359) | report-only |
| STEP-BH-01 | CHUNK-4-3 | Medium / 85 | **canary (safe-autofix)** |

## Execution order and dependencies

- **Wave A — pairing state.** Steps 1 → 2 → 3 → 4 → 5, done in order because they share `AuthViewModel.kt`, `FirebaseAuthManager.kt`, `CoupleLinkManager.kt` and `MainActivity.kt`. Step 4 depends on step 3's single redeem trigger, and step 5 depends on step 4's linked-session guard.
- **Wave B — independent.** Step 6 (`SyncRepositoryImpl.kt`, `HealthConnectViewModel.kt` share toggles) and step 7 (`HardwareStepSensorManager.kt`, `HealthConnectViewModel.kt` hardware fallback block) can run alongside Wave A. They touch different regions of `HealthConnectViewModel.kt`, so they must not be edited at the same time; do 7 then 6.
- Each step ends with `.\gradlew.bat testDebugUnitTest` green before the next one starts.

---

### Step 1 — PAIR-BH-01: an unlink must clear the local link (CHUNK-1-1)

**Root cause.** `FirebaseAuthManager.kt:449-450` falls back to `cached_couple_id` / `cached_partner_id` whenever the remote field is null, then writes the fallback back into the cache (`:462-464`). `CoupleLinkManager.unlinkDirect` (`:408-413`) sets both fields to null and `status = "UNLINKED"`, which the fallback ignores. Only `signOut()` clears the cache.

**Change.**
1. Extract a pure resolver into the `FirebaseAuthManager` companion: `resolveLinkFields(remoteCouple, remotePartner, remoteStatus, fromCache, cachedCouple, cachedPartner)`. It returns the remote values (including null) when `remoteStatus == "UNLINKED"` or when the snapshot is not from cache (`!snapshot.metadata.isFromCache`). It keeps the cache fallback only for cache-sourced snapshots with missing fields, which is the cold-start case the fallback was written for.
2. In the listener, use the resolver. When the result is null, `remove()` the cache keys instead of writing null.
3. Add `FirebaseAuthManager.clearCachedLink()`. Call it from `AuthViewModel.unlinkPartner` on success, so the local state flips even before the snapshot arrives.

**Tests.** A new resolver unit test covering: unlinked server snapshot → null; server snapshot with values → values; cache snapshot with missing fields → cached; status `UNLINKED` from cache → null.
**Accept when** unlink → cold start lands on InvitePartner, not Dashboard, and `getCurrentSession().isLinked == false`.

### Step 2 — PAIR-BH-02: no re-link to the ex-partner (CHUNK-1-2)

**Root cause.** `activeInvite` is never cleared (`AuthViewModel.kt:382-411`, `:578-597`). After an unlink, `navigateToStep(InvitePartner)` (`:544-550`) resumes listening on the old invite and couple. `observePartnerLink` (`CoupleLinkManager.kt:524`) and `checkPartnerLinkStatus` (`:608`) accept `members.size >= 2` whatever the status, and an `UNLINKED` couple still has two members.

**Change.**
1. Set `activeInvite = null` in `completeLink` and in `unlinkPartner` on success. `completeLink` already cancels `partnerLinkJob`; also cancel it in `unlinkPartner`.
2. In both `CoupleLinkManager` couple branches, require `status == "LINKED"` and drop the `|| members.size >= 2` clause. This is safe because both redeem paths set `LINKED` in the same write as `members`: in-app at `CoupleLinkManager.kt:335-348`, and the Cloud Function at `functions/src/index.ts:327-328` (verified 2026-11-24).

**Tests.** Extend `CoupleLinkManagerSparkTest` with "an UNLINKED couple with 2 members is not reported as linked". Extend `AuthViewModelPairingTest` with "after unlinkPartner, navigating to InvitePartner generates a fresh invite".
**Accept when** unlink, then reopening the invite screen, shows a new code and never auto-returns to Dashboard.

### Step 3 — PAIR-BH-03: one redeem per code (CHUNK-1-3)

**Root cause.** A code typed before sign-in is redeemed by the session collector (`AuthViewModel.kt:123-125`) and also by the `onSuccess` handlers of `signInWithGoogle` and `signInAsGuest` (`:147-153`, `:198-204`). The losing transaction throws `PairingRefused` and posts a false failure overlay.

**Change.**
1. Remove the `redeemCode(pendingCode)` branches from both `onSuccess` handlers. They should only set `userSession` and `isLoading`, leaving the init collector as the single trigger.
2. Add a `redeemInFlight` `AtomicBoolean` guard around `redeem()`, mirroring `nfcRedeemInFlight` (`:466-478`). Keep `nfcRedeemInFlight` for `linkedOverNfc()`.
3. Clear `enteredCode` once a redeem succeeds.

**Tests.** `AuthViewModelPairingTest`: "a code entered before sign-in is redeemed exactly once" (fake `CoupleLinkManager` counting `redeemInvite` calls), and "a concurrent `redeemCode` while one is in flight is dropped".
**Accept when** pairing from the EnterCode-then-sign-in path shows only the success animation.

### Step 4 — PAIR-BH-04: deep links never pair without consent (CHUNK-1-4, security)

**Root cause.** `onDeepLinkInviteCodeReceived` (`AuthViewModel.kt:523-535`) calls `redeemCode` as soon as a session exists. `MainActivity` is exported with a BROWSABLE filter for `couplefit://invite/{code}`, so any app or web page can pair a signed-in, unpaired user with an attacker's invite.

**Change.**
1. A deep link only prefills: it sets `enteredCode` and `currentStep = EnterCode`, plus a new `AuthUiState.codeNeedsConfirmation = true`.
2. Both auto-redeem paths skip when `codeNeedsConfirmation` is set: the init collector (`:123`) and `updateEnteredCode` (`:558`). This also covers a deep link that arrives before sign-in.
3. `EnterCodeScreen` shows an explicit "Pair with this code" button (44dp minimum touch target, TalkBack label) that calls a new `confirmDeepLinkCode()`, which clears the flag and redeems.
4. Ignore deep-link codes entirely when the session is already linked. Step 5 relies on this.

**Tests.** `AuthViewModelPairingTest`:
- a deep link with a session does not call `redeemInvite`;
- confirm does call it;
- a deep link before sign-in is not redeemed when the session appears;
- a deep link while linked is ignored.

**Accept when** opening `couplefit://invite/123456` lands on EnterCode with the code filled in, and nothing happens until the user taps confirm.
**Owner decision (open).** Should the custom `couplefit://` scheme be dropped so only the verified `https://couplefit.app` App Link remains? Recommendation: keep both for now. The confirm step closes the hole either way, and dropping the scheme breaks already-shared QR codes and links.

### Step 5 — PAIR-BH-05: rotation must not replay the invite link (CHUNK-3-1)

**Root cause.** `MainActivity.onCreate` calls `handleDeepLink(intent)` on every recreation (`:74`), and the intent data is never cleared. The manifest declares no `configChanges`, so a rotation or dark-mode change re-delivers the consumed code.

**Change.**
1. `if (savedInstanceState == null) handleDeepLink(intent)`. `onNewIntent` (`:350-353`) already handles links that arrive while the app runs.
2. After `handleDeepLink` reads the code, clear it with `intent.data = null` (and call `setIntent` in `onNewIntent`).
3. Step 4's "ignore when linked" guard backs this up.

**Tests.** `AuthViewModelPairingTest`: a deep-link code delivered while linked is a no-op. The activity part is verified on device (rotation is not unit-testable here).
**Accept when** pairing via a link and then rotating the phone stays on Dashboard with no failure overlay.

### Step 6 — SHARE-BH-01: turning sharing off removes the shared value (CHUNK-2-1, privacy)

**Root cause.** `SyncRepositoryImpl.kt:56-76` leaves out disabled metrics but writes with `SetOptions.merge()` (`:91`), so values uploaded earlier stay in `couples/{c}/daily/{uid}_{date}`. Nothing calls `FieldValue.delete()`, and the partner's reader does not check sharing settings.

**Change.**
1. In the upload payload, put `FieldValue.delete()` for each metric whose pref is off: `steps`, `activeMinutes`, `calories` (when neither calories nor workouts is shared), `avgHr`, `avgSpo2`. The rules allow this: the `daily` update rule (`firestore.rules:239-244`) only constrains `steps` when it is present, plus `notifiedMilestones`.
2. Add `SyncRepository.revokeSharedMetric(field: String)`. It queries `couples/{coupleId}/daily` with `whereEqualTo("userId", myUid)` and batch-updates `field to FieldValue.delete()`, chunked at 500. Own-document updates are allowed by the same rule.
3. In `HealthConnectViewModel.setShareX(false)` (`:697-711`), after persisting the pref, call `revokeSharedMetric` for that field. On failure, log it and leave the pref off; the next upload still deletes today's value.

**Tests.** `SyncRepositoryTest`:
- the payload contains `FieldValue.delete()` for each disabled metric and real values for enabled ones;
- `revokeSharedMetric` issues a delete for every own daily doc and never touches the partner's.

**Accept when** HR sharing is turned off and the partner device's next refresh shows no heart rate for any day.

### Step 7 — STEP-BH-01: a reboot never lowers today's steps (CHUNK-4-3, canary)

**Root cause.** `HardwareStepSensorManager.computeDailyDeltaAndUpdateBaseline` (`:83-89`) treats `totalBootSteps < savedBaseline` (a reboot) like a new day: it resets the baseline and returns 0, so the day's earlier steps are lost. `HealthConnectViewModel.kt:586-594` then overwrites the stored `totalSteps` with the smaller value, and that value is uploaded.

**Change.**
1. Persist `day_offset_steps` and `last_day_total` alongside the baseline.
   - On a same-day reboot: `day_offset_steps = last_day_total`, `baseline_steps = totalBootSteps`, return `day_offset_steps`.
   - On a new day: reset all three.
   - Otherwise: return `day_offset_steps + (totalBootSteps - baseline)` and store it as `last_day_total`.
2. In `HealthConnectViewModel`, write `totalSteps = max(existing?.totalSteps ?: 0, hw)`, so a hardware read can never lower the stored daily total.

**Tests.** Extend the existing `Phase74SyncDiagnosticsTest` coverage of `computeDailyDeltaAndUpdateBaseline` (`:122-137`) with: same-day reboot keeps the total; new day resets; a reboot followed by more walking adds on.
**Accept when** a simulated same-day reboot (baseline above the current counter) returns the pre-reboot total.

---

## Verification bar (whole phase)

1. `.\gradlew.bat testDebugUnitTest` at 100% and `.\gradlew.bat compileDebugAndroidTestKotlin` clean.
2. On a live device or `emulator-5554` (AGENTS.md §1.2), with a hierarchy dump and a screenshot for each:
   - unlink, then cold start, stays unlinked;
   - unlink, then reopen invite, shows a fresh code;
   - code entered before sign-in redeems once;
   - `adb shell am start -d couplefit://invite/123456` waits for confirm;
   - rotate after pairing via a link stays on Dashboard;
   - HR sharing off removes `avgHr` from Firestore daily docs;
   - steps are unchanged after a reboot.
3. Rerun Bug Hunter on the changed files (`/bug-hunter` on the 9 touched source files), with a severity floor of MEDIUM, to confirm no fixer-introduced issues.
4. Update `Fixinglist.md` rows PAIR-BH-01…05, SHARE-BH-01 and STEP-BH-01 with the outcome and evidence.

## Risks

- **Step 2** narrows link detection to `status == "LINKED"`. Both redeem paths write `status` together with `members`, so no valid link is missed. Legacy couples created before `status` existed (if any) would no longer auto-detect; check the Firestore console for couples with two members and no `status` before shipping.
- **Step 4** intentionally removes one-tap pairing from links. This is a UX change the owner should accept.
- **Step 6's** backfill touches every past daily doc of the user in the current couple. That is bounded by days paired, chunked at 500 writes per batch, and on the Spark plan it counts against the free write quota.
