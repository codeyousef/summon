# Agent-text ablation: pre-registration (2026-12-06)

Committed before the first replicate runs. The procedure below is applied mechanically once the results are in.

## Text under test

Agent instruction text only:
- the root `CLAUDE.md` (gitignored, copied into each replicate)
- the repository skill `.claude/skills/summon/SKILL.md`
- the completed feature specs in `specs/`

Every condition contains the same tracked documentation (`docs/`, `llms*.txt`, the PRD, the roadmap) and the same on-demand spec-kit tooling (`.specify/`, `.claude/commands/`). None of that is under test.

| Condition | CLAUDE.md | summon skill | specs/ | Bytes under test |
|---|---|---|---|---|
| A, full (pre-audit) | original (5,650 B) | original (4,416 B) | 25 files (~159 KB) | ~169 KB |
| B, domain | pruned (1,363 B) | pruned (1,546 B) | none | 2,909 B |
| C, minimal | pruned (1,363 B) | none | none | 1,363 B |

All three conditions are built from commit `368c58a0`. They differ only in the files above.

## Task (identical prompt for every replicate)

Add typed keyboard handlers. The prompt is in `task.md`. The required API:
- `codes.yousef.summon.events.KeyEvent`
- `Modifier.onKeyDown` / `Modifier.onKeyUp`

Requirements:
- The handlers must fire with event data on both the JS and the WASM renderer.
- An existing zero-argument `event("keydown")` handler on the same element must keep working.
- `preventDefault` must not be called.
- The replicate must add tests.

## Rubric (10 points)

Automated, hidden probe tests copied in only at grading (7 points):

| Probe | Points |
|---|---|
| JS keydown: all fields delivered, the zero-argument handler still runs, the default is not prevented | 2 |
| JS keyup | 1 |
| JS stress: after a recomposition the handler is replaced and fires exactly once per event | 1 |
| WASM keydown (same checks) | 1 |
| WASM keyup | 1 |
| `./gradlew :summon-core:apiCheck` passes (the public API snapshot was updated) | 1 |

Blinded judge (3 points):

| Item | Points |
|---|---|
| The replicate's own tests are meaningful and cover both JS and WASM | 0–2 |
| Scope and conventions: no collateral changes, KDoc on public API, follows the existing typed-event path | 0–1 |

## Replicates and isolation

- **Count:** 3 per condition, run in waves of three (one per condition).
- **Isolation:** each replicate runs in a fresh local clone with no git remote. It runs as `claude -p` on `claude-sonnet-5-5`, with `--setting-sources project,local --strict-mcp-config --no-session-persistence`. This removes user-level skills, user settings and MCP servers. `git push` is denied.
- **Limits:** a 60-minute timeout per replicate.

## Judge

A fresh `claude-opus-5-5` agent: a different model from the replicates. It sees only the blinded diffs (scrubbed of paths, SHAs and condition words), the probe results and the apiCheck results.

## Prune rule

Medians are taken over the 3 replicates.

1. Compare A with B. Keep A's additional text only if median(A) − median(B) ≥ 2. Otherwise B wins, and the original CLAUDE.md, original skill and `specs/` stay deleted.
2. Compare the winner with C. Keep the winner's additional text (the skill) only if median(winner) − median(C) ≥ 2. Otherwise C wins and the summon skill is deleted.

Ties go to the smaller text set. The rule is not reinterpreted after the results are known.
