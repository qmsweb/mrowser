# T-082 Open GitHub issues: triage and status

Status: done as analysis (30 Nov 2026). No app code changed in this task.
Branch: `claude/gallant-heisenberg-ssq9kt` (based on `main` at 1.5.2, versionCode 18).

## Goal

Go through all 28 open issues on `Emrodev/ipvio-stream` (no open pull requests at the time), check each against the code in the repository and sort them into: already fixed in code (waiting for a device test), needs a maintainer decision (CLAUDE.md section 5/6), needs more information from the reporter, or a feature that needs its own plan.

## Method

- Issue list and bodies read with `gh api` (GitHub REST).
- Code checked with grep for the fix markers named in `docs/tasks/T-055` to `T-066`, and checked that the new logic is called from the screen code (not only present as a file).
- Nothing was built or run. Gradle is not available here (CLAUDE.md section 3).
- No comments were posted and no issue was closed. Both are outward-facing and need the maintainer's go-ahead.

## Status per issue

### A. Fix is in the code, not device tested. Test on device, then close

| Issue | Topic | Where in code | Task |
|---|---|---|---|
| #152 | Phone: tap on Live TV category does nothing | `LiveTab.kt` line ~469 (`touch: a tap does not move focus`) | T-055 |
| #67 | Tablet: Live TV categories cannot be opened | same as #152 | T-055 |
| #109 | Home counters show 0 after playback | `HomeScreen.kt` line ~455 (keeps last count while loading) | none (code comment `#109`) |
| #27 | Movies: filter shows "All" after choosing a category | Genre pill shows the opened category | T-059. Not re-checked in this pass |
| #112 | Playlist disappears (Xtream) | `Secrets.kt` uses `SecretsLogic.keyAction`; the empty home screen says when the saved list is unreadable | T-056 |
| #125 | "Recently added" row | `RecentSortLogic` used in `HomeScreen.kt` and `BrowseScreen.kt` | T-058 |
| #10 | MKV without Cues: seek restarts at 0 | `CuelessMkvExtractor` and `MkvSeekLogic` called from `PlayerScreen.kt` | T-060 |
| #25 (part) | Tap on the timeline seeks | `TapSeekLogic` called from `PlayerScreen.kt` | T-060 |
| #145 | M3U categories from `tvg-group` | `M3uGroupLogic` used in `Models.kt` | T-064 |
| #151 | Series sent season by season | `SeasonMergeLogic` used in `LazySeries.kt` and `Models.kt`. Option "Combine seasons", default off | T-065 |

Notes:
- #10 and #25 touch `PlayerScreen.kt` (player core, CLAUDE.md section 5). The T-060 file asks for a review before merge.
- #151 changes the series id while the option is on. Review needed (T-065).
- #96 (Live TV genre categories): implemented (T-063). `LiveSettings.genres` in `LiveTimeshift.kt`, `LiveGenreLogic.kt`, switch applied in `LiveTab.kt` (line ~292). An earlier grep missed it; corrected 30 Nov. Device test step 5.

### B. Needs a decision by the maintainer (CLAUDE.md section 5/6)

| Issue | Question | Options and recommendation |
|---|---|---|
| #69 | HTTPS silently falls back to HTTP on a certificate hostname mismatch (`TlsFallback.interceptor()`, used by the Stalker client). Security and network code. | Recommended: ask once per host ("certificate does not match, connect over HTTP anyway?"), remember the answer, never downgrade a source entered as `https://` without asking. Needs approval (section 6, security). |
| #68 | Build and sign release APKs in CI with provenance | CI change (section 6). The "release guard" commit `6c2a1e6` (refuse to publish with another signing certificate) may cover part of it. Maintainer to decide what is still wanted. |
| #129 | Official 1.4.4 APK blocked by Google Play Protect on two Xiaomi boxes | Not a code bug as far as known. Likely reputation or signing (**unverified**). Reply and decide with the maintainer. |
| #131 | Live TV: Left opens the channel list, the setting says "skip left/right 10 s" | Open decision (already noted in T-060/T-062). Options: (a) keep Left = channel list, setting text says it applies to movies and series; (b) on Live TV Left seeks when the setting is on. Recommended: (a) plus clearer setting text. |
| #130 | Turn off score notification for specific teams | Global switch and delay already exist (Sports Hub; delay up to 120 s from T-057). Per-team switch not done. Needs decision whether a per-team switch is wanted. |
| #118 | Question and feature suggestion | Answer exists: the per-playlist reload button (since 1.4.5). Reply text needed; posting needs approval. |

