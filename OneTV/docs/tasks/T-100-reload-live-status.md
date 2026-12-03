# T-100 – Live status when the playlist is reloaded in the settings

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): "Reload" in Settings > Playlists shows nothing, so the user does not know if anything happens. Show it live, or jump to the loading screen. Also: do we need the reload button in Settings > Diagnostics?

## Analysis
"Reload" keeps the shown list while the new one loads, so the full loading screen (`PlaylistLoadingOverlay`) does not appear (it is shown only while no list is on screen). The settings page had no sign of the load.

## Decision
Inline status instead of the loading screen: the user stays on the page with the focus where it was, and the same progress numbers are shown. The full loading screen would take the focus and need a way back.

## Change
| File | Change |
|---|---|
| `ReloadStatusLogic.kt` (new) | Progress share (null = size unknown), when "Done" is shown |
| `LoadingOverlay.kt` | `PlaylistLoadInline`: "Loading playlist", the phase, a progress line with MB and percent; "Done" for 5 s afterwards. Errors keep showing in the existing error line |
| `SettingsHub.kt` | The status below "Reload active playlist" (Settings > Playlists) and below the buttons of Settings > Diagnostics |

No new UI text: "Loading playlist", "Done" and the phase texts exist in every language.

## Open question for the maintainer
The "Reload playlist" button in Settings > Diagnostics does the same as "Reload active playlist" in Settings > Playlists. Removing it is a removal of a feature (CLAUDE.md section 6), so it was not removed. Recommendation: remove it (one place for reloading); it shows the live status now in either case.

## Tests
`ReloadStatusLogicTest` (3 tests) passed here. Not built, not device tested.

## Device test steps
1. Settings > Playlists > "Reload active playlist": below the buttons "Loading playlist" appears with the phase and a moving line or percent and MB. The focus stays on the button.
2. When it is done: "Done" for about 5 s, then the box disappears.
3. A failing reload (wrong address or no network): the box disappears, the red error line appears as before, no "Done".
4. "Reload" on the row of the active playlist: the same status.
5. Settings > Diagnostics > "Reload playlist": the same status below the buttons.

## Status
Implemented, not built, not device tested. Behaviour register B-039.
