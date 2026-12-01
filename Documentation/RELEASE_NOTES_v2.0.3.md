# Alpha — Release v2.0.3

**Release Tag:** `v2.0.3`
**Version Code:** `5`
**Version Name:** `2.0.3`
**Release Date:** December 2, 2026
**Min SDK:** 29 (Android 10) · **Target SDK:** 35 (Android 15)

## Download

| | |
| :-- | :-- |
| **File** | [`release/Alpha-v2.0.3.apk`](../release/Alpha-v2.0.3.apk) (R8 minified, resource-shrunk) |
| **Size** | 37,737,981 bytes (36 MB) |
| **SHA-256** | `b52e4ae55d3b5e882850345b634c2fadae3ebbc209d818703725049065cb7f13` |
| **Signing certificate SHA-1** | `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0` |

## Upgrading

- **From v2.0.2:** install over it. It is signed with the same release key, so the update keeps your data and your sign-in.
- **From v2.0.1:** uninstall first. v2.0.1 was signed with a development key ([v2.0.2 notes](RELEASE_NOTES_v2.0.2.md)).

## What's new: honest by default

- **Pairing that leads somewhere** (`SET-PAIR-01`, `SET-PAIR-02`). *Settings › Re-link / Switch Partner* asks you to type UNLINK and then opens the pairing page. Before, it opened a code dialog that always failed for a paired account. Not paired yet? *Pair with partner* opens the pairing page directly. A demo session no longer offers an unlink that could only fail.
- **Today means today** (`UI-STALE-01`, `DATE-ROLL-01`). The dashboard showed a partner's newest record of any age as today's: a week-old 5,928 steps became "Together 5,928 steps today". Only a record dated today counts now; an older one reads "Last synced Nov 14". The dashboard also notices when midnight passes while the app is open.
- **Trophies you earned** (`UI-HONEST-02`). *Challenges › Trophies* showed invented history (win counts, duels, October dates). It now says "No trophies yet" and lists your real finished duels, with ties.
- **No dead switches** (`SET-FAKE-01`). Settings had a sync schedule, notification switches, a units switch, a biometric app lock and a data export that did nothing. They are hidden until they work; they are on the [roadmap](../README.md#next).
- **Status that's real** (`UI-HONEST-03`, `UI-HONEST-04`, `UI-HR-01`). Trends shows the real Health Connect state and last sync time, Couple Hub's sharing rows follow your switches, and a missing heart rate reads "—" instead of "0 bpm".
- **Nothing under the dock** (`UI-DUP-01`, `UI-DOCK-01`, `UI-OVERLAP-01`). One card per Health Connect blocker, every list clears the floating dock, and "Who's ahead" no longer overlaps itself.
- **Under the hood** (`TRENDS-LEAK-01`, `VITALS-LEAK-01`, `LINT-API-01`). Two Flow collector leaks are fixed, and the mesh gradient's Android 13 check is now one lint can see, so `lintDebug` reports no errors.

## Verification

- `testDebugUnitTest` 244/244 in 43 suites (0 failures, 0 skipped); `compileDebugAndroidTestKotlin` green; `lintDebug` 0 errors (179 warnings).
- `apksigner` verifies one signer, `CN=CoupleFit Release`, certificate SHA-1 above (APK Signature Scheme v2); `aapt2` reports `versionCode 5`, `versionName 2.0.3`.
- On emulator-5554 this APK installed over v2.0.2 as an update (first-install time unchanged), opened signed in to Today with the pair intact, showed the partner tile as "Last synced Nov 14", and Settings reads "Alpha v2.0.3".
- The UI changes themselves were verified on the same emulator before release ([Fixinglist.md](Fixinglist.md) section "UI audit: pairing path and honest UI").
- **Not verified**: a physical phone; TalkBack speech; the pairing page after a real unlink (the test pair was kept).

Details: [Fixinglist.md](Fixinglist.md) sections "UI audit: pairing path and honest UI" and "Release v2.0.3, README second pass and CI".
