# App-developer `summon` skill ablation: results (2026-12-06)

Pre-registration: `eval/app-skill/preregistration.md`, commit `39fd61a1`. Nine `claude-sonnet-5-5` replicates (3 per condition) built the Tasks app in a fresh project against the published `codes.yousef:summon:0.9.1.0`. Scoring was fully automated by hidden browser probes.

| Condition | Skill text | Scores | Median | Row-state approach | Minutes (median) | Cost (median) |
|---|---|---|---|---|---|---|
| N, no skill | 0 B | 10, 10, 10 | **10** | `key(task.id)` 3/3 | 2.3 | $0.33 |
| O, old skill (0.6.3-era) | 4.2 KB | 10, 10, 10 | **10** | expanded-ids set 3/3 | 2.6 | $0.40 |
| S, rewritten skill | 6.5 KB | 10, 10, 10 | **10** | `key(task.id)` 3/3 | 3.1 | $0.32 |

## Rule, applied

median(S) − median(N) = 0, below the +2 threshold, and ties go to no skill. The user-level skill `~/.claude/skills/summon` was removed. It's backed up at `~/.local/share/agent-text-audit-backups/user-summon-skill-2026-12-06.tar.gz`, and the rewrite is kept beside it.

## Observations

- **No skill needed.** Without one, agents learned the API from the jar in the Gradle cache (`javap`) or the published sources jar. They finished in 2–4 minutes and every probe passed.
- **The stale skill did no visible harm on this task.** All three O replicates stored row expansion in a set of task ids instead of positional state. That's correct, and it sidesteps the `key()` trap rather than handling it.
- **Leak audit:** no replicate read the Summon repo, the eval folder, the reference solution or the probes. The skill was invoked 3/3 times when present.
- **Harness note:** one replicate committed its own work, so its diff was recaptured against the start commit. Probes run on the working tree, so its score is unaffected.

## Limitations

- **Ceiling effect.** Every replicate scored 10/10, so this task can't show a benefit from any skill. A harder task (for example, server rendering with hydration, or the form controller with async validation) might separate the conditions.
- One task, three replicates per condition.
