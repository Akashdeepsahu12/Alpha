#!/usr/bin/env python3
"""Regenerate the offline Alpha CodeBread viewer with Graphify's local Python."""

import json
import re
from collections import defaultdict
from pathlib import Path

from tree_sitter import Language, Parser
import tree_sitter_kotlin
import tree_sitter_typescript

OUT = Path(__file__).resolve().parent
ROOT = OUT.parent
APP = ROOT / "app/src/main/java/com/couplefit"
PARSERS = {
    ".kt": Parser(Language(tree_sitter_kotlin.language())),
    ".ts": Parser(Language(tree_sitter_typescript.language_typescript())),
}
CONFIG = (
    "app/build.gradle.kts", "app/src/main/AndroidManifest.xml", "build.gradle.kts",
    "settings.gradle.kts", "gradle/libs.versions.toml", "firebase.json",
    "firestore.rules", "firestore.indexes.json", "functions/package.json",
)

# Stages resolve to declarations at build time so the viewer always shows current source.
TRACES = {
    "Launch & pairing": [
        ("AlphaLaunch", "AlphaLaunch", "Open Alpha", "The intro hands off to the selected destination.", "Reduced motion shortens the intro. An incoming link can interrupt it."),
        ("InvitePartnerScreen", "InvitePartnerScreen", "Invite a partner", "Both devices use a six-digit invitation.", "Typing and importing a code take different confirmation paths."),
        ("InviteCodes", "parse", "Check the format", "The parser accepts bare codes and supported invite links.", "Reject text that only happens to contain six digits."),
        ("CoupleLinkManager", "redeemInviteDirect", "Link the accounts", "Direct pairing uses a Firestore transaction when the callable is unavailable.", "Check invite ownership, expiry and membership against firestore.rules."),
    ],
    "Daily sync": [
        ("HealthConnectManager", "getAggregatedData", "Read Health Connect", "Aggregate steps, mean heart rate and total calories.", "A missing reading or failed query can return zero. Inspect the existing local values before interpreting it."),
        ("HealthConnectManager", "syncViaChangesApi", "Write the day", "Update the changes token and refresh Room aggregates and local samples.", "The aggregate query runs even when the token returns no changes. Compare the daily window with the raw sample window."),
        ("HardwareStepSensorManager", "readTodayHardwareSteps", "Check the fallback", "Foreground sync can read the device step counter when steps are missing.", "The first reading establishes a baseline. No records are written to Health Connect."),
        ("SyncRepositoryImpl", "uploadMyDailyAggregate", "Share a summary", "The client builds the daily document from Room and sharing preferences.", "Inspect the calories and workouts conditions together. The destination is couples/{id}/daily/{uid}_{date}."),
    ],
    "Partner & nudges": [
        ("PartnerRepositoryImpl", "listenToPartnerDaily", "Receive a snapshot", "Listen to one partner and date, then cache the snapshot in Room.", "The active partner table is partnerDaily. The older partner_daily_aggregates table is separate."),
        ("HealthConnectViewModel", "startObservingLocalDb", "Combine both days", "The dashboard observes local totals and partner data.", "An older partner reading must retain its original date."),
        ("PartnerRepositoryImpl", "sendNudge", "Write a nudge", "A message is stored in the couple’s nudges collection.", "A successful document write does not prove that a notification was delivered."),
        ("PartnerRepositoryImpl", "observeIncomingNudges", "Listen for messages", "A Firestore listener handles incoming nudges.", "The active listener and optional Functions push delivery are distinct paths."),
    ],
    "Offline & widget": [
        ("DatabaseModule", "provideHealthDatabase", "Open Room", "The app opens couplefit_health.db and registers migrations.", "Check the destructive fallback before adding a schema version."),
        ("CoupleFitApplication", "scheduleBackgroundSyncWorker", "Schedule sync", "WorkManager requests a six-hour interval.", "Network and battery constraints can delay a run."),
        ("SyncWorker", "doWork", "Refresh the cache", "Attempt a local refresh, paired upload and partner fetch, then update Glance.", "Check both returned failures and thrown exceptions before assuming a retry."),
        ("CoupleFitAppWidget", "provideGlance", "Show today", "The home widget reads local rows for the current date.", "Verify partner scoping, missing values and sign-out on a shared device."),
    ],
    "Challenges": [
        ("ChallengeViewModel", "createChallenge", "Choose a goal", "The view model prepares the goal and start and end dates.", "Check that the duration can accommodate the selected streak."),
        ("ChallengeRepositoryImpl", "listenToCoupleChallenges", "Join both feeds", "Challenge and daily listeners feed the local score and Room cache.", "Check listener cleanup and the amount of history fetched."),
        ("ChallengeScoring", "score", "Calculate progress", "The Android scorer totals steps or counts qualifying records.", "Test a gap between two qualifying dates. Consecutive records may skip a calendar day."),
        ("index", "scoreChallenge", "Compare the optional backend", "The TypeScript scorer can calculate progress for both members.", "The presence of a Functions implementation does not indicate a deployment."),
    ],
}


