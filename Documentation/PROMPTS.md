# Prompts

> **Alpha makes no LLM or model calls at runtime.** There is no system prompt, no model output shown to users and no model credential in the app. So this file is not a product prompt registry. It is the library of prompts used to **build, test and review** Alpha with AI tools.
> If a runtime AI feature is ever added, see §6 first. Related: [EVALS.md](EVALS.md), [SECURITY.md](SECURITY.md), [DESIGN.md](DESIGN.md), `AGENTS.md`.

## 1. Rules for any agent working on this repository

These are in `AGENTS.md` and repeated here as prompt text you can paste into a new session.

```text
You are working on Alpha (codename CoupleFit), an Android couple-fitness app: Kotlin, Compose,
Room, Hilt, Firebase, Health Connect (read-only). Read Documentation/ARCHITECTURE.md and
Documentation/TASKS.md first.

Rules:
- Health Connect is read-only. Never add a WRITE_* health permission.
- The Firestore rules are the security boundary. If you change a write path, change
  firestore.rules and its tests together.
- Never add secrets, keystores, keystore.properties or the live google-services.json.
- Keep `.\gradlew.bat testDebugUnitTest` green and `compileDebugAndroidTestKotlin` compiling.
  Never delete or skip a test to get green.
- Visible UI changes: batch them into one question to the owner before building. Small safe fixes
  go ahead.
- No switches that lie: a control appears only when it works.
- Do not unlink the emulator pair (TaleOrbit and AkashDeep Sahu) without an explicit yes.
- Report what you verified and what you did not.
```

## 2. Task brief template

```text
Task: <one sentence>
Why: <the user problem or the TASKS.md id>
Scope: <files or packages; what is out of scope>
Acceptance criteria:
  1. <observable behaviour>
  2. <test that must pass>
Verification: <unit tests, emulator flow from EVALS.md section 4, screenshots>
Docs to update: TASKS.md (move the item), plus any of ARCHITECTURE / DESIGN / SECURITY / MEMORY
that the change touches.
Do not: <constraints>
```

## 3. Reviewer roles

Each review is one agent with one lens. Paste the line, then the diff or the path.

| Role | Prompt |
| :-- | :-- |
| `kotlin-reviewer` | "Review this diff for coroutine and Flow lifecycle errors (including swallowed `CancellationException`), Compose state hoisting and recomposition cost, Room query correctness and Hilt scoping." |
| `code-reviewer` | "Review for correctness, maintainability, dead code and idiomatic Kotlin. Do not suggest speculative abstractions." |
| `security-reviewer` | "Audit for secrets, new permissions, Health Connect writes, exported components, Firestore rules gaps and sensitive logging. Use `Documentation/SECURITY.md` section 12 as the checklist." |
| `firestore-rules-author` | "Change `firestore.rules` and write adversarial tests: wrong user, wrong couple, third member, expired invite, replayed redeem, client-written score." |
| `a11y-architect` | "Check WCAG 2.2 AA: 44 dp targets, TalkBack roles and states, contrast 4.5:1 and 3:1, reduce motion, 200% text. List failures with the file and fix." |
| `motion-reviewer` | "Compare against `VeriMotion` (1100 ms, cubic-bezier 0.05/0.20/0.60/0.95, 170 ms stagger). Give a tier S to F and check the reduce-motion path." |
| `performance-optimizer` | "Find per-frame allocation, shader rebuilds, unstable Compose parameters and leaked collectors. Measure before and after." |
| `build-error-resolver` | "Fix this Gradle or compile error with the smallest diff. Do not refactor." |
| `planner` / `code-architect` | "Propose a plan with acceptance criteria and dependency order. Read-only. Name the files." |

## 4. Device testing prompts (ARTEMIS)

ARTEMIS is Google's mobile automation harness. It lives outside this repository (the Phase 76 run used `C:\Project\artemis` and a Gemini Flash profile). It drives the emulator `emulator-5554`. AGENTS.md also requires `mobile_get_device_state(view_type="hierarchy")` to inspect bounds and `view_type="screenshot"` to check layout.

A goal is one sentence with an observable outcome:

```text
Open Alpha (com.couplefit), inspect the Today dashboard, verify the combined steps counter shows,
and that the partner tile shows either a value from today, "Last synced <date>", or "—".
```

