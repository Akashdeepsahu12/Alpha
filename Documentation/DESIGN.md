# Design

> Alpha’s current Android design uses **Veri** components, the **Cobalt Bloom** palette, the **Cobalt Shift** background and the **Path** launch mark. This 2026-12-28 review covers the working tree on `release/2.3.2`. The Android build identifies itself as 2.2.0 (7).
>
> Explore the [Archify diagrams](../.archify/index.html) and [CodeBread map](../.codebread/index.html). See [architecture](ARCHITECTURE.md) for data sources, [decisions](MEMORY.md) for design history and [tasks](TASKS.md) for open issues. The specifications below include intended behavior. The implementation gaps in §8 need separate verification.

## 1. Principles

1. **Dark, calm, one signal.** A cobalt background, deep navy surfaces, and lime as the single "this is the thing" colour.
2. **Hierarchy from size and colour, not weight.** One typeface. Paper leads on dark surfaces and LightInk leads on warm light surfaces.
3. **Two people, always legible.** You are Jade, your partner is Magenta, together is Lime. Use names or positions alongside colour. The detail graph uses the theme foreground for you and the secondary colour for your partner.
4. **Honest empty states.** A missing partner value is "—", a stale one is "Last synced <date>". Never a fake zero (see [PRD.md](PRD.md)).
5. **Relational, not surveilling.** Copy and motion reward being in sync, never monitor or rank (ADR-009).
6. **Motion has a budget.** One reveal spec, one haptic language, and a full off switch.

## 2. Colour

`VeriPalette` (`ui/theme/Color.kt`):

| Token | Value | Use |
| :-- | :-- | :-- |
| `Canvas`, `CobaltMid`, `CobaltBright` | `#050A21`, `#102565`, `#254FB0` | Background from trough to crest |
| `Surface`, `SurfaceHigh` | `#101938`, `#19274C` | Plates, panels and raised surfaces |
| `Hairline`, `Muted` | `#FAF7EE` at 20/255 opacity, `#D6DFF8` | Decorative rims and secondary text respectively |
| `Paper`, `Ink` | `#FAF7EE`, `#090E29` | Primary text on dark surfaces and dark text on bright accents |
| `Jade`, `JadeStart`, `JadeEnd` | `#78E1BD`, `#71DFB3`, `#28BBA1` | Your identity and vitals |
| `Magenta`, `BerryStart`, `Lavender` | `#FF78BC`, `#ED73C0`, `#BD88FF` | Partner identity and steps |
| `Lime`, `Ocean` | `#E3FF56`, `#497FFF` | Shared progress and exercise, blue gradient accents |
| `Spike`, `Coral`, `Rose` | `#FA693B`, `#FF9873`, `#F03789` | Peaks and warm highlights |
| `AuraCore`, `HeartStart`, `HeartEnd` | `#080A1D`, `#ED3169`, `#B50F88` | Dark card centre and heart gradient |
| `WelcomePink`, `WelcomeViolet` | `#ED238B`, `#C192F9` | Sign-in artwork |
| `LightCanvas`, `LightMid`, `LightBlue` | `#FFFAF1`, `#F0F1FC`, `#C4D4FF` | Light silk background |
| `LightInk`, `LightJade`, `LightMagenta`, `LightLime` | `#0B1337`, `#006B52`, `#B41066`, `#506407` | Light page foreground, vitals, partner and shared signal |

**Apply colour by role.** Read `ui/theme/Theme.kt` when placing content on a page. Use `CoupleFitIdentityTokens` for people, and `StepsAccent` / `CaloriesAccent` (Magenta), `ExerciseAccent` (Lime) and `VitalsAccent` (Jade) for measurements. The distinct colour systems make text labels essential.

| Role | Dark | Light |
| :-- | :-- | :-- |
| Page text / secondary text | Paper / Muted | LightInk / `#39466C` |
| Filled action / label | Paper / Ink | `#193683` / white |
| Plate / raised plate | Surface / SurfaceHigh | `#FFFEF6` / LightMid |
| Shared progress on page | Lime | LightLime |
| Error / label | `#FF453A` / Ink | `#D70015` / white |

