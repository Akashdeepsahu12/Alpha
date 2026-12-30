# Product Requirements

> Reviewed the working tree on 2026-12-28. `app/build.gradle.kts` still declares 2.2.0 (code 7). The branch name `release/2.3.2` does not establish a shipped version.
> How it is built: [ARCHITECTURE.md](ARCHITECTURE.md). How it looks: [DESIGN.md](DESIGN.md). What is left: [TASKS.md](TASKS.md). Trust model: [SECURITY.md](SECURITY.md).

## 1. Summary

**Alpha** (codename *CoupleFit*, `com.couplefit`) is an Android fitness app built for two. A couple pairs their phones once. From then on each person sees both of their days side by side (steps, active minutes, heart rate and calories), updating through the day. The point is a shared daily pulse, not a leaderboard against strangers.

**One-line promise:** *two people, one pulse.*

## 2. Users and jobs

| User | Job to be done |
| :-- | :-- |
| **A partner who wants to move more** | See my day and my partner's day without asking, and get a small push when I need one |
| **A partner who is ahead** | Cheer my partner on without nagging |
| **A privacy-minded partner** | Decide, metric by metric, what my partner can see, and take it all back |

Out of scope users: groups, friends, coaches, clinicians, and anyone who wants a public leaderboard.

## 3. Principles (non-negotiable)

1. **Read-only health access.** Alpha never writes to Health Connect.
2. **You choose what your partner sees.** Steps, workouts and calories are shared by default. Heart rate and SpO₂ are off until the user turns them on.
3. **Share health aggregates only.** Keep individual samples and sensor events on the device. Do not collect GPS routes.
4. **Offline first.** Keep cached health history readable without connectivity. Show when a network operation is pending or failed.
5. **No switches that lie.** A control appears only when it does something.
6. **Honest numbers.** Missing is "—". Old is "Last synced <date>". Never a made-up zero or invented history.
7. **Relational, not surveilling.** Two people, one pulse. No rankings, shaming or streak guilt.

## 4. Scope

### In scope

These are acceptance criteria. The implementation gaps below must be checked before making promises to users.

| Area | Requirement | Acceptance |
| :-- | :-- | :-- |
| **Launch** | A fresh launcher start plays the skippable Path intro. | A pending invite or disabled system animation bypasses it. Reduce Motion uses a 160 ms fade. |
| **Sign-in** | Google sign-in through Credential Manager or Start as guest | Google users without a partner reach pairing. Guests can explore sample data. A cancelled sign-in is not an error (known gap `AUTH-UX-01`). |
| **Pairing** | Invite code, link, QR (scan or gallery) and NFC tap complete the same link | A pending six-digit code expires after 24 h. A couple has at most two members. Validate each input before redemption. Links and QR scans prefill and require confirmation. |
| **Unlink and re-pair** | One action to leave. "Switch partner" asks the user to type `UNLINK`, then opens the pairing page. | Both profiles lose the link atomically. |
| **Health ingestion** | Read steps, total calories, heart rate and SpO₂ from Health Connect. Use the step sensor as a fallback. | Avoid double counting phone and watch steps. Label active minutes as an estimate from steps, capped at 180 minutes per day. |
| **Today** | Combined steps as a large live counter with You / Together / Partner toggles, a live waveform, the couple pulse grid, couple pace vs yesterday, slide to cheer | Partner values are shown only if dated today. An older record shows "Last synced <date>". Missing shows "—". |
| **Metric detail** | Full-screen seven-day graph comparing You and Partner, with 7-day total, daily average and days ahead | Scrolling a page never scrubs the graph. |
| **Trends** | Compare activity together or individually over 1, 7, 30 or 365 days. Open Health Connect from the status row. | Show gaps for absent days and calculate individual averages over recorded days. Show the last sync and actual permission state. |
| **Challenges** | Steps race, total-steps goal and active-minute streak, with past duels | Progress comes from both people's daily totals and is never written by a client. Only finished duels appear, with wins, losses and ties. |
| **Challenge setup** | Review a 50,000-step race in seven days, 30,000 in two, 100,000 in fourteen, or seven active days at 30 minutes per day. | Only confirmation starts a duel. Both dates count. Streak windows allow at least seven days and expand with longer goals. |
| **Couple Hub** | Partner profile and birthday, sharing card mirroring the real switches, milestones | The sharing card shows exactly what the switches say. Milestones are server-awarded (functions only). |
| **Nudge** | One swipe sends a cheer | The partner sees it live in the app. With functions deployed it also reaches a closed app by push. |
| **Widget** | Home-screen Glance widget with both rings | Reads local data only, never the network. |
| **Settings and privacy** | Per-metric sharing, appearance, reduce motion, glass switch, data transparency screen and deletion | Every visible control matches the data sent. Report incomplete deletion and offer recovery. |
| **Diagnostics** | A Sync banner and dialog show permission, connectivity and last-sync problems | The banner does not cover content and clears on success. |
| **In-app update** (from v2.1.0) | When a newer GitHub Release has the APK attached, a release build offers it at launch: hold the badge to download, then tap to install through Android's installer. "Remind me later" hides that version for 24 h. | Only an APK signed with Alpha's own key and newer than the running build can reach the installer; anything else is deleted. TalkBack, Switch Access and a keyboard can start it with no hold. A mandatory update (Remote Config `update_min_version_code`) has no "Remind me later". Debug builds never check. Releases are published with the APK attached from v2.1.0, so the first offer comes with the release after it. |

