<!-- ASTRYX:START -->
@./AGENTS.md
<!-- ASTRYX:END -->

# Gemini notes for Alpha

Everything binding is in [`AGENTS.md`](AGENTS.md), imported above. Read it first, then `Documentation/TASKS.md`. These notes cover only what is specific to Gemini.

- **Start here.** The document map is `AGENTS.md` section 1. The app is an Android couple-fitness app (Kotlin, Compose, Room, Firebase, read-only Health Connect). The documented Spark baseline assumes no deployed Cloud Functions.
- **Device testing.** ARTEMIS, the mobile automation harness, runs on Gemini Flash models and drives `emulator-5554`. Its config lives outside this repository. Treat an ARTEMIS pass as evidence, not as a replacement for `.\gradlew.bat testDebugUnitTest`. Goal prompts are in `Documentation/PROMPTS.md` section 4.
- **Repository map.** The [local design guide](.archify/index.html) and [CodeBread brief](.codebread/CODEBREAD.md) cover screens, source traces and known limitations. Check the current source before relying on inferred links.
- **History.** The old phase plans in `.planning/` describe previous milestones. Use [PLAN](Documentation/PLAN.md) for releases and [EVALS](Documentation/EVALS.md) for dated evidence.
- **Style.** Short, direct answers. Say what you verified and what you did not. Ask before visible UI changes.
