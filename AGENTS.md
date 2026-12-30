# Alpha (CoupleFit) Agent Operating Manual (`AGENTS.md`)

> Binding rules for any autonomous agent or human pair-programmer on this repository. Claude Code reads this through `CLAUDE.md`, Gemini through `GEMINI.md`, Cursor through `.cursor/rules/`, and Copilot through `.github/copilot-instructions.md`. They all point here, so edit the rules **here only**.
> **Active testing framework:** Google ARTEMIS Mobile Automation Harness, with the emulator `emulator-5554`.

## 0. Project snapshot

**Alpha** (codename *CoupleFit*, `applicationId com.couplefit`) is an Android couple-fitness app. Two people pair their phones and see both of their days side by side. The build is v2.2.0 (code 7). Work on `release/2.3.2` is unreleased.

- **Stack:** Kotlin 2.0.21, Jetpack Compose (Material 3), Hilt, Room (offline-first single source of truth), DataStore, WorkManager, Glance widget, Health Connect (**read-only**), Firebase (Auth, Firestore, FCM, App Check, Crashlytics, Remote Config), optional Cloud Functions in `functions/` (TypeScript). `minSdk 29`, target 35.
- **Backend mode:** the documented Spark baseline assumes **no deployed Cloud Functions**. The app pairs, unlinks, scores challenges and delivers nudges itself, and `firestore.rules` is the security boundary.
- **Package map:** `app/src/main/java/com/couplefit/` has `data/` (healthconnect, sensor, local, remote, repository, pairing), `domain/`, `di/`, `service/`, `widget/`, `ui/` (auth, dashboard, veri, glass, challenge, trends, hub, settings, healthconnect, components, theme, navigation).
- **Design language:** Veri (Cobalt Shift background, Cobalt Bloom surfaces, Jade for you, Magenta for your partner, Lime for together, Helvetica Neue). Tokens live in `ui/theme`, motion in `ui/veri/VeriMotion.kt`.

```powershell
.\gradlew.bat testDebugUnitTest               # all tests must pass, see EVALS.md
.\gradlew.bat compileDebugAndroidTestKotlin   # must compile
.\gradlew.bat lintDebug                       # 0 errors expected
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease                 # signed only if keystore.properties exists
```

Use JDK 17 with the Gradle 8.14.9 wrapper. Keep local JDK paths out of version control. Use `.\gradlew.bat` in PowerShell. `cmd /c gradlew.bat` does not work.

## 1. Document map (read before you change anything)

| File | Read it for |
| :-- | :-- |
| [`README.md`](README.md) | What the project is, install, build, roadmap (art-driven, generated) |
| [`Documentation/PRD.md`](Documentation/PRD.md) | What the product must do, and what it must not |
| [`Documentation/ARCHITECTURE.md`](Documentation/ARCHITECTURE.md) | How it is built: packages, data model, sync, pairing, build |
| [`Documentation/DESIGN.md`](Documentation/DESIGN.md) | Colour, type, shape, motion, accessibility, copy |
| [`Documentation/PLAN.md`](Documentation/PLAN.md) | History, releases, roadmap |
| [`Documentation/TASKS.md`](Documentation/TASKS.md) | The live backlog. **Pick work from here.** |
| [`Documentation/MEMORY.md`](Documentation/MEMORY.md) | Decisions (ADRs), lessons and gotchas |
| [`Documentation/SECURITY.md`](Documentation/SECURITY.md) | Trust model, rules, permissions, signing, risks |
| [`Documentation/EVALS.md`](Documentation/EVALS.md) | Quality gates, test inventory, edge cases, verification |
| [`Documentation/PROMPTS.md`](Documentation/PROMPTS.md) | Dev-time prompts and reviewer roles (the app has no runtime LLM) |
| [`.agents/skills/alpha-release/SKILL.md`](.agents/skills/alpha-release/SKILL.md) | How to cut a release and rebuild the README art |

Open [Archify](.archify/index.html) for the screen guide and seven architecture views. [CodeBread](.codebread/CODEBREAD.md) explains its inferred links and local refresh command. Keep generated source maps local. The animation at `.diorama/` is development tooling.

Retired documents (phase plans, reports, old release notes) are in git: `git show f438170:Documentation/<file>.md`.

## 2. Golden rules

