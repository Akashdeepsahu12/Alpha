# README artwork

The images in the repository [README](../README.md) are animated SVGs generated from source in [`.github/readme/src/`](../.github/readme/src/). This page lists the scenes, the type and motion rules they follow, and how to rebuild them.

## Rebuild

```bash
node .github/readme/src/build.mjs              # every scene
node .github/readme/src/build.mjs hero stats   # only the named scenes
```

- Needs Node 18 or newer. No npm packages.
- Needs the fonts that ship with Android Studio. The default location is `C:/Program Files/Android/Android Studio`; set `ANDROID_STUDIO_DIR` if yours is elsewhere.
- Output goes to `.github/readme/*.svg`. Commit the SVGs together with any source change.

## Why the text is outlined

GitHub shows README images through `<img>`, which cannot load web fonts, and system fonts differ between macOS, Windows and Linux. The generator therefore converts every word into vector paths:

- [`font.mjs`](../.github/readme/src/font.mjs) reads TrueType and CFF outlines, the cmap and GPOS/kern pair kerning. Its widths matched the browser's own kerned measurements to 0.1 px for all four faces.
- Each glyph is stored once per file in `<defs>` and placed with `<use>`, so a letter can animate on its own.

| Role | Face | Licence | Source in Android Studio |
| :-- | :-- | :-- | :-- |
| Display and titles | Inter SemiBold | SIL OFL 1.1 | `jbr/lib/fonts/Inter-SemiBold.otf` |
| Body text in images | Inter Regular | SIL OFL 1.1 | `jbr/lib/fonts/Inter-Regular.otf` |
| Accents | Noto Serif Italic | SIL OFL 1.1 | `plugins/design-tools/resources/layoutlib/data/fonts/NotoSerif-Italic.ttf` |
| Labels and kickers | JetBrains Mono Medium | SIL OFL 1.1 | `jbr/lib/fonts/JetBrainsMono-Medium.ttf` |
| Numerals | 5×7 dot-matrix | Project's own | `kit.mjs` (`DOT_GLYPHS`) |

Outlined glyphs in an image are artwork, not font software, so no font files are redistributed.

## Scenes

| File | Scene | Motion |
| :-- | :-- | :-- |
| `hero.svg` | Wordmark, tagline, Y/2/P counter, couple pace, live waveforms | Letters rise from a baseline mask; the lime dot beats; a typewriter cycles four lines; the counter flips column by column between together (7,420), you (3,980) and partner (3,440); two waveforms scroll while "now" dots ride their exact height |
| `release.svg` | What's new in the current release | The version's last digit is a reel that spins through the previous release and lands again; "Honest by default." gets a hand-drawn underline that redraws; a highlight walks down five changelog rows, lighting each check |
| `manifesto.svg` | The idea, set as type | "Not a leaderboard / against strangers." is struck through line by line in pink; a ripple runs through "A shared daily pulse."; a heartbeat sweeps under "pulse."; a dot-matrix 2 shimmers and thumps |
| `chapter-*.svg` (10) | Section title cards | A ripple runs through the title letters every 6 s; the dot-matrix number shimmers; a huge outlined copy of the section name drifts behind; a glint runs along the bottom edge |
| `stats.svg` | By the numbers | Slot-machine reels spin and land on 2, 5, 0, 24H, 8 and the unit-test count, then re-spin every 11 s |
| `showcase.svg` | Screens tour | The four real screenshots slide through a phone frame; title, copy, tags and story bars stay in sync |
| `features.svg` | Six-tile bento | Heart at 72 bpm over an ECG trace, growing 7-day bars, a two-runner race, slide to cheer with a toast, filling widget rings, a 10K confetti burst |
| `pairing.svg` | Pairing in three acts | LINK, QR and NFC take turns: the invite-link pill crosses, a scan beam reads the QR (with a scan line), or the phones lean in while ripples pass between them. Each time the six digits land in the partner's slots, a status line says how they arrived, a spark carries the code to the server check and back, and both phones read "Paired". The invite's 24-hour ring empties each loop |
| `architecture.svg` | Existing diagram | Unchanged artwork; text outlined in place by `retype.mjs` |
| `privacy.svg` | What leaves your phone | Raw streams stay in the phone panel, a Σ gate passes one total a day, and the heart-rate sharing toggle flips on and off |
| `stack.svg` | Tech stack | Two marquees in opposite directions: Inter for the app layer, Noto Serif Italic for the platform layer |
| `download.svg` | Download button | Shimmer sweep, bobbing arrow and a looping progress ring |
| `install.svg` | Install in four steps | The download arrow drops while its bar fills, the "Unknown apps" switch flips, the avatar's check pops, two dots part and meet over a heart; a runner walks the track and rings each step |
| `terminal.svg` | Build and test | The screen clears and the session replays: commands type behind a block caret, the test bar fills while 43 suite cells light out of order, the dot-matrix total spins and lands, then the release build succeeds |
| `timeline.svg` | Releases and roadmap | The shipped line redraws with a comet running along it, the current release beats, the road to "Next" marches, and the planned items light up one at a time |
| `footer.svg` | Sign-off | Two pulse lines meet and draw a heart that beats |

