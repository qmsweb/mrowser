# T-084 – Download location (internal storage or SD card)

## Goal

- The user chooses where the downloads are stored: the app folder on the internal storage or on an SD card / USB stick.
- Local storage only. No upload to Google Drive (not planned).
- Option A (approved 30 Nov 2026): existing downloads are moved to the new place, then the app restarts.

## Changes

- `DownloadStore.kt`: places (`baseDirs`), chosen place per profile (`baseDir`, key `dl_base`), `folder` on the chosen place,
  `moveTo` (refuses during playback and running downloads, stops the engine, copies, checks sizes, rolls back on failure,
  removes the old files only after success), `release`.
- `DownloadMoveLogic.kt` (new): rules and messages (no Android imports).
- `DownloadUi.kt`: "Download location" choice and "Move and restart" in Settings > Storage.
- `DictT083.kt` (new) and `Lang.kt`: texts.
- Test: `DownloadMoveLogicTest.kt` (5/5 passed, JUnit with the Kotlin 2.0.21 compiler from the Gradle install).

## Not changed

- Folder names and the download database (`StandaloneDatabaseProvider`), the preference file `ipvio_vod` keeps its name.
- Playback path (cache read) except that it uses the restarted engine.

## Acceptance criteria

1. Settings > Storage lists internal storage and each SD card / USB stick with the free space.
2. Choosing another place and confirming copies all downloads of the profile; the app restarts and the downloads play.
3. A move is refused while a video plays or a download runs.
4. If the copy fails, the downloads stay at the old place and the message is shown.
5. Other profiles keep their own place.

## Risks

- Copying large downloads takes time; the UI shows only "Moving …".
- The engine is stopped during the copy; a crash in between would leave the copies in place (the old files are removed only after success).
- Removing the SD card later: the app falls back to the first place; downloads on the card are not visible until it is back.

## Documentation

- `docs/BEHAVIOUR-REGISTER.md` (B-024), `docs/FEATURES.md`, `CHANGELOG.md`.

## Test results

- Unit tests `DownloadMoveLogicTest`: 5/5 passed.
- Syntax check of `DownloadStore.kt`, `DownloadUi.kt`, `DictT083.kt`: no parse errors.
- Behaviour check: 44 markers, 0 missing.
- Device tests: not run (test steps in B-024).

## Status

implemented, not device tested (30 Nov 2026). Needs the maintainer's build and the device steps in B-024.
