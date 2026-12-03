# T-093 – Faster start, smoother screens, steadier Live TV

Branch `claude/inspiring-galileo-ae2ti8`, from `dev` 77bc472. Maintainer's request (30 Nov 2026, in German): the app opens with all data there at once, no crashes because of background loading, every screen change instant, Live TV without drop-outs or connection errors, light and fast. The maintainer asked for the work to be done in one go and tests on the device afterwards.

## Goal
Find the causes in the code that make the start, the screens and Live TV slow or unstable, and fix them without changing what the app stores for the user or what it shows.

## Analysis (code reading; nothing measured on a device)
Earlier rounds (T-047, T-068, T-069, T-070) already moved the playlist read, the dictionary, the search index and several screen lists off the main thread. What was still left:

1. **The TV guide was downloaded and parsed at every start.** `Xmltv.start` ran 6 s after the first list was shown and fetched the whole XMLTV file again, even when it had been fetched minutes before. XMLTV files of IPTV providers are often tens of MB; the XML parse is CPU work on the same cores as the screens, the download uses the same line as the live stream. Until it finished, the guide was empty after each start.
2. **The stored TMDB metadata (covers, ratings, genres) came late.** The index file `_slim.idx` was read only by the genre detection (`Classifier`), 8 s after the start (30 s on weak devices), and the home screen adopted new data only every 45 s. Top lists and genre rows could fill in almost a minute after the start.
3. **Background jobs ran at the same priority as the screens** and ran during the silent playlist refresh: the genre detection, the search index and the movie source index started while the refresh downloaded and parsed the new list, and a changed list restarted them afterwards (the work was done twice, at the busiest moment).
4. **Uncaught errors in background jobs ended the app.** The long-lived scopes (guide, archive, genre detection, downloads, Trakt, Stalker, list filter) had no exception handler, and the guide parser caught `Exception` but not `OutOfMemoryError`.
5. **Live TV recovery was loud and had an end.** Every error showed "Connection lost – retrying (n)" at once and waited 1.5 s × n. A stream ended by the server was reconnected at most 30 times per playback, and the counter never started again, so a provider that ends streams every few minutes stopped the channel after some hours. A frozen live picture waited 15 s before the reconnect. Falling behind the live window of an HLS channel also showed the message.
6. **Screen changes started invisible.** `screenEnter` faded every new screen in from opacity 0, so the first frame of a new screen showed nothing; on a busy frame the change looked delayed.
7. **Drive token decrypted in the first frame.** `DriveSync.init` (called from `LiveSync.start` in the first composition) decrypted the Drive token with the Android keystore on the main thread (listed as open in WORK_STATE since T-069).

## Changes
| File | Change | Reason |
|---|---|---|
| `EpgCacheLogic.kt` (new) | Stored copy of the parsed guide: file format (versioned), header, read with a memory stop, decision `ONLY_CACHE` / `CACHE_THEN_NETWORK` / `NETWORK` (12 h, addresses key, channels key) | 1 |
| `Epg.kt` | `Xmltv.start`: reads the stored copy first (about 1.5 s after the list), downloads only when needed, writes the copy after a download (temporary file, then rename), keeps the stored guide when the download fails, catches `OutOfMemoryError`, background priority and error guard. New parameter `force` | 1, 3, 4 |
| `SettingsHub.kt`, `AddPlaylistScreen.kt` | "Reload" and "Save & load" next to the guide address, and a guide address sent from the phone, pass `force = true` (always download) | 1 |
| `Meta.kt` | `loadIndex` is safe for two callers (the second waits instead of going on without the index); new state `indexReady`; `Classifier.version` goes up once when the stored index brings titles | 2 |
| `MainActivity.kt` | Reads the metadata index right at the start; search index, genre detection and movie source index wait for a running playlist load (`awaitListIdle`, at most 2 min) and run on `BgWork.io` | 2, 3 |
| `HomeScreen.kt` | Takes the index over as soon as `indexReady` is true (not at the next 45 s step) | 2 |
| `BgWork.kt` (new), `BgWorkLogic.kt` (new) | `BgWork.io`: IO threads at nice 5 while a background block runs (set and restored per block, so a thread is never left low); `BgWork.guard`: errors of background scopes go to Settings > Diagnostics instead of ending the app | 3, 4 |
| `Store.kt` (Classifier), `Catchup.kt` | Background priority and error guard | 3, 4 |
| `PlaylistStore.kt` | The silent refresh at the start (stored list on screen) runs on `BgWork.io`; a load started by the user keeps full speed. List filter scope gets the error guard | 3, 4 |
| `DownloadStore.kt`, `TraktSync.kt`, `StalkerMore.kt`, `StalkerApi.kt` | Error guard on their background scopes | 4 |
| `LiveRecoverLogic.kt` (new), `PlayerScreen.kt` | Live: the first two retries are quiet (loading circle only) and quick (0.25 s, 1 s, then growing to at most 10 s); behind the live window: back to the live picture at once without a message; frozen live picture: reconnect after 10 s (was 15 s); server-ended streams: the limit of 30 counts ends in a row and starts again after a minute of clean playback; a single server end reconnects quietly. Movies and episodes keep their timing | 5 |
| `ThemeMath.kt`, `Visuals.kt` | A new screen starts at 70 % opacity with a small 8 dp settle (was 0 % and 18 dp); same duration | 6 |
| `DriveSync.kt` | `connected` is set from the stored token at once; the keystore decryption runs on a helper thread and switches `connected` off if the token cannot be read | 7 |

