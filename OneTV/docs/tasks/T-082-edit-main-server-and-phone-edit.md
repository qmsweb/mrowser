# T-082 – Edit the main server of a playlist; edit playlists on the phone

## Goal

- On the TV, the edit dialog of a playlist lets the user change the main server address (M3U address, or Xtream
  server, user and password). Only backup servers can be changed there today.
- When the address changes, the settings of the playlist are kept: name, content mode, refresh plan, backup servers,
  "shown additionally" state, sublist selection and the user-agent option.
- A button "Edit with phone" (Edit with phone) next to "Add another playlist", "Reload active playlist"
  and "Reload playlist from scratch". It opens a phone page that lists all playlists and lets the user edit name,
  main server, backup servers and content mode.
- Phone access uses the existing 4-digit code only (maintainer decision, 28 Nov 2026).

Maintainer decisions (28 Nov 2026, in chat): the 4-digit code is enough on the phone page; settings are carried over
when the address changes; everything is done in one task.

## Changes

- `app/src/main/java/com/ipvio/stream/PlaylistStore.kt`: `replaceAddress` and `replaceAddressAsync`. Checks the new address
  (downloads and caches its list), then moves the settings of the old address (content mode, refresh plan, backup servers,
  shown state, user-agent option, sublists) and removes the old files. Needed for the address change.
- `app/src/main/java/com/ipvio/stream/PlaylistEditDialog.kt`: address field ("Playlist address") and its check; the change is
  applied through `replaceAddressAsync`. Needed on the TV.
- `app/src/main/java/com/ipvio/stream/PhoneEdit.kt` (new): the bridge to the TV (`PhoneEditBridge`, `phoneEditBridge`) and the TV
  dialog `PhoneEditDialog` (address and code of the phone page).
- `app/src/main/java/com/ipvio/stream/PhoneImport.kt`: new property `playlistEdit` and the routes `GET /edit`, `POST /edit`,
  `POST /edit/save`. Existing routes are not changed. Needed for the phone page.
- `app/src/main/java/com/ipvio/stream/SettingsHub.kt`: button "Edit with phone" next to "Add another playlist", "Reload active
  playlist" and "Reload playlist from scratch", and the dialog host. Needed for the entry point.
- `app/src/main/java/com/ipvio/stream/DictT082.kt` (new) and `Lang.kt` (registration): texts of the new dialog and messages.
  Only English is written; other languages show English until translated.
- `app/src/main/java/com/ipvio/stream/PhoneEditLogic.kt` (new): pure logic (form parsing, checks, pages), no Android imports.
- `app/src/test/java/com/ipvio/stream/PhoneEditLogicTest.kt` (new): tests of the pure logic (checks, escaping, code field,
  backup fields only for Xtream).
- `docs/BEHAVIOUR-REGISTER.md` (B-021, B-022), `docs/FEATURES.md`, `docs/SECURITY.md` (item 6), `CHANGELOG.md`.

## Not changed

- SharedPreferences names and keys (`ipvio_plmode`, `ipvio_plrefresh`, backup keys, `lists`/`lists_enc`) keep their
  names. Only values for an address change are written; keys that include the address are moved, not renamed.
- Stored file names and cache format (`pl_*.bin`, `pl_*.m3u.gz`, `VERSION` of `PlaylistCacheIO`). Files of the old
  address are removed only after the settings are stored under the new address.
- Phone-remote routes that exist today (`/r`, `/b/CODE`, `/listimport`, `/restore`, `/backup`, `/trakt`) keep their
  paths and parameters. New routes are added; no existing route changes.
- Player and IPTV core (`PlayerScreen.kt`, playlist sources, EPG). Only the playlist list and its address change.
- UI strings: German texts used as dictionary keys stay. New labels are added as dictionary rows in English and the
  other dictionary languages.

## Acceptance criteria

1. In the edit dialog of an M3U playlist, the address can be changed and "Übernehmen" stores it. Invalid or empty
   addresses are refused with a message and nothing changes.