Dark artwork retains its own bright highlights in both modes. Use `sharedAccent` on page backgrounds and `dangerContentColor`, `dangerFillColor` and `onDangerFillColor` for destructive settings. The theme defaults to dark and persists the user's choice.

## 3. Typography

Alpha bundles **Helvetica Neue** (`res/font/helvetica_neue`, `helvetica_neue_bold`). Roman carries every weight up to Bold. Only `ExtraBold` and `Black` reach the bold cut. `InterFontFamily` is a compatibility alias for the same family.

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

- Changing numerals should use `fontFeatureSettings = "tnum"` so digits do not wobble.
- **Dot-matrix numerals** are used for the big live counts in the Veri hero.
- **Adaptive scale** by screen width: below 360 dp ×0.90, 360 to 599 dp ×1.00, 600 to 839 dp ×1.10, 840 dp and up ×1.20 (`getAdaptiveTypography`).
- Text honours system font size. Check layouts at 200%.

## 4. Shape, space and layout

| Token | Value |
| :-- | :-- |
| Corner radii | `extraSmall` 4, `small` 8, `medium` 18 (buttons, fields), `large` 30 (cards), `extraLarge` 40 (sheets) |
| Spacing (`AppSpacing`) | 4, 8, 12, 16, 24, 32 dp only |
| `readableMeasure` | 620 dp by default, 640 dp for the compact and medium Today column (about 55 to 70 characters per line) |
| `dialogMeasure` | 320 to 500 dp |
| Bottom clearance | Reserve 96 dp under scrolling content behind the compact dock, plus the gesture-bar inset, so the floating dock never hides content |
| Touch targets | 44 × 44 dp is the floor required by `AGENTS.md`. Prefer Material's 48 dp where it fits (`PAIR-A11Y-01` tracks segments still at 44). Gaps of 8 dp or more between adjacent targets. |

**Adaptive layout.** At less than 600 dp the 68 dp capsule floats 10 dp above the navigation inset with 20 dp side margins and 6 dp inner padding. Four equal slots each contain an icon and an 11 sp single-line label. At 600 dp the shell switches to an 84 dp rail inset 12 dp. Today stays centred until 840 dp. From 840 dp it places the dashboard and a detail pane side by side with weights 1 and 1.3 (ADR-007). Test both sides of each breakpoint, long partner names and 200% text.

### Screen flow

| Surface | Reading order and interactions | States and return path |
| :-- | :-- | :-- |
| Launch and sign-in | System splash, Path animation, “For him. For her. For life.” at 40/46 sp, Together card, Continue with Google and Start as guest | Tapping skips the intro. Direct links and restoration bypass it. A linked account opens Today. Guest mode can seed a demo partner. |
| Invite | Code or QR selector, six digits or 240 dp QR, copy and regenerate actions, Share invite, Enter code or Scan QR code, NFC instructions | Show generation, failure or waiting. A shared invite includes the link and code even if QR image creation fails. |
| Enter code | Six slots, connect action, scanner, gallery picker, Tap phones when available | Manual entry can submit on digit six. Links and QR require confirmation. NFC opens a reader inside this screen. On success, show the pairing overlay above Today. |
| Today | Settings and sync diagnostics, You / Together / partner hero, five pulse tiles, pace comparison, heart monitor, lead card, cheer presets and active challenge | The hero defaults to Together. Tapping a tile opens metric detail. Both step tiles open the same comparison. The pace slider and selected cheer send nudges. The challenge card opens Challenges. |
| Metric detail | Back, seven weekday chips, metric title, selected readings, chart, legend, week summary | Start on today. Let people select a day by chip, tap or horizontal drag. Keep vertical scrolling available. Back closes the detail. |
| Challenges | New, Active, Trophies. The cobalt race card pairs jade and magenta tracks with named scores and the lead. Four quick starts open editable goals. | The empty card invites a race. Trophies explains that awards are unavailable and lists finished duels only. |
| Trends | Day shows goal bars. Week and Month show daily steps. Year groups the last 365 days by calendar month. Choose Both, You or a partner. | Tap, drag, use arrow keys or adjust with TalkBack to inspect values. Reduce motion skips the reveal and spring. Missing days leave gaps. The Health Connect row opens permissions or settings. |
| Couple Hub | Paired duration, relationship and profile editors, shared streak, anniversary countdown, visibility summary | The settings link opens the Couple tab. Sharing controls live in Sync. The avatar has local feedback only. |
| Settings | Back and Saved status, couple hero, Couple / Sync / Display / Privacy tabs, footer | Couple owns account and unlink actions. Sync owns health permissions, battery settings and five sharing controls. Display exposes Dark theme and Reduce motion. Privacy opens transparency and deletion. |
| Offline and update dialogs | Preserve the current screen underneath. State the problem and the available action. | Pairing feedback is transient. A mandatory update has no dismiss action. From other main tabs, system Back returns to Today. |

