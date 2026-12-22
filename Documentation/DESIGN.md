# Design

> The visual and interaction language of Alpha, called **Veri** after the Rondesignlab "Veri Health" study it follows. Values below were read from `ui/theme/*.kt` and `ui/veri/VeriMotion.kt` at commit `f438170` (v2.0.3).
> The earlier cyan, coral and obsidian system (Cabinet Grotesk, Inter, `#00F5D4`, `#FF3366`) is retired. Do not reuse it, and note that comments in `Color.kt` that still quote those hex values are stale. The design intent that survived is in [MEMORY.md](MEMORY.md) (ADR-003 to ADR-009).

## 1. Principles

1. **Dark, calm, one signal.** A cobalt background, charcoal surfaces, and lime as the single "this is the thing" colour.
2. **Hierarchy from size and colour, not weight.** One typeface. Cream means primary, grey means secondary.
3. **Two people, always legible.** You are Jade, your partner is Magenta, together is Lime. This holds on every chart, ring and tile.
4. **Honest empty states.** A missing partner value is "—", a stale one is "Last synced <date>". Never a fake zero (see [PRD.md](PRD.md)).
5. **Relational, not surveilling.** Copy and motion reward being in sync, never monitor or rank (ADR-009).
6. **Motion has a budget.** One reveal spec, one haptic language, and a full off switch.

## 2. Colour

`VeriPalette` (`ui/theme/Color.kt`):

| Token | Value | Use |
| :-- | :-- | :-- |
| `Canvas` | `#161616` | Base behind Cobalt Shift |
| `Surface` / `SurfaceHigh` | `#1E1E1E` / `#262626` | Cards, pills, chart tracks |
| `Hairline` | `#ECE9E0` at 8% | Card and pill rims |
| `Muted` | `#8C8B86` | Secondary text. 5.3:1 on Canvas. |
| `Paper` | `#ECE9E0` | Primary text and cream buttons |
| `Ink` | `#08080E` | Text on Jade, Lime and Paper (above 10:1 on Jade) |
| `Jade` | `#A6CFB8` | **You**, vitals, success |
| `Magenta` | `#DC308F` | **Your partner**, steps and calories |
| `Lavender` | `#D0A8C9` | Partner gradient end, soft fields |
| `Ocean` | `#457BF1` | Calories gradient |
| `Lime` | `#E7FE55` | **Together**, exercise, ring closure, the single signal |
| `Spike`, `Coral`, `Rose` | `#D9593A`, `#EFA79B`, `#D4607C` | Heart-rate peaks and warm accents |

Rules:

- A metric keeps its identity everywhere: steps and calories use Magenta, exercise uses Lime, vitals use Jade (`StepsAccent`, `ExerciseAccent`, `VitalsAccent`).
- You and your partner are never swapped. `CoupleFitIdentityTokens` maps You to the Jade spectrum, Partner to the Magenta to Lavender spectrum, and 100% ring closure to Lime.
- Body text is Paper or Muted on Canvas or Surface. Never place grey text on a colour field. Use Ink.
- Semantic error and warning still use the system red and orange. On light plates, destructive words, outlines, dots and fills use `SystemRedDeepLight` (`#D70015`, 4.7:1 on the cream plate), because iOS red there is only 3.1:1. Dark keeps the theme's red (`dangerContentColor`, `dangerFillColor`).
- Light theme exists in `Theme.kt` and the token files, but Veri is designed and tested dark first. Shared Veri pieces take their colours from the `ColorScheme`, never fixed cream or `Muted`, because the light page is cream too: the `VeriSegmented` capsule is `onSurface` with an Ink or Paper label chosen by luminance, its rim is `outlineVariant`, and the `VeriLeadTitle` lead word is `onSurfaceVariant`. `TextColorContrastTest` measures these in both themes.

## 3. Typography

One family: **Helvetica Neue**, bundled (`res/font/helvetica_neue`, `helvetica_neue_bold`). Roman carries every weight up to Bold; only `ExtraBold` and `Black` reach the bold cut. `InterFontFamily` is a compatibility alias for the same family.

