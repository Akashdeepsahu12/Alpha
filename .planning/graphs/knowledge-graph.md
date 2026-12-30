# Alpha knowledge graph

[Archify](../../.archify/index.html) explains component boundaries. [CodeBread](../../.codebread/index.html) indexes source declarations, Hilt bindings and five data paths. The older Mermaid snapshot mixed retired specs with Android code. Git retains that snapshot.

## Local code index

Run these commands from the repository root with Graphify installed. The first command updates the local code graph only. Graphify stores its output under the ignored `graphify-out/` directory.

```powershell
$env:GRAPHIFY_NO_AUTO_REFRESH = '1'
graphify update .
graphify callers writeMockData
graphify callers SyncRepositoryImpl.uploadMyDailyAggregate
```

Check call sites with a source search before removing anything. Overloaded declarations, callbacks and tests can be missing. Graphify flagged `Phase74SyncDiagnosticsTest.kt` during the December 28 extraction even though the Kotlin test suite compiled. [Evals](../../Documentation/EVALS.md) records verification.
