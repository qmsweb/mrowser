# T-095 – 1.5.3 closes by itself after the playlist has loaded

Reported 1 Dec 2026 (Reddit, r/IPVIO): 1.5.3 closes by itself on a Fire TV Stick (Fire OS 8.1.8.5) and on Android 13 as soon as the server list has loaded; 1.5.2 works. Stack trace from the user:

`java.lang.IllegalStateException: Unsupported concurrent change during composition. A state object was modified by composition as well as being modified outside composition.` (in `Recomposer.applyAndCheck`, from a frame callback). The class name `SettingsHubKt$$ExternalSyntheticLambda34` in the trace is a lambda merged by R8, not the place of the error.

## Cause (code reading; not reproduced on a device)
Two changes of 1.5.3 together:
1. `PlaylistDiag.log` writes every playlist load step to the diagnostics log `Diag.history` (Compose state) since T-083. It runs on the IO thread of the playlist load.
2. Since T-085 the download engine writes the log (`Diag.note("Download engine started …")`) and `DownloadStore.version` when it starts. It is started by `DownloadStore.hasAny`, which the sidebar calls **while it is composed** (`Sidebar.kt`, T-052a: Downloads entry only when a download exists).

When the sidebar is composed for the first time while the playlist load writes its log lines on the IO thread, `Diag.history` is changed inside the composition and outside it at the same time. Compose cannot merge the two changes of a list state and throws; the app closes. In 1.5.2 neither write existed. The guide and background lines added in T-093 (`dev`) write the log from background threads too, so `dev` is affected as well.

## Changes
| File | Change |
|---|---|
| `Diag.kt` | Every change of the log (`note`, `report`) is posted to the main thread and runs outside composition. Time stamp taken at the call. Without a main looper it writes at once |
| `DownloadStore.kt` | `hasAny` no longer starts the download engine during composition; it starts it on the main thread right after the frame (once). `manager` is `@Volatile` (read without the lock) |

The sidebar reads `progress` (Compose state), so the Downloads entry appears as soon as the engine knows a download, as before.

## Risks
- Log lines appear one main-thread turn later. Lines from different threads stay in call order only roughly (the time stamp is correct).
- The Downloads entry in the sidebar can appear a frame later after a start.
- Other screens that call the engine during composition (detail page, Downloads page) can still start it there; after this change that start no longer writes the log during composition. Their other state writes (`progress`, `version`) are written from the main thread only, so no conflict is expected (**unverified** on a device).

## Tests
- Ran: `Diag.kt` compiled against a public Android stub jar and a small stand-in for the Compose state API, and run on the JVM (fallback path, 2 lines, 1 error counted). Syntax check of `DownloadStore.kt`.
- Not possible as a JVM test: the conflict needs Compose's snapshot system on Android. Device steps below.
- Not run: Gradle, device.

## Device test steps
1. Install over 1.5.3 on a Fire TV Stick. Start with a large playlist whose refresh is due (Settings > Playlists > refresh plan "At every start"). The app does not close after the list has loaded. Repeat 5 times (cold start each time).
2. Same with a Stalker playlist.
3. Settings > Diagnostics > Log: the "cache", "parsed" and "Download engine started" lines are there.
4. With at least one download: the "Downloads" entry is in the sidebar after the start. Without downloads it is not.
5. Start a download, pause it, resume it; the Downloads page updates as before.

## Status
Implemented, not built, not device tested.
