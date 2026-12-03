---
name: pre-release-check
description: Run the full pre-release check of IPVIO Stream before a release is merged or published. Checks versions, that every new text is translated into every UI language, the signing certificate, documentation, the menu paths in the What's new notes, and the behaviour register. Use when the maintainer says "release", "pre-release", "ready to release", prepares a release/* branch, or before merging dev into main.
---

# Pre-release check

This skill runs one read-only script and explains its result. It changes nothing in the project.

The script is `.claude/scripts/pre-release-check.py`. It is the only place where the checks are defined. If a check is missing, add it there, not here.

## What the check covers

| Section | What it checks | Blocks the release? |
|---|---|---|
| 1 Versions | `versionCode` is higher than in the last release, `versionName` is new, CHANGELOG heading exists, feature register names the same version | ERROR blocks |
| 2 Translations | Every text added since the last release has a real translation in all 14 language columns (`I18nCore.CODES`). No English copy, no German copy, every row is registered in `Lang.kt` | ERROR blocks, WARN check by hand |
| 3 Signing | The digest of the published APK, the maintainer key digest recorded in `docs/RELEASE.md`, the certificate of a built APK, no keystore or secrets in git | ERROR blocks |
| 4 Documentation | Release notes file, `check-release-notes.sh`, task IDs of the commits appear in the CHANGELOG, task files exist | ERROR and WARN |
| 5 Behaviour | Register entries whose code changed (their device test steps must be run), `behaviour-check.sh` | ERROR blocks |
| 5 Release notes paths | Every menu path in the What's new notes (e.g. `Settings > Playlists`) uses labels that exist in the English column of the dictionaries | WARN, check on the TV |
| 6 Tests and tools | Tests for changed logic files, protected identifiers, German words in added lines | ERROR and WARN |
| 7 Further checks | Secret patterns in added lines (ERROR), TODO/FIXME and debug logs, changes to dependencies, Gradle settings, CI workflows, manifest and backup keys (approval needed, CLAUDE.md sections 5, 6, 12), SDK version changes, R8 switched off, age of the lint baseline | ERROR and WARN |

## How to run it

1. Be on the branch you release from (normally `dev`, with the release commit: version bump, CHANGELOG, release notes).
2. Fetch the latest `main`, so the comparison is correct: `git fetch origin`.
3. Run the check. Pick one:
   - Ask Claude: "/pre-release-check" (this skill).
   - Or run it yourself in a terminal from the repository root:
     `python3 .claude/scripts/pre-release-check.py`
   - To compare with another release instead of `main`: add `--base v1.5.3`.
   - To check the signature of an APK you built: add `--apk path/to/app-release.apk`.
4. Read the result. The script ends with a summary line: "N errors, M warnings". Exit code 1 means at least one error.

## How to read the output

- **ERROR**: the release must not go out until it is fixed. Each line says what to do.
- **WARN**: read it and decide. A WARN for a short English term (for example "Live TV" in a language where it is the same word) can stay if you confirmed it.
- **INFO**: information only. The paths list in section 5 is the list of menu paths to check on the TV.
- **PASS**: checked and fine.

## What Claude does with the result

1. Show the ERRORs first, in plain words, with the file or key to change.
2. Fix only what is clearly a text or documentation error that is within the request (for example a missing CHANGELOG heading). Do not change code to make a check pass.
3. Never change the signing digests, the maintainer key line or the release.yml expected digest on its own. Those are the maintainer's decisions (CLAUDE.md section 6).
4. Never publish or merge. The maintainer does that.
5. Report the result as it is. If a check was not run, say so. The script does not run Gradle, the JVM tests or Android Lint.

## Known limits (say these to the maintainer)

- The translation check looks at presence and copies, not at quality. A native speaker must read the new rows (CLAUDE.md section 4 and the release blocker in `WORK_STATE`).
- Texts written directly in the code without a dictionary row are not found by this check. Run `/english-check` for German text, and search new strings by hand.
- The signing check can only compare digests. It cannot prove that a key is the right one. The maintainer must record the digest once from the keystore (`docs/RELEASE.md`, "Maintainer release key digest").
- Menu paths are compared with the English dictionary labels. A label that is built in code and not in the dictionaries shows as WARN, even when it is correct. Check it on the TV.
- Unit tests, Android Lint and the device tests are not run here. The release job runs the unit tests before publishing.

## Manual steps that remain after the script

1. Build the release APK on the maintainer machine. Run `apksigner verify --print-certs` on it and compare the digest with the maintainer key digest.
2. Run the device test steps of every register entry the script lists (section 5 Behaviour).
3. Have a native speaker read the new translations for each language (at least the languages with WARN).
4. Read the What's new text on the TV, step by step, and compare the menu paths with the screen.
5. Check that the CHANGELOG section and the release notes say whether user data is kept and whether a manual install is needed.