| Role | Size / line | Weight | Notes |
| :-- | :-- | :-- | :-- |
| Hero metric (`HeroMetricDisplay`) | 52 / 56 sp | ExtraBold | tracking −1 sp, tabular numerals |
| `displayLarge` | 38 / 44 | Bold | tracking −0.5 |
| `displayMedium` | 32 / 38 | Bold | |
| `displaySmall` | 28 / 34 | SemiBold | |
| `headlineLarge` | 26 / 32 | Bold | |
| `headlineMedium` | 22 / 28 | SemiBold | |
| `headlineSmall` (screen title) | 21 / 27 | Bold | `MaterialTheme.screenTitle` |
| `titleLarge` / `Medium` / `Small` | 19 / 17 / 15 sp | SemiBold, SemiBold, Medium | |
| `bodyLarge` / `Medium` / `Small` | 17 / 15 / 13 sp | Normal | line heights 23 / 20 / 18 |
| `labelLarge` / `Medium` / `Small` | 14 / 13 / 11 sp | Medium | |

- All numerals that change use `fontFeatureSettings = "tnum"` so digits do not wobble.
- **Dot-matrix numerals** are used for the big live counts in the Veri hero.
- **Adaptive scale** by screen width: below 360 dp ×0.90, 360 to 599 dp ×1.00, 600 to 839 dp ×1.10, 840 dp and up ×1.20 (`getAdaptiveTypography`).
- Text honours system font size. Check layouts at 200%.

## 4. Shape, space and layout

| Token | Value |
| :-- | :-- |
| Corner radii | `extraSmall` 4, `small` 8, `medium` 18 (buttons, fields), `large` 30 (cards), `extraLarge` 40 (sheets) |
| Spacing (`AppSpacing`) | 4, 8, 12, 16, 24, 32 dp only |
| `readableMeasure` | up to 620 dp for reading containers (about 55 to 70 characters per line) |
| `dialogMeasure` | 320 to 500 dp |
| Bottom clearance | 96 dp under every scrolling list, plus the gesture-bar inset, so the floating dock never hides content |
| Touch targets | 44 × 44 dp is the floor required by `AGENTS.md`. Prefer Material's 48 dp where it fits (`PAIR-A11Y-01` tracks segments still at 44). Gaps of 8 dp or more between adjacent targets. |

**Adaptive layout.** Compact and medium widths use one centred column. At 840 dp and wider the Today screen splits into master and detail panes (ADR-007).

## 5. Surfaces and glass

- **`AuraCard`** is the base card: a soft colour field with a dark breathing core on `Surface`, 30 dp radius, hairline rim.
- **`Modifier.veriGlass`** paints the material on every API level: tint, sheen, glint, inner edge and specular rim (`directionalRimBrush`: white 22% to 4%, top to bottom).
- **Backdrop refraction** appears only inside `AuraCard(glassBackdrop = true)`: saturation ×1.6, an 8 dp blur, and on API 33+ an AGSL rounded-rect lens with chromatic dispersion. Below API 31, with glass off in Settings, or without a backdrop provider, the card stays painted.
- **Text is never blurred.** Blur applies to the backdrop only, never to a container holding text (ADR-004).
- **Floating dock.** Four destinations (Today, Challenges, Trends, Couple Hub) in a glass pill that floats over full-bleed content (ADR-003).
- **Cobalt Shift.** Broad diagonal bands of navy and blue flow downward over eight seconds. A moving highlight and fine grain repeat seamlessly. A navy or paper overlay protects text contrast in each theme.

## 6. Components

