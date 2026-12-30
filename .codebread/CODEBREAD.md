# Alpha · CodeBread

[Open the offline map](index.html) · [Architecture diagrams](../.archify/index.html) · [Audit backlog](../Documentation/TASKS.md)

The map covers 132 Android production Kotlin files, 1 TypeScript source file and 9 build, manifest and Firebase files. It indexes 697 functions and methods, 5 Room tables and 1146 links across 142 files. Tests, resource bundles, local settings and credentials are outside this map.

## Read the map

Use **Connections** to inspect one file, **Map** to follow edges and **Code** for exact declarations. **Traces** links each stage to a real source range. **Hilt** lists provider and binding declarations from the four modules.

Tree-sitter extracts declarations. Links include explicit project imports, Hilt bindings, inferred calls and Room DAO references. Name matching prefers a single candidate in the same file, then a single visible candidate in the language. It can miss overloaded calls or associate unrelated receivers. A missing edge does not establish dead code. Traces describe related stages, including alternatives, without measuring runtime behavior.

## Follow the data

- **Pairing.** The invite parser accepts a six-digit code or supported link. CoupleLinkManager handles invite creation and redemption with a direct Firestore fallback. The optional Functions source does not establish deployment.
- **Health.** Health Connect provides steps, mean heart rate, total calories and oxygen records. The hardware step counter is a fallback. Raw heart rate and oxygen samples stay in `health_metrics`. Daily totals go to `health_daily_aggregates`.
- **Sharing.** SyncRepositoryImpl builds the selected summary for `couples/{coupleId}/daily/{uid}_{date}`. Inspect both workout and calorie flags. PartnerRepositoryImpl writes incoming rows to `partnerDaily`. The older `partner_daily_aggregates` table remains in the schema.
- **Background.** WorkManager schedules SyncWorker every six hours subject to network and battery constraints. The Glance widget reads the local cache. A scheduled run alone gives no freshness guarantee.
- **Challenges.** The Android scorer reads daily documents through ChallengeRepositoryImpl. The repository caches its results in `coupleChallenges`. The optional TypeScript scorer is indexed separately.

## Refresh locally

Use Python 3.10+ with tree-sitter 0.25.2, tree-sitter-kotlin 1.1.0 and tree-sitter-typescript 0.23.2. From the repository root, run the following PowerShell command with the local Graphify environment.

~~~powershell
& (Get-Content graphify-out/.graphify_python) .codebread/generate_couplefit_map.py
~~~

The generator checks unique node IDs, link endpoints, DAO references, stage targets and binding counts, then writes this brief, [graph.json](graph.json) and [index.html](index.html) from the local CodeBread viewer template. Both outputs embed project source. Keep them local.
