# T-101 – Sports Hub: games find their channel more often

Branch `claude/vibrant-maxwell-i5k4ic`. Maintainer's request (1 Dec 2026, in German): the channel matching in the Sports Hub does not work perfectly yet; a game often runs on a channel, but the Sports Hub does not show it.

## Analysis (code reading; nothing measured on a device)
A game gets its channel from (1) a channel chosen by hand, (2) a TV guide show around its start time that names both teams, (3) a channel name that names both teams (`SportWatch.resolve`, `SportTab`). Causes found:

1. **Only the first few dozen sports channels were compared.** `SportLogic.slots` stopped collecting after 1,200 shows (`limit * 2`) in playlist order, and kept only the 600 earliest upcoming shows. With 48 hours of guide, a sports channel has about 20 to 40 shows, so only the first 30 to 60 sports channels were looked at. A game on a channel further down the playlist never found its channel. The same cut list was used for the matching in the Sports Hub and in the Sport tab. This is the most likely cause.
2. **Team names had to appear exactly as ESPN writes them**, both of them, as whole words. ESPN uses English names; guides of German and other providers write "1. FC Köln", "Bayern München", "Man Utd", "Muenchen". Short ESPN names ("Cologne") did not match the guide ("Köln").
3. **Shows that name only one team** ("Live: Borussia Dortmund", "Bundesliga: Dortmund empfängt …" with the other team only in the description, or cut) did not match, even at the exact kick-off time.

Not changed (limits that stay):
- Only the XMLTV guide is used. Channels whose program comes only from the provider's short EPG (no XMLTV) still cannot be matched by their program.
- A "conference" show (several games) still does not match a single game.
- The stored favorite team keys (`SportData.norm`, `ipvio_sportfavs`) are unchanged; the new folding is used for matching only.

## Change
| File | Change | Cause |
|---|---|---|
| `SportLogic.kt` | `collect`: every sports show of every channel (no cut); `current`: drops ended shows once a minute; `display`: sorted and capped lists for the screen (as before). `slots` keeps its old result for the display | 1 |
| `SportHub.kt` | Collects all shows when the list or the guide changes, again every 30 minutes; once a minute only `current` | 1 |
| `SportTab.kt` | Same; the display lists stay capped at 600, the matching uses all shows | 1 |
| `SportWatch.kt` | Shows sorted by start; a game looks only at the shows in its time window (keeps the hub fast with all shows); passes the start difference | 1, 3 |
| `SportMatchLogic.kt` (new) | Folding (accents, ß, ae/oe/ue), core name without club words ("1. FC Köln" → "koln"), other names of cities and teams (Köln/Cologne, München/Munich, Man Utd, PSG, Spurs, BVB, …), one clearly named team is enough when the show starts within 20 minutes of the game | 2, 3 |
| `SportData.kt` | `matchesAt` uses `SportMatchLogic`; `matches` stays for channel names (both teams needed) | 2, 3 |

## Risks
- **More shows in memory**: one small object per sports show of the next 36 hours (the guide window). With 1,000 sports channels about 30,000 objects.
- **Collecting** reads every program once when the guide or the list changes and every 30 minutes, off the main thread.
- **Wrong channel**: one named team at the same start time can match a show about the team (for example a pre-match show that starts at kick-off). Generic words ("Real", "City", "United") never count alone.
- **New names in the guide** need a new alias entry; the list covers the most common German, Italian, Spanish and English forms.

## Tests
- New `SportMatchLogicTest` (8 tests): German city names, ae/oe/ue spellings, short forms, one team only at the same start time, generic words, another game of the league does not match, core names, folding. Passed here.
- New `SportSlotsTest` (3 tests): shows of the 95th sports channel are collected (before: cut after 40 channels), ended shows are dropped, the display stays capped. Passed here together with the existing `SportLogicTest` (2), compiled with a small stub of `Item` and `Kind` because `Models.kt` pulls in Android classes.
- Existing `SportLogicTest.eventsAndSlots` (display result of `slots`) unchanged.

Not run: Gradle build, device test.

## Device test steps
1. Playlist with many sports channels (for example a provider with 200+ "Sport" channels) and a TV guide. Sports Hub, a game today whose channel is far down the channel list: the game card shows a channel ("Watch Live").
2. A Bundesliga game: "1. FC Köln – Bayern München" in the guide, ESPN "FC Cologne – Bayern Munich": the channel is found.
3. Premier League: guide "Man Utd v Spurs": the game Manchester United – Tottenham Hotspur finds the channel.
4. A guide show that names only one team at kick-off time ("Live: Borussia Dortmund"): the channel is found. A show about Dortmund three hours earlier does not count.
5. Two games of the same league at the same time: each game gets its own channel, not the other's.
6. Sport tab (menu "Sport"): "Now" and "Soon" lists look as before; the games below show channels for games on channels far down the list.
7. Scroll through the Sports Hub with many games: smooth (no stutter when the minute update comes).
8. Favorite teams (stars) are still there after the update.

## Status
Implemented, not built, not device tested. Behaviour register B-040.
