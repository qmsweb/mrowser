# Testing

Source: refactoring audit of 2026-11-11, section 7, the T-002 note and [quality/baseline-2026-11-11.md](quality/baseline-2026-11-11.md). Unit tests are in `app/src/test/java/com/ipvio/stream/`.

## Commands

Run in Android Studio, terminal in the project folder (Windows):

| Command | Purpose |
|---|---|
| `gradlew.bat testDebugUnitTest` | all unit tests |
| `gradlew.bat lintDebug` | Android Lint; report `app/build/reports/lint-results-debug.html` |

CI: `build.yml` runs unit tests and a debug build on push to `main` and `dev` and on pull requests. `release.yml` runs the tests again before it publishes a release from `main`. `pr-checks.yml` warns when app code changes without test changes (CLAUDE.md section 17). Status of the runs: PENDING (check the Actions tab on GitHub; the audit expected it to be red since 1.1 because of the `PhoneImportTest` expectation, which T-001 fixed, and the `org.json` stub, which T-001b fixed).

## Test list

Status on branch `dev`, 15 Nov 2026. "Open" means not built yet. The checks marked automatic run in CI.

Automatic checks:

| # | Check | Status |
|---|---|---|
| T1 | All unit tests pass (`testDebugUnitTest`). 358 `@Test` in 46 files | exists; runs in `build.yml` and `release.yml` |
| T2 | Lint without new errors against a baseline (2026-11-11: 9 errors, 203 warnings) | lint report runs in `release.yml`, not blocking; baseline file open |
| T3 | Signed release build and signature check (`apksigner verify`) | in `release.yml` |
| T4 | `versionName` gives the release tag; an existing tag stops the release | tag check in place; check that `versionCode` increases: open |
| T5 | Dictionary consistency (`DictConsistencyTest`) | exists; extend when languages are added (pt-BR and zh are in open PRs) |
| T6 | Snapshot of SharedPreferences store names and keys against a committed list (protects user data, CLAUDE.md section 5) | open |
| T7 | Every store name written by a `prefs()` helper is listed in `Backup.NAMES` (ADR 0003) | open |
| T8 | Playlist parsers for M3U, Xtream and Stalker, including cut-off downloads | partly (`ProviderLogicTest`, `StalkerLinkTest`); cut-off case open |
| T9 | Phone remote: 4-digit access code and failed-attempt counter | partly (`RemoteLogicTest`); counter test open |
| T10 | Backup JSON round trip (export, then import) | open |
| T11 | Favorite order, playlist mode switch and settings reset logic | exists (`FavOrderLogicTest`, `AddFlowLogicTest`, `SettingsResetLogicTest`) |
| T12 | Same-name series split (year, country, placeholders in different categories), parse report (T-067) | exists (`SeriesSplitTest`) |
| T13 | Guide matching by normalized tvg-id and channel name (T-067) | exists (`EpgMatchLogicTest`) |
| T14 | Partial `get.php` movie/series categories, playlist switch memory rule (T-067, T-068) | exists (`LoadLogicTest`, `SwitchLogicTest`) |
| T15 | Screen caches found again by list identity, id lookup in one pass, start delays, home screen kept under a page, movie source index equal to the full pass, fade-in and scroll times, automatic buffer stepping down (T-069) | exists (`ScreenCacheLogicTest`, `StartupLogicTest`, `HomeKeepLogicTest`, `MovieSourcesLogicTest`, `MotionTimingTest`, `BufferRelaxTest`) |
| T17 | Texts added after 1.5.2 are translated in all 13 other languages, no row repeats the English text (1.5.3) | exists (`DictRel153Test`); the check script for new German texts without a row is described in `docs/tasks/T-090-trakt-sign-in-robustness.md` |
| T18 | Stored TV guide (file format, damaged file, memory stop, when to download), live recovery timing and server-end counter, background wait limit, screen fade start (T-093) | exists (`EpgCacheLogicTest`, `LiveRecoverLogicTest`, `BgWorkLogicTest`, `MotionTimingTest`; `Media3ContractTest` checks the behind-live-window code) |
| T23 | Live still pictures: file name, black pictures dropped, oldest deleted above the limit, size (T-105) | exists (`LiveStillLogicTest`) |
| T22 | Home preview: title sizes, description lines, rows with and without the preview, live row, show progress, live preview limits, classic home rules and their translations (T-103, T-104, T-106) | exists (`BillboardLogicTest`, `DictT106Test`) |
| T21 | Sports Hub matching: folded team names, core names, other names, one team at the same start time; all sports shows collected, ended ones dropped, display capped (T-101) | exists (`SportMatchLogicTest`, `SportSlotsTest`) |
| T20 | One version per title across languages, versions index, switch to the grid only for "Weak device" by hand, reload status progress and "Done" (T-097, T-099, T-100) | exists (`LangMergeLogicTest`, `DevicePerfLogicTest`, `ReloadStatusLogicTest`) |
| T19 | Calm moment after the last key, longest waits, genre detection batch size and pause on weak devices, version step every 96 titles, fixed order of the start jobs (T-096) | exists (`CalmLogicTest`, `StartupLogicTest`) |
| T16 | What "Device performance" switches, card image sizes, translations of its texts (T-070) | exists (`DevicePerfLogicTest`, `DictT070Test`) |