No storage format of user data changed. The guide copy is a new file in the app's cache folder (`xmltv_guide.bin`); Android may delete it at any time, then the guide is downloaded as before. No new dependency, no new UI text (status texts reuse the existing dictionary rows; new diagnostics lines are English like the existing ones).

## Risks
- **Guide freshness:** the guide is reused for up to 12 h. It holds shows from −1 h to +36 h, so at most the first hours of the next day come from the older copy. "Reload" in Settings > Live TV & guide always downloads.
- **Guide memory during a refresh:** while a new guide is parsed, the stored one stays in memory (before, the guide was empty at that moment). The parser's memory stop (70 % of the heap) can then cut the new guide earlier.
- **Priority:** background work finishes later when the screens are busy. A nice value of 5 keeps the threads in the normal CPU group, so on an idle device the work runs at full speed. Tasks that a screen waits for (search index while the search is open) can wait a little longer for a background build that holds the lock.
- **Waiting for the load:** while a playlist refresh runs (daily by default), genres, search index and movie source index start after it (at most 2 minutes later). Opening the search during the refresh builds its index on demand, as on weak devices before.
- **Live:** quiet retries mean a real outage shows its message about 1–2 s later than before. The player core (`PlayerScreen.kt`) is a protected area (CLAUDE.md section 5); the maintainer asked for this work.
- **Drive:** for up to a moment after a start, Drive counts as connected even if the token cannot be decrypted; the first sync then fails as "not connected" and the state switches off.
- **Fade:** visible change: screens no longer fade in from black; they appear at once with a short settle.

## Tests
Ran here (Kotlin 2.0.21 compiler from the Gradle install, JUnit 4.13.2):
- New: `EpgCacheLogicTest` (10), `LiveRecoverLogicTest` (7), `BgWorkLogicTest` (2), `MotionTimingTest` +1. All passed.
- All JVM-runnable test classes together (110 classes, the ones needing `android.jar` or `org.json` excluded): **683/683 passed**.
- `BgWork.kt` compiled against a public Android stub jar (API 16) and kotlinx-coroutines 1.6.4, and run on the JVM: dispatching works, 50 parallel jobs finish, an `OutOfMemoryError` thrown in a guarded scope is caught (no crash). This run found and fixed a bug: a failing `Process.myTid()` would have stopped the job.
- Syntax check of all changed Android files with the compiler: no syntax errors (no type check: Compose, Media3, OkHttp are not available here).
- `Media3ContractTest` extended (BEHIND_LIVE_WINDOW = 1002); needs Media3, runs in CI only.
- Behaviour check: see below.

Not run: Gradle build, Android Lint, device test, any measurement.

## Device test steps (maintainer)
1. Install over 1.5.3 (user data stays). Start, open the TV guide: it fills as before. Settings > Diagnostics > Log: no "Guide: stored copy used" yet (first start with this build).
2. Force stop, start again: the guide is there right after the home screen (within about 2 s). The log shows "Guide: stored copy used, N channels, read in X ms, Y min old". No new download (the line "Guide: … matched …" does not repeat).
3. Settings > Live TV & guide > "Reload": the guide is downloaded again ("Loading …" is not shown while the old guide is there; the status line shows "Loaded: N channels with guide data" after it).
4. Airplane mode / pull the network cable, wait 12 h or change the device clock by +13 h, start: the stored guide stays, the log says "download failed …, stored copy kept".
5. Start with a TMDB key and a list that was used before: covers, ratings, "Top rated" and genre rows are there within a few seconds after the home screen (before: up to about a minute). Log: no crash, no "Background job stopped".
6. Live TV: watch a channel, unplug the network for 2 s and plug it in: the picture comes back with only the loading circle (no "Connection lost" text). Unplug for 20 s: the text appears after the second attempt and the channel comes back when the network is back.
7. Live TV for several hours on a provider that ends streams regularly: the channel keeps reconnecting (before: it stopped after 30 ends).
8. Movie or episode: unplug the network: "Connection lost – retrying (1/3)" appears at once as before.
9. Screen changes (Home → Live TV → Search → Settings → Movies → detail page → Back): the new screen is visible at once, with a very short settle, no fade from black. With "Device performance: Weak device" there is no animation at all (as before).
10. Start with a daily refresh due (Settings > Playlists > refresh plan "At every start"): scrolling on the home screen stays smooth while the refresh runs; the search finds titles of the new list after the refresh.
11. Google Drive connected: start: Drive stays connected, backup and sync work. Drive not connected: nothing changes.
12. Diagnostics: send the "Start:" line and any "Guide:" lines.

## Behaviour register
New: B-031 (guide stored copy), B-032 (Live TV quiet recovery and long sessions), B-033 (screens visible from the first frame, metadata at start). `behaviour-check.sh`: see WORK_STATE. Existing entries touched: none (search focus entries B-004, B-005, B-013 depend on the search screen, not on when its index is built).

## Status
Implemented, not built, not device tested.
