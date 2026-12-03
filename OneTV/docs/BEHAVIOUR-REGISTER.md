# Behaviour register

This file lists user-visible behaviours that must not disappear when code changes. It is the record the maintainer asked for after a
Left-key regression (25 Nov 2026): a change to one screen silently broke a behaviour that had worked before.

## Rules

1. **Every new feature or changed behaviour gets an entry** here, in the same change. Entry = expected behaviour, the code marker that
   must stay in the code, and the manual test steps for the device.
2. **Every change to code that has an entry is checked against it.** Run `.claude/scripts/behaviour-check.sh` (read only). It fails when a
   marker is no longer in its file. Then go through the test steps of the touched entries before the change is reported as done.
3. **Removing a behaviour** needs the maintainer's approval (CLAUDE.md section 6). Remove its entry in the same change, and say so in the CHANGELOG.
4. The markers are a tripwire, not a proof. They show that the code is still there; only the device test shows that it works.
   Mark entries that have no device test yet as **not device tested**.

## Entries

Format used by `behaviour-check.sh`: one line `- Marker: \`text\` in \`path\`` per marker. The path is relative to the repository root.

### B-001 Movies and Series, list view: Left from the grid returns to the same category

- Expected: in a category (e.g. "Romance") press Down into the titles grid, then Left in the first column. Focus goes back to the
  category "Romance", not to a neighbour such as "Mystery". Fixed in 25 Nov 2026 with an explicit handler (the spatial focus
  search picked the row at the same height).
- Marker: `fun backToCategory()` in `app/src/main/java/com/ipvio/stream/CategoriesScreen.kt`
- Marker: `ev.key == Key.DirectionLeft && i % cols == 0` in `app/src/main/java/com/ipvio/stream/CategoriesScreen.kt`
- Expected (28 Nov 2026): going back from the grid to the category list does not move the list when the category is on screen (no jump).
- Test steps: Movies > Categories (list view). Move to "Romance", Down into the grid, Left. Expect "Romance", and the category list stays still. Repeat with Series, with a category that is not first, and after moving Down through the list so the category is in the middle.
- Status: fixed 25 Nov 2026, not device tested.

### B-002 Movies and Series: the selected category is remembered by name