Manual checks on a device or Fire TV, for each release:

| # | Check | Status |
|---|---|---|
| M1 | Playback of HLS, DASH and provider streams | per release |
| M2 | Software audio on headphones and Bluetooth | per release |
| M3 | Phone import and phone search over Wi-Fi | per release |
| M4 | Remote focus and navigation | per release |
| M5 | Update over the previous release: same signature, data kept | per release |
| M6 | Playlist mode switch, favorite order, demo mode, settings reset (open in `docs/tasks/WORK_STATE.md`) | open |

Not planned now: instrumented tests on an emulator in CI.

## Known state

- The audit counted 231 `@Test` functions in 31 test files.
- `PhoneImportTest`: 10 of 10 passed in the maintainer's run on 2026-11-11 (T-001 done).
- `Round25Test.parsesTraktJsonTolerantly` (`Round25Test.kt:70`) was red (expected `[Heat, Lost]`, was `[]`) because `org.json` is only a stub in local unit tests. T-001b added `testImplementation("org.json:json:20250517")` (commit `75e1892`). After that the maintainer reported a successful test run on 2026-11-11.
  - `org.json:json` is used for unit tests only; it is not part of the APK. Its "JSON License" is not OSI-approved (see [SECURITY.md](SECURITY.md), item 14).
- Exact Gradle totals ("X tests completed, Y failed") after T-001b: PENDING.
- Lint: 9 errors, 203 warnings, 10 hints (baseline 2026-11-11). Details in the baseline file.

## Tests that cannot run as plain JVM tests

`PlayerLogic.kt` imports Media3. Therefore `PlayerLogicTest`, `PlayerBufferTest` and `CoreLogicTest` depend on Media3 classes. The audit could not run them outside Gradle. Detaching `PlayerLogic` from Media3 is a prerequisite for splitting `PlayerScreen.kt` (P5). All other `*Logic.kt` files have no Android imports.

## Only meaningful on a device

Unit tests cannot cover these. Each needs a test step for the maintainer after a change:

| Area | Why | Source |
|---|---|---|
| Phone import, transfer and phone search over real Wi-Fi | HTTP server on the TV, access code, QR code. The emulator test used `adb forward` and a PC browser (T-002) | `PhoneImport.kt`, `RemoteHub.kt` |
| Software audio (headphones, Bluetooth) | FFmpeg decoder is loaded by reflection; Media3 1.11.1 with decoder 1.9.0+1 is untested | `SoftAudio.kt:24`, `app/build.gradle.kts:96-102` |
| R8 release build (T-024) | earlier R8 builds did not start; start, software audio and scrolling need a device | [ADR 0005](adr/0005-r8-whole-app.md), `docs/tasks/T-024-r8-whole-app.md` |
| Playback of HLS, DASH and provider streams | needs real providers | `PlayerScreen.kt` |
| Stream check on the detail page (T-033) | real providers, one-connection accounts, MKV/MP4 with index at the end | `MediaProbe.kt`, `docs/tasks/T-033-media-probe.md` |
| Live rewind, recording, second stream, multi view | player and storage behaviour | `LiveTimeshift.kt`, `Recorder.kt`, `DualView.kt`, `MultiView.kt` |
| Remote-control focus and navigation | TV focus handling | `Nav.kt` |
| Alarms and reminders after reboot | `BootReceiver`, `ReminderReceiver` | `AndroidManifest.xml:39-71` |
| App update install | signature check and installer | `AppUpdate.kt` |
| Devices without Android Keystore | plaintext fallback in `Secrets` | `Secrets.kt:14-15` |
| TLS fallback with real providers | hostname mismatch case | `TlsFallback.kt:47-65` |
| Low-memory devices (1 GB) | memory use, `largeHeap` | `Mem.kt` |

## Rules

- Never report a test as passed unless it was run (CLAUDE.md section 3).
- Test names and some test classes are still German or named `Round17Test` to `Round25Test`; renaming is planned in P4.
