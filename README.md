# Cadence 1.00 (Android)

## Build
Push to GitHub: the existing workflow runs the tests and builds the APK.
Locally: JDK 17, Android SDK 35, Gradle 8.11.1, then `gradle testDebugUnitTest assembleRelease`.

Optional repository settings: variable `CADENCE_SERVER_URL`; secrets `CADENCE_KEYSTORE_BASE64`, `CADENCE_KEYSTORE_PASSWORD`,
`CADENCE_KEY_ALIAS`, `CADENCE_KEY_PASSWORD`. Without the secrets the APK uses a temporary debug key and will not install
over a copy signed with your own key.

## New in 2.00
- Accounts hub (top right): Cadence, YouTube Music, GitHub, Spotify, Last.fm, Discord.
- Notification inbox with owner broadcast and pings (needs cadence-server 2.00).
- Your taste (Settings > Music sources): queue style, variety, region, artists, never-play list.
- Queues are rebuilt each time and follow the energy of the song (estimated from titles, not audio analysis).
- Search "All" lists every kind of result; ringtone, hour-loop and similar bait is filtered out.
- Console colours, app background colour, community requests, discovery, security and data screens.

### Your server as the default
Commit `server.json` (`{"url":"https://your.address"}`) to the root of this repository, or type `server publish <url>`
in the app console as owner. Builds bake that address in, and installed apps refresh it from GitHub.

## New in 1.10
- **Theme follows the song.** Colour comes from the cover and glides between songs. With nothing playing it uses your
  wallpaper (Android 12+) or a colour for the time of day. Settings > Appearance.
- **Beat studio** (Settings > Sound): presets, beat punch, sub harmonics, 10-band parametric EQ with response curve, dithered output.
- **Emoji**: about 80 animated Cadence emoji, tabs, search, recents, tap-to-burst large emoji.
- **Resonance**: typing, unread badges, polls, events, voice rooms, stages with raise-hand, email-code sign-in, server console.
- **Nearby** (Settings > Together): listen together on one Wi-Fi or hotspot with an 8-character code.
  Each phone streams the song itself, so it saves server quota but online songs still need internet or a cached copy.

Voice needs a server with a LiveKit key. It joins muted and the music ducks while someone else talks.
Android only; there is no desktop or web client.

## New in 1.00
Version re-baselined from 1.10; everything in 1.10 is still here. Because 1.00 is a lower number, the in-app updater will not
offer it to 1.10 installs: install the APK by hand (it installs over 1.10 when signed with the same key).

- Console: `server help` sets up, finds, verifies and publishes Cadence servers; `node on` offers this phone as an Always-On node.
- Pair with a self-hosted server by scanning its QR code. Live updates use WebSocket, SSE, long polling, then polling.
- Several Cadence accounts on one phone, passkeys, per network quality limits, source rotation when rate limited.
- Nerd stats moved to Settings → Player.
