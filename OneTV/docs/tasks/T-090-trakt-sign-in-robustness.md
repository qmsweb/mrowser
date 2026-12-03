# T-090: Trakt sign-in on the phone fails with "The sign-in was not accepted" for other users

Status: **implemented, not built, not device tested** (30 Nov 2026). Maintainer's request: "build it again with an easier setup", without a new secret or Trakt ID.

## Problem

Two users on 1.5.2 get "The sign-in was not accepted. Start again from the TV page." on the phone page. For the maintainer it works. The message was one text for four different causes, and nothing was logged. The cause for the two users is **not confirmed**: no code path depends on the account or the device.

## What was found in the code (read, not run against Trakt)

- `TraktSignIn.finish` used the open attempt up on every try. A typing mistake, a busy Trakt or a lost connection ended the attempt, so the next send showed the same "not accepted".
- A second send (double tap, back and send again) found no attempt and answered "not accepted", even when the first send had worked.
- Every HTTP answer other than 2xx from Trakt (403, 429, 5xx too) became "not accepted". Nothing was written to the log.
- The pasted text had to be exactly `code|state`. Spaces, quotes or the whole page address failed.

## Changes

- `TraktLogic.kt`: `parseCallback` ignores spaces, quotes, invisible characters, and accepts the whole helper page address (`?code=...&state=...`); only text with both parts is accepted. New `checkAttempt` (none / expired / wrong state / ok) and `isTemporaryHttp` (429 and 5xx).
- `TraktSignIn.kt`: the attempt stays open until the sign-in worked or ran out (10 minutes); sends are handled one after the other; a send after a finished sign-in answers OK; one log line per send.
- `TraktAuth.kt`: three new outcomes (`NO_ATTEMPT`, `EXPIRED`, `WRONG_STATE`); one more try after a lost connection; 429 and 5xx count as "busy" (`NETWORK`), not as a refusal; Accept and `trakt-api-*` headers; log lines with the HTTP status only (no code, token or body).
- `PhoneImport.kt`: one text per case on the phone page, a "Try again" link that reuses the open attempt, the send button is disabled after the first tap.
- Not changed: client ID, redirect page, token storage, routes, sync.

## Tests

- `TraktLogicTest`: 17/17 on the JVM (Kotlin 2.0.21 compiler bundled with Gradle 8.14.3, JUnit 4.13.2); four new tests.
- Syntax check of `TraktAuth.kt`, `TraktSignIn.kt`, `PhoneImport.kt`: no syntax errors. Not run: Gradle, type check of the Android files, device test, a real sign-in.

## Device test steps (maintainer)

1. Settings > Import & Trakt > "Mit Trakt verbinden"; on the phone open the address, enter the TV code, sign in at Trakt, paste the text, tap once: "Signed in to Trakt".
2. Same, but tap "Send to TV" twice quickly: the page says "Signed in", not "not accepted".
3. Paste the whole address of the helper page instead of `code|state`: works.
4. Paste a wrong text (change one letter of the state): "belongs to an older sign-in" and "Try again"; "Try again", sign in once more, paste the new text: works without going back to the TV.
5. Use a second Trakt account (not the one that owns the app) on the release APK.
6. Settings > Diagnostics > Log: lines "Trakt sign-in: ..." with a result; ask the two users to send them after a failed try (VPN or custom DNS on? which phone?).

## Open

- The real cause for the two users is still unknown. If the log shows "Trakt answered HTTP 4xx", the next step is the Trakt app settings (redirect address, PKCE) or a block of their network by Trakt.
- Needs a new release: the two users still run 1.5.2.

## Release check 1.5.3: translations and signature (30 Nov 2026)

- **Translations.** Compared every text added since 1.5.2: 34 rows needed work. 32 rows from T-082 to T-084 had real text only in German and English (the other columns repeated English). Two texts had no row (the "file is missing" label of a download, the instruction on the phone-edit screen). `DictRel153.kt` holds the English rows and one block per language (tr, bs, hr, sr, es, fr, it, nl, ar, pl, zh, pt), registered in `Lang.kt`. The row "Device ID 2 (optional)" was removed from `DictT082.kt`: it was later in the load order than `DictK.kt` and replaced the existing translations with English. `DictRel153Test` 5/5 and all 41 dictionary tests pass on the JVM. Translations are drafts. The Trakt phone pages stay English only, like the other phone pages that have no language switch.
- **Signature.** The certificate (v2 signing block) of the published APKs 1.4.3, 1.4.8, 1.4.9, 1.5.0, 1.5.1 and 1.5.2 is the same one: SHA-256 `e447a64b67fa17ad8caf0372e93e8b52fc9809b9e4c17c75e8477538ebe8b560`, the digest `release.yml` demands ("Refuse a signing certificate other than the published one"). The release job stops when the new APK has another certificate. Not checked here: the new 1.5.3 build itself (the job checks it).
