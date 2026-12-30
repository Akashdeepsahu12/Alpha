<a id="readme-top"></a>

<div align="center">

<img src=".github/readme/hero.svg" width="100%" alt="Alpha: two people, one pulse. A couple-fitness app for Android that shares steps, heart rate and active minutes live with your partner."/>

<br/><br/>

<a href="https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.2.0/Alpha-v2.2.0.apk"><img src=".github/readme/download.svg" width="400" alt="Download the Alpha APK: version 2.2.0, 36 MB, Android 10 and newer"/></a>

<br/><br/>

![Version](https://img.shields.io/badge/version-2.2.0-E3F23C?style=flat-square&labelColor=121413)
![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3F6152?style=flat-square&logo=android&logoColor=white&labelColor=121413)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-E0409A?style=flat-square&logo=kotlin&logoColor=white&labelColor=121413)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-3F6152?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=121413)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20·%20Firestore%20·%20Functions-E0409A?style=flat-square&logo=firebase&logoColor=white&labelColor=121413)
![Health Connect](https://img.shields.io/badge/Health%20Connect-read--only-E3F23C?style=flat-square&labelColor=121413)
![Unit tests](https://img.shields.io/badge/unit%20tests-296%20passing-3F6152?style=flat-square&labelColor=121413)
![License](https://img.shields.io/badge/license-MIT-EEEAE0?style=flat-square&labelColor=121413)

<br/>

<a href="#whats-new"><kbd>&nbsp;What’s new&nbsp;</kbd></a>
<a href="#overview"><kbd>&nbsp;Overview&nbsp;</kbd></a>
<a href="#screens"><kbd>&nbsp;Screens&nbsp;</kbd></a>
<a href="#features"><kbd>&nbsp;Features&nbsp;</kbd></a>
<a href="#pairing"><kbd>&nbsp;Pairing&nbsp;</kbd></a>
<a href="#architecture"><kbd>&nbsp;Architecture&nbsp;</kbd></a>
<a href="#privacy"><kbd>&nbsp;Privacy&nbsp;</kbd></a>
<a href="#stack"><kbd>&nbsp;Stack&nbsp;</kbd></a>
<a href="#install"><kbd>&nbsp;Install&nbsp;</kbd></a>
<a href="#build"><kbd>&nbsp;Build&nbsp;</kbd></a>
<a href="#next"><kbd>&nbsp;Roadmap&nbsp;</kbd></a>

</div>

<br/>

<a id="whats-new"></a>
<a href="Documentation/PLAN.md#2-releases"><img src=".github/readme/release.svg" width="100%" alt="What's new in Alpha 2.2.0: simpler to pair. A new app icon: a soft A, the two of you joined by three steps. One Share invite: QR image, link and code in a single share. Scan, then confirm: a scanned QR fills in the code for one tap. A calmer sign-in: fewer links, and no logo inside the app. No double codes: a second tap can't mint a second invite code."/></a>

<p align="center"><sub><b>v2.2.0</b> &nbsp;·&nbsp; December 17, 2026 &nbsp;·&nbsp; <a href="Documentation/PLAN.md#2-releases">Release notes</a> &nbsp;·&nbsp; <a href="https://github.com/Akashdeepsahu12/Alpha/releases">All releases</a> &nbsp;·&nbsp; <a href="#install">Install</a> &nbsp;·&nbsp; <a href="#next">Release history</a></sub></p>

<br/>

<a id="overview"></a>
<img src=".github/readme/chapter-overview.svg" width="100%" alt="Chapter 1. What is Alpha? A fitness app built for two."/>

**[Explore the screen designs and seven architecture diagrams](.archify/index.html)** · [CodeBread source map](.codebread/index.html) · [Audit findings](Documentation/TASKS.md) · [Verification](Documentation/EVALS.md)

Open the HTML files from a local checkout. The working branch `release/2.3.2` still builds version 2.2.0 (7). Release artwork and download links describe the December 17 APK. The current source includes later design, privacy and tooling work.

**Alpha** (project codename *CoupleFit*) is an Android fitness app built for two. You and your partner pair your phones once. From then on, each of you sees both of your days side by side: steps, active minutes, heart rate and calories, updating live.

<img src=".github/readme/manifesto.svg" width="100%" alt="Not a leaderboard against strangers. A shared daily pulse: two people, one number."/>

How far you've walked *together*, who's ahead this week, and a one-swipe nudge when your partner needs a push. That's the whole idea.

<table>
<tr>
<td width="33%" valign="top">

**👥 Two people, one number**

Today leads with your combined steps, then splits them into *You* and *Partner*.

</td>
<td width="33%" valign="top">

**🔒 Your data stays yours**

Alpha reads Health Connect. See the [sharing limits](Documentation/SECURITY.md) before pairing.

</td>
<td width="33%" valign="top">

**📴 Works offline**

Room keeps daily history available offline. Pairing and live updates need a connection.

</td>
</tr>
</table>

<img src=".github/readme/stats.svg" width="100%" alt="By the numbers: 2 people per couple, 5 sharing toggles, 0 writes to Health Connect, 24-hour invite codes, 8 Cloud Functions, 291 unit tests in 47 suites."/>

<br/>

<a id="screens"></a>
<img src=".github/readme/chapter-screens.svg" width="100%" alt="Chapter 2. A look inside. Dot-matrix numbers, liquid glass, live waveforms."/>

<img src=".github/readme/showcase.svg" width="100%" alt="Animated tour of four screens in a phone frame: Today's Pulse, Couple pulse, Metric detail and Pairing, each with a short description."/>

<div align="center">
<table>
  <tr>
    <td align="center"><img src=".github/readme/screen-today.jpg" width="190" alt="Today's Pulse screen showing 7,420 combined steps in a dot-matrix counter with You, 2 and Partner toggles"/></td>
    <td align="center"><img src=".github/readme/screen-pulse.jpg" width="190" alt="Couple pulse grid of glass cards: together today, you, partner, heart rate, active minutes and a slide to cheer control"/></td>
    <td align="center"><img src=".github/readme/screen-detail.jpg" width="190" alt="Active minutes detail with a seven-day graph comparing You and Partner, plus 7-day total, daily average and days ahead"/></td>
    <td align="center"><img src=".github/readme/screen-pairing.jpg" width="190" alt="Enter the code screen with six dot-matrix digits, paste from clipboard, scan QR and upload QR from gallery"/></td>
  </tr>
  <tr>
    <td align="center"><b>Today's Pulse</b><br/><sub>Combined steps, live waveform</sub></td>
    <td align="center"><b>Couple pulse</b><br/><sub>Glass metric cards, slide to cheer</sub></td>
    <td align="center"><b>Metric detail</b><br/><sub>7-day you-vs-partner graph</sub></td>
    <td align="center"><b>Pairing</b><br/><sub>Code, QR or NFC</sub></td>
  </tr>
</table>
</div>

<br/>

<a id="features"></a>
<img src=".github/readme/chapter-features.svg" width="100%" alt="Chapter 3. Everything you share, and nothing you don't want to."/>

<img src=".github/readme/features.svg" width="100%" alt="Six features, each animated: couple pulse cards with a beating heart, seven-day trends, a steps race, slide to cheer, home-screen widget rings and a 10K milestone."/>

### 🫀 Today: your shared pulse
- **Together counter.** A large dot-matrix display of your combined steps. Toggle between you, **2** (together) and your partner; each chip shows a first initial (**Y** and **P** until names are set).
- **Live waveform.** An animated line under the counter traces both of your activity through the day.
- **Couple pulse grid.** Liquid-glass cards for *Together today* (with % of goal), *You*, *Partner*, *Heart rate* (bpm) and *Active minutes*.
- **Only today counts.** Partner figures come from today's sync. An older record is labelled *Last synced Nov 14* and never added to today, and a missing reading shows "—", not zero.
- **Couple pace.** Compares today with yesterday on a single track, so you can see at a glance whether you're ahead.
- **Slide to cheer.** Swipe to nudge your partner. They see it live in the app, or as a push notification when Cloud Functions are deployed.

### 📈 Trends and metric detail
- In **Trends**, compare both people or focus on one. Tap or drag across daily bars for Week and Month, or monthly totals for Year.
- Tap a Today card for a **full-screen detail** of that metric, with a day picker across the last week.
- A **you-vs-partner graph** for the last 7 days, with *7-day total*, *daily average* and *days ahead* for each of you.
- A plain-language summary at the bottom, for example *"This week Partner led on 1 of 7 days."*
- The sensor card shows the **real Health Connect status** and the time of the last sync.

### 🏁 Challenges
- Start a **steps race**, a **total-steps** goal or an **active-minute streak** with your partner.
- Progress is computed from both of your daily totals and is never written by a phone: in the app on the free Spark plan, or hourly by `evaluateChallengesScheduled` when Cloud Functions are deployed.
- **Past duels** lists your real finished challenges, with wins, losses and ties. Trophies only ever show what you've earned; the trophy system itself is on the [roadmap](#next).

### 💞 Couple Hub
- Your partner's profile, birthday and personalization in one place.
- The sharing card mirrors your **actual sharing switches**, row by row.
- Milestone awards depend on the optional `onDailyAggregateUpdated` backend. The Hub heartbeat is local feedback.

### 🏠 Home-screen widget
- A **Jetpack Glance** widget shows both of your rings on the home screen.
- The display reads Room. **Poke** sends a nudge when linked. Its immediate confirmation is optimistic.

<br/>

<a id="pairing"></a>
<img src=".github/readme/chapter-pairing.svg" width="100%" alt="Chapter 4. Pair in seconds. A code, a QR scan, or a tap of two phones."/>

<img src=".github/readme/pairing.svg" width="100%" alt="Pairing in three acts: the inviter shares a 6-digit code by invite link, QR scan or NFC tap; the partner's phone fills in the six digits; the server checks the code in one atomic transaction; both phones read Paired. Codes expire after 24 hours and a couple has at most 2 members."/>

1. **The inviter** opens *Invite your partner* and gets a **6-digit code** (for example `709967`) with a matching **QR code**.
2. They share it by **link**, **QR**, or by holding the two phones together for an **NFC tap** (host card emulation).
3. **The partner** enters the six digits, pastes them from the clipboard, scans the QR, or picks a QR image from the gallery.
4. The code is checked **server-side**: by the `redeemInvite` Cloud Function when it's deployed, otherwise by Firestore security rules inside one atomic transaction. Codes expire after **24 hours**, and a couple is capped at **2 members**.

> [!TIP]
> **Switching partners?** In *Settings*, **Re-link / Switch Partner** asks you to type `UNLINK`, then takes you straight to the pairing page. Not paired yet? **Pair with partner** opens it directly.

<br/>

<a id="architecture"></a>
<img src=".github/readme/chapter-architecture.svg" width="100%" alt="Chapter 5. How it works. Offline-first, with one source of truth."/>

<img src=".github/readme/architecture.svg" width="100%" alt="Data flow: Health Connect and the step sensor feed Room, the local source of truth, which drives the Compose UI and the Glance widget; a sync worker uploads daily aggregates to Firestore; Cloud Functions score challenges and send FCM nudges to the partner"/>

Alpha follows **Clean Architecture + MVVM** with **unidirectional data flow** and a strict **offline-first single source of truth**:

| Step | What happens | Where in the code |
| :-- | :-- | :-- |
| **1. Ingest** | Health Connect provides steps, heart rate, total calories and oxygen readings. Foreground sync can fall back to the hardware step counter. Active minutes are estimated. | `data/healthconnect`, `data/sensor` |
| **2. Store** | Room v4 stores samples and daily aggregates for screens and the widget. | `data/local`, `data/repository` |
| **3. Sync** | Foreground refresh and constrained six-hour work exchange summaries. Separate writes carry preferences and diagnostics. | `service`, `widget` |
| **4. Secure** | Firestore rules let you write **only your own** daily documents. Pairing is one atomic transaction the rules check end to end, and invite codes can be looked up one at a time but never listed. | [`firestore.rules`](firestore.rules) |
| **5. React** | With Cloud Functions deployed: hourly challenge scoring, milestones and **FCM** pushes. On the free Spark plan, the app scores challenges and delivers nudges itself, under the same rules. | [`functions/src/index.ts`](functions/src/index.ts) |

<details>
<summary><b>☁️ Cloud Functions reference</b></summary>
<br/>

| Function | Trigger | Purpose |
| :-- | :-- | :-- |
| `createInvite` | Callable | Mints a 6-digit invite code, valid for 24 h |
| `redeemInvite` | Callable | Validates the code and links the two accounts (max 2 per couple) |
| `unlinkCouple` | Callable | Dissolves the pairing for both partners |
| `deleteUserData` | Callable | Requests server-side deletion when deployed |
| `onDailyAggregateUpdated` | Firestore write | Detects milestones (10k steps, goals, streaks) once per day |
| `onNudgeCreated` | Firestore write | Sends the partner an FCM push, with a cooldown |
| `evaluateChallengesScheduled` | Hourly cron | Scores active challenges and declares winners |
| `evaluateChallengesNow` | Callable | On-demand challenge evaluation |

The Spark path supports in-app pairing, unlink, best-effort cleanup, scoring and foreground nudges. Firestore rules govern direct writes. The callable rate limiter and closed-app pushes require separate backend support.

</details>

<details>
<summary><b>🗂️ Project structure</b></summary>
<br/>

```text
app/src/main/java/com/couplefit/
├── data/
│   ├── healthconnect/   Health Connect client and Changes API ingestion
│   ├── sensor/          On-device step counter
│   ├── local/           Room database, DAOs, entities (the source of truth)
│   ├── remote/          Firestore and Functions clients
│   ├── pairing/         Invite codes, QR generation and scanning, NFC invites
│   └── repository/      Repositories combining local and remote
├── domain/              Models and repository interfaces
├── di/                  Hilt modules
├── service/             WorkManager sync workers, FCM service
├── widget/              Jetpack Glance home-screen widget
└── ui/
    ├── dashboard/       Today screen
    ├── veri/            Couple pulse grid, live hero, metric detail, motion
    ├── glass/           Liquid-glass rendering engine
    ├── challenge/       Challenges
    ├── trends/          Health trends
    ├── hub/             Couple Hub
    └── auth/ settings/ healthconnect/ navigation/ theme/ components/
functions/src/index.ts   Cloud Functions (TypeScript)
firestore.rules          Firestore security rules
```

</details>

<br/>

<a id="privacy"></a>
<img src=".github/readme/chapter-privacy.svg" width="100%" alt="Chapter 6. Your data stays yours. Health access, sharing and its limits."/>

<img src=".github/readme/privacy.svg" width="100%" alt="Raw heart-rate samples, GPS routes and sensor events stay on your phone; daily totals sync. Your partner sees steps, workouts and calories by default; heart rate and SpO2 are opt-in."/>

- **Read-only Health Connect.** Alpha asks only for read permissions and never writes health data.
- **Per-metric sharing.** Steps, workouts and calories are shared by default. Heart rate and SpO₂ stay off until you turn them on.
- **Sharing limits.** Raw heart and oxygen samples stay local. Workouts also shares calories. Diagnostics can include steps with step sharing off. Older partner data can remain cached.
- **Owner-only writes.** You can write only your own daily documents. Milestones and challenge results are never client-writable.
- **Review before use.** The [audit](Documentation/TASKS.md) covers account isolation, synthetic tablet readings, disabled metrics and stale data.
- **Account removal.** Unlink and cloud deletion are separate actions. The direct deletion path can leave cloud records, the Auth account and local data behind.

<br/>

<a id="stack"></a>
<img src=".github/readme/chapter-stack.svg" width="100%" alt="Chapter 7. Built with Kotlin, Jetpack Compose and Firebase."/>

<img src=".github/readme/stack.svg" width="100%" alt="Tech stack marquee: Kotlin 2.0, Jetpack Compose, Material 3, Room, Hilt, WorkManager, Glance, DataStore, Coroutines and Flow; Health Connect, Firebase Auth, Cloud Firestore, Cloud Functions, Cloud Messaging, App Check, Crashlytics, ZXing and NFC."/>

| Layer | Technology |
| :-- | :-- |
| Language | **Kotlin 2.0.21**, coroutines 1.9 and Flow, JVM 17 |
| UI | **Jetpack Compose** (BOM 2024.10.00), Material 3, Navigation Compose 2.8, custom liquid-glass renderer |
| Widget | **Jetpack Glance** 1.1.1 |
| DI | **Hilt** 2.51.1 with KSP |
| Local data | **Room** 2.6.1, DataStore 1.1.1 |
| Health | **Health Connect** 1.1.0 (read-only) and the device step sensor |
| Background | **WorkManager** 2.9.1 |
| Pairing | **ZXing** 3.5.4 (QR), Android NFC host card emulation |
| Cloud | **Firebase** BOM 33.5.1: Auth, Firestore, Cloud Functions, FCM, App Check (Play Integrity), Crashlytics, Analytics, Performance, Remote Config |
| Build | AGP 8.7.2, Gradle 8.14.9 wrapper, R8 with Baseline Profiles |
| SDK | `minSdk 29` · `targetSdk 35` · `compileSdk 35` |

<br/>

<a id="install"></a>
<img src=".github/readme/chapter-install.svg" width="100%" alt="Chapter 8. Get the APK. Sideload it on Android 10 or newer."/>

<div align="center">
<a href="https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.2.0/Alpha-v2.2.0.apk"><img src=".github/readme/download.svg" width="400" alt="Download the Alpha APK: version 2.2.0, 36 MB, Android 10 and newer"/></a>
</div>

<br/>

<img src=".github/readme/install.svg" width="100%" alt="Install in four steps: 1, download Alpha-v2.2.0.apk, 36 MB. 2, allow your browser to install apps. 3, sign in with Google, or explore the demo. 4, pair up by code, QR scan or NFC tap."/>

| | |
| :-- | :-- |
| **File** | [`Alpha-v2.2.0.apk`](https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.2.0/Alpha-v2.2.0.apk) on the [v2.2.0 release](https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.2.0), also at [`release/Alpha-v2.2.0.apk`](release/Alpha-v2.2.0.apk) |
| **Version** | 2.2.0 (version code 7) |
| **Package** | `com.couplefit` |
| **Size** | 36 MB (38,025,745 bytes) |
| **Requires** | Android 10 (API 29) or newer, plus [Health Connect](https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata) on Android 10–13 (it's built into Android 14+) |
| **SHA-256** | `c46ea293ab3dd8310723bdfc56d34c67ce0841bcff425e6ae1f867a5191cc74b` |
| **Signing certificate** | SHA-1 `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0` |

1. Download the APK on your Android phone using the button above.
2. Open it. If Android asks, allow **Install unknown apps** for your browser or file manager.
3. Launch **Alpha**, sign in, and grant Health Connect **read** access when prompted.
4. Pair with your partner using a code, a QR scan or an NFC tap.

> [!NOTE]
> This is a sideload build, not a Play Store release. **On v2.1.0?** Alpha offers this update itself: hold the update badge when it appears, or install over it. **Coming from v2.0.2 or v2.0.3?** Install over it: it's signed with the same key, so your data stays. **Coming from v2.0.1?** Uninstall it first. It was signed with a different key, and Android won't update an app across signing keys.

<details>
<summary><b>Verify the download (optional)</b></summary>
<br/>

```powershell
Get-FileHash .\Alpha-v2.2.0.apk -Algorithm SHA256
```
```bash
sha256sum Alpha-v2.2.0.apk
apksigner verify --print-certs Alpha-v2.2.0.apk   # Android SDK build-tools
```
The hash should match the SHA-256 above, and `apksigner` should print the signing certificate's SHA-1 from the table.

</details>

<br/>

<a id="build"></a>
<img src=".github/readme/chapter-build.svg" width="100%" alt="Chapter 9. Build from source. Clone it, add Firebase, run Gradle."/>

<img src=".github/readme/terminal.svg" width="100%" alt="Build from source: git clone, then ./gradlew testDebugUnitTest runs 291 unit tests in 47 suites with none failing, and ./gradlew assembleRelease builds the R8-minified 36 MB APK."/>

**Current branch** · The unreleased Cobalt Shift background draws animated bands in Kotlin. It uses an eight-second loop and freezes on the opening frame with Reduce Motion. The v2.2.0 artwork above shows the published release's test counts. See [verification results](Documentation/EVALS.md) for the latest tests and emulator performance.

**Prerequisites:** JDK 17, Android Studio Ladybug (2024.2.1) or newer, and an Android 10+ device or emulator with Google Play Services and Health Connect.

```bash
git clone https://github.com/Akashdeepsahu12/Alpha.git
cd Alpha
```

**Firebase setup**
1. Download the Android configuration for `com.couplefit` from your Firebase project and save it as `app/google-services.json`. The CI placeholder can fail at startup. Keep the live file out of Git.
2. Enable **Authentication**, **Cloud Firestore**, **Cloud Messaging** and **App Check**.
3. Deploy the rules (required) and, on the Blaze plan, the functions (optional):
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes
   cd functions && npm ci && npm run deploy
   ```

**Local development tools**

From the app root, run the following commands as needed. The optional Three.js diorama watches local edits. It stays outside the Android APK.

```powershell
npm ci --prefix .diorama
node .diorama/serve.mjs
```

Open [the live diorama](http://127.0.0.1:5173/) on the same computer. Press **C** to simulate a change or **Space** to pause. Stop the foreground server with Ctrl+C.

Run `python .archify/render.py` with Python 3.10+ to render the seven local candidate files. Read the [CodeBread guide](.codebread/CODEBREAD.md) before refreshing the source map. It embeds code. Keep it private.

**Run in Android Studio**

Open the directory containing `settings.gradle.kts`. Set **Gradle JDK** to JDK 17 under **Settings → Build, Execution, Deployment → Build Tools → Gradle**. Sync the project, select the `app` configuration and your device, then click **Run**. For terminal builds, set `JAVA_HOME` to your JDK 17 installation.

**Build and test**
```bash
./gradlew testDebugUnitTest            # unit tests (296 tests in 48 suites)
./gradlew compileDebugAndroidTestKotlin
./gradlew assembleDebug                # debug APK
./gradlew assembleRelease              # R8-minified release APK with Baseline Profiles
```
On Windows, use `.\gradlew.bat` instead of `./gradlew`. Release builds are signed only when a `keystore.properties` file points at a release key; without one, `assembleRelease` produces an unsigned APK.

<details>
<summary><b>🧪 What the tests cover</b></summary>
<br/>

- **Security contracts:** zero-trust couple linking, the 2-member cap, invite expiry, and Firestore ownership rules.
- **Data layer:** Room DAO queries (migration coverage remains open), partner-metric caching, sync behaviour.
- **Honest numbers:** partner data counts as today's only when it is from today (`PartnerTodayTest`).
- **Privacy:** permission minimization (read-only health access, no write permissions).
- **Pairing:** invite code parsing, QR payloads, NFC invites and the switch-partner path.
- **UI:** Compose tests for dashboard states and metric cards.

</details>

<details>
<summary><b>✨ Motion and accessibility notes</b></summary>
<br/>

- Dot-matrix counters and the spinning-digit reels animate only the digits that changed, on the GPU via `graphicsLayer`, with tabular numerals so widths never jitter.
- Reduce Motion and the Android animation setting control most effects. Couple Hub still needs to apply the effective preference.
- Animated numbers expose their full value to TalkBack once, instead of reading each reel.
- The design targets 44 dp minimum controls and accessible contrast. Verify real touch bounds and TalkBack on a device.
- Every animated image in this README honours `prefers-reduced-motion`: with motion turned off, each one shows its finished frame.

</details>

<details>
<summary><b>🎨 How the README artwork is made</b></summary>
<br/>

Every image above is an animated SVG generated by [`.github/readme/src/build.mjs`](.github/readme/src/build.mjs), with no dependencies beyond Node 18+. GitHub can't load web fonts in a README, so the generator outlines all text into vector paths using the openly licensed fonts that ship with Android Studio: **Inter** for display and body, **Noto Serif Italic** for accents and **JetBrains Mono** for labels. The numerals use the app's own 5×7 dot-matrix construction. Motion is plain CSS inside each SVG, so it runs anywhere an image does.

```bash
node .github/readme/src/build.mjs          # rebuild every image
node .github/readme/src/build.mjs hero     # or just one scene
```

See [`.agents/skills/alpha-release/SKILL.md`](.agents/skills/alpha-release/SKILL.md) for the scene list, the motion rules and the release steps.

</details>

<br/>

<a id="next"></a>
<img src=".github/readme/chapter-next.svg" width="100%" alt="Chapter 10. What's next. Releases, roadmap and credits."/>

<img src=".github/readme/timeline.svg" width="100%" alt="Releases and roadmap: 2.0.0 on October 22, live couple sync; 2.0.1 on October 22, first public APK; 2.0.2 on December 2, sign-in fixed; 2.0.3 on December 2, honest by default; 2.1.0 on December 10, in-app updates; 2.2.0 on December 17, simpler pairing. Planned, not yet in the app: biometric app lock, notification settings, imperial units, data export, trophies, sync cadence."/>

### 🗺️ Roadmap

v2.0.3 hid the settings that didn't do anything yet. Each one comes back when it works end to end:

| Planned | What it takes |
| :-- | :-- |
| **Biometric app lock** | `androidx.biometric` and a lock screen in front of the app |
| **Notification settings** | Preferences the push service actually reads |
| **Imperial units** | A units preference that every screen formats with |
| **Data export** | A GDPR / CCPA JSON export of everything Alpha stores about you |
| **Sync cadence** | A background interval you choose (today: every 6 hours, plus when the app opens) |
| **Trophies** | Awards derived from finished duels: first win, streaks |

These are tracked as `SET-FAKE-02` and `TROPHY-01` in [`Documentation/TASKS.md`](Documentation/TASKS.md), with the rest of the backlog.

### 🏷️ Release history

| Version | Date | Highlights | Notes |
| :-- | :-- | :-- | :-- |
| **2.2.0** | Dec&nbsp;17,&nbsp;2026 | A new app icon; one "Share invite" for QR, link and code; scan-then-confirm pairing; a calmer sign-in with no logo inside the app | [Release](https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.2.0) · [Notes](Documentation/PLAN.md#2-releases) |
| **2.1.0** | Dec&nbsp;10,&nbsp;2026 | Updates inside the app (hold to update, genuine APKs only); Settings rebuilt; light-mode contrast fixed | [Release](https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.1.0) · [Notes](Documentation/PLAN.md#2-releases) |
| **2.0.3** | Dec&nbsp;2,&nbsp;2026 | Honest by default: a working pairing path, today-only partner data, real past duels, no dead switches | [Notes](Documentation/PLAN.md#2-releases) |
| **2.0.2** | Dec&nbsp;2,&nbsp;2026 | Google sign-in restored; signed with Alpha's own release key | [Notes](Documentation/PLAN.md#2-releases) |
| **2.0.1** | Oct&nbsp;22,&nbsp;2026 | First public APK | [Notes](Documentation/PLAN.md#2-releases) |
| **2.0.0** | Oct&nbsp;22,&nbsp;2026 | Live couple sync, Health Connect ingestion, home-screen widget | [Notes](Documentation/PLAN.md#2-releases) |

From v2.1.0 every release is on the [Releases page](https://github.com/Akashdeepsahu12/Alpha/releases) with its APK attached. Earlier APKs stay available from their releases and tags: [v2.1.0](https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.1.0), [v2.0.3](https://github.com/Akashdeepsahu12/Alpha/blob/v2.0.3/release/Alpha-v2.0.3.apk).

### 🙏 Credits

- The artwork's type is **Inter** (Rasmus Andersson), **Noto Serif** (Google) and **JetBrains Mono** (JetBrains), all under the SIL Open Font License 1.1, outlined into the images.
- Built on Jetpack (Compose, Room, WorkManager, Glance, Health Connect), Firebase, Hilt and ZXing.

### 🤝 Contributing

Issues and pull requests are welcome. Keep `./gradlew testDebugUnitTest` green, and if you touch the README artwork, rebuild it with `node .github/readme/src/build.mjs` and commit the SVGs together with their source.

### 📚 Documentation

The project's documents are kept to one short set. Start with the one that matches your question:

| Document | What it answers |
| :-- | :-- |
| [`PRD.md`](Documentation/PRD.md) | What Alpha must do, and what it won't |
| [`ARCHITECTURE.md`](Documentation/ARCHITECTURE.md) | How it is built: packages, data model, sync, pairing, build and CI |
| [`DESIGN.md`](Documentation/DESIGN.md) | The Veri look: colour, type, motion, accessibility, copy |
| [`PLAN.md`](Documentation/PLAN.md) | Release history, phase history and the roadmap |
| [`TASKS.md`](Documentation/TASKS.md) | The live backlog |
| [`MEMORY.md`](Documentation/MEMORY.md) | Decisions, lessons and gotchas |
| [`SECURITY.md`](Documentation/SECURITY.md) | Trust model, Firestore rules, permissions, signing, known risks |
| [`EVALS.md`](Documentation/EVALS.md) | Quality gates, test inventory and how a change is verified |
| [`PROMPTS.md`](Documentation/PROMPTS.md) | Prompts used to build and test Alpha (the app has no runtime AI) |

Contributors and coding agents: read [`AGENTS.md`](AGENTS.md) first. The earlier phase plans, reports and per-version notes were retired on 2026-12-04 and remain in git history (`git show f438170:Documentation/<file>.md`).

### 📄 License

[MIT](LICENSE) © 2026 Akash Deep Sahu

<br/>

<img src=".github/readme/footer.svg" width="100%" alt="Made for two. Alpha, CoupleFit, MIT licence, 2026."/>

<div align="center">
<sub><a href="#readme-top">↑ Back to top</a></sub>
</div>