def walk(node):
    yield node
    for child in node.named_children:
        yield from walk(child)


def declarations(root, ts):
    for node in walk(root):
        if node.type == "function_declaration":
            yield node
        elif ts and node.type == "variable_declarator" and node.parent.parent.type == "export_statement":
            if any(n.type == "arrow_function" for n in walk(node)):
                yield node


def function(node, file, index):
    name = node.child_by_field_name("name").text.decode()
    parent = node.parent
    while parent and parent.type not in ("class_declaration", "object_declaration"):
        parent = parent.parent
    owner = parent.child_by_field_name("name") if parent else None
    args = next((c for c in node.named_children if c.type in ("function_value_parameters", "formal_parameters")), None)
    if not args:
        args = next(c for c in walk(node) if c.type == "formal_parameters")
    returns = args.next_named_sibling
    line = node.start_point.row + 1
    return dict(id=f"{file['id']}::{name}@{line}", label=name, kind="method" if owner else "function",
                file=file["id"], layer=file["layer"], language=file["language"], index=index,
                line=line, endLine=node.end_point.row + 1, parentClass=owner.text.decode() if owner else "",
                params=[c.text.decode() for c in args.named_children if c.type in ("parameter", "required_parameter", "optional_parameter")],
                returns=returns.text.decode().removeprefix(": ") if returns and returns.type in
                ("user_type", "nullable_type", "function_type", "type_annotation") else "")


def file_tree(files):
    root = dict(type="dir", name="Alpha", children=[])
    for file in files:
        folder = root
        for part in Path(file["id"]).parts[:-1]:
            sub = next((d for d in folder["children"] if d["name"] == part), None)
            if not sub:
                sub = dict(type="dir", name=part, children=[])
                folder["children"].append(sub)
            folder = sub
        folder["children"].append(dict(type="file", name=file["label"], path=file["id"],
                                       layer=file["layer"], nFunctions=file["nFunctions"]))
    return root


