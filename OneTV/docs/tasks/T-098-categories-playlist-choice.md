# T-098 – Playlist choice on the Movies and Series categories page

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): on the categories page of Series and Movies, change the playlist or show several, like on the home screen (dropdown with checkboxes).

## Analysis
The home screen of Movies and Series has the "Playlist" pill (`SectionPlaylistPill`, T-051) in its header. The categories page got its categories once from the home screen when it opened (`CatReq`), and the home screen is not composed while the categories page is shown, so a change there could not reach the page.

## Change
| File | Change |
|---|---|
| `CategoriesScreen.kt` | "Playlist" pill next to the other pills (only with more than one playlist); when the selection or the shown playlists change, the page builds its categories again (`catReqFor`) and keeps showing the old ones meanwhile |
| `HomeScreen.kt` | `catReqOf` (the former body of `openCats`) and `catReqFor` (the same for the current selection, off the main thread) |

The selection is the same as on the home screen of the section (stored per section in `ipvio_section`, unchanged). Ticking a playlist that is not loaded loads it, as on the home screen.

## Risks
Building the categories again runs the home screen computation for the section (background thread); with a very large list it takes a moment. The focus stays where it was; the category list changes under it.

## Tests
No JVM test: the change is UI wiring around the existing selection logic (`SectionSourceLogic`, tested). Not built, not device tested.

## Device test steps
1. Two playlists, both shown. Movies > Categories: the "Playlist" pill shows "All playlists".
2. Untick one playlist: the categories of that playlist disappear after a moment; the count changes.
3. Back to Movies: the home screen shows the same selection.
4. Tick a playlist that is not loaded: it loads, its categories appear.
5. Series > Categories: the same with the series selection (independent of movies).
6. One playlist only: no pill.
7. Category memory (B-001, B-002): open a category, go back: the same category is selected.

## Status
Implemented, not built, not device tested. Behaviour register B-037.
