# Plan

> The project's history in brief, what is released, and where it goes next.
> The live backlog is [TASKS.md](TASKS.md). Decisions and lessons are in [MEMORY.md](MEMORY.md).
> The full text of every retired phase plan, report and release note is still in git: `git show f438170:Documentation/<file>.md`.

## 1. Where we are

| | |
| :-- | :-- |
| **Current release** | **v2.2.0**, December 17, 2026 (`versionCode 7`), on [GitHub Releases](https://github.com/Akashdeepsahu12/Alpha/releases) |
| **Working branch** | `release/2.3.2`. The app still declares v2.2.0 (code 7). |
| **Backend** | The documented Spark setup uses direct Firestore access. Production deployment was not inspected. |
| **Quality** | See [Evals](EVALS.md) for the December 30 Android checks. Release-specific evidence follows below. |
| **Next release** | Not scheduled. Candidates are in §5. |

### Unreleased work · 2026-12-30

Trends now compares daily and monthly step history for both people or either person. Challenges uses one listener per linked session. The shared dock updates its tint when the theme changes. The [release blockers](TASKS.md) include missing partner fields that can appear as recorded zeroes.

### Unreleased work · 2026-12-28

The [design guide](../.archify/index.html) covers four screens and seven technical views. [CodeBread](../.codebread/CODEBREAD.md) connects source, traces and Hilt bindings. The local diorama watches edits independently of Android.

The audit removed the obsolete JavaScript backend, unused dependencies, unused manifest declarations, sensitive debug logs and a debug Health Connect write attempt. Resuming steps preserves other sharing choices. Remaining blockers include consent, account isolation, incomplete erasure and synthetic tablet readings. Review [Tasks](TASKS.md) before a release.

### Unreleased work · 2026-12-22

Cobalt Shift now draws diagonal folds and moving grain in Compose. The 6.61-second portrait reference ends before the loop closes, so the renderer follows the preset's eight-second duration. The WebM is not bundled. The Gradle wrapper moved from 8.9 to 8.14.9 and the machine-specific JDK path was removed.

The debug preview built and 293 unit tests passed across 48 suites. Android test sources compiled. [Emulator frame timing](EVALS.md) remains an open issue.

## 2. Releases

| Version | Date | Code | What it is |
| :-- | :-- | :-- | :-- |
| **2.2.0** | 2026-12-17 | 7 | **Simpler to pair.** A new launcher icon, "Path": a soft A whose crossbar joins you (Jade) and your partner (Magenta) with three Lime steps, plus a matching themed-icon layer (`ICON-G5-01`, AD-17). No logo inside the app: the cream "alpha" tile left the sign-in header and the Settings footer, and the splash no longer sits on a cream circle. Pairing clean-up (`INVITE-UI-01`): one "Share invite" (QR image, link and code), copy and new-code icons on the invite card, "Scan QR code" prefills Enter code for a confirm tap, fewer links on sign-in, and a second tap can no longer mint a second code. APK 38,025,745 bytes, SHA-256 `c46ea293ab3dd8310723bdfc56d34c67ce0841bcff425e6ae1f867a5191cc74b`. |
| **2.1.0** | 2026-12-10 | 6 | **Updates, built in.** Release builds check the latest GitHub Release at launch and offer a newer one with the hold-to-charge prompt; only an APK signed with Alpha's key and a higher `versionCode` reaches the installer (`UPD-01`, AD-16). Settings rebuilt: couple hero, sliding four-tab bar, Veri plates, "Saved" pinned while scrolling (`SET-REDESIGN-84`). Light-theme contrast fixed in the shared Veri pieces. Adds `REQUEST_INSTALL_PACKAGES`. The first release published as a GitHub Release (`REL-GH-01`). Updates v2.0.2 and v2.0.3 in place (same key). APK 37,885,801 bytes, SHA-256 `f5edb8310b455ba9caa5442c19e6137075e91945035d9ceb76148ed5afc2ce45`. |
| **2.0.3** | 2026-12-02 | 5 | **Honest by default.** *Switch partner* opens the pairing page. Partner data counts only if dated today, otherwise "Last synced <date>". Real past duels replace invented history. Settings that did nothing are hidden. Every list clears the dock. One card per Health Connect blocker. Two Flow collector leaks fixed. APK 37,737,981 bytes, SHA-256 `b52e4ae55d3b5e882850345b634c2fadae3ebbc209d818703725049065cb7f13`. |
| **2.0.2** | 2026-12-02 | 4 | **Google sign-in restored.** Signed for the first time with Alpha's own release key (kept outside the repo). A clear message when Google refuses a sign-in. Upgrading from 2.0.1 needs an uninstall because the signing key changed. APK SHA-256 `82527d6821e1c2fe50a5f3134401f7ec1d1c0da58589ecfaa0e745bffb2c0dd3`. |
| **2.0.1** | 2026-10-22 | 3 | First public APK. It was signed with a development machine's debug key. |
| **2.0.0** | 2026-10-22 | 2 | Live couple sync, Health Connect ingestion, home-screen widget, challenges, nudges. |

Signing certificate SHA-1 for 2.0.2 and later: `A1:0D:A0:9C:A4:94:C1:1A:77:C9:B1:9C:F0:DC:0B:3D:41:40:5F:C0`. The current APK is at `release/Alpha-vX.Y.Z.apk`, and older ones at their git tags. From v2.1.0 each release is also a GitHub Release with its APK attached.

**Earlier tags** (the CoupleFit era, before the Alpha fork): `v2.9.x` up to `v2.9.60-sync-diagnostics-hardware-fallback`. Alpha tags: `v3.0.0-alpha-veri` and `v3.1.0-alpha-veri-parity` (2026-11-19). The public version line restarted at 2.0.0 for the APK releases above.

**Verification limits at v2.2.0.** 291 unit tests in 47 suites, instrumented tests compile, `lintDebug` 0 errors (179 warnings, unchanged). `apksigner` shows one signer (`CN=CoupleFit Release`, the SHA-1 above) and `aapt2` shows `versionCode 7`, `versionName 2.2.0`. The same code as a debug build was checked on `alpha_api35` (API 35): the new launcher icon, the cold-start splash and the sign-in header. The release APK was **not** installed over v2.1.0 on a device: `Pixel_10_Pro` booted twice but stopped answering `adb shell` each time (see `EMU-STATE-01`). Not checked: the Settings footer, the themed icon, a physical phone, and the in-app update from v2.1.0 (`UPD-VER-01`, now testable because v2.2.0 is newer).

**Verification limits at v2.1.0.** 290 unit tests in 47 suites, instrumented tests compile, `lintDebug` 0 errors. `apksigner` shows one signer (`CN=CoupleFit Release`, the SHA-1 above) and `aapt2` shows `versionCode 6`, `versionName 2.1.0`. Not installed on `emulator-5554` for this release: the emulator shut down during the check and was not restarted. Not run on a physical phone. The update prompt has not run end to end, because no build older than v2.1.0 has the updater (`UPD-VER-01`).

**Verification limits at v2.0.3.** Installed over v2.0.2 on `emulator-5554` as an update, signed in to Today with the pair intact. Not verified on a physical phone, with TalkBack speech, or on the pairing page after a real unlink (the emulator pair was kept on purpose).

## 3. Phase history

Phases are the unit of work in this project. IDs such as `GLASS-03` or `PAIR-BH-04` name individual findings.

### 3.1 CoupleFit foundation (Phases 1 to 8)

| Phase | Result |
| :-- | :-- |
| 1 | Modern build: Kotlin, Compose, Hilt, Room, Version Catalog |
| 2 | Auth and couple linking |
| 3 | Sync and the partner dashboard |
| 4 | Nudges and milestones |
| 5 | Challenges, the Glance widget, observability |
| 6 | Privacy and release readiness |
| 7 to 8 | Information architecture (four tabs from a card sort), navigation polish, user flows and wireframes |

### 3.2 Design-system iterations (Phases 9 to 49)

Many passes on the old cyan/coral look. Most were superseded by Veri; what survives is recorded as ADRs.

| Phases | Theme | What survived |
| :-- | :-- | :-- |
| 9 to 14 | Frontend design, tokens, craft and micro-interactions | Tabular numerals, haptic language |
| 15 to 22, 29, 37 to 49 | Liquid glass, the floating dock, refraction lens, mesh gradient | Floating dock (ADR-003), optical glass without container blur (ADR-004), AGSL lens |
| 18 to 20, 23 | Live heart-rate surface and interactive graph | Live monitor and the touch-slop graph (ADR-008) |
| 24 to 28, 33, 41.1, 47 | Ambient video background | One global registry of clips (ADR-005) |
| 30 to 32, 58 | Colour-blind ergonomics, type scale, readable measure, adaptive type | `readableMeasure`, adaptive scale (ADR-007) |
| 34, 43 | Tactile motion, number pop-in | Spring physics and heartbeat haptics (ADR-006) |

### 3.3 Hardening (Phases 50 to 62)

| Phase | Result |
| :-- | :-- |
| 50 | Media3 video engine, bilateral telemetry, dashboard modularisation |
| 51, 61, 62 | Partner telemetry sync, Firestore pipeline, background sync rewired |
| 52 | Security rules hardening, read-only health access |
| 53 | GPU and leak fixes (shader allocation, ExoPlayer) |
| 54 | Room as single source of truth, Changes API token fix |
| 55 | YAGNI simplification |
| 56 | Production build and test rigour |
| 57 | Rollback of automated UI changes |
| 59 | Fixing-list convergence |
| 60 | Text colour and contrast |

### 3.4 Pre-Alpha closing (Phases 63 to 76)

| Phase | Result |
| :-- | :-- |
| 63 to 64 | Agent and skill ecosystem; Astryx design-system tooling |
| 65 | "Anti-slop" UI remediation wave |
| 66 | User-driven foreground sync |
| 67 to 68 | Client-side rules for partner sync, multi-room convergence |
| 69 to 72 | Hub declutter, partner names, birthdays, anti-mock sanitisation |
| 73 | Launcher icon suite |
| 74 | Self-healing Health Connect pipeline, hardware step fallback, 1-tap diagnostics |
| 75 to 76 | ARTEMIS mobile test harness set up and run |

### 3.5 Alpha (Phases 79 to 84)

| Phase | Date | Result |
| :-- | :-- | :-- |
| 79 | 2026-11-19 | **Veri redesign** and measured motion. A backend audit (`BE-01` to `BE-18`) made the app work without Cloud Functions on Spark. Rules and indexes deployed. |
| 80 | 2026-11-19 | Veri parity: dials removed, live graph, full-screen metrics (`DIAL-01`, `PAR-01`, `PAR-02`, `WEB-01`, `FS-01`) |
| (cleanup) | 2026-11-19 | Dead-code removal from the non-UI layers |
| 81 | 2026-11-24 | **QR, link and NFC pairing** (`PAIR-QR-01`, `PAIR-NFC-01`, `PAIR-FX-01`) |
| 82 | 2026-11-25 | **Bug Hunter data and pairing fixes** (`PAIR-BH-01` to `05`, `SHARE-BH-01`, `STEP-BH-01`): a deep link only prefills, an invite is always finished once, a revoked share is backfilled, a reboot cannot lower steps |
| 83 | 2026-11-26 | **Aera / Hydroflask glass kit** (`GLASS-01` to `06`, `DETAIL-CRASH-01`, `BLUR-01` to `04`). `AGSL-01` partially done. |
| v2.0.2 / v2.0.3 | 2026-12-01 to 02 | Google sign-in fix and release signing (`AUTH-SHA-01` to `03`); the honest-UI audit; lint and CI fixes; README rewrite |
| 84 | 2026-12-04 | **Settings redesign** (`SET-REDESIGN-84`): a couple hero, a sliding four-tab bar, Veri plates and icon tiles, measured motion with a full Reduce-motion path, "Saved" pinned while scrolling. Light-theme contrast fixed in the shared Veri pieces. Shipped in v2.1.0. |
| v2.1.0 | 2026-12-09 to 10 | In-app updates (`UPD-01`); the first GitHub Release (`REL-GH-01`) |
| v2.2.0 | 2026-12-16 to 17 | Pairing clean-up (`INVITE-UI-01`); the new launcher icon "Path" and no logo inside the app (`ICON-G5-01`, AD-17) |

Phases 81 to 83 were committed together on 2026-11-30 (`2c8c1fe`), when the Alpha repository was created. Phases 77 and 78 are not recorded in the repository.

## 4. How work runs (the lifecycle)

`AGENTS.md` sets an eight-step lifecycle for every change: oversee progress, plan with acceptance criteria, execute in dependency order, verify with `testDebugUnitTest` and `compileDebugAndroidTestKotlin`, ship with a conventional commit and tag, clean up, triage, and refresh the knowledge graph. In practice a change is done only when:

1. Unit tests pass and the instrumented tests compile.
2. Anything visible was checked on the emulator or a device.
3. [TASKS.md](TASKS.md) and the affected documents are updated in the same change.
4. A release (when there is one) follows `.agents/skills/alpha-release/SKILL.md`.

Commit style: conventional (`feat(scope):`, `fix(scope):`, `docs:`, `chore(release):`, `ci:`).

## 5. Roadmap

Ordered by value to a real couple using the app. Each row maps to open items in [TASKS.md](TASKS.md).

### Now

| Item | Why |
| :-- | :-- |
| Enforce calorie and step consent across daily and diagnostic writes | Prevent unrequested sharing |
| Replace synthetic tablet readings and false Hub delivery feedback | Keep both partners’ views truthful |
| Scope local rows by session and clear stale partner data on unlink | Prevent reuse across accounts |
| Rethrow `CancellationException` (`AUTH-CO-01`, `CO-CANCEL-02`) | Correctness |
| Update the stale test label (`TEST-STALE-02`) | The instrumented test would fail on a device |

### In flight

| Item | State |
| :-- | :-- |
| **Phase 84, Settings redesign** (`SET-REDESIGN-84`) | Shipped in v2.1.0. The decisions in `SET-84-ASK` are still open. |
| **In-app updates** (`UPD-01`, AD-16) | Shipped in v2.1.0, the first build with the updater. The end-to-end check needs the next release (`UPD-VER-01`). |

### Next (needs a decision from the owner)

| Item | Decision needed |
| :-- | :-- |
| Move Firebase to the Blaze plan and deploy `functions/` | Enables closed-app pushes. Enforcing the limiter also requires closing direct redemption (`SPK-01`). Cost and billing are the owner's call. |
| Hidden settings (`SET-FAKE-02`): notifications, units, biometric lock, JSON export, sync cadence | Which comes first |
| Trophies (`TROPHY-01`) | What counts as a trophy |
| Pairing accessibility and polish (`PAIR-A11Y-01` to `05`, `PAIR-NAV-01`) | Some are visible changes, so they are asked in one batch |
### Later

- Two-phone NFC and torch verification on real hardware (`PAIR-VER-01`).
- App-wide backdrop refraction (`GLASS-01`, `GLASS-06`).
- Dependency upgrades: Credential Manager, `googleid`, Firebase BoM 34+ (`DEP-AUTH-01`).
- Lint warning triage (`LINT-WARN-01`) and Room schema export.
- Medication tracking, only with a real data model (`MED-01`).
- Split large view models and authentication managers when their responsibilities next change.
