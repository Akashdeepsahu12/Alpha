<div align="center">

<img src=".github/readme/hero.svg" alt="Alpha: two people, one pulse. Steps, heart rate and active minutes, shared live with your partner." width="100%"/>

<a href="https://github.com/Akashdeepsahu12/Alpha">
  <img src="https://readme-typing-svg.demolab.com?font=Inter&weight=500&size=22&duration=2600&pause=900&color=E3F23C&center=true&vCenter=true&width=640&lines=Close+your+day+together.;Steps%2C+heart+rate+and+active+minutes%2C+shared+live.;Pair+by+code%2C+QR+or+NFC+tap.;Offline-first.+Read-only+health+access." alt="Animated tagline: Close your day together. Steps, heart rate and active minutes, shared live. Pair by code, QR or NFC tap. Offline-first, read-only health access."/>
</a>

<br/><br/>

<a href="https://github.com/Akashdeepsahu12/Alpha/raw/main/release/Alpha-v2.0.1.apk">
  <img src=".github/readme/download.svg" alt="Download the Alpha APK, version 2.0.1, for Android 10 and newer" width="380"/>
</a>

<br/>

![Version](https://img.shields.io/badge/version-2.0.1-E3F23C?style=flat-square&labelColor=121413)
![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3F6152?style=flat-square&logo=android&logoColor=white&labelColor=121413)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-E0409A?style=flat-square&logo=kotlin&logoColor=white&labelColor=121413)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-3F6152?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=121413)
![Firebase](https://img.shields.io/badge/Firebase-Auth%20·%20Firestore%20·%20Functions-E0409A?style=flat-square&logo=firebase&logoColor=white&labelColor=121413)
![License](https://img.shields.io/badge/license-MIT-EEEAE0?style=flat-square&labelColor=121413)

</div>

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## What is Alpha?

**Alpha** (project codename *CoupleFit*) is an Android fitness app built for two. You and your partner pair your phones once, and from then on each of you sees both of your days side by side: steps, active minutes, heart rate and calories, updating live.

It isn't a leaderboard against strangers. It's a shared daily pulse. You can see how far you've walked *together*, who's ahead this week, and nudge your partner with a single swipe when they need a push.

- **Two people, one number.** The home screen leads with your combined steps for the day, then breaks it down into *You* and *Partner*.
- **Your health data stays yours.** Alpha only *reads* from Health Connect and never writes to it. You choose per metric what your partner can see.
- **Works offline.** Everything you see comes from a local database first. The network only syncs it.

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## Screens

<div align="center">
<table>
  <tr>
    <td align="center"><img src=".github/readme/screen-today.jpg" width="200" alt="Today's Pulse screen showing 7,420 combined steps in a dot-matrix counter with You, 2 and Partner toggles"/></td>
    <td align="center"><img src=".github/readme/screen-pulse.jpg" width="200" alt="Couple pulse grid of glass cards: together today, you, partner, heart rate, active minutes and a slide to cheer control"/></td>
    <td align="center"><img src=".github/readme/screen-detail.jpg" width="200" alt="Active minutes detail with a seven-day graph comparing You and Partner, plus 7-day total, daily average and days ahead"/></td>
    <td align="center"><img src=".github/readme/screen-pairing.jpg" width="200" alt="Enter the code screen with six dot-matrix digits, paste from clipboard, scan QR and upload QR from gallery"/></td>
  </tr>
  <tr>
    <td align="center"><b>Today's Pulse</b><br/><sub>Combined steps, live waveform</sub></td>
    <td align="center"><b>Couple pulse</b><br/><sub>Glass metric cards, slide to cheer</sub></td>
    <td align="center"><b>Metric detail</b><br/><sub>7-day you-vs-partner graph</sub></td>
    <td align="center"><b>Pairing</b><br/><sub>Code, QR or NFC</sub></td>
  </tr>
</table>
</div>

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## Features

### 🫀 Today: your shared pulse
- **Together counter.** A large dot-matrix display of your combined steps. Toggle between **Y** (you), **2** (together) and **P** (partner).
- **Live waveform.** An animated line under the counter traces both of your activity through the day.
- **Couple pulse grid.** Liquid-glass cards for *Together today* (with % of goal), *You*, *Partner*, *Heart rate* (bpm) and *Active minutes*.
- **Couple pace.** Compares today with yesterday on a single track, so you can see at a glance whether you're ahead.
- **Slide to cheer.** Swipe to send your partner a push notification nudge. It's rate-limited server-side so nobody gets spammed.

### 📈 Trends and metric detail
- Tap any card to open a **full-screen detail** for that metric, with a day picker across the last week.
- A **you-vs-partner graph** for the last 7 days, with *7-day total*, *daily average* and *days ahead* for each of you.
- A plain-language summary at the bottom, e.g. *"This week Partner led on 1 of 7 days."*

### 🏁 Challenges
- Start a **steps race** or an **active-minute streak** with your partner.
- Scores are computed **on the server** (`evaluateChallengesScheduled` runs hourly), so neither phone can fudge the result.

### 💞 Couple Hub
- Your partner's profile, birthday and personalization in one place.
- Milestone celebrations (10k steps, closed goals, streaks), fired once per day with no duplicates.

### 🔗 Pairing: code, QR or NFC

<div align="center">
<img src=".github/readme/pairing.svg" alt="Pairing flow: the inviter shares a 6-digit code by link, QR or NFC tap; the partner enters the code; the server checks it and both phones are paired" width="100%"/>
</div>

1. **The inviter** opens *Invite your partner* and gets a **6-digit code** (e.g. `709967`) with a matching **QR code**.
2. They share it by **link**, **QR**, or by holding the two phones together for an **NFC tap**.
3. **The partner** enters the six digits, pastes them from the clipboard, scans the QR, or picks a QR image from the gallery.
4. A Cloud Function (`redeemInvite`) checks the code **on the server**. Codes expire after **24 hours**, and a couple is capped at **2 members**.

### 🏠 Home-screen widget
- A **Jetpack Glance** widget shows both of your rings on the home screen.
- It reads **only** from the local database and never touches the network, so it's fast and battery-friendly.

### 🔒 Privacy controls
- **Read-only** Health Connect access. Alpha never writes health data.
- **Per-metric sharing toggles.** Turn off steps, workouts, calories, heart rate or SpO₂ sharing individually.
- **Unlink** at any time, and **delete all your data** with one action (`deleteUserData`, GDPR/CCPA-style).
- Raw sensor waveforms and GPS routes never leave your device. Only daily aggregates sync.

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## How it works

<div align="center">
<img src=".github/readme/architecture.svg" alt="Data flow: Health Connect and the step sensor feed Room, the local source of truth, which drives the Compose UI and the Glance widget; a sync worker uploads daily aggregates to Firestore, Cloud Functions score challenges and send FCM nudges to the partner" width="100%"/>
</div>

Alpha follows **Clean Architecture + MVVM** with **unidirectional data flow** and a strict **offline-first single source of truth**:

| Step | What happens | Where in the code |
| :-- | :-- | :-- |
| **1. Ingest** | Steps, active minutes, calories, heart rate and SpO₂ are read incrementally through the Health Connect *Changes API*, plus the phone's own step sensor. | `data/healthconnect`, `data/sensor` |
| **2. Store** | Everything lands in **Room** first. The UI and the widget observe Room `Flow`s, so screens never wait on the network. | `data/local`, `data/repository` |
| **3. Sync** | WorkManager uploads *daily aggregates only* to Firestore (on app open and periodically), then refreshes the widget. | `service`, `widget` |
| **4. Secure** | Firestore rules let you write **only your own** daily documents. Membership and invites can only be changed by Cloud Functions. | [`firestore.rules`](firestore.rules) |
| **5. React** | Cloud Functions score challenges, fire milestone events and push **FCM** nudges to your partner. | [`functions/src/index.ts`](functions/src/index.ts) |

<details>
<summary><b>☁️ Cloud Functions reference</b></summary>
<br/>

| Function | Trigger | Purpose |
| :-- | :-- | :-- |
| `createInvite` | Callable | Mints a 6-digit invite code, valid for 24 h |
| `redeemInvite` | Callable | Validates the code and links the two accounts (max 2 per couple) |
| `unlinkCouple` | Callable | Dissolves the pairing for both partners |
| `deleteUserData` | Callable | Erases all of a user's data |
| `onDailyAggregateUpdated` | Firestore write | Detects milestones (10k steps, goals, streaks) once per day |
| `onNudgeCreated` | Firestore write | Sends the partner an FCM push, rate-limited |
| `evaluateChallengesScheduled` | Hourly cron | Scores active challenges and declares winners |
| `evaluateChallengesNow` | Callable | On-demand challenge evaluation |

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

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## Tech stack

| Layer | Technology |
| :-- | :-- |
| Language | **Kotlin 2.0.21**, coroutines 1.9 and Flow, JVM 17 |
| UI | **Jetpack Compose** (BOM 2024.10.00), Material 3, Navigation Compose 2.8, custom liquid-glass renderer |
| Widget | **Jetpack Glance** 1.1.1 |
| DI | **Hilt** 2.51.1 with KSP |
| Local data | **Room** 2.6.1, DataStore 1.1.1 |
| Health | **Health Connect** 1.1.0 (read-only) and the device step sensor |
| Background | **WorkManager** 2.9.1 |
| Pairing | **ZXing** 3.5.4 (QR), Android NFC |
| Cloud | **Firebase** BOM 33.5.1: Auth, Firestore, Cloud Functions, FCM, App Check (Play Integrity), Crashlytics, Analytics, Performance, Remote Config |
| Build | AGP 8.7.2, Gradle version catalog, R8 with Baseline Profiles |
| SDK | `minSdk 29` · `targetSdk 35` · `compileSdk 35` |

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## 📲 Install the APK

<div align="center">
<a href="https://github.com/Akashdeepsahu12/Alpha/raw/main/release/Alpha-v2.0.1.apk">
  <img src=".github/readme/download.svg" alt="Download the Alpha APK, version 2.0.1" width="380"/>
</a>
</div>

| | |
| :-- | :-- |
| **File** | [`release/Alpha-v2.0.1.apk`](release/Alpha-v2.0.1.apk) |
| **Version** | 2.0.1 (version code 3) |
| **Package** | `com.couplefit` |
| **Size** | 36 MB |
| **Requires** | Android 10 (API 29) or newer, plus [Health Connect](https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata) on Android 10–13 (it's built into Android 14+) |
| **SHA-256** | `9a0b8cb15416222159628b52c8ad27bd4896905f79e5013c03a55e180b4bd945` |

1. Download the APK on your Android phone using the button above.
2. Open it. If Android asks, allow **Install unknown apps** for your browser or file manager.
3. Launch **Alpha**, sign in, and grant Health Connect **read** access when prompted.
4. Pair with your partner using a code, a QR scan or an NFC tap.

> [!NOTE]
> This is a sideload build signed with a development key, not a Play Store release. If you later install a build signed with a different key, uninstall this one first.

<details>
<summary><b>Verify the download (optional)</b></summary>
<br/>

```powershell
Get-FileHash .\Alpha-v2.0.1.apk -Algorithm SHA256
```
```bash
sha256sum Alpha-v2.0.1.apk
```
The output should match the SHA-256 in the table above.

</details>

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## 🛠️ Build from source

**Prerequisites:** JDK 17, Android Studio Ladybug (2024.2.1) or newer, and an Android 10+ device or emulator with Google Play Services and Health Connect.

```bash
git clone https://github.com/Akashdeepsahu12/Alpha.git
cd Alpha
```

**Firebase setup**
1. Create a Firebase project and put your `google-services.json` in `app/`.
2. Enable **Authentication**, **Cloud Firestore**, **Cloud Messaging** and **App Check**.
3. Deploy the rules and functions:
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes
   cd functions && npm install && npm run deploy
   ```

**Build and test**
```bash
./gradlew testDebugUnitTest            # unit tests (227 tests in 41 suites)
./gradlew compileDebugAndroidTestKotlin
./gradlew assembleDebug                # debug APK
./gradlew assembleRelease              # R8-minified release APK with Baseline Profiles
```
On Windows, use `.\gradlew.bat` instead of `./gradlew`.

<details>
<summary><b>🧪 What the tests cover</b></summary>
<br/>

- **Security contracts:** zero-trust couple linking, the 2-member cap, invite expiry, and Firestore ownership rules.
- **Data layer:** Room DAOs and migrations, partner-metric caching, sync behaviour.
- **Privacy:** permission minimization (read-only health access, no write permissions).
- **Pairing:** invite code parsing, QR payloads and NFC invites.
- **UI:** Compose tests for dashboard states and metric cards.

</details>

<details>
<summary><b>✨ Motion and accessibility notes</b></summary>
<br/>

- Dot-matrix counters and the spinning-digit reels animate only the digits that changed, on the GPU via `graphicsLayer`, with tabular numerals so widths never jitter.
- All motion respects the system **Remove animations** setting (`ANIMATOR_DURATION_SCALE == 0`).
- Animated numbers expose their full value to TalkBack once, instead of reading each reel.
- Touch targets are at least 44×44 dp, and text meets WCAG 2.2 AA contrast.
- The animated images in this README also honour `prefers-reduced-motion`.

</details>

<img src=".github/readme/divider.svg" alt="" width="100%"/>

## 📚 Documentation

Detailed design notes, phase plans and release notes live in [`Documentation/`](Documentation/). Start at the [index](Documentation/INDEX.md), or see the [v2.0.1 release notes](Documentation/RELEASE_NOTES_v2.0.1.md).

## 📄 License

[MIT](LICENSE) © 2026 Akash Deep Sahu

<div align="center">
<br/>
<sub>Made for two. 🫶</sub>
</div>