### Data states

A measured zero is valid. Keep the source date and availability separate from the numeric value. When data is missing, show “—” and speak “No reading”. If only an older partner row exists, include the last sync date. Use a flat monitor for absent samples, and leave holes in history where readings are unknown. Preserve the last trustworthy value while syncing. Distinguish an offline preview, a queued action and a confirmed send in the copy.

## 5. Surfaces and glass

- **`AuraCard`** is the base card: a soft colour field with a dark breathing core on `Surface`, 30 dp radius, hairline rim.
- **`Modifier.veriGlass`** paints the material on every API level: tint, sheen, glint, inner edge and specular rim (`directionalRimBrush`: white 22% to 4%, top to bottom).
- **Backdrop refraction.** Glass inside `AuraCard(glassBackdrop = true)` uses `LocalVeriBackdrop` with saturation ×1.6 and blur at 14% of the shorter edge, clamped to 3–8 dp. API 33+ adds an AGSL rounded-rect lens with chromatic dispersion. Below API 31 or without a backdrop, the painted layers remain. The compact dock records its own backdrop. Display has no glass switch.
- **Resting text stays sharp.** Blur the backdrop beneath labels (ADR-004). The short reveal effect in §7 applies during entry.
- **Floating dock.** Four destinations (Today, Challenges, Trends, Couple Hub) float over full-bleed content (ADR-003). The compact dock uses a 72% theme tint over live blur on Android 12+ and adds refraction on Android 13+. Older devices and disabled glass use a solid dock.
- **Cobalt Shift.** Broad diagonal bands of navy and blue flow downward over eight seconds. A moving highlight and fine grain repeat seamlessly. Dark and light palettes each have three stops. Check text against the brightest and darkest folds.

## 6. Components

