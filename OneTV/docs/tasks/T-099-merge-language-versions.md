# T-099 – The same movie or series in several languages is shown once

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): movies and series appear several times ("Popular" shows the same movie 10 times, a category has the same movie 20 times because of different languages). They must always be merged, also on a new install.

## Analysis
- Parsing removes the language tag from the title ("DE - Inception" → "Inception", `Models.clean`), so the versions share `Item.mk` (kind, cleaned title, year) and differ in `Item.lang`.
- The home screen removed duplicates per title **and language** (`firstPerKey { mk + "|" + lang }`); series were not de-duplicated at all. So every language was its own card in rows, "Popular", genres, Top lists, categories and search.
- B-012 (T-076) merges films in category grids by the provider's TMDB id (Xtream only, after a reload). This task adds the merge by title and year for every source type.
- "Combine seasons" (`merge_seasons`) is already on for new installs on `dev` (`Store.kt`, `AppSettings.init`); existing installs keep their choice because turning it on changes series ids (history). Not changed here.

## Change
| File | Change |
|---|---|
| `LangMergeLogic.kt` (new) | `merge`: per title the version in the preferred language, otherwise the first; entries of that language stay, other languages of the same title are left out; list order kept, same list object when nothing changes. `versions`: titles in several languages, one entry per language |
| `LangVersions.kt` (new) | Index of the versions of the current list (built in the background per list), `merge` with the app language, `others`, `inLang`, `langsOf` |
| `MainActivity.kt` | Builds the index for each list; Play: the source labels are built like on the detail page, but the automatic choice and the fallbacks stay in the language of the chosen source |
| `HomeScreen.kt` | Movies and series lists merged across languages (rows, genres, Top lists, "Popular", "All", categories); each provider category merged inside itself; "Popular" takes a title once; "Because you watched" merged |
| `SearchScreen.kt` | Movie and series hits merged |
| `BrowseScreen.kt`, `BrowseLang.kt` | The "Language" filter shows the version in the chosen language; its choices include the languages of the versions the list does not show |
| `Playback.kt` | `Sources.withLanguages`: sources of the movie, then the other languages; labels start with the language when several languages are listed |
| `DetailScreen.kt` | Movie "Source" choice lists the other languages; series in other languages: "Language" choice opens that version |

Only the display changes. Every version keeps its id: history, progress, "My list", downloads and stored source choices keep working. No stored data, no cache format changed.

## Which version is shown
The app language (Settings > Language). Without a version in that language: the first version in playlist order.

## Risks
- **Different titles with the same name and year** in different languages are shown as one (for example a remake without a year). The other one is reached through "Language" or "Source" on the detail page.
- **Series**: two series with the same name in one language stay separate (T-067); across languages they merge. A provider that lists a different show under the same name in another language would hide it behind "Language".
- **Saved source choice**: for a movie that now lists several languages, the source labels gain the language name, so a source chosen before on its detail page falls back to "Automatic" once.
- **Categories of one language** ("EN | Action") are unchanged: merging happens inside each category, so a language category keeps its titles.
- **Before the index is built** (a few seconds after a list change) the detail page and the language filter do not offer the other languages yet.
- **Memory**: the index keeps only titles that exist in more than one language.

## Tests
`LangMergeLogicTest` (8 tests) passed here. Compile check of the changed Android files: no syntax errors (no type check). Not built, not device tested.

## Device test steps
1. App language German, a playlist with movies in DE, EN and TR. Home > Movies: "Popular", rows and "Recently added" show each movie once, in German.
2. Movies > Categories (auto genres and provider categories): a mixed category shows each movie once. A language category ("EN | …") still shows its titles.
3. Open a movie that exists in several languages: "Source" lists e.g. "Deutsch · HD · …", "English · FHD · …". Play: the German version plays. Choose the English source, Play: English plays.
4. Movies > "All movies" > Language: "English": the English versions are shown (also of movies whose card was German).
5. Series in DE and EN: one card. Detail page: "Language" lists both; picking English opens the English series; Back returns.
6. Search "inception": one hit per movie.
7. Continue watching and history: a version watched before still appears and resumes.
8. App language English: the cards show the English versions.

## Status
Implemented, not built, not device tested. Behaviour register B-038.