### Release facts

Version, version code, date, APK size, unit-test and suite counts, and the release build time are kept in one record, `RELEASE` in [`kit.mjs`](../.github/readme/src/kit.mjs). The hero kicker, download button, stats reel, What's new card, install steps, terminal and timeline all read it. On a release, update it, add a row to `RELEASE_ROWS` (`release.mjs`) and `RELEASES` (`timeline.mjs`), and rebuild.

## Motion rules

- **Frame 0 is complete.** Below the hero, nothing starts hidden. Loops begin from their finished state (bars full, rings filled, route drawn, heart filled) and then replay. Sequences do the same: `pairing.svg` opens on the end of its NFC act (digits in, both phones paired), `terminal.svg` on the finished session, and `install.svg` with the runner at step 4.
- **Ids never collide with glyphs.** Glyph ids are the font key plus a base-36 glyph number (`s2` is Inter SemiBold's "A"), so `Svg.uid()` adds an underscore (`s_2`). Before that fix, the download button's shimmer gradient shared the id `s2` with a glyph, resolved to a path and never painted. A browser may hold an image that starts offscreen at t = 0 until it is painted, and in testing a one-shot entrance there left chapter titles invisible. Only the hero, which is on screen when the page opens, has entrance animations.
- **Reduced motion shows the finished frame.** Nothing is hidden with a static `opacity:0`, so with `prefers-reduced-motion: reduce` every image is complete and readable.
- **Always something moving.** Each scene keeps a gentle loop running (drift, shimmer, reels, marquees, waveforms), so it is alive whenever it comes into view.
- **Keep animated layers small.** A drifting layer only covers the card plus one step of travel. Layers several thousand pixels wide were the first suspect when titles went missing, and they cost raster memory either way.
- **Curves.** Entrances use expo-out (`cubic-bezier(.16,1,.3,1)`); moves between states use ease-in-out (`cubic-bezier(.65,0,.35,1)`); marquees and waveforms are linear.
- **No external requests.** The previous README pulled its tagline from a third-party typing-SVG service. The typewriter now lives in `hero.svg`.

## Accuracy notes

Values shown in the artwork were checked against the code on 2026-12-01, and the release facts again on 2026-12-02 for v2.0.3:

- 244 `@Test` methods in 43 files under `app/src/test` (`testDebugUnitTest` 244/244 on 2026-12-02); 8 exported Cloud Functions in `functions/src/index.ts`.
- The invite link in `pairing.svg` uses the app's real format, `https://couplefit.app/invite/{code}` (`CoupleLinkManager.kt`); the QR is decorative (real finder patterns, seeded filler) and does not scan.
- The planned items in `timeline.svg` are the hidden settings and trophies from `triage.md` (`SET-FAKE-02`, `TROPHY-01`).
- Invite codes live 24 hours (`INVITE_TTL_MS` in `CoupleLinkManager.kt`); a couple has at most 2 members (`firestore.rules`).
- Sharing defaults in `CoupleFitPreferencesDataStore.kt`: steps, workouts and calories on; heart rate and SpO₂ off.
- `SyncWorker` runs every 6 hours in the background (`CoupleFitApplication.kt`), plus a sync when the app opens. The architecture diagram previously said every 15 minutes.
- Cloud Functions are optional: on the Spark plan the app pairs inside one Firestore transaction checked by the rules, so the README no longer claims that only functions can change membership.

Counters elsewhere in the artwork (7,420 steps, 72 bpm, 8,240 / 6,410) are illustrative sample data, matching the screenshots where one exists.
