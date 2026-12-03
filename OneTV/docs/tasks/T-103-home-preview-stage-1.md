# T-103 – Home screen: big preview like the reference picture (stage 1 of 3)

Branch `claude/vibrant-maxwell-i5k4ic` (from `dev` 0f8effe). Maintainer's request (1 Dec 2026, in German, with two pictures): a home screen like the reference (big picture, title, meta line, description), the preview never disappears while moving through the rows, trailers while resting on a title, later the same for Live TV with a muted channel preview and still pictures on the live cards. Titles in the current app are a bit too big.

## Maintainer's decisions (1 Dec 2026)
- Three stages, one pull request each: 1. the big preview (this task), 2. Live TV in the big preview with a muted channel preview, 3. still pictures on the "Recent Live TV" cards (last seen frame, logo as fallback).
- The slideshow at the top keeps "Watch now" / "More info". The preview shown while moving through the rows has no buttons (the focus cannot reach them); OK on a card works as before.
- Live preview muted.
- Keep the app's font (no serif font).

## Analysis
Most of it exists: the slideshow at the top (`Hero`), the big preview of the focused title while the focus is in the rows (`BillboardLayer`, `BillboardBackdrop`, `BillboardInfo`, round 17b), and the trailer behind the preview after 2 s (`TrailerPreview`, setting "Trailer on the home screen", key `trailer_home` in `ipvio_general`, default off). Differences to the request:
1. The title used 84 / 66 / 54 design points.
2. The preview was hidden in "Continue watching", "My list" and "Recently watched".
3. A title without TMDB pictures (e.g. Arabic series TMDB does not know, picture 2 of the request) showed a dark placeholder instead of a picture.
4. The trailer was off unless switched on, so it was not seen.

## Change
| File | Change | Point |
|---|---|---|
| `BillboardLogic.kt` (new) | Title sizes 64 / 52 / 42 (line height +8), description 3 lines and 240 characters, rows without preview | 1, 2 |
| `Billboard.kt` | `BillboardInfo` uses the new sizes and 3 description lines; `BillboardBackdrop` falls back to the provider's cover when TMDB has no picture | 1, 3 |
| `HomeScreen.kt` | The preview also shows in Continue watching, My list and Recently watched (`BillboardLogic.showsFor`) | 2 |
| `General.kt` | "Trailer on the home screen" is on unless the user switched it off (a stored choice stays) | 4 |

Unchanged: the slideshow at the top with its buttons, the preview being off with "Weak device", Live TV rows (stage 2), the font.

## Risks
- **Visible change**: smaller titles, the preview in more rows, trailers play for everyone who never touched the switch (they use data and need a TMDB key; switch: Settings > General > "Trailer on the home screen").
- **Description of 3 lines** can come close to the row title on small screens with long texts; the smaller title leaves one line more than before.
- **Provider covers** are often portrait pictures; full-screen they are cut and enlarged. Better than the dark placeholder, but not as sharp as a TMDB scene picture.

## Tests
`BillboardLogicTest` (6 tests) passed here. Syntax check of the changed files: no errors. Not built, not device tested.

## Device test steps
1. Home (and Movies, Series): move down into a title row: the big preview shows title, meta line and up to three description lines; the title is clearly smaller than before; it does not run into the row title.
2. Long title (over 34 characters): one line, smaller.
3. Continue watching, My list, Recently watched: the preview stays (before: it disappeared).
4. Live TV row ("Live TV" on Home), quick tiles: no preview (as before; stage 2).
5. A title TMDB does not know (e.g. a series with a provider cover only): the cover fills the background instead of a dark area.
6. Rest on a movie for 2 s (TMDB key set, never switched "Trailer on the home screen" off): the trailer plays behind the preview. Switch it off in Settings > General: no trailer.
7. Slideshow at the top: "Watch now" / "More info" work as before.
8. "Weak device": no big preview, no trailer (as before).
9. Kicker above the title shows only the quality (B-008).

## Next stages (plan, not done)
- **Stage 2**: Live cards mark the preview too: logo, current show and progress, next show; after about 1.5 s of rest the channel plays muted in the big picture (own small player, stopped before the full player starts, since many providers allow one connection). No video preview with "Weak device".
- **Stage 3**: when a channel is left, a small still picture is stored in the cache folder; "Recent Live TV" cards show it, otherwise the logo.

## Status
Stage 1 implemented, not built, not device tested. Behaviour register B-041.
