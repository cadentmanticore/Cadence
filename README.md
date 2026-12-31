# Cadence 1.10 (Android)

## Build
Push to GitHub: the existing workflow runs the tests and builds the APK.
Locally: JDK 17, Android SDK 35, Gradle 8.11.1, then `gradle testDebugUnitTest assembleRelease`.

Optional repository settings: variable `CADENCE_SERVER_URL`; secrets `CADENCE_KEYSTORE_BASE64`, `CADENCE_KEYSTORE_PASSWORD`,
`CADENCE_KEY_ALIAS`, `CADENCE_KEY_PASSWORD`. Without the secrets the APK uses a temporary debug key and will not install
over a copy signed with your own key.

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
