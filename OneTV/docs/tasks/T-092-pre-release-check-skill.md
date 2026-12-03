# T-092 Pre-release check (skill and script)

Status: done as a tool (30 Nov 2026). Read only; no app code changed. Not yet run on a real release.
Branch: `claude/blissful-brahmagupta-3cu3g3`.

## Goal

One check the maintainer runs before every release: `/pre-release-check`. It covers what the maintainer asked for on 30 Nov 2026: translations of new texts in all languages, the signing key, documentation, the menu paths in the What's new notes, and some further checks.

## Affected files

| File | Reason |
|---|---|
| `.claude/scripts/pre-release-check.py` (new) | The check itself. Reads git and the working tree, writes a report, exit code 1 on ERROR. Mirrors the translation rules of `I18nCore.kt` and the registration in `Lang.kt` |
| `.claude/skills/pre-release-check/SKILL.md` (new) | The skill: how to run it, how to read the output, what Claude does with it, known limits, manual steps |
| `docs/RELEASE.md` | New section pointing to the check. New line "Maintainer release key digest", not recorded yet (the check fails until it is) |
| `docs/tasks/WORK_STATE.md`, `CHANGELOG.md` | Handoff and internal line |

## What the check does and what it found on the first run

On the branch `claude/blissful-brahmagupta-3cu3g3` against `origin/main` (1.5.3, versionCode 19):

- ERROR: versionCode and versionName not raised yet (expected before a release).
- ERROR: the published signing digest in `docs/RELEASE.md` and `release.yml` is the **Android debug key** (`e447a64b…`, known since 27 Nov). The project's own key digest is not recorded anywhere in the repository.
- ERROR: no maintainer key digest recorded in `docs/RELEASE.md`.
- WARN: `docs/FEATURES.md` version (fixed earlier in T-091, now matches on `dev`).
- WARN: menu path label "Log" (`Settings > Diagnostics > Log`) is not an English dictionary label. Needs a look on the TV.

Tested the translation check against two states of `origin/dev`:

- Commit that added the T-082 texts (`e6d5155`), before any translation: 9 of 9 new texts reported as English copies in 12 languages. Correct.
- Current `origin/dev` against `origin/main`: no new rows (the T-082 to T-084 texts are already translated in 1.5.3). Correct.
- Current `origin/dev` against the state before the T-082 texts: 1 WARN ("Zeitraum" is English in Serbian, to be checked by a native speaker). Correct.

## Further checks (added the same day, section 7 of the script)

Secret patterns in added lines (ERROR), TODO/FIXME and debug logs, changes to dependencies, Gradle settings, CI workflows, manifest and backup keys (approval needed per CLAUDE.md sections 5, 6, 12), SDK version changes, R8 switched off, age of the quality baseline, Google Drive fields vs `docs/GOOGLE_DRIVE.md`.

CLAUDE.md section 16 now says: run `/pre-release-check` before every release.

## Findings that need the maintainer

1. **Signing (high).** The published APK of 1.5.1 is signed with the Android debug key (see `docs/RELEASE.md`). An APK signed with the project key cannot update it. The guard in `release.yml` compares with the debug digest, so the guard does not protect users from a key change. The maintainer must record the project key digest once, and decide how installed apps move to it if they differ.
2. **Menu labels.** Only "Log" was flagged. The labels of the other paths in the current 1.5.3 notes are in the English dictionary.

## Acceptance criteria

- The script runs on the release branch and gives a result for each section. Done (tested on `dev` and on the release branch).
- Translation check fails on untranslated texts. Done (tested on `e6d5155`).
- Signing check fails while no maintainer key digest is recorded. Done.
- No change to the app, the signing, the release workflow or the CHANGELOG rules. Done.

## Not done (open)

- The signing check cannot prove that a digest belongs to the project key; the maintainer records it from the keystore.
- Unit tests and Android Lint are not part of the script (release job runs the tests).
- The translation check looks at presence and copies only. Quality needs a native speaker.
- Texts built in code without a dictionary row are not found (use `/english-check` and manual search).
- Not tested on a real release build (no Android SDK here, no APK).

## Checks run

- `python3 -m py_compile` on the script: no syntax errors.
- Script run on the release branch and on `origin/dev` (see above).
- `behaviour-check.sh`: 54 markers, 0 missing.
- `english-check.sh`: no German word in added lines.

## Test steps for the maintainer

1. Open a terminal in the repository root on the `dev` branch after `git fetch origin`.
2. Run `python3 .claude/scripts/pre-release-check.py`. Expect exit code 1 until the release is prepared.
3. Read every ERROR. Expect: version not raised, maintainer key digest missing, debug key digest. Decide the signing question with the maintainer before the release.
4. Record the maintainer key digest in `docs/RELEASE.md` (line "Maintainer release key digest"), run the script again: the "no maintainer digest" error must be gone.
5. Read the WARN lines in section 5 on the TV and fix any label that does not match the screen.