### C. Feature requests (need a plan first, section 7)

| Issue | Topic | Notes |
|---|---|---|
| #24 | Show stream metadata (resolution, HDR, audio tracks) before playback | Large, visible. Plan first. |
| #75 | Choose STB model (e.g. MAG424) for Stalker | Stalker is IPTV core. Plan and approval. |
| #103 | Custom secondary EPG source per channel | Same area as T-028 (epg-second-source). Plan first. |
| #99, #182 | Arabic language support, keyboard language switching, live stream mode | Duplicates of each other (close one as duplicate). Arabic UI work is in T-029 and `DictAr5.kt`. Keyboard switching is not planned. |
| #105 | Series: observe new chapters | Feature. Plan first. |
| #28 | Resume after exit (movies and series start at the beginning) | Resume logic exists in the app (`HomeLayout.kt`, `PlayerScreen.kt`). Reporter report may be old. **Verify on device** with a movie and an episode before answering. |

### D. Needs information from the reporter or a log

| Issue | What is missing |
|---|---|
| #73 | Message shown: "The selected content is too large for this device's memory. Please choose fewer languages." (`DictF.kt`). It is a memory estimate for a large Xtream list (also T-067/T-068 area). Needed: device model, RAM, number of titles, logcat. Fix only after the estimate is checked on a device. |
| #104 | "Connection lost … retrying" on one series episode. Needed: logcat, stream URL type (container, codec). |
| #108 | Same message on movies and episodes, reported as a regression since the last update. Needed: logcat and the update version. Regression check against the last release diff not done in this pass. Related to #104. |
| #84 | "Series" cannot play. Needed: provider type, what is shown, whether 1.5.x still fails. |
| #23 | Movie language not shown in browse; description language differs from audio. Needed: example title and provider. Language data may come from the provider (**unverified**). |
| #25 (rest) | Several touch issues (slow icons, modal does not close, overlay blocks icons, buttons do not react). Needed: screen and steps. |
| #28 | See C. |

## Checks

- Code markers: looked up with grep and the callers checked (see table A). No test run.
- JVM tests: not run in this task (no code change).
- Behaviour register: no behaviour changed, nothing to check (CLAUDE.md 7a).

## Test steps for the maintainer

1. Install the current `dev` or `main` build on a phone (touch only) and on Fire TV.
2. Phone: open Live TV, tap "All channels" and one other category. Expected: the channel list changes (#152, #67).
3. Start a movie, go back to Home within 10 s. Expected: the Live TV, Movies and Series counts keep their numbers (#109).
4. Open Movies, pick a 5 GB MKV without Cues, press Right to skip. Expected: playback does not restart at 0 (#10). Tap a point on the timeline. Expected: it jumps there (#25).
5. Live TV: open Settings, check the "Genre categories" switch exists (#96).
6. Series with season-by-season entries: Settings > Playlists > Series > "Combine seasons" on. Expected: one series (#151). Review before merge.
7. Start a movie and exit at 30 minutes. Start it again. Expected: it resumes (#28).

## Next steps (in order, after maintainer answers)

1. Maintainer answers the questions in B.
2. Device tests for A (steps 2 to 7). Then close the fixed issues with a short comment each (drafts in `docs/tasks/ISSUE-COMMENTS-2026-11-25.md`, to be refreshed).
3. Plans for C, one file each, starting with #69 (security, needs approval first).
4. Ask the reporters of D for the missing information.

## Open

- Nothing in this file is verified on a device.
- Issue closure, comments and label changes: not done (need the maintainer).

## Update 30 Nov 2026 (maintainer decisions and first fixes)

- Decisions: #73 diagnostics only, no limit change. #69 ask per host (design already in code, see below). #131 answered and closed (comment posted). #130 no per-team switch; the global switch and delay answer it.
- #69: already implemented. `TlsFallback.kt` never downgrades silently; `TlsConsentDialog()` is shown in `MainActivity.kt`; agreed hosts are stored in `ipvio_tls`. Not device tested. Draft reply for #69 not posted yet.
- #96: implemented (T-063), see section A. The earlier "not found" note was a grep miss.
- #73: load report gets a memory line (`LoadReportLogic.memoryLine`, call in `PlaylistStore.reportLoad`). Test: `LoadReportMemoryTest` 4/4, compiled and run with the Kotlin compiler from Gradle, against stubs for `LangTagLogic`, `ParseReport` and `PlaylistError` (not the real files). Device test: load the reporter's list and send the two "memory:" and "list has" lines.
- Open: #130 reply not posted; #69 reply not posted; device tests for section A.