| Component | Behaviour |
| :-- | :-- |
| Couple pulse grid and live hero | You, Us and Partner tiles. Partner tiles show the today-only states in [PRD.md](PRD.md). |
| Activity ring | Two concentric rings (You, Partner) that close in Lime together |
| Live monitor strip | Current heart rate and steps with a waveform that draws in over 320 ms |
| Metric detail | Full-screen seven-day, two-person graph. One canvas, and the chart ignores touches until finger movement passes touch slop, so scrolling never scrubs the graph (ADR-008). |
| App icon "Path" (2026-12-17, AD-17) | On the Canvas tile with a soft Ocean glow at the bottom: a soft A in an Ocean-to-Lavender gradient whose crossbar is you (a Jade point) and your partner (a Magenta point) joined by three small Lime steps. The adaptive layers are PNGs in every density, and the themed (Material You) layer is the same mark as one white vector, `ic_launcher_monochrome.xml`. The Android 12+ splash shows the launcher icon on Canvas with no icon background colour. The app shows no logo inside its screens: the cream "alpha" tile (`AlphaMark`) is gone from the sign-in header and the Settings footer. |
| Cream pill button | Paper fill, Ink text, 18 dp radius. The primary action on a screen. |
| `VeriSegmented`, switches | `outlineVariant` rim; the capsule is `onSurface` (cream in dark, charcoal in light) and slides on a spring. An off switch's track is `onSurface` at 50% (3:1 or better on a plate). |
| Settings (Phase 84) | A couple hero: a solid Jade `AuraCard` (no You-to-Partner gradient, §10) with both avatars, a heartbeat line and Ink-on-colour text. Below it, a four-tab `VeriSegmented` (Couple, Sync, Display, Privacy) that becomes two rows when the labels do not fit at large text. Then Veri plates (`surfaceContainer`, `outlineVariant` rim, 30 dp) with icon-tile rows, a five-pip share meter and a copy chip. "Saved" is pinned at the header row's end, so it shows wherever the page is scrolled. |
| Tick-ruler sync dial | Shows last sync and pairs with the Sync diagnostic banner |
| Nudge | One tap sends a cheer. The partner gets a heartbeat haptic and a notification. |
| Pairing visuals | QR card with scan line, NFC tap pulse, success burst (`PairingFeedbackOverlay`) |
| Update prompt (`HoldToChargeUpdateOverlay`) | A dialog over an Ink scrim (75%) with the platform blur behind it on Android 12+. A near-opaque charcoal `AuraCard` (30 dp, `veriGlass` rim) holds: a "VERSION UPDATE" glass pill; a 168 dp ring around a 96 dp glass squircle badge; the headline "Hold to power up v2.0.4" in plain Paper; a Muted subtitle; up to three highlight chips (Lime sparkle, Paper text); "Tap to view release notes" and, unless mandatory, "Remind me later". **Press and hold the badge for 1.5 s** to charge it. The ring sweeps Jade to Lime with a Lime tip, and Jade and Lime fields brighten behind it. At full charge the same ring becomes the download meter (the badge shows the percent), then the badge turns Lime and reads "Install". A quick tap wiggles the badge and turns the subtitle Lime for 1.6 s to teach the hold. TalkBack, Switch Access and a keyboard (Enter or Space) start it with no hold. |

## 7. Motion

All reveals use one spec (`VeriMotion`):

| Parameter | Value |
| :-- | :-- |
| Duration | 1100 ms |
| Easing | cubic-bezier(0.05, 0.20, 0.60, 0.95) |
| Stagger between items | 170 ms |
| Rise | 11% of the item's height |
| Start scale | 0.96 |
| Blur | starts at 12% of the item's height, clamped to 4 to 16 dp, squared falloff, sharp by 0.7 progress |
| Number after label | 300 ms |
| Wave draw-in | 320 ms, starting 600 ms after the number |

Other motion: spring physics for presses (`BounceClick`) and sheets (ADR-006), `ThemeReveal` for the theme switch, and the pairing overlay.

**Settings (Phase 84).** The page rises in reading order on the reveal spec. A tab switch slides a sixth of the width and cross-fades on `SpringNavigation`, while the container resizes on `SpringPhysical`. That spring overshoots under 1%, so the footer never slides over a shorter tab; `SpringNavigation` would overshoot about 16%. The heartbeat line draws in over 320 ms after 900 ms, and the light along it and the linked dot share the live pill's 1.8 s cadence. Tiles and pips pop on `SpringResponsive`. Reduce motion stops all of it.

