# T-106 – Settings > View: home screen "Big preview" or "Classic"

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): a choice in Settings > View to use the old home screen, for users who do not want the new one.

## Change
| File | Change |
|---|---|
| `General.kt` | `homeClassic`, key `home_classic` in `ipvio_general` (default false = big preview); `setHomeClassic` |
| `BillboardLogic.kt` | Classic rules: title 84 / 66 / 54, 2 description lines (170 characters), the rows without preview before T-103 (Continue watching, My list, Recently watched, Live TV), no live channels in the preview |
| `Billboard.kt` | Live channels do not mark the preview in Classic; title and description follow the choice |
| `HomeScreen.kt` | Rows with preview follow the choice |
| `HomeParts.kt` | Live cards keep the logo in Classic (no still pictures) |
| `ViewSettings.kt` | Tab "Start page" (first build: cards tab, moved after the maintainer's test): "Start page" with "Big preview" / "Classic" and a hint; the mini preview shows the title size of the choice |
| `HomeScreen.kt` (fix) | In the live preview of Settings > View, tab "Start page", the big preview is shown with a sample movie, so switching shows the difference at once (before: the focus was in the settings bar, so no preview was shown and the start page looked the same) |
| `DictT106.kt`, `Lang.kt` | The three new texts in all 14 languages (drafted, not reviewed by native speakers) |

Not part of the choice: "Trailer on the home screen" (its own switch), the provider cover when TMDB has no picture (T-103, kept in both). Still pictures are still taken in Classic (they are only not shown), so switching back shows them at once.

## Fix after the maintainer's test (1 Dec 2026)
"The start page stays the same when I switch between Big preview and Classic." The choice was stored, but nothing showed it: the slideshow at the top is the same in both (as before T-103), the difference appears only with the focus in a row, and in the live preview the focus is in the settings bar, so no preview was shown. The choice was also in the cards tab instead of "Start page". Fixed as described in the table.

## Risks
- New key in `ipvio_general`; a backup taken after this change carries it (the settings file is backed up as a whole). Older app versions ignore it.
- Translations drafted, not reviewed (release blocker rule: present in every language, checked by `DictT106Test` and the pre-release check).

## Tests
`BillboardLogicTest` (+2: classic rules, default rules) and `DictT106Test` (2: every row in every language, translated): 13/13 passed here. Pre-release check, translation part: no findings. Not built, not device tested.

## Device test steps
1. Settings > View, tab "Start page": "Start page" shows "Big preview" (selected) and "Classic", with a hint below. App language English: "Start page", "Big preview", "Classic".
1b. "Start live preview", tab "Start page": the home screen behind shows the big preview of a movie; switching between "Big preview" and "Classic" changes the title size and the description lines at once.
2. Choose "Classic", go Home: the preview title is big again, two description lines; Continue watching, My list, Recently watched and the Live TV row show no preview; no live preview; live cards show the logo.
3. Choose "Big preview" again: the new home screen (B-041 to B-043) is back at once, live cards show their stills.
4. Restart the app: the choice stays.
5. Other languages (e.g. Turkish, Arabic): the three texts are translated.

## Status
Implemented, not built, not device tested. Behaviour register B-044.