More goals (one per flow in `Documentation/EVALS.md` section 4):

```text
Open Alpha. Tap each card on Today and confirm a full-screen metric detail opens with a seven-day graph.
Scroll vertically over the graph and confirm the graph does not scrub.

Open Challenges. Confirm the Trophies tab says "No trophies yet" or lists real finished duels only.

Open Settings. Confirm every visible control changes something visible. Do not tap Re-link / Switch Partner.

Turn on Reduce motion. Visit all four tabs. Confirm the background video is static and no screen clips.

Set font size to the largest. Visit all four tabs. Confirm no text is cut off and the dock covers nothing.
```

Record the trace location and result in the task note. A pass from ARTEMIS is evidence, not a substitute for the unit tests.

## 5. Design and media prompts

### 5.1 Stitch (UI mock-ups) with the Veri system

For technical diagrams, open [Archify](../.archify/index.html). The light documentation skin is independent of the Android theme. Verify each connection against source and identify optional services explicitly.

The earlier Stitch prompts used the retired cyan, coral and obsidian system and are not reused (they remain in git at `f438170`, file `STITCH_PROMPTS.md`). Use this block for any new screen:

```text
DESIGN SYSTEM (REQUIRED)
Platform: Android phone, 390x844 dp.
Use Cobalt Shift behind navy surfaces. Canvas #050A21, Surface #101938 and SurfaceHigh #19274C.
Jade #78E1BD identifies you. Magenta #FF78BC identifies your partner. Lime #E3FF56 marks shared progress.
Use Paper #FAF7EE for primary text, Muted #D6DFF8 for secondary text and Ink #090E29 on bright fills.
Use Helvetica Neue and follow the adaptive scale in DESIGN.md. Label both people independently of colour.
Large live numbers in dot-matrix style, tabular numerals.
Primary button: cream pill, Ink text. Floating glass dock with four tabs:
Today, Challenges, Trends, Couple Hub. Leave 96 dp clear above the bottom.
Mood: two people, one pulse. No leaderboards, no shaming.
```

Screen lines to append: **Today** (combined steps in dot-matrix with You / 2 / Partner toggle, live waveform, couple pulse glass tiles, slide to cheer), **Challenges** (race, goal and streak cards, past duels), **Trends** (seven-day you-vs-partner graph, Health Connect status), **Couple Hub** (partner profile, sharing rows that mirror the switches), **Pairing** (six dot-matrix digits, paste, scan QR, upload QR, tap phones).

### 5.2 Background video

Clips live in `res/raw` (`green1`, `blue`, `green`): portrait 9:16 or 9:20, H.264 High profile with the moov atom first, loop with no visible seam, slow organic motion, no bright flashes.

## 6. If a runtime AI feature is ever added

Before writing code:

1. Add a section to this file for each prompt: purpose, owner, model, inputs, output schema, version, and where it lives in code (a single `prompts/` object, never string literals in UI code).
2. Add an eval set to [EVALS.md](EVALS.md): golden inputs and expected outputs, plus injection cases (partner-supplied names, nudge text).
3. Update [SECURITY.md](SECURITY.md) section 10: what data goes to the model, the provider's retention terms and how the user consents. Health data must never be sent to a model without explicit opt-in per metric, in line with the read-only and minimal-sharing principles.
4. Keep the model call behind the Spark-safe rule: the app must still work with it off.

## 7. Release and documentation prompts

```text
Release vX.Y.Z: follow .agents/skills/alpha-release/SKILL.md. Verify the APK with apksigner and
aapt2 before telling me it is done. Push with `git push alpha-repo alpha:main` only when I say so.
```

```text
Update the docs for this change: move finished items out of Documentation/TASKS.md, add a decision
to Documentation/MEMORY.md if it would surprise a newcomer, and keep ARCHITECTURE.md, DESIGN.md
and SECURITY.md true to the code. Do not create new Markdown files.
```

## 8. Bug Hunter

The `bug-hunter` skill runs a scan-only pass by default and writes to `.bug-hunter/` (gitignored). Fixing or committing needs explicit intent. The Phase 82 scan confirmed 26 findings that were deferred (`BH-DEFER` in [TASKS.md](TASKS.md)). Re-run the scan before acting on them, because the code has changed.