- Expected: leaving a list and coming back restores the category that was selected, also after the list was rebuilt (#65).
- Marker: `CatMemory.selName` in `app/src/main/java/com/ipvio/stream/CategoriesScreen.kt`
- Test steps: select a category other than the first, open a title, go back. The same category is selected and the focus is in it.

### B-003 Live TV: Left from the grid returns to the same category

- Expected: same as B-001 for Live TV. Works since 1.4.x; checked on 25 Nov 2026.
- Expected (wrap, 25 Nov 2026): Up on the first category ("Playlist" or "Home") goes to the last category; Down on the last goes to the first. Same as the channel list and TV guide.
- Marker: `backToCategory()` in `app/src/main/java/com/ipvio/stream/LiveTab.kt`
- Marker: `GuideWrapLogic.wrapTarget(catFocusIdx, names.size` in `app/src/main/java/com/ipvio/stream/LiveTab.kt`
- Marker: `onFocus = { catFocusIdx = i }, onRight` in `app/src/main/java/com/ipvio/stream/LiveTab.kt`
- Test steps: Live TV, category "Sport", Down, Left. Expect "Sport". Wrap: on the first category press Up, expect the last one; on the last press Down, expect the first. Not device tested.

### B-004 Search: picking a recent search keeps the focus in the search screen

- Expected: pick a recent search chip; focus stays on the search screen, not in the sidebar (#101).
- Marker: `Same as #101 above` in `app/src/main/java/com/ipvio/stream/SearchScreen.kt`
- Test steps: Search, empty field, pick a chip. Focus stays in the search screen.

### B-005 Search: "Show all hits" is reachable on an empty category

- Expected: on a category with no hits, Down from the category tiles goes to "Show all hits"; OK shows all hits.
- Marker: `noHitsBtn` in `app/src/main/java/com/ipvio/stream/SearchScreen.kt`
- Test steps: Search "xyzabc"-type word with hits only in another category; select the empty category; Down; OK.

### B-006 Home: "Top rated" shows each TMDB title once

- Expected: the same film from several provider entries appears once, with its best-rated copy (T-073).
- Marker: `TopRatedLogic.distinctByKey` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Test steps: Home, "Top rated" row: no title twice (e.g. The Godfather).

### B-007 Lists: the focused row stays in the middle of the screen

- Expected: moving Up/Down keeps the focused row centred until the list ends (T-074). Not on the full detail pages of movies and series: there the page keeps Compose's default scrolling (switched off by `DetailScreen`, 28 Nov 2026).
- Marker: `FocusCenterLogic.scrollDistance` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Marker: `FocusScrollMode.off = true` in `app/src/main/java/com/ipvio/stream/DetailScreen.kt`
- Test steps: any long vertical list; move Down and Up; no row jumps or is cut off. Movie and series detail page: move Up and Down through the buttons and episodes; the picture must not jump.

### B-008 Home and Billboard: the kicker above the title shows only the picture quality

- Expected: FHD, 2K or SD above the title, no "Movie"/"Series" word (25 Nov 2026).
- Marker: `qualityOf(c)?.let { Kicker(it.uppercase()) }` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `qualityOf(c)?.let { Kicker(it.uppercase()) }` in `app/src/main/java/com/ipvio/stream/Billboard.kt`
- Test steps: Home hero and Billboard with a title of known quality.

### B-009 Trakt: automatic sync interval setting

- Expected: "Automatically sync" in the Trakt panel with six choices; default every 6 hours; "Only manually" never syncs at app start (T-075).
- Marker: `TraktSyncLogic.autoDue(System.currentTimeMillis(), lastSyncMs(app), autoInterval(app))` in `app/src/main/java/com/ipvio/stream/TraktSync.kt`
- Marker: `TraktSync.setAutoInterval(ctx, ms)` in `app/src/main/java/com/ipvio/stream/ListImportUi.kt`
- Test steps: T-075 in `docs/tasks/T-073-T-074-user-issues-batch.md`.

### B-012 Movies and Category grids: the same film is shown once (T-076)

- Expected: the same film from several provider entries (e.g. "Der Pate" and "The Godfather", both TMDB 238) appears once in a
  category grid and in "Top rated". The provider's TMDB id is used when it is sent; the metadata cache is the fallback.
  Titles without any id stay as they are. Series are not covered yet (see T-076).
- Marker: `TopRatedLogic.collapse(l, { it.tmdb }` in `app/src/main/java/com/ipvio/stream/CategoriesScreen.kt`
- Marker: `TopRatedLogic.keyOf(t.first.tmdb` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `(f["tmdb"] ?: f["tmdb_id"])` in `app/src/main/java/com/ipvio/stream/XtreamLogic.kt`
- Marker: `const val VERSION = 7` in `app/src/main/java/com/ipvio/stream/PlaylistCacheIO.kt`
- Test steps: reload the Xtream playlist once (the cache is rewritten in version 7). A category with a film in German and English
  shows it once. Old caches (version 6) still load; the titles are then shown as before until the playlist is reloaded.
- Status: JVM tests of the logic pass (T-076). Not device tested.

### B-013 Search: Up from the number row goes to the recent searches; no kind word on result covers (T-077)

- Expected: pressing Up on the on-screen number row (the keyboard's top row) focuses the first recent search, not the category tiles.
  Result covers under a category heading show no "Movie"/"Series" word (the heading already says it).
- Marker: `onUp: () -> Boolean = { false }` in `app/src/main/java/com/ipvio/stream/SearchScreen.kt`
- Marker: `PosterCard(x, { onOpen(x) }, Modifier.width(sk(168)).restoreFocus(x.id).then(fr), kindBadge = false)` in `app/src/main/java/com/ipvio/stream/SearchScreen.kt`
- Marker: `else if (kindBadge) Badge(kindLabel(item.kind), DS.Scrim)` in `app/src/main/java/com/ipvio/stream/Components.kt`
- Test steps: Search with recent searches; on "1" press Up: the first recent search is focused. Open a category (e.g. Movies) with hits: the covers show no kind word.
- Status: not device tested.

### B-014 Settings: the page moves only when a control is cut off; Down at the last control goes to the Back arrow (T-077)

- Expected: on a settings page the page does not move while the focused control is visible; Down at the last control moves
  the focus to the Back arrow next to the page title (no wrap, no jump of the page, cursor stays visible).
- Expected (28 Nov 2026): holding Down stops at the last control and does not jump on; a new press of Down (after releasing the key) goes to the Back arrow.
- Marker: `if (FocusScrollMode.edgeOnly) FocusCenterLogic.edgeDistance(offset, size, containerSize)` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Marker: `if (!fm.moveFocus(FocusDirection.Down) && !repeat) runCatching { backFocus.requestFocus() }` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Marker: `val repeat = e.nativeKeyEvent.repeatCount > 0 || now - lastDownAt < 350L` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt` (T-085: remotes without repeat count)
- Test steps: Settings > General: press Down to the last control: the page stops moving before it, the Back arrow gets the focus on the next Down. Hold Down at the end of the list: it stops and does not jump to the top; release and press Down once more: the Back arrow gets the focus. Same on Design > Colors and Sports Hub.
- Status: not device tested. Known limit: the hints under the last control are no longer scrolled into view by Down.

### B-015 Live TV: genre rows (Sport, Movies, Documentaries, Kids, News, Music) can be moved (T-077)

- Expected: a genre row can be moved with Up/Down (floating) or with the menu ("Move up", "Move down", "To the top", "To the bottom").
  The default order is unchanged: genres, favourites, provider categories.
- Marker: `val liveMoveKeys = (liveOrderKeys + groupsAll.keys.toList()).distinct()` in `app/src/main/java/com/ipvio/stream/LiveTab.kt`
- Marker: `val moveCat = plainCat || LiveGenre.isGenreKey(n)` in `app/src/main/java/com/ipvio/stream/LiveTab.kt`
- Test steps: Live TV, on "Sport" press OK and hold or the menu key; move it down two places; restart the app: it keeps the place. The default order is as before.
- Status: not device tested. The switch "Genre categories in Live TV" still turns all of them off.

### B-016 Playlist lists: Left or Right closes them, like Back (T-077)

- Expected: the playlist list opened from the top bar ("Playlist" button on Home, Movies and Series) closes with Left or Right, as well as with Back.
- Marker: `closeOnSide = true` in `app/src/main/java/com/ipvio/stream/Header.kt`
- Marker: `if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) { onDismiss(); true } else false` in `app/src/main/java/com/ipvio/stream/SectionPlaylistUi.kt`
- Test steps: open the "Playlist" list on Home, press Left: it closes. Same on Movies and Series (the area playlist pill).
- Status: not device tested.

### B-017 Sports Hub: the games of each league appear as soon as the league answers (T-077)

- Expected: the day view shows the games of the leagues that have already answered, instead of waiting for all leagues.
- Marker: `got[l.path] = part` in `app/src/main/java/com/ipvio/stream/SportHub.kt`
- Test steps: open Sports Hub with several leagues on; the first games appear before the slowest league has answered.
- Status: not device tested. Known: the first open after an app start still waits for the first answer (no start-up prefetch yet).

### B-018 Profiles: a new profile can get a PIN at once (T-078)

- Expected: "Add profile" asks for an optional 4-digit PIN, entered twice. With a PIN the new profile is locked: it asks for the PIN
  when it is opened from the picker, and adult content is hidden there. Back leaves it without a PIN.
- Marker: `Parental.setPinFor(ctx, pinFor, p)` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Marker: `fun confirmed(first: String, second: String): Boolean` in `app/src/main/java/com/ipvio/stream/ParentalLogic.kt`
- Test steps: Settings > Profiles > Add profile: enter 1234, then 1235: "PINs do not match". Enter 1234 twice. Back to the picker, open the new profile: the PIN is asked. Wrong PIN refused. Add another profile and press Back at the PIN step: it opens without asking.
- Status: JVM tests of the check pass (`ParentalLogicTest`, `DictT078Test`). Not device tested.

### B-019 Profiles: PIN per profile, lock icon, change PIN (T-079)

- Expected: "Add profile" does not ask for a PIN any more. Each profile row has "Add PIN" (or "Change PIN" when it has one). A profile
  with a PIN shows a lock icon. The PIN prompt names the profile, e.g. "New PIN for „Profile 4“". Change PIN asks the current PIN first.
- Marker: `SmallPill(if (Parental.hasPinFor(ctx, p.id)) "PIN ändern" else "PIN hinzufügen")` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Marker: `if (Parental.hasPinFor(ctx, p.id)) AppIcon(AIcon.Lock, Accent2, size = 22.dp)` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Test steps: Settings > Profiles > Add profile: no PIN prompt. Profile row: "Add PIN", enter a PIN twice; the lock icon appears. "Change PIN": the old PIN first, then the new one twice. A wrong old PIN is refused.
- Status: texts tested (`DictT079Test`). Not device tested.

### B-020 Diagnostics: report to the phone; the log is one scroll area (T-079)

- Expected: "Am Handy öffnen" starts the transfer page (address, QR code and code), where "Letzten Absturzbericht anzeigen" shows the whole report as text to copy.
  The log is one focus stop: Down and Up scroll it, and at the end or the top the focus leaves the box.
- Marker: `PhoneImport { }.apply { crash = { phoneDiagReport(ctx) } }` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Marker: `if (down && scroll.value >= scroll.maxValue) false` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Test steps: Settings > Diagnostics: "Am Handy öffnen", scan the QR code on the phone, open "Letzten Absturzbericht anzeigen": the whole report is there. On the TV, Down reaches the log box in a few presses and scrolls to the end.
- Status: not device tested.

### B-010 Trakt sign-in on the phone: the login link opens in its own tab

- Expected: the code page stays open; the paste works after the login (not "The sign-in was not accepted").
- Marker: `target="_blank" rel="noopener"` in `app/src/main/java/com/ipvio/stream/PhoneImport.kt`
- Test steps: scan the Trakt QR code on the phone, sign in, paste the code.

### B-011 Sports Hub settings: one "Live results" switch

- Expected: one switch "Live results" on the Sports Hub settings page (25 Nov 2026).
- Marker: `ToggleRow("Live-Ergebnisse"` in `app/src/main/java/com/ipvio/stream/SportSettings.kt`
- Test steps: Settings > Sports Hub: the switch appears once.

### B-021 Playlist edit: the main server (address, Xtream login) can be changed; the settings move with it (T-082)

- Expected: in the edit window of a playlist the address can be changed. The new address is checked first (its list is loaded);
  if that fails, nothing changes and the message stays in the playlist settings. On success the content mode, refresh plan,
  backup servers, "shown additionally" state, user-agent option and sublists stay as they were. An active playlist is shown from the new address.
- Marker: `if (addressChanged) PlaylistStore.replaceAddressAsync(ctx, index, newAddress)` in `app/src/main/java/com/ipvio/stream/PlaylistEditDialog.kt`
- Marker: `multi = (multi - key(old)) + (if (shown) setOf(key(u)) else emptySet())` in `app/src/main/java/com/ipvio/stream/PlaylistStore.kt`
- Test steps: Settings > Playlists > Edit: change the address of the active playlist to a working one: the list reloads from the new address, the name, content mode and backup servers stay. Enter an invalid address: a message appears and the playlist stays. Enter an address that does not answer: the message "The new address could not be loaded" appears and the old list stays.
- Status: not device tested.

### B-022 Playlist settings: "Edit with phone" edits all playlists on the phone (T-082)

- Expected (T-085): the content modes on the phone page are English: "Live TV + movies & series", "Live TV only", "Movies & series only" (marker: `val modes = PhoneEditLogic.MODE_LABELS`).
- Expected: the phone page also takes a Stalker portal (portal address and MAC address) and edits Stalker playlists with their own fields (28 Nov 2026).
- Expected: "Edit with phone" appears next to "Reload active playlist" and below "Reload playlist from scratch". It shows an address and a four-digit code. On the phone the page "/edit" lists all playlists; name, address, content and backup servers can be saved with the code. Saving applies the change on the TV.
- Marker: `PillButton("Mit Handy bearbeiten", light = true) { phoneEdit = true }` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Marker: `"POST /edit/save" -> {` in `app/src/main/java/com/ipvio/stream/PhoneImport.kt`
- Test steps: Settings > Playlists: "Edit with phone", scan or type the address on the phone, enter the code: all playlists are listed. Change the name and the content of one playlist and save: the TV shows the new name after a moment. A wrong code is refused.
- Status: not device tested. Phone page texts are English only (as on the other phone pages). Stalker: the phone page sends the stored portal address; the TV shows it like any playlist.

### B-023 Playlist edit for Stalker portals; diagnostics lines in the log; Stalker EPG probe (T-083)

- Expected: the edit window of a Stalker playlist shows portal address, MAC address, serial number and device IDs (no raw address). Invalid values show "Portal address or MAC address is not valid." and nothing changes.
- Expected: the playlist lines (cache, parsed, stored list, load failed) appear in Settings > Diagnostics > Log.
- Expected: after a Stalker playlist has loaded, the log has one line "Stalker EPG probe: …" with the shape of the portal's programme answer. The guide is not shown yet (diagnostics only).
- Marker: `if (stalker == null) Field(address, { address = it; addressErr = null }, "Adresse der Playlist")` in `app/src/main/java/com/ipvio/stream/PlaylistEditDialog.kt`
- Marker: `Diag.note("$step: $msg")` in `app/src/main/java/com/ipvio/stream/PlaylistDiag.kt`
- Marker: `StalkerApi.probeEpg(u)` in `app/src/main/java/com/ipvio/stream/PlaylistStore.kt`
- Test steps: Settings > Playlists > Edit on a Stalker playlist: the four fields are there; change nothing and press Apply. Open Settings > Diagnostics > Log after a start: "parsed", "cache" or "stored list" lines are there, and after a Stalker load one "Stalker EPG probe" line.
- Status: not device tested.

### B-024 Downloads: storage place can be chosen (internal storage or SD card / USB stick); moving them restarts the app (T-084)

- Expected: Settings > Storage shows "Download location" with the places and their free space. Choosing another place shows the
  move button. Moving copies all downloads of the profile, then the app restarts and the downloads play from the new place.
  Refused while a video plays or a download runs ("Stop playback before moving the downloads." / "Pause or wait for the running downloads…").
  If the copy fails, the downloads stay at the old place.
- Marker: `suspend fun moveTo(c: Context, base: File): String?` in `app/src/main/java/com/ipvio/stream/DownloadStore.kt`
- Marker: `if (chosen != current) {` in `app/src/main/java/com/ipvio/stream/DownloadUi.kt`
- Test steps: Settings > Storage: with a finished download, choose the SD card, press "Move and restart": the app restarts; the download is still listed and plays. Choose the internal storage again: same result. With a download running, the move is refused with the message. Check the free space on the SD card: the downloads are there in the app folder of the SD card.
- Status: not device tested.

### B-025 Downloads page: one row per series (episodes below), play from the list; pause and resume keep the focus (T-085)

- Expected: the Downloads tab shows one row per series ("Folgen anzeigen" opens its episodes, sorted by season and episode) and one row per movie with "Abspielen". Pause and resume are one button: "Pausieren" becomes "Fortsetzen" at once and back, and the focus stays on it.
- Marker: `if (DownloadGroupLogic.seriesName(list.first().title) != null) {` in `app/src/main/java/com/ipvio/stream/DownloadUi.kt`
- Marker: `run { DownloadStore.version }` in `app/src/main/java/com/ipvio/stream/DownloadUi.kt`
- Expected (T-085 fix): when a series opens, the cursor is on the first episode; OK on its title plays it.
- Test steps: Downloads tab with a series and a movie: the series is one row; "Folgen anzeigen" lists its episodes, the cursor is on the first episode; Back returns. Movie: "Abspielen" starts it. In Settings > Storage, press "Pausieren" on a running download: the focus stays on the button, it reads "Fortsetzen"; press it: it reads "Pausieren" again without leaving the page.
- Status: not device tested.

### B-026 Series: back from the player opens the season and episode that played last (T-085)

- Expected: after playing an episode and pressing Back, the detail page shows that season and highlights that episode (as Live TV keeps the last channel).
- Marker: `val retVer = DetailReturn.version` in `app/src/main/java/com/ipvio/stream/DetailScreen.kt`
- Test steps: play episode 5 of season 3, press Back: season 3 is open and episode 5 is focused. Play another season first, then open the series again: the last played episode is still used.
- Status: not device tested.

### B-027 Downloads: finished downloads stay in the list after a restart; they play and can be deleted (T-086)

- Expected: every finished download is listed in the Downloads tab and in Settings > Storage, also after the app restarts. "Abspielen" plays it from its file; "Löschen" removes it from the list and its file. A download whose file is gone shows "Datei fehlt" and cannot be played.
- Marker: `val fromList = DoneListLogic.missingFrom(` in `app/src/main/java/com/ipvio/stream/DownloadStore.kt`
- Marker: `if (d.state == Download.STATE_COMPLETED) recordDone(d)` in `app/src/main/java/com/ipvio/stream/DownloadStore.kt`
- Test steps: finish a download, restart the app: it is still listed. Play it from the Downloads tab. Delete it: it disappears, and after a restart it is still gone. An entry whose file was removed by hand shows "Datei fehlt".
- Limit: for HLS downloads, deleting a download the engine no longer knows removes only its playlist from the cache; the segment files may stay until the cache is cleared.
### B-030 Trakt sign-in on the phone: a failed try can be repeated, the reason is named (T-090)

- Expected: a wrong or late paste does not end the sign-in on the TV; "Try again" on the phone page reuses it. A second send after a successful sign-in says "Signed in". The pasted text may be `code|state` or the whole helper page address. The page names the reason.
- Marker: `TraktLogic.checkAttempt(p, returnedState, nowMs)` in `app/src/main/java/com/ipvio/stream/TraktSignIn.kt`
- Marker: `TraktLogic.isTemporaryHttp(r.code)` in `app/src/main/java/com/ipvio/stream/TraktAuth.kt`
- Marker: `fun traktFailure(` in `app/src/main/java/com/ipvio/stream/PhoneImport.kt`
- Test steps: see `docs/tasks/T-090-trakt-sign-in-robustness.md`.
- Status: not device tested.

### B-031 TV guide: the stored guide is there right after a start; it is downloaded only when needed (T-093)

- Expected: after a start the TV guide is shown from the stored copy within about 2 s. The guide file is downloaded again only when the copy is older than 12 h, the guide addresses or the channels changed, or "Reload" is pressed in Settings > Live TV & guide. A failed download keeps the shown guide.
- Marker: `EpgCacheLogic.decide(head, uk, sig, System.currentTimeMillis(), force)` in `app/src/main/java/com/ipvio/stream/Epg.kt`
- Marker: `PlaylistStore.channels, force = true)` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Test steps: 1 to 4 in `docs/tasks/T-093-start-speed-and-live-stability.md`.
- Status: not device tested.

### B-032 Live TV: short drop-outs recover quietly; long sessions keep reconnecting (T-093)

- Expected: the first two errors of a live channel are retried at once with only the loading circle; the "Connection lost" text appears from the third try. Falling behind the live window returns to the live picture without a message. A stream the server ends is reconnected; the limit of 30 counts ends in a row and starts again after a minute of clean playback. Movies and episodes keep the message at the first error.
- Marker: `LiveRecoverLogic.showMessage(liveNow, retries, e.errorCode)` in `app/src/main/java/com/ipvio/stream/PlayerScreen.kt`
- Marker: `LiveRecoverLogic.nextEnds(liveEnds, readySince, System.currentTimeMillis())` in `app/src/main/java/com/ipvio/stream/PlayerScreen.kt`
- Test steps: 6 to 8 in `docs/tasks/T-093-start-speed-and-live-stability.md`.
- Status: not device tested.

### B-033 Start and screen changes: data and screens without waiting (T-093)

- Expected: a new screen is visible from its first frame (70 % opacity, short settle), not faded in from black. Covers, ratings and genre rows from the stored metadata are on the home screen a few seconds after the start, not after up to a minute. Background jobs (genres, search index, movie sources) wait for a running playlist load and run at a lower priority.
- Marker: `Animatable(ThemeMath.SCREEN_ENTER_FROM)` in `app/src/main/java/com/ipvio/stream/Visuals.kt`
- Marker: `LaunchedEffect(MetaRepo.indexReady)` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `awaitListIdle()` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Test steps: 5, 9 and 10 in `docs/tasks/T-093-start-speed-and-live-stability.md`.
- Status: not device tested.

### B-034 The app does not close after the playlist has loaded (T-095)

- Expected: after a cold start the playlist loads and the app stays open (1.5.3 closed with "Unsupported concurrent change during composition"). The diagnostics log still shows the load lines; the "Downloads" sidebar entry still appears when a download exists.
- Marker: `onMain { history = DiagLogic.append(history, now, msg) }` in `app/src/main/java/com/ipvio/stream/Diag.kt`
- Marker: `if (manager == null) startSoon(c)` in `app/src/main/java/com/ipvio/stream/DownloadStore.kt`
- Test steps: see `docs/tasks/T-095-crash-after-playlist-load-1.5.3.md`.
- Status: not device tested.

### B-035 Background work waits while the viewer presses keys (T-096)

- Expected: while the viewer moves through the menus (a key within the last 3 s), the genre detection makes no TMDB requests (at most 30 s per batch, then one batch runs). The home screen takes new genre data over at most every 45 s and only after 8 s without a key, so rows do not change order while they are used. Start jobs (movie sources, search index, genres, sports alerts, Trakt, update check, other playlists) start in a fixed order and each waits for 2 s without a key (at most 60 s). With a stored guide on screen, the guide download waits the same way. On weak devices the genre detection asks 4 titles at once (before 12) with a 400 ms pause.
- Marker: `if (event.action == android.view.KeyEvent.ACTION_DOWN) Calm.onKey()` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Marker: `Calm.await(CalmLogic.QUIET_MS, CalmLogic.PAUSE_MAX_MS)` in `app/src/main/java/com/ipvio/stream/Store.kt`
- Marker: `while (!Calm.isCalm(CalmLogic.HOME_QUIET_MS)) delay(2_000)` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `if (!force && progs.isNotEmpty()) Calm.await()` in `app/src/main/java/com/ipvio/stream/Epg.kt`
- Test steps: see `docs/tasks/T-096-calm-background-and-recomposition.md`.
- Status: not device tested.

### B-036 Picking "Weak device" by hand switches Movies/Series to the grid view (T-097)

- Expected: Settings > General > Device performance: changing to "Weak device" saves the Grid view for Movies and Series once. "Automatic" (also on a weak device) and "Strong device" never change the view; the view can be switched back.
- Marker: `if (DevicePerfLogic.switchesToGrid(was, it))` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Test steps: see `docs/tasks/T-097-weak-device-grid-view.md`.
- Status: not device tested.

### B-037 Categories page of Movies and Series: playlist choice (T-098)

- Expected: with more than one playlist, the categories page shows the "Playlist" pill (checkbox per playlist, same selection as the home screen of the section). A change rebuilds the categories of the page.
- Marker: `if (section != 0 && PlaylistStore.lists.size > 1) SectionPlaylistPill(section)` in `app/src/main/java/com/ipvio/stream/CategoriesScreen.kt`
- Marker: `internal suspend fun catReqFor(ctx: Context, tab: Int): CatReq` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Test steps: see `docs/tasks/T-098-categories-playlist-choice.md`.
- Status: not device tested.

### B-038 The same movie or series in several languages is one card (T-099)

- Expected: rows, "Popular", genres, Top lists, "All", categories and search show a movie or series once, in the app language when it exists. The other languages are on the detail page ("Source" for movies, "Language" for series); the Movies/Series language filter shows the version in the chosen language. Playback never switches the language by itself.
- Marker: `val movies = LangVersions.merge(PrivateCats.filter(moviesAll))` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `val f = inLanguage(ofSource(items, k.source), k.lang)` in `app/src/main/java/com/ipvio/stream/BrowseScreen.kt`
- Marker: `val sameLang = variants.filter { it.lang == lang }` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Test steps: see `docs/tasks/T-099-merge-language-versions.md`.
- Status: not device tested.

### B-039 Reload in the settings shows a live status (T-100)

- Expected: "Reload" in Settings > Playlists shows "Loading playlist" with the phase and progress below the buttons, and "Done" for a few seconds after a load without error. Settings > Diagnostics shows the same status while a load runs; it has no reload button any more (T-102).
- Marker: `PlaylistLoadInline()` in `app/src/main/java/com/ipvio/stream/SettingsHub.kt`
- Test steps: see `docs/tasks/T-100-reload-live-status.md`.
- Status: not device tested.

### B-040 Sports Hub: games find their channel on every channel of the playlist (T-101)

- Expected: the TV guide shows of all channels are compared with the games (before: only about the first 1,200 shows in playlist order). Team names also match in other spellings and languages ("Köln" for "Cologne", "Man Utd", "Muenchen"); at the same start time (within 20 minutes) one clearly named team is enough. The "Now" and "Soon" lists of the Sport tab stay capped as before.
- Marker: `fun collect(channels: List<Item>, progs: (Item) -> List<EpgEntry>, nowSec: Long): List<Slot>` in `app/src/main/java/com/ipvio/stream/SportLogic.kt`
- Marker: `fun matchesAt(g: Game, text: String, startDiffSec: Long?): Boolean` in `app/src/main/java/com/ipvio/stream/SportData.kt`
- Marker: `if (timeOk && showMatches(g, s.prog.title + " " + s.prog.desc, diff))` in `app/src/main/java/com/ipvio/stream/SportWatch.kt`
- Test steps: see `docs/tasks/T-101-sports-hub-channel-matching.md`.
- Status: not device tested.

### B-041 Home: the big preview stays in every title row, smaller title, trailer on (T-103)

- Expected: while the focus is in a movie or series row (also Continue watching, My list, Recently watched), the big preview shows the focused title with a smaller title (64 / 52 / 42 design points), the meta line and up to three description lines. Without TMDB pictures the provider's cover is shown. The trailer plays after 2 s unless "Trailer on the home screen" is switched off. The slideshow at the top keeps its buttons; quick tiles show no preview (Live TV row: see B-042).
- Marker: `BillboardLogic.showsFor(row.key as? String, General.homeClassic)` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `val tsz = BillboardLogic.titleSp(c.title.length)` in `app/src/main/java/com/ipvio/stream/Billboard.kt`
- Marker: `trailerHome = p.getBoolean("trailer_home", true)` in `app/src/main/java/com/ipvio/stream/General.kt`
- Test steps: see `docs/tasks/T-103-home-preview-stage-1.md`.
- Status: not device tested.

### B-042 Home: Live TV in the big preview, muted channel preview (T-104)

- Expected: a channel card of the home "Live TV" row shows LIVE, the channel name, the show running now with time and progress and the next show in the big preview. After 1.5 s of rest the channel plays without sound in the big picture. The preview ends when the focus leaves the channel, when a page opens over the home screen, when the app goes to the background and before the full player starts. No preview with "Weak device".
- Marker: `LivePreview(it0, liveOn, Modifier.fillMaxSize())` in `app/src/main/java/com/ipvio/stream/Billboard.kt`
- Marker: `LivePreviewHub.stopNow()` in `app/src/main/java/com/ipvio/stream/MainActivity.kt`
- Marker: `.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)` in `app/src/main/java/com/ipvio/stream/LivePreview.kt`
- Marker: `T-104: marks the big preview like the title cards` in `app/src/main/java/com/ipvio/stream/HomeParts.kt`
- Test steps: see `docs/tasks/T-104-home-preview-stage-2-live.md`.
- Status: not device tested.

### B-043 Home Live TV cards show the last picture seen of the channel (T-105)

- Expected: after a live channel played for 15 s (and every 2 minutes, and 3 s after the home preview shows a picture), a small still picture is stored in the cache; the channel's card in the home "Live TV" row and the big preview show it. Without one the logo is shown, as before. Black pictures are not kept.
- Marker: `if (sv != null && player.isPlaying) runCatching { LiveStills.captureSurface(ctx, sv, cur.itemId) }` in `app/src/main/java/com/ipvio/stream/PlayerScreen.kt`
- Marker: `val still = remember(item.id, LiveStills.version, General.homeClassic) { if (General.homeClassic) null else LiveStills.model(ctx, item) }` in `app/src/main/java/com/ipvio/stream/HomeParts.kt`
- Test steps: see `docs/tasks/T-105-live-stills.md`.
- Status: not device tested.

### B-044 Settings > View: home screen "Big preview" or "Classic" (T-106)

- Expected: Settings > View, tab "Start page", offers "Start page: Big preview / Classic"; in the live preview of that tab the home shows the big preview with a sample movie so the choice is visible at once. "Big preview" (default) is the home screen of B-041 to B-043. "Classic" restores the earlier preview: bigger title (84 / 66 / 54), two description lines, no preview in Continue watching, My list, Recently watched and the Live TV row, no live preview, the logo on the live cards. "Trailer on the home screen" stays its own switch.
- Marker: `Chips(listOf("Große Vorschau", "Klassisch"), if (General.homeClassic) 1 else 0, hHome)` in `app/src/main/java/com/ipvio/stream/ViewSettings.kt`
- Marker: `if (item.kind == Kind.LIVE && !BillboardLogic.liveInPreview(General.homeClassic)) return` in `app/src/main/java/com/ipvio/stream/Billboard.kt`
- Marker: `homeClassic = p.getBoolean("home_classic", false)` in `app/src/main/java/com/ipvio/stream/General.kt`
- Test steps: see `docs/tasks/T-106-classic-home-choice.md`.
- Status: not device tested.

### B-045 Home: first view with the Live TV row under the big picture, calm trailer (T-107)

- Expected: in "Big preview" the Home start page shows the big picture (title of the big preview, meta line, description, buttons) with the Live TV row directly below; there are no quick tiles (Classic keeps them). The home trailer fills the screen, centred. Classic is unchanged. While the home trailer is on the screen and no key is pressed for 3 s, rows, info and sidebar fade out; "Watch now" and "Stop trailer" stay (Left/Right choose, OK activates); any other key brings everything back.
- Marker: `for (blockId in BillboardLogic.homeOrder(HomeLayout.order, General.homeClassic)) {` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `if (bbTab) CalmButtons(calmA,` in `app/src/main/java/com/ipvio/stream/HomeScreen.kt`
- Marker: `var trailerStopped by mutableStateOf(false)` in `app/src/main/java/com/ipvio/stream/Billboard.kt`
- Test steps: see `docs/tasks/T-107-home-first-view-and-calm-trailer.md`.
- Status: not device tested.

