# T-102 – Remove the "Reload playlist" button from Settings > Diagnostics

Branch `claude/vibrant-maxwell-i5k4ic` (restarted from `dev` 97397b5 after #195). Maintainer's decision (1 Dec 2026, in German): remove the reload button in Diagnostics.

## Goal
One place to reload the playlist. The button in Settings > Diagnostics did the same as "Reload active playlist" in Settings > Playlists (both called the same `reload` of the home screen).

## Change
| File | Change |
|---|---|
| `SettingsHub.kt` | Button removed from `DiagPage`; its unused `reload` parameter removed. The live load status (T-100) stays on the page, so a running load (also the background refresh) is still visible there |

Removal of a feature, approved by the maintainer (CLAUDE.md section 6). CHANGELOG says so. No stored data touched. The dictionary row of the label stays (rows are translation keys; an unused row does no harm and is removed in the regular dictionary clean-up, if at all).

## Risks
Users who reloaded from Diagnostics find the button in Settings > Playlists.

## Tests
UI only; no unit test possible (CLAUDE.md section 17). Behaviour check run (B-039 updated). Not built, not device tested.

## Device test steps
1. Settings > Diagnostics: the buttons "Copy report" and "Open on phone" are there, "Reload playlist" is gone.
2. Settings > Playlists > "Reload active playlist", then open Settings > Diagnostics while it loads: the load status is shown there.
3. Settings > Playlists: "Reload active playlist" works as before (B-039).

## Status
Implemented, not built, not device tested.
