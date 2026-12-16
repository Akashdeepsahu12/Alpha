# Product Requirements

> Status as of v2.0.3 (2026-12-02), checked against the code at commit `f438170`.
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
3. **Daily totals only leave the phone.** Raw samples, GPS routes and sensor events stay local.
4. **Offline first.** Every screen reads the local database. The network only syncs it.
5. **No switches that lie.** A control appears only when it does something.
6. **Honest numbers.** Missing is "—". Old is "Last synced <date>". Never a made-up zero or invented history.
7. **Relational, not surveilling.** Two people, one pulse. No rankings, shaming or streak guilt.

## 4. Scope

### In scope (shipped in v2.0.3)

| Area | Requirement | Acceptance |
| :-- | :-- | :-- |
| **Sign-in** | Google sign-in through Credential Manager, plus a guest/demo mode | A user reaches the pairing step. A cancelled sign-in is not an error (known gap `AUTH-UX-01`). |
| **Pairing** | Invite code, link, QR (scan or gallery) and NFC tap all complete the same link | A pending 6-digit code expires after 24 h. A couple has at most 2 members. The same parser accepts every form. A link prefills and needs a confirm tap. |
| **Unlink and re-pair** | One action to leave. "Switch partner" asks the user to type `UNLINK`, then opens the pairing page. | Both profiles lose the link atomically. |
| **Health ingestion** | Steps, active minutes, calories, heart rate and SpO₂ from Health Connect (Changes API). The step sensor is a fallback. | A phone and watch never double-count steps. A reboot never lowers the day's total. |
| **Today** | Combined steps as a large live counter with You / Together / Partner toggles, a live waveform, the couple pulse grid, couple pace vs yesterday, slide to cheer | Partner values are shown only if dated today. An older record shows "Last synced <date>". Missing shows "—". |
| **Metric detail** | Full-screen seven-day graph comparing You and Partner, with 7-day total, daily average and days ahead | Scrolling a page never scrubs the graph. |
| **Trends** | Weekly view, Health Connect status and last sync time | Status reflects the real permission and sync state. |
| **Challenges** | Steps race, total-steps goal and active-minute streak, with past duels | Progress comes from both people's daily totals and is never written by a client. Only finished duels appear, with wins, losses and ties. |
| **Couple Hub** | Partner profile and birthday, sharing card mirroring the real switches, milestones | The sharing card shows exactly what the switches say. Milestones are server-awarded (functions only). |
| **Nudge** | One swipe sends a cheer | The partner sees it live in the app. With functions deployed it also reaches a closed app by push. |
| **Widget** | Home-screen Glance widget with both rings | Reads local data only, never the network. |
| **Settings and privacy** | Per-metric sharing, appearance, reduce motion, glass switch, data transparency screen, delete my data | Each control that is visible works. |
| **Diagnostics** | A Sync banner and dialog show permission, connectivity and last-sync problems | The banner does not cover content and clears on success. |
| **In-app update** (from v2.1.0) | When a newer GitHub Release has the APK attached, a release build offers it at launch: hold the badge to download, then tap to install through Android's installer. "Remind me later" hides that version for 24 h. | Only an APK signed with Alpha's own key and newer than the running build can reach the installer; anything else is deleted. TalkBack, Switch Access and a keyboard can start it with no hold. A mandatory update (Remote Config `update_min_version_code`) has no "Remind me later". Debug builds never check. Releases are published with the APK attached from v2.1.0, so the first offer comes with the release after it. |

### Out of scope today

- Writing to Health Connect, or any health advice or scoring.
- Social features beyond one couple. Public profiles or leaderboards.
- iOS, web and Wear OS. (Android 10 / API 29 and up only.)
- Notification preferences, imperial units, biometric lock, JSON data export and a user-chosen sync cadence. These controls are hidden until built (`SET-FAKE-02`).
- Medication tracking (no data model, `MED-01`).
- A trophy system (`TROPHY-01`). Past duels show real results only.
- Deploying Cloud Functions. The app works without them (see §6).

## 5. Key flows

**First run.** Open the app and sign in. On "Invite your partner", share your invite, or tap Enter code (Scan QR code on the QR tab) if your partner invited you. Pair, see the confirmation, land on Today.

**Pair (inviter).** Invite your partner and get a 6-digit code and QR. The card's corner icons copy the code or make a new one. One Share invite sends the QR image with the link and code, or you hold the phones together. Both phones show the pairing animation. The torch blinks once, on NFC pairings only.

**Pair (joiner).** Type or paste the six digits, scan the QR (from Enter code, or Scan QR code on the invite screen's QR tab) or pick a QR image. A scanned code or a deep link prefills the field and you confirm.

**Daily use.** Open Today. The app syncs on open and every 6 hours in the background. Tap a card for its detail. Slide to cheer.

**Change partner.** Settings, Couple tab, Switch partner, type `UNLINK`, then pair again.

**Leave.** Unlink, or delete all data. Both work without functions.

**Update.** At launch a release build checks for a newer release. If there is one, the update prompt appears over whatever screen is open: hold the badge until it is charged, watch it download, then tap "Install" and confirm in Android's installer. Or tap "Remind me later".

## 6. Operating modes

| Mode | Pairing, unlink, delete, scoring, nudges | Residual limits |
| :-- | :-- | :-- |
| **Spark (today)** | In the app, enforced by `firestore.rules` | No per-user attempt limit on the redeem path (`SPK-01`, `PAIR-SEC-01`). Pushes reach only an open app. |
| **Blaze (optional)** | Cloud Functions, plus hourly challenge scoring, server milestones and FCM pushes | Closes both limits. No app change needed. |

## 7. Non-functional requirements

| Area | Requirement |
| :-- | :-- |
| **Platform** | Android 10+ (`minSdk 29`), target 35, phones and large screens (two-pane from 840 dp) |
| **Privacy** | See §3 and [SECURITY.md](SECURITY.md). Health Connect read-only. Sharing is opt-in for heart rate and SpO₂. |
| **Offline** | Every screen renders from Room with no network. Sync resumes automatically. |
| **Performance** | 60 fps through reveals and glass on a mid-range device. Background sync runs only with a network and a battery that is not low. No startup time target is set yet. |
| **Accessibility** | WCAG 2.2 AA. 44 dp targets. TalkBack semantics. Reduce motion honoured. Text to 200%. See [DESIGN.md](DESIGN.md) §8. |
| **Reliability** | Sync retries three times with backoff. A failed share revoke must eventually reach the server (known gap `SHARE-BH-03`). |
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
| Move to the Blaze plan to close the redeem-guessing risk? | `SPK-01`, `PAIR-SEC-01` in [TASKS.md](TASKS.md) |
| Which hidden settings are worth building first? | `SET-FAKE-02` |
| What should trophies be derived from? | `TROPHY-01` |