| Component | Behaviour |
| :-- | :-- |
| Couple pulse grid and live hero | Hero chips select You, Together or the partner. The grid contains Together, You, partner, heart rate and active minutes. Only the partner tile receives the last sync note. |
| Activity ring | The standalone Compose ring has component tests. Today uses the pulse grid. The Glance widget draws separate activity summaries. |
| Live monitor strip | 41 ticks with the latest positive heart sample at the centre, earlier readings to its left and a partner summary. Opens heart-rate detail. The hero wave is decorative. |
| Metric detail | Full-screen seven-day, two-person graph. One canvas, and the chart ignores touches until finger movement passes touch slop, so scrolling never scrubs the graph (ADR-008). |
| App icon "Path" (2026-12-17, AD-17) | On the Canvas tile with a soft Ocean glow at the bottom: a soft A in an Ocean-to-Lavender gradient whose crossbar is you (a Jade point) and your partner (a Magenta point) joined by three small Lime steps. The adaptive layers are PNGs in every density, and the themed (Material You) layer is the same mark as one white vector, `ic_launcher_monochrome.xml`. The Android 12+ system splash uses `alpha_splash.xml` on Canvas. Its arch shares the `alpha_arch` path with the Compose animation. The sign-in header and Settings footer remain logo-free. |
| `VeriPillButton` | Full capsule, minimum height 56 dp, 16 sp label, 40 dp trailing icon disc. The filled action uses `primary` and `onPrimary`. A secondary pill uses `surfaceContainer` and a 1 dp outline. |
| `VeriSegmented`, switches | The rim uses `outlineVariant`. The capsule is `onSurface` (Paper in dark, LightInk in light) and slides on a spring. An off switch's track is `onSurface` at 50% (3:1 or better on a plate). |
| Settings (Phase 84) | A couple hero: a solid Jade `AuraCard` (no You-to-Partner gradient, §10) with both avatars, a heartbeat line and Ink-on-colour text. Below it, a four-tab `VeriSegmented` (Couple, Sync, Display, Privacy) that becomes two rows when the labels do not fit at large text. Then Veri plates (`surfaceContainer`, `outlineVariant` rim, 30 dp) with icon-tile rows, a five-pip share meter and a copy chip. "Saved" is pinned at the header row's end, so it shows wherever the page is scrolled. |
| Tick-ruler sync dial | Shows last sync and pairs with the Sync diagnostic banner |
| Nudge | Select a cheer and send it, or use the pace slider. Delivery depends on an active listener or optional server push and notification permissions. |
| Pairing visuals | QR card with scan line, NFC tap pulse, success burst (`PairingFeedbackOverlay`) |
| Update prompt (`HoldToChargeUpdateOverlay`) | A dialog over an Ink scrim (75%) with the platform blur behind it on Android 12+. A dark `AuraCard` with a 30 dp radius and `veriGlass` rim holds the “VERSION UPDATE” pill, a 168 dp ring and a 96 dp badge. The version headline uses Paper, the subtitle uses Muted, and up to three highlights use a Lime sparkle with Paper text. Offer release notes and, for optional updates, “Remind me later”. **Press and hold the badge for 1.5 s** to charge it. The ring sweeps Jade to Lime with a Lime tip, and Jade and Lime fields brighten behind it. At full charge the same ring becomes the download meter (the badge shows the percent), then the badge turns Lime and reads "Install". A quick tap wiggles the badge and turns the subtitle Lime for 1.6 s to teach the hold. TalkBack, Switch Access and a keyboard (Enter or Space) start it with no hold. |

## 7. Motion

**Launch (Option A).** After the Android system splash, a fresh launcher start shows the Path mark on Canvas with a cobalt glow. A Paper tracker climbs the left stroke. The camera follows it, accelerates past the arch and fades into Canvas at 2110 ms. The current destination fades in over 200 ms. Sign-in groups rise 11% over 480 ms at 85 ms intervals, with the card and actions entering together. Tapping skips the intro. Reduce Motion replaces the camera move with a 160 ms static fade. Disabled system animations bypass the intro.

Standard screen reveals use `VeriMotion`:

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

**Settings (Phase 84).** The page rises in reading order on the reveal spec. A tab switch slides a sixth of the width and cross-fades on `SpringNavigation`, while the container resizes on `SpringPhysical`. That spring overshoots under 1%, so the footer never slides over a shorter tab. `SpringNavigation` would overshoot about 16%. The heartbeat line draws in over 320 ms after 900 ms, and the light along it and the linked dot share the live pill's 1.8 s cadence. Tiles and pips pop on `SpringResponsive`. Reduce motion stops all of it.

**Update prompt.** The card rises on the reveal spec. The hold is linear in time, and the charge follows `FastOutLinearInEasing`, so the ring speeds up as it fills (the last fifth of the hold fills about a third of the ring). The squircle squishes to 0.92 as it charges. An early release springs back on `SpringPhysical`. At 100% the badge pops on `SpringNavigation` (the bouncy token) and a Lime wave sweeps out over 700 ms on `RevealEasing`. Ripple rings drift outward (1.6 s loop) only while holding or downloading. The quick-tap wiggle uses `SpringNavigation`, and the ring pulse uses `SpringResponsive`. Reduce motion keeps the charge, ring, colours and haptics, and drops the rise, wiggle, pulse, pop, wave and ripples.