**Update prompt.** The card rises on the reveal spec. The hold is linear in time, and the charge follows `FastOutLinearInEasing`, so the ring speeds up as it fills (the last fifth of the hold fills about a third of the ring). The squircle squishes to 0.92 as it charges. An early release springs back on `SpringPhysical`. At 100% the badge pops on `SpringNavigation` (the bouncy token) and a Lime wave sweeps out over 700 ms on `RevealEasing`. Ripple rings drift outward (1.6 s loop) only while holding or downloading. The quick-tap wiggle uses `SpringNavigation`, and the ring pulse uses `SpringResponsive`. Reduce motion keeps the charge, ring, colours and haptics, and drops the rise, wiggle, pulse, pop, wave and ripples.

**Haptics** (`CoupleFitHaptics`): a heartbeat pattern for a received nudge and for pairing success; a short tick for toggles and presses. The update hold ticks at every 12% of charge, then every 6% from 70%, and lands a heavy click at 100%.

**Reduce motion.** The Settings switch and the system "remove animations" setting both freeze the background and turn off reveal blur and rise, wave draw-in and spring overshoot. Content then fades in or appears at once.

**Frame budget.** Reveal blur and the AGSL lens must hold 60 fps on a mid-range device. Report any miss as a MotionScore regression (see [EVALS.md](EVALS.md)).

## 8. Accessibility

Target: WCAG 2.2 Level AA.

- **Contrast.** 4.5:1 for body text, 3:1 for large text and graphics. Known passing pairs: Muted on Canvas 5.3:1, Ink on Jade above 10:1. Settings, dark and then light, measured by `TextColorContrastTest`: danger red on a plate 4.9 and 4.7:1, the Delete button's words 5.6 and 5.4:1, an off switch track 4.4 and 3.3:1, the selected-tab capsule 13.7 and 15.7:1, a title's lead word 5.3 and 8.1:1. Update prompt, measured on the device by `HoldToChargeUpdateOverlayComposeUiTest`: the "VERSION UPDATE" pill 4.55:1 (its glass needs the charcoal base; the plain white tint gave 3.99:1), Muted subtitle 5.2:1, "Remind me later" 4.7:1, the red error 5.2:1, the badge text at full charge 9.0:1, and "Install" (Ink on Lime) 15.4:1. Glass draws its sheen over its content, so measure text on glass. Do not estimate it.
- **Targets.** 44 × 44 dp minimum, set with `minimumInteractiveComponentSize` or `defaultMinSize` on small icons.
- **TalkBack.** Every control has a role and a state. Merge tile content into one node with a spoken summary ("Steps, you 6,420, partner 5,980"). Charts expose a text alternative and are never the only way to read a value. Announce sync and pairing results with live regions.
- **Focus order** follows reading order. Dialogs trap focus and return it to the opener.
- **Colour is never the only signal.** You and Partner also differ by label and position.
- **Text scaling** to 200% and display zoom must not clip. Use `readableMeasure` and wrapping rows.
- Open accessibility work is listed in [TASKS.md](TASKS.md) (`A11Y-BH-01`, `PAIR-A11Y-01` to `05`, `A11Y-TILE-01`).

## 9. Voice and copy

- Plain and warm. Short sentences. Second person ("Your partner has 5,980 steps").
- Name the partner by their chosen name, never "User 2".
- Say what is shared and what is not. The privacy screen lists exactly which metrics leave the phone.
- Errors say what happened and what to do next. They never blame the user.
- No streak-shaming, no rankings, no "you are behind" language (ADR-009).

## 10. Do and do not

| Do | Do not |
| :-- | :-- |
| Reuse `AuraCard`, `veriGlass` and `VeriMotion` | Add a new card style or a one-off animation curve |
| Use `AppSpacing` tokens and `Shapes` | Hard-code padding or corner radii |
| Use `VeriPalette` and the metric accents | Introduce a new accent colour or a gradient between You and Partner colours |
| Keep text sharp on glass | Blur or tint a container that holds text |
| Check reduce motion, 200% text, TalkBack and the 96 dp clearance on every new screen | Ship a screen that requires motion to be legible |

Before changing anything visible, follow the approval rule in [AGENTS.md](../AGENTS.md): batch noticeable UI changes into one question.
