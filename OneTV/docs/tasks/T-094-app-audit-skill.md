# T-094 App audit skill

Status: done as a tool (30 Nov 2026). No app code changed.
Branch: `claude/inspiring-galileo-ae2ti8` (added to the T-093 pull request at the maintainer's request).

## Goal
A skill `/app-audit` that guides a full audit of the app in stages (inventory, start and loading, player and Live TV, sources and EPG, screens, settings and data safety, network and security, downloads and extras, UI/UX, wording, tests and tech debt, summary). Text given by the maintainer.

## Affected files
| File | Reason |
|---|---|
| `.claude/skills/app-audit/SKILL.md` (new) | The skill, text as given by the maintainer |
| `docs/tasks/WORK_STATE.md`, `CHANGELOG.md` | Handoff and internal line |

## Notes
- The skill creates `docs/audit/AUDIT-STATE.md` on its first run; it does not exist yet.
- Stage 2 (Player and Live TV), stage 3 (EPG) and stage 1 (start) cover files changed in T-093. Run them after T-093 is merged into `dev`, so the audit reads the current code.

## Tests
None needed (no app code). Behaviour check not affected.
