# Pre-registration: does the user-level `summon` skill help app developers? (2026-12-06)

Written before any replicate runs.

## Question

The user-level skill `~/.claude/skills/summon/SKILL.md` is aimed at people building apps with Summon. Does a rewritten, code-verified skill improve an agent's result on an app-building task compared with no skill? The old skill (Feb 2026, 0.6.3-era APIs) is included to see whether stale text hurts.

## Task

`base/TASK.md` (verbatim prompt for every replicate): build a small Tasks single-page app in a fresh Kotlin Multiplatform project that depends on the published `codes.yousef:summon:0.9.1.0`. It covers loading async data, a list with row-local UI state, add with validation, toggle, delete, query-string filters and a `/tasks/:id` detail route.

## Conditions (only difference: `.claude/skills/summon/SKILL.md` in the project)

| Condition | Skill file |
|---|---|
| N | none |
| O | old skill, verbatim copy of `~/.claude/skills/summon/SKILL.md` (4,222 B) |
| S | new skill, `new-skill/SKILL.md` |

## Replicates and isolation

- 3 replicates per condition, 9 runs, in three waves of one run per condition (in random order).
- Model `claude-sonnet-5-5`, headless `claude -p`, `--setting-sources project,local`, no MCP servers, no session persistence, 60-minute timeout.
- Each run starts from a copy of `base/` in its own folder under `/var/tmp/tasks-eval/`, away from the reference solution and probes. The condition map is stored outside the run folder.

## Scoring (fully automated, no judge)

`probes/probe.mjs`, never shown to replicates. It drives the built app in Chromium. 10 points:

| Check | Points |
|---|---|
| `./gradlew jsBrowserDevelopmentWebpack` produces the bundle | 1 |
| loads: loading indicator, then the two API tasks | 1 |
| add: appends, clears input, updates count | 1 |
| validation: blank title rejected with message, message hides after a valid add | 1 |
| toggle: done state and remaining count | 1 |
| delete | 1 |
| row-local expanded state follows its row when an earlier row is deleted | 2 |
| filters: links set `?filter=`, list filters, direct load works | 1 |
| detail: in-app navigation without reload, direct load of `/tasks/t2` | 1 |

The grader runs a fresh `./gradlew jsBrowserDevelopmentWebpack` on each result before probing. Validation of the probes:
- the reference solution scores 10/10;
- the same solution without composition keys scores 8/10, failing only the row-state check.

## Prune rule

Medians over the 3 replicates. Keep the new skill only if median(S) ≥ median(N) + 2. Otherwise delete the user-level skill, since no skill does as well. Ties go to no skill. The old skill is replaced either way (it documents APIs that don't exist). O is reported for information only.

## Leak audit

From transcripts, list:
- reads of the Summon repo (`/mnt/Storage/Projects/summon`), the eval folder (`summon-eval`) or the user-level skill path;
- whether the skill was invoked;
- downloads of the sources jar.

A replicate that read the reference solution or probes is discarded and re-run.
