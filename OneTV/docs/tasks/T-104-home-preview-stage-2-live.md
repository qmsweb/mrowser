# T-104 – Home screen: Live TV in the big preview with a muted channel preview (stage 2 of 3)

Branch `claude/vibrant-maxwell-i5k4ic`, after T-103 (stage 1). Maintainer's request (1 Dec 2026, in German): when a channel of "Recent Live TV" is selected, the big preview shows it like a movie, and a preview of the channel plays in the big picture. Decisions: muted; one pull request per stage, stage 2 right after stage 1 (both tested together).

## Analysis
- The home Live TV row (`chnow`: favorite and recently watched channels, otherwise the first channels) uses `ChannelNowCard`. It did not report its focus to the big preview, `Billboard.mark` ignored live channels, and the row was in the list of rows without preview.
- A second, slim player exists for the multi view (`DualView.SecondStream`); its setup (data sources with host failover, `openStream`, Stalker resolve) is reused.
- Many providers allow one connection per login, so the preview must end before the full player opens its stream. The home screen is not composed while something plays (`HomeKeepLogic.homeIsBase`), so leaving it releases the preview; `MainActivity.start` also stops it first.

## Change
| File | Change |
|---|---|
| `LivePreview.kt` (new) | `LivePreview`: own ExoPlayer, starts after 1.5 s of rest, audio track off and volume 0, at most 720p and 4 Mbit/s, small buffer, TextureView (gradients and text are drawn over it), fades in with the first frame, ends silently on errors, on pause of the app, when the channel changes or the preview is no longer active. `LivePreviewHub.stopNow()` for the full player |
| `Billboard.kt` | Live channels mark the preview; the big picture shows the channel logo where the video will be and the preview on top; `LiveBillboardInfo`: LIVE (and quality), channel name, show running now with time and progress, two lines of its description, next show |
| `BillboardLogic.kt` | The Live TV row shows the preview; preview delay and limits; show progress |
| `HomeScreen.kt` | The live preview runs only while the big picture is fully shown and the home screen is not hidden under a page |
| `HomeParts.kt` | `ChannelNowCard` reports its focus to the preview (`billboardFocus`) |
| `MainActivity.kt` | `start` stops the preview before the full player starts |

No new UI text ("LIVE" and "Next" exist), no stored data, no new dependency, no setting. No preview with "Weak device" (no big preview there at all).

## Risks
- **Connections**: the preview is a connection to the provider. With a one-connection provider and another device watching at the same time, the preview fails silently (logo stays). Starting the full player stops the preview first; if a provider is slow to free the connection, the first start can fail once and the player's normal retry takes over (not tested).
- **Data and load**: a muted 720p stream while resting on a channel. Ends when the focus leaves the channel.
- **TextureView** costs a bit more GPU than a SurfaceView; the preview is limited to 720p.
- **Player core not touched**: `PlayerScreen.kt` is unchanged; only its `openStream` helper is used, as `DualView` does.

## Tests
`BillboardLogicTest` (9 tests, 3 new) passed here. Syntax check of the changed files: no errors. The player part can only be tested on a device. Not built, not device tested.

## Device test steps
1. Home: move to the "Live TV" row: the big preview shows LIVE, the channel name, the show running now with time and progress bar, the next show.
2. Rest 1.5 s on a channel: the channel plays without sound in the big picture (fades in). Move to the next channel: the preview changes to it after 1.5 s.
3. Press OK on the channel while the preview plays: the full player starts with sound (no "connection" error). Back: home, the preview starts again after 1.5 s.
4. Leave the preview running and open Settings, a detail page, Search, or press Home on the remote: the preview stops (no sound, no network use). Back: it starts again.
5. A channel without guide data: LIVE and the channel name only; the preview still plays.
6. A channel that does not play: the logo stays, no error message.
7. Move from the live row to a movie row: the movie preview and trailer work as before.
8. "Weak device": no big preview and no live preview.
9. Provider with one connection: a device watching another stream, rest on a channel at home: no preview, no crash.

## Status
Implemented, not built, not device tested. Behaviour register B-042.
