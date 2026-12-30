---
name: alpha-release
description: Cut a release of the Alpha (CoupleFit) Android app. Bump the version, run the gates, build and verify the signed APK, rebuild the generated README artwork, write the release row in Documentation/PLAN.md, then commit, tag and (only when asked) push. Use when asked to "release", "update the app release", "ship vX.Y.Z", or "rebuild the README art".
---

# Alpha release

A release is: **a signed APK committed at `release/Alpha-vX.Y.Z.apk`, updated README art and links, a row in `Documentation/PLAN.md`, an annotated git tag pushed to the `alpha-repo` remote, and a GitHub Release on that tag with the APK attached** (published with the GitHub CLI since v2.1.0). The README download button links to the Release asset. The in-app updater reads the latest GitHub Release, so step 12 is how installed phones (v2.1.0 and later) hear about a new version.

Claude Code does not auto-discover `.agents/skills/`. Read this file and follow it.

## Preconditions

- On branch `alpha`, working tree understood (`git status`). Do not release over unrelated uncommitted work.
- `keystore.properties` exists in the repo root (gitignored) and points at `~/.couplefit/couplefit-release.jks`. **Without it the APK is unsigned and unusable.** Never read, print or commit it.
- The emulator `emulator-5554` is running and signed in. Never unlink its pair.
- Decide the version: patch for fixes, minor for features. Read the current values from `app/build.gradle.kts`. The December 2026 baseline is `2.2.0`, `versionCode 7` (increase `versionCode` by 1 every release).
- The GitHub CLI is installed (`C:\Program Files\GitHub CLI\gh.exe`, from `winget install GitHub.cli`) and signed in (`gh auth status`). If it is not signed in, the owner runs `gh auth login --web`. Never handle the token.

## Steps

1. **Bump** `versionCode` and `versionName` in `app/build.gradle.kts`.
2. **Gates** (PowerShell, repo root):
   ```powershell
   .\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin lintDebug
   ```
   All tests pass, the instrumented tests compile, lint has 0 errors. Note the test and suite counts from `app/build/test-results/testDebugUnitTest/*.xml` (v2.0.3: 244 tests, 43 suites).
3. **Build** (about 8 minutes; run it in the background):
   ```powershell
   .\gradlew.bat assembleRelease
   ```
4. **Verify the APK.** Use `apksigner` and `aapt2` from the Android SDK `build-tools` folder.
   ```powershell
   apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
   aapt2 dump badging app\build\outputs\apk\release\app-release.apk | Select-String "package:"
   Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256
   ```
   Expect one signer, `CN=CoupleFit Release`, SHA-1 `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0`, and the new `versionCode` and `versionName`. An `app-release-unsigned.apk` means `keystore.properties` was missing: stop.
5. **Copy and prune.** Copy the APK to `release/Alpha-vX.Y.Z.apk`. Remove the previous APK from the tree. It stays available at its tag. In Bash a hook blocks `git rm`, so use PowerShell: `git rm release\Alpha-v<previous>.apk`.
6. **Device check.** Install over the previous version, as an update:
   ```powershell
   adb -s emulator-5554 install -r release\Alpha-vX.Y.Z.apk
   ```
   It must open signed in to Today with the pair intact, and Settings must read "Alpha vX.Y.Z". Record what you did **not** check (a physical phone, TalkBack speech, NFC).
7. **README artwork** (see the next section). Update the `RELEASE` record, add one row each to `RELEASE_ROWS` and `RELEASES`, then:
   ```powershell
   node .github/readme/src/build.mjs
   ```
8. **README text.** Point both download buttons at `https://github.com/Akashdeepsahu12/Alpha/releases/download/vX.Y.Z/Alpha-vX.Y.Z.apk` (the Release asset from step 12). Update the size, SHA-256, version badge, test badge, the "What's new" caption and the release-history table. Link "Release notes" to `Documentation/PLAN.md` (the release table), not to a per-version file.
9. **Documents.** Add the version's row to `Documentation/PLAN.md` section 2 (what changed, APK size and SHA-256, what was and was not verified). Move finished items in `Documentation/TASKS.md` to "Recently resolved". Update counts in `EVALS.md` and `AGENTS.md` if the test numbers changed. Do not create a `RELEASE_NOTES_*.md` file.
10. **Commit and tag.**
    ```powershell
    git add -A
    git commit -m "chore(release): vX.Y.Z"
    git tag -a vX.Y.Z -m "Alpha vX.Y.Z: <one line>"
    ```
    Review `git status` first so no secret, scratch file or large screenshot goes in.
11. **Push only when the owner says to.** "Push to main" means:
    ```powershell
    git push alpha-repo alpha:main
    git push alpha-repo vX.Y.Z
    ```
    CI (`.github/workflows/android.yml`) runs on push. Its release artifact is unsigned by design.