1. **Multi-agent specialist routing.**
   - For architectural decisions, use `planner` or `code-architect` (read-only), then `builder` to implement.
   - For Kotlin and Compose, use `kotlin-reviewer` and `build-error-resolver`.
   - For anything touching UI or accessibility, use `a11y-architect` (WCAG 2.2 AA: 44 × 44 dp targets at minimum, TalkBack semantics, 4.5:1 body contrast).
   - For Firestore rules, use `firestore-rules-author`.
   - Before completing any task, run `code-reviewer` and `security-reviewer`.
2. **Verify on a live device.** Every fix, refactor or feature is checked on a device or on `emulator-5554` via ARTEMIS: `mobile_get_device_state(view_type="hierarchy")` for the UI tree and bounds, `view_type="screenshot"` for layout and clipping. Do not mark a task resolved without evidence (a screenshot, test output, or an `apksigner` / `aapt2` line). Say what you did **not** verify.
3. **Keep tests green.** `.\gradlew.bat testDebugUnitTest` passes 100% and `compileDebugAndroidTestKotlin` compiles. Never remove, skip or weaken a test to get green. Fix the code to match the contract.
4. **Track work in `Documentation/TASKS.md`.** Findings, bugs and features live there with an ID, a priority, and a proposed fix. When an item is done, move it to the "Recently resolved" table with the date.
5. **Keep the documents true to the code, in the same change.** Update the affected files from §1 whenever you change behaviour, architecture, design tokens, permissions or rules. Do not create new Markdown files. Add to an existing one. (The 2026-12-04 consolidation replaced about 180 files; do not recreate `Fixinglist.md`, `triage.md`, `phases.md` or `INDEX.md`.)
6. **Security is not optional.** Health Connect stays read-only (no `WRITE_*`). A change to a write path changes `firestore.rules` and its tests together. Never add secrets, keystores, `keystore.properties` or the live `google-services.json`. Use the checklist in [`Documentation/SECURITY.md`](Documentation/SECURITY.md) §12.
7. **Ask before visible UI changes.** Batch noticeable UI changes into one question to the owner. Small safe fixes just go.
8. **No switches that lie.** A control appears only when it works end to end. No invented numbers: missing is "—", old is "Last synced <date>".
9. **Git.** Conventional commits (`feat(scope):`, `fix(scope):`, `docs:`, `chore(release):`, `ci:`). Commit or push only when asked. "Push to main" means `git push alpha-repo alpha:main`. Never force-push, and never skip hooks.
10. **Protect the emulator pair.** `emulator-5554` is signed in as TaleOrbit and paired with AkashDeep Sahu. Never unlink it, or run Re-link / Switch Partner on it, without an explicit yes from the owner.

## 3. Specialist agent roles

- `kotlin-reviewer`: coroutines (including swallowed `CancellationException`), Flow lifecycle, Compose state hoisting, Room queries, architectural purity.
- `a11y-architect`: touch targets, semantics, contrast (4.5:1 body, 3:1 large), screen-reader flow.
- `security-reviewer`: Health Connect permissions (read-only), Firestore rules, Firebase Auth, sensitive vitals, secrets.
- `firestore-rules-author`: mandatory for any change to `firestore.rules`, including adversarial tests.
- `code-reviewer`: quality, maintainability, defensive design, idiomatic patterns.
- `build-error-resolver`: smallest-diff fixes for Gradle and compile errors.
- `performance-optimizer`: recomposition bounds, per-frame allocation, shader and GPU cost, leaks, frame rate.
- `motion-reviewer`: animation against `VeriMotion`, MotionScore tiers S/A/B/C/F, reduce-motion path.
- `egm-review`: coordinates multi-persona documentation reviews.

The prompt for each role is in [`Documentation/PROMPTS.md`](Documentation/PROMPTS.md) §3.

## 4. Execution lifecycle (GSD mandate)

> Mandatory for every fix, refactor and feature. Use `/gsd-next` to oversee phase progression and `/gsd-plan-phase` to draft a plan with acceptance criteria, task dependencies and test bars. Use `/gsd-execute-phase` to carry it out in dependency order with a lean context, and `/impeccable` throughout so the work is high-quality, intentional and free of AI slop. Use `/gsd-verify-work` for deterministic checks, `/gsd-ship` to commit and tag, `/gsd-cleanup` to remove dead files and code, `/gsd-inbox` to triage notes into milestones, and `/gsd-graphify` for the knowledge graph.

