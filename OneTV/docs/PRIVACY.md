# Privacy

IPVIO Stream is a free, open-source (GPL-3.0) IPTV player for Android TV, Google TV and Fire TV. It has no accounts of its own and no server of its own. The developer does not receive your data, and the app has no analytics or advertising.

## What stays on your device

Playlists and their login data, favorites, watch history, settings and API keys are stored on your device only. Playlist addresses with their login data are encrypted with the Android keystore where the device has one. A backup file is only created when you ask for it, and you choose where it goes (a file, your phone, or your own Google Drive if you turn that on).

## Trakt (optional)

IPVIO Stream uses Trakt but is not endorsed or certified by Trakt.

Connecting Trakt is optional and off until you do it in *Settings > Import & Trakt*.

- **What the app reads:** your watched movies and episodes and your watchlist. **It only reads. It never changes your Trakt account.**
- **What it does with it:** the titles are matched with your playlist on the device. Matches get a watched mark and appear in two categories named "Trakt" in Movies and Series. Nothing is sent anywhere except to Trakt.
- **The sign-in:** you sign in at trakt.tv on your phone (PKCE, no password and no client secret in the app). Trakt sends the phone to a static page at `https://emrodev.github.io/IPVIO-Stream/trakt-callback/`. The page only shows a one-time code and stores or sends nothing. The code can only be exchanged with a secret that never leaves your TV.
- **What is stored:** the access and refresh token, encrypted with the Android keystore. If the device has no keystore, nothing is stored and the sign-in is refused. The tokens are not part of the app's backup file.
- **Disconnecting:** *Settings > Import & Trakt > Disconnect* revokes the token at Trakt, deletes it from the device and removes the two Trakt categories. You can also remove the app at any time in your Trakt account settings.
- **Update interval:** the app reads Trakt at app start, at most as often as you set under "Automatically sync", and when you tap "Sync now".

## Other services

Metadata services (TMDB, OMDb, subtitle services) are only used with keys you enter yourself, and receive the titles you look up. Your playlist provider receives the requests needed to play and list content. The app checks GitHub for updates.

## Contact

Questions and bug reports: https://github.com/Emrodev/IPVIO-Stream/issues
