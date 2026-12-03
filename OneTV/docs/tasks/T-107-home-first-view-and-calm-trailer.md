# T-107 – Home: first view like the reference, calm trailer

Branch `claude/vibrant-maxwell-i5k4ic` (pull request #198). Maintainer's report (1 Dec 2026, in German, two screenshots): after installing #198 the home still looks like the classic view although "Big preview" is selected; the trailer should be fully visible: everything fades out while no key is pressed, only two buttons stay ("Watch now" and "Stop trailer"), like the detail page.

## Cause
The choice works (screenshot 2 shows the small big-preview title). What the maintainer sees first is the **slideshow at the top of Home**, which T-103 to T-106 never changed: title 80 points, quick tiles between picture and Live TV row, Live TV row far below. The reference puts the Live TV row directly under the buttons. The big preview itself appears only after moving down into a row, so the first view looked classic.

## Change
| File | Change |
|---|---|
| `BillboardLogic.kt` | `homeOrder` (Live TV row takes the place of the quick tiles, tiles move to the Live TV row's place), `heroHeightDp` (picture fills the screen down to the Live TV row), calm trailer constants and `calmMove`, `calmWanted` |
| `HomeScreen.kt` | New home only: picture height from the screen, title size of the big preview (one line), block order from `homeOrder`; calm trailer: after 3 s without a key everything fades out (rows, info, sidebar, gradients), two buttons "Watch now" / "Stop trailer" stay; Left/Right choose, OK activates, any other key brings everything back and is not passed on |
| `Billboard.kt` | `keyTick`, `calm`, `calmSel`, `trailerStopped` (a stopped trailer plays again for the next title); gradients fade with the calm state |

Unchanged: Classic home, the setting, the font, all texts (the two button texts already exist and are translated). The calm mode is not used for live channels.

## Follow-up (maintainer, 1 Dec 2026)
- The new home has **no quick tiles** (Live TV, Movies, Series, Favorites ...): `homeOrder` drops "tiles"; the Live TV row takes their place. Classic keeps them.
- The home trailer fills the screen, **centred and not cut** (largest 16:9 picture that fits; before: 72 % of the width, top right). Applies whenever the home trailer plays, not only in the calm state.

- (Maintainer, after the device test: "works well") Smaller title cards: the new home shows 8 poster cards per row (`BillboardLogic.posterPerRow`; the card size "Large" showed 6, "Small" keeps 10, Classic unchanged). Landscape cards unchanged.
- Back while the trailer is on the screen works like "Stop trailer" (before: Back went to the top of the home screen).

- Cinema view: the cover of the selected title fills the whole screen in the full picture size, with only a soft shade at the left (title) and bottom (rows); the rows sit lower (`rowPivot` 0.66 instead of 0.5: the cards start at 66 % of the screen height), with a gap to the bottom edge. Classic unchanged.

## Risks
- Visible change for users of the new home (first view, block order of the Live TV row and quick tiles, sidebar fades with the trailer).
- The key handler consumes the key that wakes the screen and the keys while calm; Back also only wakes.
- The trailer picture is as big as the screen allows; on a screen that is not 16:9 there are bars. The sidebar is drawn over its left part until the calm state.

## Tests
`BillboardLogicTest` 16/16 (5 new) run here. Syntax check of `HomeScreen.kt` and `Billboard.kt`: no syntax errors (no type check, Android classes missing). Behaviour check 89 markers, 0 missing. Not built, not device tested.

## Device test steps
1. Settings > View > Start page: "Big preview". Open Home: big picture with smaller title, meta line, description, buttons, the Live TV row directly below (no quick tiles).
2. Switch to "Classic": quick tiles back under the picture again, title 80 points.
3. Big preview: move down to a title row, rest 2 s: trailer starts. Do not press anything for 3 s: rows, text and sidebar fade out; only "Watch now" and "Stop trailer" are seen, the trailer clean.
4. Press any key (Up, Down, Back): everything fades back, focus unchanged. Press OK: opens the title as before.
5. While faded: Left/Right switch between the buttons; OK on "Watch now" plays the title; OK on "Stop trailer" stops it and shows everything. Next title: the trailer plays again.
6. Live TV row: no fading (live preview is muted channel video, not a trailer).
7. The trailer fills the screen, centred, nothing cut off.
8. Back while the trailer plays (also while faded): the trailer stops, the focus stays on the card. A second Back works as before.
9. Rows show 8 poster cards on a 16:9 screen; with card size "Small" 10; Classic as before.
10. Cover fills the screen behind title and rows (no dark half), the row has a gap to the bottom edge; title text and row titles stay readable on bright covers.
11. Detail page and player after the trailer: start without errors.

## Status
Implemented, not built, not device tested. Behaviour register B-045.
