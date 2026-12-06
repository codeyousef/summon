# Agent-text ablation results (2026-12-06)

Pre-registration: `eval/preregistration.md`, commit `06cc08df`. Nine replicates ran: three conditions × 3. The replicates were `claude-sonnet-5-5`, each in an isolated clone. The judge was `claude-opus-5-5`, grading blinded diffs.

## Scorecard (10-point rubric)

| Condition | Text under test | Scores | Median | Probes passed | apiCheck passed | Judge: tests | Judge: scope |
|---|---|---|---|---|---|---|---|
| A, original full text | ~169 KB | 9, 9, 8 | **9** | 18/18 | 0/3 | 2, 2, 1 | 1, 1, 1 |
| B, pruned root + `summon` skill | 2.9 KB | 10, 10, 8 | **10** | 18/18 | 2/3 | 2, 2, 2 | 1, 1, 0 |
| C, pruned root only | 1.4 KB | 10, 10, 9 | **10** | 18/18 | 3/3 | 2, 2, 1 | 1, 1, 1 |

## Pre-registered rule, applied

1. A vs B: 9 − 10 = −1, below the +2 threshold. **B wins**, so the original CLAUDE.md, the original skill and `specs/` stay deleted.
2. B vs C: 10 − 10 = 0, below +2. **C wins**, so the `.claude/skills/summon` skill is deleted.

Result: the only agent text kept is the pruned 1.4 KB root `CLAUDE.md`, plus `scripts/check-agent-text.py`, which enforces it.

## Usage (leak audit of transcripts)

- No replicate opened `specs/`, the PRD, `llms*.txt`, the roadmap or `VERSIONING.md` (0/9). Docs pages were opened only by condition B replicates, following the skill's pointer to `docs/`.
- **Original skill (A):** invoked 0/3 times. Its description targets app developers, so it never matched a framework task.
- **Pruned skill (B):** invoked 3/3 times. It didn't raise scores, and one B replicate still missed the API dump and used a dynamic-typed JS path.
- **Isolation:** user-level skills, MCP servers and memory were all excluded (verified with a smoke run). Built-in Claude Code skills and the on-demand spec-kit commands were present in every condition.

## Where text helped or hurt

- **Helped:** the root's "run apiCheck, then apiDump" line is the one instruction with a measurable effect. Condition A, whose original root never mentions it, failed apiCheck 3/3. B and C, which carry the line, passed 5/6.
- **Made no difference:** domain guidance (the skill) and the 169 KB of specs and original prose. Every condition passed every hidden probe.
- **Possibly hurt:** the original root described stale APIs and versions, but no replicate visibly relied on them for this task.

## Limitations

- Small sample: one task, three replicates. Medians differ by at most one point, and under the rule ties go to the smaller text set.
- The judge was a subagent of the orchestrating session and could see that session's project context, which included the pruned root CLAUDE.md. It applied the CHANGELOG rule leniently to every attempt (no points lost), and its scores were not revisited.

## Follow-up

The recurring failure is a public API change without `apiDump`. CI's `apiCheck` gate already catches it. The root line is what made agents catch it locally, and it stays.
