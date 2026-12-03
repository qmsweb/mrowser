# T-079 Browse header card (Movies and Series, Cinema view)

Status: implemented on a test branch, not built, not device tested.

## Goal
Redesign the upper part of the Movies and Series screen (Cinema view): title, title count, "Back = Filters" hint, position counter and filter pills in one card. The detail area below the cover row stays exactly as it is and gets more room.

## Affected files
- `BrowseScreen.kt`: header and filter row wrapped in one card (`Column` with background and border); title font 34 sp to 26 sp; filter pills replaced by filter tiles (`FilterTile`, `DropdownTile` in `Dropdown.kt`: icon, value, small setting name; `FilterPill` and `DropdownPill` unchanged for other screens); cover row cap 40 % to 34 % of the screen height.
- `CHANGELOG.md`.

## Not changed
`DetailScreen.kt`, all focus and key handling, filter logic, saved state, Grid view layout (it shares the card).

## Acceptance criteria
- Filters, sort, reset, view and per-row pills work as before; Menu key still focuses the first pill.
- Left/Right in the cover row, Down opens details, Up in the detail returns to the covers; category memory is kept.
- Grid view still shows the card and its grid fully.

## Risks
- Grid view shares the header, so it is affected visually as well.
- Smaller covers on screens where the row was height-bound.

## Chips
Active filters show as chips under the tiles (`ActiveChip` in `Dropdown.kt`): OK removes one filter, the last chip "Reset" clears all. Shown only while a filter is on; when the last one goes the focus returns to the first filter tile.

## Open ideas (not done)
- none

## Test steps (maintainer)
1. Open Movies, then a category in Cinema view: title and filters share one card, no German word appears.
2. Move through the covers, press Down: the detail area looks as before.
3. Open a filter pill, change it, press Reset.
4. Switch to Grid view: card and grid look fine.
5. Back from a movie: the previous category and position are kept.

## Round 2 (after the first device test)
- Removing a chip: the focus is moved to the last other chip (or the first filter tile) before the filter is removed, so it never passes through the sidebar.
- A changed filter or sort resets the list to title 1 (`filterSig` effect in `BrowseScreen.kt`); the focus stays on the filters.
- `origin/dev` merged into this branch: the year filter is now the year popup from dev (shown as a tile, the chip shows its range).
- Test: change a filter at title 30, the list starts at 1; remove chips one by one; open the year popup and pick a range.
- Cover size in the Cinema view no longer changes when a chip appears or goes (`sizeSubtract`); the row count stays the same. Test: add and remove chips, count the visible covers.
