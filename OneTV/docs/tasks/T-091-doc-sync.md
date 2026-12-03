# T-091 Documentation sync with the code

Status: done (30 Nov 2026). Documentation only, no app code changed.
Branch: `claude/blissful-brahmagupta-3cu3g3` (based on `main` 1.5.3).

## Goal

Bring the docs that drifted from the code back in line (CLAUDE.md section 13). Item 6 of the follow-up list from the 30 Nov review.

## Affected files and reason

| File | Change | Reason |
|---|---|---|
| `docs/FEATURES.md` | Header now says 1.5.3; notes that the rows were last checked on 23 Nov | Header still said 1.4.8 |
| `docs/TECH-DEBT.md` | Large-file line counts measured on 30 Nov, audit value in brackets; singleton and file counts measured | Counts were from the 11 Nov audit (e.g. 162 files, now 332) |
| `docs/tasks/WORK_STATE.md` | Newest log entry, next free task ID T-092 | Next free ID said T-071 (highest was T-090) |
| `docs/tasks/T-091-doc-sync.md` | New (this file) | Every task has a task file (CLAUDE.md section 7) |
| `CHANGELOG.md` | One internal line under Unreleased | Every task is listed (CLAUDE.md section 13) |

## Not changed (needs a decision)

- `CLAUDE.md` section 12 says `build.yml` still uses `@v4` tags. Measured on 30 Nov: `build.yml` uses `@v7` tags (`actions/checkout@v7`, `setup-java@v6`, `setup-gradle@v6`, `upload-artifact@v7`), `release.yml` and `pr-checks.yml` are SHA-pinned. CLAUDE.md is the maintainer's rule file, so it was left alone. Proposed wording for the maintainer: "build.yml uses version tags (`@v7` and others), not commit SHAs; release.yml and pr-checks.yml are SHA-pinned".
- `RELEASE_NOTES_1.1.md` in the repository root is old and has no references in the docs. Deleting it is a removal, so it needs the maintainer's go-ahead.
- `docs/TECH-DEBT.md` row 15 (CI) still says `@v4`. Left as it is: it repeats the CLAUDE.md item and is listed under the same decision.

## Acceptance criteria

- No doc names 1.4.8 as the current version. Done.
- Measured counts are labelled with the date of measurement. Done.
- The next free task ID is stated once and is correct (T-092). Done.
- No German text in the changed files (`english-check`: 0 findings). Done.
- The behaviour check still passes (`behaviour-check.sh`: 54 markers, 0 missing). Done.

## Risks

- None for the app: no code or build file touched.
- The "measured" counts are grep-based (top-level `object` lines). They can include helper objects. Marked in the text.

## Checks run

- `.claude/scripts/behaviour-check.sh`: 54 markers, 0 missing.
- `.claude/scripts/english-check.sh`: no German word in added lines.
- Not run: Gradle, unit tests, device. Not needed for a documentation change.

## Test steps for the maintainer

None on the device. Review only: open `docs/FEATURES.md` (header) and `docs/tasks/WORK_STATE.md` (top lines and "Next free ID") and check they match your view of the project.
