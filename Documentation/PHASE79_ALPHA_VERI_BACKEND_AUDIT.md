# Phase 79 — Alpha: Veri redesign, measured motion & backend audit

> **Branch**: `alpha` (cloned from `CoupleFit` `claudecode` @ `5adc9ce`)
> **Date**: 2026-11-19
> **Design reference**: [Veri Health App — Behance gallery 244192609](https://www.behance.net/gallery/244192609/Veri-Health-App-SaaS-UX-UI-Design) (18 boards, 6 Vimeo motion reels)
> **Motion method**: [reanimate](https://github.com/NiazMorshed2007/reanimate) — record → spec → build → verify
> **Backend decision (owner)**: stay on the Firebase **Spark** plan (no Cloud Functions deployed)

---

## 1. What was delivered

| Area | Result |
| :--- | :--- |
| App identity | Launcher label, widget and in-app brand read **Alpha**. `applicationId` stays `com.couplefit` because `app/google-services.json` only registers that package; changing it disconnects Firebase. |
| Veri design | Dark ink canvas with jade/magenta glow and film grain, cream "paper" pills, bracket captions, rhythm dots, dot-matrix numerals, aura (colour-field) metric cards, tick ruler, hold-to-sync dial, pill dock. |
| New on Today | `VeriLiveHero`: Veri's round day chips become a **You / Us / Partner** selector; the dot-matrix step count re-forms on change; the converging wave drifts under a lime "now" marker. Health Connect banners restyled as `VeriNoticeCard`. |
| Motion | `ui/veri/VeriMotion.kt` holds the measured spec; `VeriRise` (used by every Veri screen) and the wave draw-in use it. |
| Haptics | Press tick + click on every Veri control (`veriPress`), tick per ruler step and per sync-dial segment, celebration on sync, tab tick on the dock, heartbeat when a partner's nudge arrives. |
| Launcher icon | Restored the Android 13+ themed-icon layer as a vector "alpha" wordmark (`drawable/ic_launcher_monochrome.xml`). |

## 2. Measured motion (reanimate method)

The six Veri reels were sampled frame by frame in the browser (`<video>` → canvas → per-card saturation, edge sharpness and centroid), the reanimate *record → spec* step. Reanimate's own scripts need Bun and target CSS/Framer/GSAP; the spec and curve fit transfer directly to Compose.

| Reference | Measurement | Compose spec |
| :--- | :--- | :--- |
| Vimeo 1165282333, bento "Stay in range" entrance | Cards settle in reading order, 150–200 ms apart (mean ~170 ms); lead card settles over ~1.1 s; centroid rises 22 px on a 205 px card (~11 %); heavy defocus → sharp; exit is the exact reverse | `tween(1100, CubicBezierEasing(0.05, 0.20, 0.60, 0.95))` (least-squares fit, RMS ≈ 0.02 over 13 samples), stagger 170 ms, rise 11 % of own height, scale 0.96 → 1, blur 16 dp → 0 (API 31+) |
| Vimeo 1165282306, "Sugar 90" live graph | Label first, dot-matrix number ~300 ms later, wave draws left→right in ~0.3 s, then drifts under a fixed marker | Wave draw-in 320 ms after a 600 ms hold, same easing |

## 3. Backend audit — what happened, how, and the fix

### Root cause
The Firebase project `couplefit-6053a` is on the **Spark** plan, so the Cloud Functions in `functions/` (`createInvite`, `redeemInvite`, `unlinkCouple`, `deleteUserData`, nudge push, milestones, challenge scoring) were never deployed and answer **404**. Phase 67 (`SYNC-01`) worked around that by doing pairing in the app and **opening the security rules** so the app could write invites, couples and other people's profiles; Phase 68 (`SYNC-02`/`ROOM-01`) then added "auto-convergence" to patch the split couple rooms the fallback created.

### Findings

| ID | Sev | What happened | How | Fix |
| :--- | :--- | :--- | :--- | :--- |
| `BE-01` | 🔴 Critical | Any signed-in user could make themselves anyone's partner and read their profile and health data | `users/{uid}` update allowed when `request.resource.data.partnerId == request.auth.uid`; partner reads trusted that field | Rules: profile link fields valid only if the couple (after the write) backs them; another user may set them only inside a redemption (`redeemerLinksCreator`) or clear a pointer to themselves |
| `BE-02` | 🔴 Critical | Every pending invite code could be listed and redeemed by strangers | `invites/{code}` had `allow read: if isAuthenticated()` (includes list queries) | `get` by code only; `list` only your own invites |
| `BE-03` | 🔴 Critical | Anyone could join or take over a half-empty couple | `couples` update allowed `members.size() < 2 && me in newMembers` with no invite check | Membership changes only `[creator] → [creator, me]` while redeeming that couple's pending, unexpired invite in the same transaction |
| `BE-04` | 🔴 High | `cpl_…` "direct couple ID" pairing joined any couple by ID and rewrote the other user's profile | `CoupleLinkManager.redeemInvite` branch + Settings dialog accepting couple IDs | Removed; only 6-digit codes |
| `BE-05` | 🔴 High | Client "auto-convergence" added the device to other couples | `PartnerRepositoryImpl` did `members arrayUnion(me)` and rewrote `users/{me}.coupleId` | Removed; mismatches are logged, membership only via pairing |
| `BE-06` | 🟠 High | Real server errors ("code expired") were swallowed; slow cold starts created duplicate couples | 6 s client timeout + catch-all fallback on any exception | Callable first with 30 s timeout; only a bare 404 switches to in-app pairing; server messages shown verbatim; after a timeout the profile is re-checked before reporting failure |
| `BE-07` | 🟠 High | Partner saw no data after a re-pair | Upload also wrote to a cached old couple; that write is denied and aborted the whole sync | Upload only to the current couple |
| `BE-08` | 🟠 High | Every partner without a display name was called "Akash", saved to DataStore and pushed into the couple's `memberNames` | Hard-coded fallback for UIDs starting `RmkTP` **or longer than 10 chars** (all Firebase UIDs) in 6 files | Neutral "Partner", never persisted; shared `resolvePartnerDisplayName` |
| `BE-09` | 🟠 Medium | Invite codes were guessable | `Math.random()` (server) / `kotlin.random` (client) | `crypto.randomInt` / `SecureRandom` |
| `BE-10` | 🟠 Medium | Each nudge and milestone push would fire twice once functions are deployed | `onCriticalAlertCreated` / `onDailyAggregateWritten` aliases exported → second triggers | Aliases removed (accept the deletion prompt on next deploy) |
| `BE-11` | 🟠 Medium | Nudges were never delivered by the function | Rate-limit query needed a composite index that did not exist; failure was caught and ignored | Transactional per-sender cooldown doc, no index needed; index file also added |
| `BE-12` | 🟠 Medium | Account deletion left nudges behind | Queried `fromUid`, the field is `senderUid` | Fixed; collection-group deletes across past couples (server) |
| `BE-13` | 🟡 Medium | `evaluateChallengesNow` callable had no auth check and scanned every couple | — | Auth required; evaluates only the caller's couple |
| `BE-14` | 🟡 Medium | Challenge progress was always 0 on Spark | Only the undeployed function wrote `progress` | `ChallengeScoring` (Kotlin port of `scoreChallenge`) computes it from daily docs in the app |
| `BE-15` | 🟡 Medium | Nudges were write-only on Spark | Push needs the function | App listens for PENDING nudges addressed to you, shows toast + notification + heartbeat haptic, marks SEEN (rules allow only the recipient) |
| `BE-16` | 🟡 Medium | Partner was told "You sent you a nudge" | `senderName = "You"` | Sends the user's real name |
| `BE-17` | 🟡 Low | Functions can't deploy | `engines.node: 18` (and 20) are past decommission | Node 22 |
| `BE-18` | 🟡 Low | Redeem brute force (server path) | No attempt limit | `rateLimits/{redeem_uid}`, 10 attempts/hour |
| `UI-01` | 🟡 Low | Fake data shown as real | Hard-coded medication rows ("Vitamin D3 · Taken"), daily "Vitamin D3 due" pill, invented birthdays (June 14 / September 28), "paired 14 days ago" | Honest empty state, pill disabled, blank birthdays prompt "Add birthday", pairing date counts from today |
| `UI-02` | 🟡 Low | Trends contradicted itself | 0 steps clamped to "1 %"; synchrony up to 95 % when one partner had 0 steps | No clamp; synchrony 0 % when only one of you moved |
| `UI-03` | 🟡 Low | "Paired for 1 Days" | No pluralization | "1 day / N days" |

### Spark pairing protocol (how it is safe without functions)
One Firestore transaction per action; `firestore.rules` accept each write only as part of the whole (`getAfter` / `existsAfter`):
- **Create invite**: `invites/{code}` (6 digits, `PENDING`, expires ≤ 25 h) + `couples/{id}` (`members == [me]`, `INVITING`) + my profile pointer; older pending invites become `REPLACED`, their couples `CANCELLED`. Refused if I'm already paired.
- **Redeem**: invite `PENDING → REDEEMED by me` + couple `[creator] → [creator, me]`, `LINKED` + both profiles point at each other. Refused if expired, my own code, or either of us already paired.
- **Unlink**: clear my pointers, clear my partner's pointer back to me, couple `LINKED → UNLINKED`.

**Residual risk (accepted with the Spark choice)**: a 6-digit code can still be guessed by looking codes up one at a time; it is live for at most 24 h and is retired on use. Push delivery of nudges only works while the partner's app is open.

## 4. Verification

| Gate | Result |
| :--- | :--- |
| `.\gradlew.bat testDebugUnitTest` | 🟢 159 / 159 (new: `ChallengeScoringTest`, `CoupleLinkManagerSparkTest`; updated: `Phase71PartnerNameSyncTest`, text-contract tests in `SecurityContractTest` / `CoupleLinkingSecurityTest`) |
| `.\gradlew.bat compileDebugAndroidTestKotlin` | 🟢 compiles |
| `.\gradlew.bat assembleDebug` | 🟢 `app-debug.apk` |
| Firestore rules in emulator (`firebase emulators:exec --only firestore`) | 🟢 25 / 25, including forged/split redemption, third member, listing codes, expired code, partner hijack |
| Functions unit tests (`mocha`) | 🟢 17 / 17 |
| Emulator (`alpha_api35`, Pixel 7, API 35) | 🟢 Sign-in, Today (mid-entrance defocus frame + settled), hero chips Y/2/P, Challenges, Trends, Couple Hub, Settings captured |
| ARTEMIS | ⚪ Not run: the ARTEMIS harness lives on the previous machine (`C:\Project\artemis`), not on this one. Verification used `adb` screenshots and the UI tree instead. |
| Production deploy (2026-11-19) | 🟢 `firebase deploy --only firestore:rules,firestore:indexes --project couplefit-6053a`: rules compiled and released; `firestore:indexes` lists exactly the repo's 2 composite indexes and 2 collection-group overrides |
| Live pairing against production | ⚪ Not run: guest sign-in creates real accounts and data in the project. |

## 5. Owner actions

1. ✅ Done 2026-11-19 — rules and indexes deployed. To redeploy after changes:
   ```
   npx firebase-tools@13.35.1 login
   npx firebase-tools@13.35.1 deploy --only firestore:rules,firestore:indexes --project couplefit-6053a
   ```
2. Install the new build on both phones. Older CoupleFit builds keep working with the new rules for invites, redeem and sync; their `cpl_…` direct-join and auto-convergence writes are now refused, by design.
3. If you move to Blaze later: `firebase deploy --only functions` turns on server pairing, push nudges, milestones and server scoring with no app change.

---

## 6. Phase 80 addendum — Veri parity pass, live graph and full-screen metrics (2026-11-19)

| ID | Change |
| :--- | :--- |
| `DIAL-01` | Removed the semicircle dials: the "% of goal" ring on *Together today* is now dot-matrix digits, and the old three-page pager on Today (with two 240° `MotionArcProgressGauge` horseshoes, Material chips, standings card and charts) is gone. |
| `PAR-01` | Today's lower half rebuilt from Veri parts (`VeriTodayDetails`): *Who's ahead* drawn like Veri's *Time in range* card, cheer chips + cream "Cheer" pill, active challenge as a magenta field with On/Off pill, dot-matrix progress and tick ruler. |
| `WEB-01` | Veri website card **02 · Live monitoring** on Today (`VeriLiveMonitorCard`): tick strip from today's heart-rate samples, newest sample as the lime centre tick, grow-in on the measured reveal curve, travelling scan highlight, pulsing now-tick. No samples → says so, stays flat. |
| `FS-01` | Tap any Today metric (bento cards, live monitor, *Who's ahead*) → `VeriMetricDetailHost`: full-screen view in Veri's live-graph layout (← chip, M–S day chips, dot-matrix values for you and your partner, two-line 7-day graph that draws in, springs its lime marker, breathes a halo on the selected day, tap or drag with a haptic tick per day, week summary). Opens with scale + corner-radius + fade on a spring; closes in 300 ms. Data: `MetricHistoryViewModel` over Room (`health_daily_aggregates` + `partnerDaily`). Heart rate shows averages, highest and days recorded instead of "who led". |
| `PAR-02` | Material primary is now Veri cream with ink text (no jade surface tint), so every filled button, selected chip and indicator matches; Challenges uses the new `VeriSegmented` control; Trends' switchers get the cream capsule; Settings buttons are full pills and the Danger zone is a hairline plate with a red dot and an outlined red pill. |
| `UX-01` | Status-bar scrim in the shell so scrolled content fades under the clock instead of colliding with it. |

**Verification**: `testDebugUnitTest` 159/159, `compileDebugAndroidTestKotlin` and `assembleDebug` green; on `alpha_api35`: Today (top, lower half, live monitor), Steps / Together / Heart-rate full views (day selection, marker move), Challenges, Trends, Couple Hub, Settings captured.