1. **Oversee (`/gsd-next`).** Check [`TASKS.md`](Documentation/TASKS.md) and [`PLAN.md`](Documentation/PLAN.md) for the next priority.
2. **Plan (`/gsd-plan-phase`).** Write explicit acceptance criteria, dependencies and test bars (the brief template is in [`PROMPTS.md`](Documentation/PROMPTS.md) §2).
3. **Execute (`/gsd-execute-phase` with `/impeccable`).** Work in dependency order. After execution, update the documents in §1.
4. **Verify (`/gsd-verify-work`).** Run `.\gradlew.bat testDebugUnitTest` and `.\gradlew.bat compileDebugAndroidTestKotlin`, plus the device checks in [`EVALS.md`](Documentation/EVALS.md) §4.
5. **Ship (`/gsd-ship`).** Check `git status`, commit with a conventional message, and tag a release (see the release skill).
6. **Clean up (`/gsd-cleanup`).** Remove unused files, orphan stubs, commented-out code and stale artifacts. Keep the documents in §1.
7. **Triage (`/gsd-inbox`).** Capture new notes and ideas as rows in [`TASKS.md`](Documentation/TASKS.md). Do not create a separate `triage.md`.
8. **Graph (`/gsd-graphify`).** Rebuild the local knowledge graph (`graphify-out/`, gitignored).

## 5. Code conventions

- Kotlin with explicit types on public APIs. Hilt for DI. Coroutines and `Flow`, never raw threads. Catch `CancellationException` first or rethrow it.
- Compose: state hoisted, stable parameters, no allocation in a draw pass, tokens from `ui/theme` (`VeriPalette`, `AppSpacing`, `Shapes`, `VeriMotion`). No hard-coded colours, paddings or curves.
- Room is the single source of truth. Screens and the widget read Room. The network only syncs it.
- Surgical changes: touch what the task needs, and do not refactor neighbours. Delete dead code you create. Nothing speculative.
- Dates in tests are relative to now, never fixed.

## 6. Tool-managed block

The block below is written and updated by the Astryx CLI for the web design-system tooling in `package.json`. It does **not** apply to the Android app. Leave it unchanged.

<!-- ASTRYX:START -->
Astryx v0.7.13 · 174 components
CLI: run every command as `npx astryx <cmd>` (shown below as `astryx ...`).

SETUP (once, in app entry e.g. main.tsx) — without these, components render unstyled:
  import "@astryxdesign/core/reset.css";
  import "@astryxdesign/core/astryx.css";

WORKFLOW — start every page from a template, never from scratch:
1. `astryx build "<idea>"` — names the template to scaffold from and the parts it lacks.
2. `astryx template <name> <path>` — scaffold it; keep its frame, gap and padding; replace the content.
3. `astryx template <Block>` for parts it lacks; `astryx component <Name>` to read props before using one.
Changing an existing page? Keep it: skip step 2 and add blocks/components inside its sections.
Before you deliver a build, run `astryx doctor --built <dir>`; don't deliver it if it fails.

RULES:
- No <div> — components handle all layout and spacing.
- Read `astryx docs layout` before changing a template's frame.
- Dense data = rows (Table, List/Item), not Card-wrapped lists. Badge = counts only.
- Style with component props first, then tokens (var(--color-*|--spacing-*|--radius-*)). No raw hex/px. No StyleX/Tailwind compiler here — don't use xstyle/utility classes directly. Some templates use StyleX and need a compiler plugin; see `astryx docs styling-overview`.
- Palettes and custom colors go through the theme, never :root overrides. Run `astryx theme add <slug>` to import; `theme eject <slug>` only forks source. See `astryx docs theme`.
- SELF-CHECK: re-read the file; replace any raw <div>/<span>, imported .css/@apply, or hardcoded #hex/px with the component or a token.

`astryx help` lists every command. Key ones beyond the workflow:
  search "<query>"   find any component / hook / doc / template
  discover <words>   integrations you could add
  docs <topic>       getting-started, principles, tokens, theme … (`astryx docs` lists all)
  docs cli           commands and API reference
  docs authoring     build an integration package, and every field it holds
  upgrade --from <old version> --apply   run after a dependency bump
<!-- ASTRYX:END -->