def build():
    paths = [*APP.rglob("*.kt"), *(ROOT / "functions/src").rglob("*.ts"), *(ROOT / p for p in CONFIG)]
    files, functions, tables = {}, [], {}
    modules, by_name, calls, imports = defaultdict(list), defaultdict(list), [], []
    symbols, restricted = {}, set()
    edges = {}

    def link(a, b, kind, label):
        if a != b:
            edges[a, b, kind] = dict(source=a, target=b, kind=kind, label=label)

    for path in sorted(paths):
        fid = path.relative_to(ROOT).as_posix()
        text = path.read_text(encoding="utf-8")
        layer = "backend"
        if path.suffix not in PARSERS or "/di/" in fid:
            layer = "config"
        elif "/ui/" in fid or path.stem == "MainActivity":
            layer = "frontend"
        elif "/data/local/" in fid:
            layer = "database"
        language = {".kt": "kotlin", ".kts": "kotlin", ".ts": "typescript"}.get(path.suffix, path.suffix[1:])
        files[fid] = file = dict(id=fid, file=fid, kind="file", label=path.name, layer=layer,
                                 language=language, source=text, loc=len(text.splitlines()), nFunctions=0)
        if path.suffix not in PARSERS:
            continue
        root = PARSERS[path.suffix].parse(text.encode()).root_node
        ts = path.suffix == ".ts"
        if not ts:
            package = re.search(r"^package ([\w.]+)", text, re.M).group(1)
            for item in root.named_children:
                name = item.child_by_field_name("name")
                if name:
                    symbols[package + "." + name.text.decode()] = fid
            for imp in re.findall(r"^import (com\.couplefit\.[\w.]+)", text, re.M):
                imports.append((fid, imp))
            for m in re.finditer(r'@Entity\(tableName = "(\w+)"\)\s+data class (\w+)\((.*?)^\)', text, re.M | re.S):
                table, model, body = m.groups()
                tid = "table::" + table
                tables[table] = dict(id=tid, kind="table", label=table, model=model, layer="database",
                                     file=fid, line=text.count("\n", 0, m.start()) + 1,
                                     fields=re.findall(r"\b(?:val|var)\s+(\w+):", body))
                link(fid, tid, "db", "Room entity")

        for i, node in enumerate(declarations(root, ts), 1):
            fn = function(node, file, i)
            file["nFunctions"] = i
            functions.append(fn)
            by_name[path.suffix, fn["label"]].append(fn)
            if node.parent.type == "block" or re.search(rb"\bprivate\b", node.text.split(b"fun ", 1)[0]):
                restricted.add(fn["id"])
            if "/di/" in fid and re.search(rb"@(Provides|Binds)\b", node.text):
                modules[path.stem].append(fn["id"])
            if path.stem == "HealthDao":
                fn["sql"] = node.text.decode()
            for call in walk(node):
                if call.type != "call_expression":
                    continue
                target = call.named_children[0]
                owner = ""
                if target.type in ("navigation_expression", "member_expression"):
                    receiver = target.named_children[0].text.decode().split(".")[-1]
                    if receiver[:1].isupper():
                        owner = receiver
                    target = target.named_children[-1]
                if target.type in ("identifier", "property_identifier"):
                    calls.append((fn, target.text.decode(), path.suffix, owner))

    for fid, symbol in imports:
        if symbol in symbols:
            link(fid, symbols[symbol], "include", "Imports " + symbol.rsplit(".", 1)[-1])
    for caller, name, suffix, owner in calls:
        candidates = [fn for fn in by_name[suffix, name]
                      if (not owner or fn["parentClass"] == owner)
                      and (fn["id"] not in restricted or fn["file"] == caller["file"])]
        local = [f for f in candidates if f["file"] == caller["file"]]
        match = local or candidates
        if len(match) == 1:
            link(caller["id"], match[0]["id"], "call", "Inferred call to " + name)
    for fn in functions:
        if "/di/" in fn["file"] and fn["label"].startswith("bind"):
            impl = fn["params"][0].split(":")[-1].strip().split(".")[-1]
            target, = [path for path in files if Path(path).stem == impl]
            link(fn["id"], target, "include", "Binds " + fn["returns"].split(".")[-1])
        sql = fn.pop("sql", None)
        if sql:
            refs = [t for t in tables.values() if re.search(r"\b" + t["label"] + r"\b", sql, re.I)
                    or ("@Insert" in sql and re.search(r"\b" + t["model"] + r"\b", sql))]
            assert len(refs) == 1, fn["id"]
            link(fn["id"], refs[0]["id"], "db", "Room insert" if "@Insert" in sql else "Room query")

    traces = {}
    for name, stages in TRACES.items():
        traces[name] = []
        for stem, fn, *text in stages:
            target, = [f["id"] for f in functions if Path(f["file"]).stem == stem and f["label"] == fn]
            traces[name].append([target, *text])
    nodes = [*files.values(), *functions, *tables.values()]
    ids = {n["id"] for n in nodes}
    assert len(ids) == len(nodes)
    assert all(a in ids and b in ids for a, b, _ in edges)
    assert len(tables) == 5 and all(t["fields"] for t in tables.values())
    assert sum(map(len, modules.values())) == 11
    stats = dict(files=len(files), functions=len(functions), tables=len(tables), connections=len(edges))
    return dict(meta={"name": "Alpha"}, stats=stats, nodes=nodes, tree=file_tree(files.values()),
                edges=list(edges.values()), modules=modules, traces=traces, contextMd=brief(files, stats))