**Haptics.** `CoupleFitHaptics` plays a heartbeat pattern for a received nudge and pairing success. Toggles and presses use a short tick. The update hold ticks at every 12% of charge, then every 6% from 70%, and lands a heavy click at 100%.

In Challenges, the invitation loops around a finish flag. During a duel each arc fills to that person’s share of the goal. Reduce motion freezes the illustration, reveals final scores immediately and removes ruler momentum. Each goal change ticks. Only a confirmed start plays the celebration.

**Reduce motion.** `MainActivity` combines the stored preference with a zero system animator scale. Freeze the background, remove reveal blur and travel, and snap selection indicators. Keep a static equivalent for each status. Check the exceptions in §8.

**Frame budget.** Reveal blur and the AGSL lens must hold 60 fps on a mid-range device. Report any miss as a MotionScore regression (see [EVALS.md](EVALS.md)).

## 8. Accessibility

Target: WCAG 2.2 Level AA.

- **Contrast.** Aim for 4.5:1 for body text and 3:1 for large text and meaningful graphics. `TextColorContrastTest` checks theme pairs and silk crests. For translucent surfaces use rendered pixels, including the brightest part of the gradient and glass sheen. Repeat the overlay checks in `HoldToChargeUpdateOverlayComposeUiTest` after palette changes.
- **Targets.** 44 × 44 dp minimum, set with `minimumInteractiveComponentSize` or `defaultMinSize` on small icons.
- **TalkBack.** Every control has a role and a state. Merge tile content into one node with a spoken summary ("Steps, you 6,420, partner 5,980"). Charts expose a text alternative and are never the only way to read a value. Announce sync and pairing results with live regions.
- **Focus order** follows reading order. Dialogs trap focus and return it to the opener.
- **Colour is never the only signal.** You and Partner also differ by label and position.
- **Text scaling** to 200% and display zoom must not clip. Use `readableMeasure` and wrapping rows.

### Audit findings to verify

| Screen | Current gap | Acceptance check |
| :-- | :-- | :-- |
| Today | The partner hero and lead-card spoken summary can announce zero when the partner tile shows no reading. Expanded telemetry derives every chart from step fractions with minimum values and prints 94% alignment. | Compare empty, stale, measured zero and positive data at 360 and 840 dp. A missing reading must never become a number or a sample in another unit. |
| Couple Hub | “Live Presence” follows this device's network. “Live heartbeat sent” follows a local animation. The Hub defaults to full motion even when the shell reduces it. | Distinguish connectivity from presence and local feedback from delivery. Stop the glow, scale and ripples under Reduce motion. |
| Pairing and controls | The waiting dot and code caret animate independently. Disabled or loading pills drop click semantics without supplying a disabled state. | Test a keyboard and TalkBack. Announce the button name, disabled or busy state and outcome once. Stop decorative motion. |
| Navigation and detail | The dock uses single-line labels. Seven weighted day chips share one row with Back. The two-row Settings tab bar has its own selection animation. | Measure hit areas and text at 320 and 360 dp with 200% scaling. Confirm touch, keyboard selection, spoken weekdays and scroll gestures. |
| Light theme | Cheer chips draw fixed Paper labels over the light page. Some gradient edges and confirmation buttons use fixed white text. | Measure actual rendered contrast at rest and during selection in both themes. |

[Open tasks](TASKS.md) include `A11Y-BH-01`, `PAIR-A11Y-01` to `05` and `A11Y-TILE-01`.

## 9. Voice and copy

- Plain and warm. Short sentences. Second person ("Your partner has 5,980 steps").
- Name the partner by their chosen name, never "User 2".
- Say what is shared and what is not. Explain that Workouts also shares calories. Label daily mean heart rate, step-derived active minutes and rolling oxygen averages accurately.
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