12. **Publish the GitHub Release (the in-app update source).** After the tag is pushed, with the owner's go-ahead for the release:
    ```powershell
    & 'C:\Program Files\GitHub CLI\gh.exe' release create vX.Y.Z release\Alpha-vX.Y.Z.apk --repo Akashdeepsahu12/Alpha --verify-tag --latest --title "Alpha vX.Y.Z" --notes-file <notes.md>
    ```
    Write the notes with `- ` bullets: the app shows the first three as highlight chips. Never mark it pre-release. Then check `https://api.github.com/repos/Akashdeepsahu12/Alpha/releases/latest` names the new tag with one `.apk` asset, and that the README download URL answers. Every release build from v2.1.0 offers it on its next launch.
    - GitHub picks "latest" by creation date. When publishing a Release for an older tag, pass `--latest=false`.
    - The tag must be `vX.Y.Z` and newer than what people run, or nothing is offered.
    - The APK must be the one signed with Alpha's release key. Any other APK is deleted on the phone as "not a genuine Alpha update".
    - To force an update, set Remote Config `update_min_version_code` to the new `versionCode`, and only after the release is published. Builds below it then lose "Remind me later".

## Signing and Google sign-in

- Google sign-in works only for keys registered in Firebase project `couplefit-6053a`. If the signing key changes, register the new SHA-1 and SHA-256 with `npx firebase-tools@13.35.1 apps:android:sha:create` (commands in `Documentation/SECURITY.md` section 8), then refresh the local `google-services.json`.
- **Changing the signing key forces an uninstall** for everyone who has the app: Android will not update across keys. Say so in the release row. (v2.0.1 to v2.0.2 was such a change.)
- **Back up `~/.couplefit/couplefit-release.jks` and `keystore.properties` together.** Losing the key means installed copies can never be updated.
- If the app is ever published on Google Play with Play App Signing, register Play's app-signing SHA-1 too.

## README artwork

The animated README artwork comes from `.github/readme/src/` (Node 18 or newer, no npm packages). Never hand-edit an SVG: change the source and rebuild.

```powershell
node .github/readme/src/build.mjs              # every scene
node .github/readme/src/build.mjs hero stats   # only the named scenes
```

- Needs the fonts that ship with Android Studio (default `C:/Program Files/Android/Android Studio`; set `ANDROID_STUDIO_DIR` otherwise).
- Output goes to `.github/readme/*.svg`. Commit the SVGs together with any source change.
- **Why text is outlined:** GitHub shows README images through `<img>`, which cannot load web fonts. `font.mjs` converts every word to vector paths (TrueType and CFF outlines, cmap, GPOS pair kerning). Each glyph is stored once per file in `<defs>` and placed with `<use>`. Faces: Inter SemiBold and Regular, Noto Serif Italic, JetBrains Mono Medium (all SIL OFL 1.1), plus a project-made 5 by 7 dot-matrix for numerals (`DOT_GLYPHS` in `kit.mjs`). Outlined glyphs are artwork, so no font files are redistributed.
- **Release facts** live in one record, `RELEASE` in `kit.mjs`: version, code, date, size, unit-test and suite counts, build time. The hero kicker, download button, stats reel, What's new card, install steps, terminal and timeline all read it. On a release also add a row to `RELEASE_ROWS` in `scenes/release.mjs` and a node to `RELEASES` in `scenes/timeline.mjs`.
- **Scenes** (one SVG each): `hero`, `release`, `manifesto`, ten `chapter-*`, `stats`, `showcase` (uses four real screenshots), `features`, `pairing`, `architecture` (legacy diagram, text outlined in place by `retype.mjs`, rebuild is `DOC-README-09`), `privacy`, `stack`, `download`, `install`, `terminal`, `timeline`, `footer`.

**Motion rules**

- **Frame 0 is complete.** Below the hero, nothing starts hidden. Loops start from their finished state.
- **Ids never collide with glyphs.** `Svg.uid()` adds an underscore (`s_2`) because glyph ids look like `s2`. A gradient that shared an id with a glyph once never painted.
- **Reduced motion shows the finished frame.** Never hide something with a static `opacity:0`.
- **Always something moving:** each scene keeps a gentle loop.
- **Keep animated layers small.** A drifting layer covers the card plus one step of travel.
- **Curves:** entrances expo-out `cubic-bezier(.16,1,.3,1)`; state changes ease-in-out `cubic-bezier(.65,0,.35,1)`; marquees and waveforms linear.
- **No external requests** (no third-party typing-SVG service).

**Accuracy checklist: confirm each against the code before the art ships**

- Test count and suite count (`@Test` methods under `app/src/test`; `testDebugUnitTest` result).
- 8 Cloud Functions exported in `functions/src/index.ts`.
- Invite link format `https://couplefit.app/invite/{code}`; invite life 24 hours (`INVITE_TTL_MS`); a couple has at most 2 members (`firestore.rules`).
- Sharing defaults in `CoupleFitPreferencesDataStore.kt`: steps, workouts, calories on; heart rate and SpO₂ off.
- `SyncWorker` runs every 6 hours (`CoupleFitApplication.kt`), plus a sync when the app opens.
- The roadmap items in `timeline.svg` match open rows in `TASKS.md` (`SET-FAKE-02`, `TROPHY-01`).
- Sample numbers in the art (7,420 steps, 72 bpm and similar) are illustrative and must match the screenshots where one exists. The QR in `pairing.svg` is decorative and does not scan.
- Check the art in Chromium; spot-checking Safari and Firefox is still open (`DOC-README-10`).

## Done means

Signed APK verified with `apksigner` and `aapt2`; installed over the previous version on the emulator; README art rebuilt and committed with its source; `PLAN.md` and `TASKS.md` updated; commit and annotated tag made; push done only if the owner asked. Report the SHA-256, the size, and what was not verified.
