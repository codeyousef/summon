#!/usr/bin/env python3
"""Checks docs/roadmap/v0.9.0-verification.md against the latest test results.

Every `Class.method` reference must be a passing test case in the latest JVM, JS, or WASM
results of summon-core, summon-adaptive, or summon-network-ktor. Every `e2e: <title>` reference
must have passed at least once and failed nowhere across the latest pinned-container run and
the latest local JVM-backend run (skips for unsupported browsers or backends are allowed).
"""

import glob
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
MATRIX = ROOT / "docs/roadmap/v0.9.0-verification.md"
MODULES = ["summon-core", "summon-adaptive", "summon-network-ktor", "summon-passkeys", "summon-aether"]
# Pinned-container run (stub backend, all browsers) and local run against the JVM backend
# (SUMMON_ADAPTIVE_BACKEND=jvm; required for passkeys). See e2e-tests/README.md.
E2E_RESULTS = [
    ROOT / ".gradle/private-suite/browser-artifacts/adaptive-demo/results.json",
    ROOT / ".gradle/private-suite/browser-artifacts/adaptive-demo-jvm/results.json",
]


def unit_results():
    """Maps 'Class.method' to (passed_runs, failed_runs, platforms)."""
    results = {}
    for module in MODULES:
        for path in glob.glob(str(ROOT / module / "build/test-results/*/TEST-*.xml")):
            platform = pathlib.Path(path).parent.name
            for case in ET.parse(path).iter("testcase"):
                cls = case.get("classname", "").rsplit(".", 1)[-1]
                name = re.sub(r"[\[(].*$", "", case.get("name", ""))
                key = f"{cls}.{name}"
                failed = case.find("failure") is not None or case.find("error") is not None
                skipped = case.find("skipped") is not None
                entry = results.setdefault(key, {"passed": set(), "failed": set(), "skipped": set()})
                (entry["failed"] if failed else entry["skipped"] if skipped else entry["passed"]).add(platform)
    return results


def e2e_results():
    """Maps test title to (project, status) pairs across every available results file."""
    files = [path for path in E2E_RESULTS if path.exists()]
    if not files:
        return None
    statuses = {}

    def walk(suite):
        for spec in suite.get("specs", []):
            for test in spec.get("tests", []):
                for result in test.get("results", []):
                    statuses.setdefault(spec["title"], []).append((test.get("projectName"), result.get("status")))
        for child in suite.get("suites", []):
            walk(child)

    for path in files:
        for suite in json.loads(path.read_text()).get("suites", []):
            walk(suite)
    return statuses


def e2e_passed(runs):
    """At least one passing run and no failing one; skips (unsupported browser/backend) are allowed."""
    return any(status == "passed" for _, status in runs) and all(status in ("passed", "skipped") for _, status in runs)


def evidence_cells(text):
    """The Evidence column (last cell) of every matrix table row, skipping headers and separators."""
    cells = []
    for line in text.splitlines():
        if not line.startswith("|") or set(line) <= set("|-: "):
            continue
        last = [cell.strip() for cell in line.strip().strip("|").split("|")][-1]
        if last != "Evidence":
            cells.append(last)
    return cells


def main():
    evidence = "\n".join(evidence_cells(MATRIX.read_text()))
    unit_refs = sorted(set(re.findall(r"`([A-Z][A-Za-z0-9]+\.[a-z][A-Za-z0-9]+)`", evidence)))
    e2e_refs = sorted(set(re.findall(r"`e2e: ([^`]+)`", evidence)))
    units = unit_results()
    e2e = e2e_results()
    problems = []

    for ref in unit_refs:
        entry = units.get(ref)
        if entry is None or not entry["passed"]:
            problems.append(f"unit  {ref}: no passing result")
        elif entry["failed"]:
            problems.append(f"unit  {ref}: failed on {sorted(entry['failed'])}")
    if e2e is None:
        problems.append(f"e2e   results missing: {[str(p) for p in E2E_RESULTS]}")
    else:
        for ref in e2e_refs:
            runs = e2e.get(ref)
            if not runs:
                problems.append(f"e2e   {ref}: not found in results")
            elif not e2e_passed(runs):
                problems.append(f"e2e   {ref}: {runs}")

    for ref in unit_refs:
        if ref in units and units[ref]["passed"]:
            print(f"ok    {ref}  [{', '.join(sorted(units[ref]['passed']))}]")
    if e2e:
        for ref in e2e_refs:
            if ref in e2e and e2e_passed(e2e[ref]):
                passed = sorted({project for project, status in e2e[ref] if status == "passed"})
                print(f"ok    e2e: {ref}  [{', '.join(passed)}]")
    for problem in problems:
        print(f"FAIL  {problem}")
    print(f"\n{len(unit_refs)} unit and {len(e2e_refs)} e2e references; {len(problems)} problems")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
