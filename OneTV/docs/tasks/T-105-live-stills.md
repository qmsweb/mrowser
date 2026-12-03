# T-105 – Still pictures on the home Live TV cards (stage 3 of 3)

Branch `claude/vibrant-maxwell-i5k4ic` (from `dev` 634173e). Maintainer's request (1 Dec 2026): the "Recent Live TV" cards show a picture of the channel. Decision: the last picture seen (a real picture of every channel would need one connection per channel, which many providers block); the logo when there is none.

## Change
| File | Change |
|---|---|
| `LiveStillLogic.kt` (new) | Size 320×180, JPEG 72, first still after 15 s of a channel, then every 2 minutes, at most 200 files (oldest go first), file name = SHA-1 of the channel id, black or flat pictures are not kept |
| `LiveStills.kt` (new) | Copies the picture from the player's SurfaceView (`PixelCopy`, API 24+) or the home preview's TextureView, writes it to `cache/live_stills/` in the background (temporary file, then rename), keeps an index, gives the image request (the time written is part of the cache key, so a new still replaces the old one) |
| `PlayerScreen.kt` | Keeps a reference to its `PlayerView`; while a live channel plays (not catch-up), copies a still after 15 s and every 2 minutes. Playback itself is not touched |
| `LivePreview.kt` | Copies a still 3 s after the home preview shows a picture |
| `HomeParts.kt` | `ChannelNowCard` shows the still (16:9, LIVE badge, favorite star) instead of the logo when one exists |
| `Billboard.kt` | The big preview shows the still until the live preview plays, otherwise the logo |

No new UI text ("LIVE" exists), no setting, no new dependency. The files are a new cache in the cache folder: Android may delete them at any time, then the logo is shown as before. Not part of the backup.

## Risks
- **Protected area**: `PlayerScreen.kt` gets a small addition (a view reference and a timer that copies the picture). A copy runs on the main thread's callback and is a GPU copy of a 320×180 picture every 2 minutes; the compression runs in the background.
- **Protected surfaces** (DRM) and tunneled playback (setting "Tunneled playback") give no picture; then no still is kept (black pictures are dropped).
- **Profiles share the stills** (they are per channel, not per profile). The cards only show channels of the profile's own favorites and history.
- **Storage**: at most 200 × about 15 KB.

## Tests
`LiveStillLogicTest` (5 tests) passed here. Syntax check of the changed files: no errors. Picture copy and cards can only be tested on a device. Not built, not device tested.

## Device test steps
1. Watch a live channel for at least 20 s, go back to Home: the channel's card in "Live TV" shows a picture of the channel with a LIVE badge.
2. Watch another channel for a short time (under 15 s): its card still shows the logo (no still yet).
3. Rest on a card at Home until the muted preview plays, wait 5 s, move on and back: the card shows the newer picture.
4. Big preview of a channel with a still: the still is shown until the preview plays (instead of the logo).
5. A channel that shows only black at the moment of the copy: no black card (logo or the older still stays).
6. Settings > Player > Tunneled playback on (if available): no crash; stills may not be taken.
7. Live TV and the player work as before: zapping, the channel list, catch-up.

## Status
Implemented, not built, not device tested. Behaviour register B-043.