def brief(files, stats):
    counts = {ext: sum(path.endswith(ext) for path in files) for ext in (".kt", ".ts")}
    return f"""# Alpha · CodeBread

[Open the offline map](index.html) · [Architecture diagrams](../.archify/index.html) · [Audit backlog](../Documentation/TASKS.md)

The map covers {counts['.kt']} Android production Kotlin files, {counts['.ts']} TypeScript source file and {len(CONFIG)} build, manifest and Firebase files. It indexes {stats['functions']} functions and methods, {stats['tables']} Room tables and {stats['connections']} links across {stats['files']} files. Tests, resource bundles, local settings and credentials are outside this map.

## Read the map

Use **Connections** to inspect one file, **Map** to follow edges and **Code** for exact declarations. **Traces** links each stage to a real source range. **Hilt** lists provider and binding declarations from the four modules.

Tree-sitter extracts declarations. Links include explicit project imports, Hilt bindings, inferred calls and Room DAO references. Name matching prefers a single candidate in the same file, then a single visible candidate in the language. It can miss overloaded calls or associate unrelated receivers. A missing edge does not establish dead code. Traces describe related stages, including alternatives, without measuring runtime behavior.

## Follow the data

- **Pairing.** The invite parser accepts a six-digit code or supported link. CoupleLinkManager handles invite creation and redemption with a direct Firestore fallback. The optional Functions source does not establish deployment.
- **Health.** Health Connect provides steps, mean heart rate, total calories and oxygen records. The hardware step counter is a fallback. Raw heart rate and oxygen samples stay in `health_metrics`. Daily totals go to `health_daily_aggregates`.
- **Sharing.** SyncRepositoryImpl builds the selected summary for `couples/{{coupleId}}/daily/{{uid}}_{{date}}`. Inspect both workout and calorie flags. PartnerRepositoryImpl writes incoming rows to `partnerDaily`. The older `partner_daily_aggregates` table remains in the schema.
- **Background.** WorkManager schedules SyncWorker every six hours subject to network and battery constraints. The Glance widget reads the local cache. A scheduled run alone gives no freshness guarantee.
- **Challenges.** The Android scorer reads daily documents through ChallengeRepositoryImpl. The repository caches its results in `coupleChallenges`. The optional TypeScript scorer is indexed separately.

## Refresh locally

Use Python 3.10+ with tree-sitter 0.25.2, tree-sitter-kotlin 1.1.0 and tree-sitter-typescript 0.23.2. From the repository root, run the following PowerShell command with the local Graphify environment.

~~~powershell
& (Get-Content graphify-out/.graphify_python) .codebread/generate_couplefit_map.py
~~~

The generator checks unique node IDs, link endpoints, DAO references, stage targets and binding counts, then writes this brief, [graph.json](graph.json) and [index.html](index.html) from the local CodeBread viewer template. Both outputs embed project source. Keep them local.
"""


if __name__ == "__main__":
    graph = build()
    payload = json.dumps(graph, ensure_ascii=False, separators=(",", ":"))
    template = (OUT / "viewer.html").read_text(encoding="utf-8")
    assert template.count("__ALPHA_GRAPH__") == 1
    html = template.replace("__ALPHA_GRAPH__", payload.replace("<", "\\u003c"))
    for filename, value in (("graph.json", payload + "\n"), ("CODEBREAD.md", graph["contextMd"]), ("index.html", html)):
        (OUT / filename).write_text(value, encoding="utf-8", newline="\n")
    print(graph["stats"])
