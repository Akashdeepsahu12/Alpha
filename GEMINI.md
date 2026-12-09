<!-- ASTRYX:START -->
@./AGENTS.md
<!-- ASTRYX:END -->

# Gemini notes for Alpha

Everything binding is in [`AGENTS.md`](AGENTS.md), imported above. Read it first, then `Documentation/TASKS.md`. These notes cover only what is specific to Gemini.

- **Start here.** The document map is `AGENTS.md` section 1. The app is an Android couple-fitness app (Kotlin, Compose, Room, Firebase, read-only Health Connect). The Firebase project is on the Spark plan, so no Cloud Function is deployed.
- **Device testing.** ARTEMIS, the mobile automation harness, runs on Gemini Flash models and drives `emulator-5554`. Its config lives outside this repository. Treat an ARTEMIS pass as evidence, not as a replacement for `.\gradlew.bat testDebugUnitTest`. Goal prompts are in `Documentation/PROMPTS.md` section 4.
- **Legacy rules file.** `.gemini/rules/agents_workflow_rules.md` dates from the CoupleFit era. It names documents that no longer exist (`agents1.md`, `Fixinglist.md`, `triage.md`, `INDEX.md`, `phases.md`) and says never to delete a Markdown file. `AGENTS.md` supersedes it. Where they disagree, follow `AGENTS.md`.
- **Long context.** Do not load the whole repository. Load the documents you need from the map, then the files named in the task. `app/src/main` is about 26,500 lines.
- **Style.** Short, direct answers. Say what you verified and what you did not. Ask before visible UI changes.
