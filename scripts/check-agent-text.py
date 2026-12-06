#!/usr/bin/env python3
"""Fail when agent instruction files (CLAUDE.md, AGENTS.md, .claude/skills) drift from the code.

Checks:
  1. Every `./gradlew <task>` names a task registered in a build script or provided by a plugin.
  2. Every backticked repository path (`dir/file`) exists.
  3. Version literals match version.properties.
  4. No fenced Kotlin snippets: examples rot; put them in compiled code (tests/samples) instead.

Usage: scripts/check-agent-text.py [repo]   (exit 1 on any finding)
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
INSTRUCTION_GLOBS = ["CLAUDE.md", "AGENTS.md", ".claude/skills/**/*.md"]

# Tasks contributed by Gradle and the applied plugins (Kotlin Multiplatform, Dokka, BCV, Kover, Shadow, Node).
PLUGIN_TASKS = {
    "build", "clean", "check", "test", "assemble", "tasks", "dependencies", "allTests", "jvmTest", "jsTest",
    "jsNodeTest", "jsBrowserTest", "wasmJsTest", "wasmJsNodeTest", "wasmJsBrowserTest", "compileKotlinJvm",
    "compileKotlinJs", "compileKotlinWasmJs", "jsBrowserDevelopmentRun", "wasmJsBrowserDevelopmentRun",
    "jsBrowserProductionWebpack", "wasmJsBrowserProductionWebpack", "jsBrowserDevelopmentWebpack",
    "wasmJsBrowserDevelopmentWebpack", "publishToMavenLocal", "apiCheck", "apiDump", "dokkaGenerate",
    "koverVerify", "koverHtmlReport", "shadowJar", "installJvmDist", "jmh",
}


def instruction_files():
    seen = set()
    for pattern in INSTRUCTION_GLOBS:
        for path in ROOT.glob(pattern):
            if path.is_file() and "node_modules" not in path.parts and path not in seen:
                seen.add(path)
                yield path


def registered_tasks():
    names = set(PLUGIN_TASKS)
    for script in ROOT.glob("**/*.gradle.kts"):
        if any(part in {"build", "node_modules", ".gradle"} for part in script.parts):
            continue
        text = script.read_text(errors="replace")
        names.update(re.findall(r'(?:register|create|named|task)(?:<[^>]*>)?\(\s*"([\w-]+)"', text))
        names.update(re.findall(r'val\s+(\w+)\s+by\s+tasks\.(?:registering|creating)', text))
    return names


def current_version():
    for line in (ROOT / "version.properties").read_text().splitlines():
        if line.startswith("VERSION="):
            return line.split("=", 1)[1].strip()
    return None


def check(path, tasks, version):
    findings = []
    text = path.read_text(errors="replace")
    rel = path.relative_to(ROOT)
    in_fence = False
    for number, line in enumerate(text.splitlines(), 1):
        fence = re.match(r"\s*```(\w*)", line)
        if fence:
            if not in_fence and fence.group(1).lower() in {"kotlin", "kt", "kts"}:
                findings.append(f"{rel}:{number}: fenced Kotlin snippet; reference compiled code instead")
            in_fence = not in_fence
        for task in re.findall(r"\./gradlew\s+(?:-[\w-]+\s+)*([:\w-]+)", line):
            name = task.rsplit(":", 1)[-1]
            if name and name not in tasks:
                findings.append(f"{rel}:{number}: unknown Gradle task `{task}`")
        if not in_fence:
            for candidate in re.findall(r"`([\w.-]+/[\w./*-]+)`", line):
                if "*" in candidate or candidate.startswith(("http", "codes.", "io.", "build/")) or "/build/" in candidate:
                    continue
                if not (ROOT / candidate).exists():
                    findings.append(f"{rel}:{number}: path `{candidate}` does not exist")
        if version:
            for literal in re.findall(r"(?<![\w.])0\.\d+\.\d+(?:\.\d+)?(?![\w.])", line):
                if literal != version and re.search(r"version|VERSION|release", line, re.I):
                    findings.append(f"{rel}:{number}: version {literal} != version.properties {version}")
    return findings


def main():
    tasks = registered_tasks()
    version = current_version()
    findings = [finding for path in instruction_files() for finding in check(path, tasks, version)]
    for finding in findings:
        print(finding)
    print(f"check-agent-text: {len(findings)} finding(s)")
    return 1 if findings else 0


if __name__ == "__main__":
    sys.exit(main())
