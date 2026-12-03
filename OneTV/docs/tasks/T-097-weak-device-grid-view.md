# T-097 – "Weak device" chosen by hand switches Movies/Series to the grid

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): should the view switch to Grid instead of Cinema? Only when the user really switches from Automatic to Weak device.

## Analysis
Nothing switched the view before: Cinema is the default (`BrowsePrefs`, key `detail2` in `ipvio_browse`), also with "Weak device". The cinema view is the heavier one (big covers, scene image).

## Change
| File | Change |
|---|---|
| `DevicePerfLogic.kt` | `switchesToGrid(old, new)`: true only for a change to Weak device from another choice |
| `SettingsHub.kt` | Settings > General > "Device performance": picking "Weak device" by hand saves the Grid view (`BrowsePrefs.set(ctx, false)`) |

"Automatic" on a weak device never changes the view. Leaving "Weak device" keeps the view. The view can be switched back in Movies/Series ("View"). The hint text of the setting was not changed (it is a translation key; a new text would need all languages).

## Risks
Visible change for users who pick "Weak device": their Cinema view becomes Grid once. Stored key unchanged.

## Tests
`DevicePerfLogicTest.onlyPickingWeakByHandSwitchesToTheGrid` (passed here). Not built, not device tested.

## Device test steps
1. Movies: View = Cinema. Settings > General > Device performance: "Weak device". Movies: the grid is shown.
2. Movies: switch the view back to Cinema; Device performance "Automatic", then "Strong device": the view stays Cinema.
3. Device performance "Weak device" again: Grid again.

## Status
Implemented, not built, not device tested. Behaviour register B-036.