2. In the edit dialog of an Xtream playlist, server, user and password can be changed; the change is stored only after
   a successful check (the list loads or the server answers).
3. After an address change, name, content mode, refresh plan, backup servers, "shown additionally" state and the
   user-agent option are the same as before.
4. After an address change of the active playlist, the list is loaded from the new address and shown.
5. No playlist data is removed when the new address fails: the old entry stays as it was.
6. The phone page lists all playlists. Name, main server, backup servers and content mode can be changed and saved
   with the 4-digit code.
7. The phone page is reached from "Edit with phone" at "Add another playlist", "Reload active playlist"
   and "Reload playlist from scratch".
8. Wrong code: the phone page refuses the change (the existing code check and retry limit apply).
9. Existing phone routes (`/r`, `/b/CODE`, `/listimport`, `/restore`, `/backup`, `/trakt`) work as before.
10. `.claude/scripts/behaviour-check.sh` passes, and the register entries for the playlist edit and the phone remote
    are checked.
11. A unit test for the pure logic (address validation and settings carry-over) in `app/src/test/`.

## Risks

- **Data loss on address change:** the carry-over must be complete before the old entry is removed. Mitigation: store
  the new entry first, then remove the old files. Device test needed (criterion 3, 5).
- **Phone page over plain HTTP on the local network:** a 4-digit code is weak against guessing; the phone page can now
  change playlist addresses. Known open item in `CLAUDE.md` section 10. Maintainer accepted the 4-digit code for this
  task (28 Nov 2026). Mitigation: existing failure counter and lock of the phone page; docs state the limit.
- **Phone-remote routes are protected** (`CLAUDE.md` section 5): new routes only, no change to existing ones.
- **Secrets:** Xtream passwords are part of the address. They must not be written to logs or to the phone page in clear
  text beyond what the edit form needs (to be decided in PLAN).
- **Xtream backup servers** are stored per address key: they move with the address change.
- **Device-only behaviour:** the dialog focus, the phone page and the reload flow cannot be tested here (no Gradle, no
  device). Test steps go into the pull request.

## Documentation

- `docs/FEATURES.md`: playlist address change and phone editing.
- `docs/SECURITY.md`: phone page now allows changing playlist addresses; code-only access stated as a maintainer decision.
- `docs/BEHAVIOUR-REGISTER.md`: new entries with markers and device test steps.
- `CHANGELOG.md`: entry under "Unreleased" (user-facing wording, no task IDs in release notes).

## Test results

- Behaviour check (`.claude/scripts/behaviour-check.sh`): run, 41 markers, 0 missing
- Unit tests: `PhoneEditLogicTest` 10/10 passed (JUnit 4.13.2 with the Kotlin 2.0.21 compiler from the Gradle install; run on the pure logic files and their package dependencies)
- Syntax check of the changed Android files (`PhoneEdit.kt`, `PhoneImport.kt`, `PlaylistEditDialog.kt`, `SettingsHub.kt`, `PlaylistStore.kt`, `DictT082.kt`): no parse errors. Type check not possible without the Android SDK.
- Device tests: not run (test steps are in the register entries B-021 and B-022)

## Stalker portals (added 28 Nov 2026)

The phone send page takes a Stalker portal (portal address, MAC address, optional serial number and device IDs), and the phone edit page edits Stalker playlists with their own fields. Stored address format unchanged (`stalker:` + portal + `#mac=`). JVM tests `PhoneEditLogicTest` 14/14 passed.

## Follow-up (29 Nov 2026, T-083)

- Stalker in the TV edit window (own fields); diagnostics lines in the in-app log; Stalker EPG probe (diagnostics only). See B-023.
- Open: Stalker EPG display and catch-up (needs the probe answer from a real portal).

## Status

implemented, not device tested (28 Nov 2026). Needs the maintainer's build and device steps (B-021, B-022).

Needs maintainer approval before implementation.
Maintainer approval given in chat on 28 Nov 2026 ("Code reicht", "Einstellungen übernehmen", "Alles gleich").