### Implementation gaps observed on 2026-12-28

- The dashboard now restores steps independently. Verify the other four preferences stay unchanged when both vitals are off.
- Sync diagnostics include steps even with step sharing off. Workouts also enables calorie uploads while the separate Calories switch can show off. Both paths need tests against the actual Firestore payloads.
- The app attempts to remove past values. Failed revocations have no durable retry and older partner records can stay cached. Sharing preferences persist across sessions on one installation.
- Signing out, unlinking, deleting Firestore data and deleting an identity are distinct operations. The current deletion flow can report success after partial cleanup. See [Security §4](SECURITY.md#4-authentication-and-sessions).

### Out of scope today

- Writing to Health Connect, or any health advice or scoring.
- Social features beyond one couple. Public profiles or leaderboards.
- iOS, web and Wear OS. (Android 10 / API 29 and up only.)
- Notification preferences, imperial units, biometric lock, JSON data export and a user-chosen sync cadence. These controls are hidden until built (`SET-FAKE-02`).
- Medication tracking (no data model, `MED-01`).
- A trophy system (`TROPHY-01`). Past duels show real results only.
- Deploying Cloud Functions. The app works without them (see §6).

## 5. Key flows

**First run.** Sign in with Google to pair. An unpaired user can invite or enter a code. A confirmed link opens Today. Start as guest attempts anonymous Firebase sign-in and can fall back to a local demo. Use Settings, Pair with partner to leave the sample pairing. A local guest needs to sign in first.

**Pair (inviter).** Invite your partner and get a 6-digit code and QR. The card's corner icons copy the code or make a new one. One Share invite sends the QR image with the link and code, or you hold the phones together. Both phones show the pairing animation. The torch blinks once, on NFC pairings only.

**Pair (joiner).** Type or paste the six digits, scan a QR code or pick a QR image. Confirm a scanned code or a prefilled deep link. Tap to pair uses the NFC reader and starts redemption directly.

**Daily use.** Open Today to refresh. WorkManager requests a six-hour interval for background sync, subject to connectivity, battery and permission constraints. Tap a metric for detail or slide to cheer.

**Change partner.** Settings, Couple tab, Switch partner, type `UNLINK`, then pair again.

**Leave.** Unlink to end the current partnership. Delete my data requests cleanup and signs out on reported success. It cannot guarantee removal of local caches or all earlier couple data.

**Update.** At launch a release build checks for a newer release. If there is one, the update prompt appears over whatever screen is open: hold the badge until it is charged, watch it download, then tap "Install" and confirm in Android's installer. Or tap "Remind me later".

## 6. Operating modes

| Mode | Pairing, unlink, delete, scoring, nudges | Residual limits |
| :-- | :-- | :-- |
| **Spark (documented baseline)** | The Android client uses Firestore transactions and listeners. Rules check access. | No per-user attempt limit for direct invite lookups (`SPK-01`, `PAIR-SEC-01`). Nudges rely on an active listener. |
| **Blaze (optional)** | Callables, hourly scoring, milestone triggers and FCM pushes | The callable limits redemptions. Direct access remains unless the rules also change. Deployment and delivery were not verified. |

## 7. Non-functional requirements

| Area | Requirement |
| :-- | :-- |
| **Platform** | Android 10+ (`minSdk 29`), compile and target SDK 35. The dashboard uses two panes at expanded widths from 840 dp. |
| **Privacy** | See §3 and [SECURITY.md](SECURITY.md). Health Connect read-only. Sharing is opt-in for heart rate and SpO₂. |
| **Offline** | Previously synced health data remains readable from Room. Pairing, confirmed changes and fresh partner data require connectivity. |
| **Performance** | 60 fps through reveals and glass on a mid-range device. Background sync runs only with a network and a battery that is not low. No startup time target is set yet. |
| **Accessibility** | WCAG 2.2 AA. 44 dp targets. TalkBack semantics. Reduce motion honoured. Text to 200%. See [DESIGN.md](DESIGN.md) §8. |
| **Reliability** | `SyncWorker` retries up to three times for exceptions reaching its outer catch. It currently treats returned upload and download failures as completed work. Failed sharing revocations need durable retry (`SHARE-BH-03`). |
| **Quality gates** | `testDebugUnitTest` green, `compileDebugAndroidTestKotlin` compiles, `lintDebug` has 0 errors. See [EVALS.md](EVALS.md). |

## 8. Success measures

Alpha is a personal and portfolio project with no analytics goals. The product checks that matter:

1. Two phones pair on the first attempt through each of code, QR and NFC.
2. The partner's number on my phone matches what my partner sees on theirs, for today.
3. Turning a share switch off removes that metric from the partner's view, including past days.
4. No screen shows a fabricated number.

Check 1 on real NFC hardware is not yet verified (`PAIR-VER-01`).

## 9. Open questions

| Question | Where it is tracked |
| :-- | :-- |
| Require server-mediated invite redemption and restrict direct Firestore access? | `SPK-01`, `PAIR-SEC-01` in [TASKS.md](TASKS.md) |
| Which hidden settings are worth building first? | `SET-FAKE-02` |
| What should trophies be derived from? | `TROPHY-01` |
