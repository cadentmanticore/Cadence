# Cadence 7

## Build the APK
Put the contents of this folder at the root of your repository and push. `.github/workflows/build.yml`
runs the tests and builds `Cadence-<run>.apk`. (If you commit the whole project with this folder as
`cadence/`, use the workflow in the project root instead.)

## Resonance server (`cadence-server/`)
Accounts, friends, rooms, chat and sync. It needs one thing: `DATABASE_URL` (Neon, Supabase or Prisma
Postgres free tiers work). Tables are created on first use.

1. Create a Postgres database and copy its connection string (with `sslmode=require`).
2. Deploy the folder to Koyeb or SnapDeploy with the included `Dockerfile`, set `DATABASE_URL`, port 3000.
3. Health check path: `/api/health` (point Healthchecks.io or Uptime Kuma at it).
4. In the app open Resonance, enter the server address and create an account.

## What needs your own keys
Spotify catalogue (client id and secret), Musixmatch lyrics, DeepL, the AI providers, Discord webhook,
Last.fm and ListenBrainz. All are entered in Settings.

## Not included
- Direct streaming or decryption from Spotify, Apple Music, Deezer, Tidal, Qobuz and Amazon Music.
  These are DRM protected. Their songs (catalogue search and playlist links) are matched and played
  from YouTube Music.
- Telegram (TDLib), Echo Music, DabMusic, Canvas, Lyprio (private signing key), SONOS/Sendspin/Music
  Assistant/FCast specific casting, Discord user-token Rich Presence, and OAuth-based cloud APIs.
  Cloud backup uses Android's file providers (Drive, OneDrive, Dropbox) or WebDAV (Nextcloud).

GPL-3.0, like the original.
