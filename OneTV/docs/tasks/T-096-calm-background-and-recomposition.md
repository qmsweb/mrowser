# T-096 – Calm background work and less recomposition

Branch `claude/vibrant-maxwell-i5k4ic`, from `dev` dfced13. Maintainer's request (1 Dec 2026, in German): make the app smoother. After an analysis of the biggest remaining slow-downs, the maintainer asked for four points in one go and will test on the device afterwards.

## Goal
Remove the remaining stutter from background work and from needless recomposition, without changing stored data or what the app shows.

## Analysis (code reading; nothing measured on a device)
The analysis was first done on an older base. On `dev`, T-093 had already added the stored TV guide (point 3 of the request) and background priority with a wait for the playlist load (part of point 4). Those were not changed again.

Remaining causes:
1. **Genre detection ran while the viewer used the menus.** `Classifier.run` (`Store.kt`) asked TMDB 12 titles at once with 150 ms pauses, for up to 60,000 titles (hours on large lists), and paused only during playback.
2. **The home screen rebuilt its rows in the middle of use.** Every 45 s it took over the new genre data, also while the viewer was moving through the rows.
3. **Recomposition on every genre detection step** (about every 96 titles): the Movies/Series screen read `Classifier.version` at its top (`BrowseScreen.kt`), and every category tile read it (`CategoriesScreen.kt`).
4. **Focus animation recomposed whole cards.** `PosterCard` and `LiveCard` (`Components.kt`) read the animated border color during composition, so each of the 10 to 15 animation frames recomposed the card that loses and the card that gets the focus.
5. **The loading skeleton** (`SkeletonHome`) read its pulsing color during composition (recomposition on every frame while the list loads).
6. **The player got a new channel list at every recomposition** (`MainActivity.kt`): the zap list was filtered from all channels without `remember`, so the whole player screen recomposed with it.
7. **Start jobs ran in the first seconds without regard to key presses**, and the update check ran in the same moment as the search index (3 s).

## Changes
| File | Change | Reason |
|---|---|---|
| `CalmLogic.kt` (new) | Pure rules: calm after N ms without a key, longest waits, batch size and pause of the genre detection (light device: 4 and 400 ms, else 12 and 150 ms as before), version step every 96 titles | 1, 2, 7 |
| `Calm.kt` (new) | Time of the last key (`SystemClock.uptimeMillis`), `isCalm`, `await` | 1, 2, 7 |
| `MainActivity.kt` | `dispatchKeyEvent` notes every key press; start jobs wait for a calm moment (`Calm.await()`, 2 s without a key, at most 60 s) after their delay; update check 15 s (before 3 s), Trakt 12 s (before 8 s); zap list remembered | 6, 7 |
| `StartupLogic.kt` | Delays of the start jobs as named constants and their order (`ORDER`) | 7 |
| `Store.kt` (Classifier) | Batch size and pause from `CalmLogic`; waits while keys are pressed (at most 30 s per batch); version step and index save keep their title count | 1 |
| `HomeScreen.kt` | Takes new genre data over only after 8 s without a key; skeleton pulse as layer opacity | 2, 5 |
| `BrowseScreen.kt` | "New info" check as `derivedStateOf` | 3 |
| `CategoriesScreen.kt` | Tile images as `derivedStateOf` (recomposed only when the images change) | 3 |
| `Components.kt` | `drawnBorder`: the same stroke as `border()`, color read while drawing; used by `PosterCard` and `LiveCard` | 4 |
| `Epg.kt` | With a stored guide on screen, the download waits for a calm moment; without a guide or with "Reload" it starts at once | 7 |

"Light device" for the genre detection = "Device performance: Weak device", or "Automatic" on a device with little memory (the same devices that already got the 30 s genre delay in T-070).

No storage format changed, no new dependency, no new UI text.

### Not done (with reason)
- **Keys for the lazy lists** (Movies/Series grid, home rows, player channel list), proposed in the analysis. With a key, a lazy list keeps its scroll position on the first visible item when the list changes (sort, filter, category switch), instead of on the index. That would change the scroll and focus behaviour that B-001 and the category memory depend on, and duplicate ids in a list would crash the app. The gain is small next to that risk. Left out; needs its own plan if wanted.

## Risks
- **Genre detection takes longer** on a device that is used a lot: it pauses while keys are pressed (at most 30 s per batch, so it never stops for good). On weak devices it asks fewer titles at once.
- **Home rows update later**: new genre rows appear after 8 s without a key (before: at the next 45 s step regardless).
- **Start jobs later**: the update check comes after about 15 s (before 3 s); with constant key presses each start job waits at most 60 s more. Opening the search before its index is ready builds it on demand (as before).
- **Guide download later** when a stored guide is shown and keys are pressed (at most 60 s more).
- **Border drawing**: `drawnBorder` copies the geometry of Compose's `border()` for a rounded rectangle (stroke inset by half its width, radius reduced by half the width). A visual difference is not expected; check on the device.
- **Zap list**: now computed again only when the playback, the channel list or `ZapContext.list` changes. `ZapContext.list` is set before a playback starts, so the result is the same as before.

## Tests
Ran here (Kotlin 2.0.21 compiler from the Gradle install, JUnit 4.13.2):
- New `CalmLogicTest` (8), `StartupLogicTest` +2, together with `BgWorkLogicTest`: **16/16 passed**.
- Compile check of the changed Android files without Android classes: no syntax errors; the remaining errors are references to Android, Compose, Media3 and OkHttp classes that are not available here (no type check).
- `behaviour-check.sh`: 67 markers, 0 missing (new B-035). `protected-check.sh` against `origin/dev`: no change in protected identifiers.

Not run: Gradle build, Android Lint, device test, any measurement.

## Device test steps (maintainer)
1. Install over the current build (user data stays). Settings > General > Device performance: "Automatic".
2. TMDB key set, a large list with many titles without genres yet (or a new playlist): hold Down on the home screen for 10 s. Scrolling stays smooth. Settings > Diagnostics (genre progress): the progress does not move while keys are pressed and goes on a few seconds after the last key.
3. Same list: stay on the home screen and keep moving for about a minute. The rows do not change order while you move. Rest for 10 s: new genre rows can appear.
4. Movies or Series: while the genre detection runs, the pill "New info · refresh" appears; the list itself does not jump or reload by itself (as before).
5. Categories page (movies): tiles get their cover images while the detection runs; moving across the tiles stays smooth.
6. Focus on movie and series cards and on live cards (home rows, grid): the accent border appears and fades as before; corners and width look the same as before.
7. Cold start with the stored list: the loading skeleton (if visible) pulses as before.
8. Live TV: start a channel from a category, switch channels with Up/Down: the channel order is the category's as before. Start from favorites or an own channel list: switching stays in that list.
9. Cold start, then press keys constantly for 30 s: no stutter from the search index, update check or guide download in that time. Stop pressing: the bell shows an available update after a short time (if one exists); the search finds titles.
10. Settings > Live TV & guide > "Reload": the guide downloads at once, also while keys are pressed.
11. "Device performance: Weak device": steps 2 and 9 again; the genre progress grows more slowly.
12. Diagnostics: send the "Start:" line and the "Opened …: N ms" lines.

## Behaviour register
New: B-035. Existing entries touched: B-033 (start jobs still wait for a running playlist load; now also for a calm moment), B-031 (guide: "Reload" still downloads at once). Their markers are unchanged and present.

## Dependencies
Builds on T-093 (`BgWork`, `awaitListIdle`, stored guide) and T-070 (`DevicePerf`).

## Status
Implemented, not built, not device tested.
