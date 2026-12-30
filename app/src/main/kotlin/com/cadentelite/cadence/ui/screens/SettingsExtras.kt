package com.cadentelite.cadence.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cadentelite.cadence.security.AppLock
import com.cadentelite.cadence.settings.*
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.TextPrompt
import kotlinx.coroutines.launch

private val EQ_HZ = listOf("31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz")
val studioPresets: Map<String, List<Float>> = linkedMapOf(
    "Flat" to List(10) { 0f },
    "Warm" to listOf(3f, 3f, 2f, 1f, 0f, -0.5f, -1f, -1.5f, -2f, -2f),
    "Bass head" to listOf(7f, 6f, 4.5f, 2f, 0f, 0f, 0f, 0.5f, 1f, 1f),
    "Vocal focus" to listOf(-3f, -2f, -1f, 0.5f, 2f, 3.5f, 3.5f, 2f, 0f, -1f),
    "Air" to listOf(0f, 0f, 0f, -0.5f, 0f, 0.5f, 1.5f, 3f, 4.5f, 5f),
    "V shape" to listOf(5f, 4f, 2f, -1f, -2.5f, -2.5f, -1f, 2f, 4f, 5f),
    "Podcast" to listOf(-6f, -4f, -1f, 1f, 2f, 3f, 3f, 1f, -1f, -3f),
    "Late night" to listOf(-4f, -3f, -1f, 0f, 1f, 2f, 1.5f, 0f, -1f, -2f),
)

private val db: (Float) -> String = { if (it == 0f) "0 dB" else "%+.1f dB".format(it) }
private val off: (Float) -> String = { if (it == 0f) "Off" else "${(it * 100).toInt()}%" }

/** Settings for everything new in Cadence 7. */
val extraEntries: List<Entry> = buildList {
    // Home
    add(choice("layout", "Home screen", "Logo in the corner", HomeLogo.entries, { it.label }, "cadence brand name", get = { it.homeLogo }) { copy(extra = extra.copy(homeLogo = it)) })
    add(toggle("layout", "Home screen", "Show greeting", get = { it.homeGreeting }) { copy(extra = extra.copy(homeGreeting = it)) })
    add(slider("layout", "Home screen", "Quick picks rows", 2f..6f, whole, "suggestions", steps = 3, get = { it.quickPickRows.toFloat() }) { copy(extra = extra.copy(quickPickRows = it.toInt())) })
    add(choice("layout", "Home screen", "Charts from", ChartSource.entries, { it.label }, "trending apple deezer", get = { it.chartSource }) { copy(extra = extra.copy(chartSource = it)) })
    add(slider("layout", "Home screen", "Chart length", 10f..50f, whole, "trending", steps = 7, live = false, get = { it.chartCount.toFloat() }) { copy(extra = extra.copy(chartCount = it.toInt())) })
    add(slider("layout", "Home screen", "“Similar to” shelves", 0f..5f, whole, "recommendations", steps = 4, live = false, get = { it.similarShelves.toFloat() }) { copy(extra = extra.copy(similarShelves = it.toInt())) })
    add(slider("layout", "Home screen", "Space between sections", 0f..32f, whole, "density", get = { it.sectionSpacing }) { copy(extra = extra.copy(sectionSpacing = it)) })

    // Typography
    add(choice("type", "Body", "Body font", AppFont.entries, { it.label }, "typography typeface", get = { it.appFont }) { copy(appFont = it) })
    add(slider("type", "Body", "Size", 0.8f..1.4f, pct, "font scale", live = false, get = { it.fontScale }) { copy(fontScale = it) })
    add(slider("type", "Body", "Letter spacing", -0.05f..0.1f, { "%+.2f em".format(it) }, "tracking", live = false, get = { it.letterSpacing }) { copy(extra = extra.copy(letterSpacing = it)) })
    add(slider("type", "Body", "Line height", 0.9f..1.4f, pct, "leading", live = false, get = { it.lineHeightScale }) { copy(extra = extra.copy(lineHeightScale = it)) })
    add(toggle("type", "Headings", "Separate heading font", keywords = "title display", get = { it.headingFontSeparate }) { copy(extra = extra.copy(headingFontSeparate = it)) })
    add(choice("type", "Headings", "Heading font", AppFont.entries, { it.label }, "title display", { it.headingFontSeparate }, { it.headingFont }) { copy(extra = extra.copy(headingFont = it)) })
    add(slider("type", "Headings", "Heading size", 0.8f..1.5f, pct, "title", live = false, get = { it.headingScale }) { copy(extra = extra.copy(headingScale = it)) })
    add(slider("type", "Headings", "Heading weight", 400f..900f, whole, "bold", steps = 4, live = false, get = { it.headingWeight.toFloat() }) { copy(extra = extra.copy(headingWeight = it.toInt())) })
    add(toggle("type", "Headings", "Uppercase section titles", keywords = "caps", get = { it.uppercaseSections }) { copy(extra = extra.copy(uppercaseSections = it)) })
    add(toggle("type", "Lyrics", "Separate lyrics font", keywords = "typography", get = { it.lyricsFontSeparate }) { copy(extra = extra.copy(lyricsFontSeparate = it)) })
    add(choice("type", "Lyrics", "Lyrics font", AppFont.entries, { it.label }, "typography", { it.lyricsFontSeparate }, { it.lyricsFont }) { copy(extra = extra.copy(lyricsFont = it)) })

    // Full screen lyrics
    add(choice("lyrics", "Full screen", "Full screen backdrop", FullLyricsBackdrop.entries, { it.label }, "fullscreen background", get = { it.fullLyricsBackdrop }) { copy(extra = extra.copy(fullLyricsBackdrop = it)) })
    add(toggle("lyrics", "Full screen", "Cadence logo in the corner", keywords = "fullscreen", get = { it.fullLyricsLogo }) { copy(extra = extra.copy(fullLyricsLogo = it)) })
    add(toggle("lyrics", "Full screen", "Playback controls", "Play, skip and progress under the lyrics", "fullscreen", get = { it.fullLyricsControls }) { copy(extra = extra.copy(fullLyricsControls = it)) })
    add(toggle("lyrics", "Full screen", "Keep screen awake", keywords = "fullscreen", get = { it.fullLyricsKeepAwake }) { copy(extra = extra.copy(fullLyricsKeepAwake = it)) })
    add(text("lyrics", "Providers", "Musixmatch API key", "From developer.musixmatch.com", "Needed for Musixmatch", secret = true, keywords = "lyrics provider", get = { it.musixmatchKey }) { copy(extra = extra.copy(musixmatchKey = it)) })

    // Effects
    add(slider("motion", "Effects", "Effect speed", 0.3f..2f, { "%.1f×".format(it) }, "visualizer", show = { it.effect != Effect.NONE }, get = { it.effectSpeed }) { copy(extra = extra.copy(effectSpeed = it)) })
    add(slider("motion", "Effects", "Reaction to the music", 0f..2f, pct, "visualizer sensitivity beat", show = { it.effect != Effect.NONE }, get = { it.effectReactivity }) { copy(extra = extra.copy(effectReactivity = it)) })

    // Playback reliability
    add(toggle("playback", "Reliability", "Rescue stuck songs", "Reload with another route when a song won't start", "loading buffering stall fix", get = { it.stallGuard }) { copy(extra = extra.copy(stallGuard = it)) })
    add(slider("playback", "Reliability", "Wait before rescuing", 6f..40f, { "${it.toInt()} s" }, "loading timeout", show = { it.stallGuard }, get = { it.stallSeconds.toFloat() }) { copy(extra = extra.copy(stallSeconds = it.toInt())) })
    add(slider("playback", "Music video", "Video quality", 240f..1080f, { "${it.toInt()}p" }, "music video resolution", live = false, get = { it.videoQuality.toFloat() }) { copy(extra = extra.copy(videoQuality = it.toInt())) })
    add(toggle("playback", "Music video", "Fill the frame", "Crop instead of letterboxing", "music video", get = { it.videoFill }) { copy(extra = extra.copy(videoFill = it)) })

    // Studio equalizer and dynamics
    add(toggle("audio", "Studio equalizer", "10 band studio EQ", "Cadence's own filters, identical on every phone", "parametric", get = { it.studioEq }) { copy(extra = extra.copy(studioEq = it)) })
    add(block("audio", "Studio equalizer", "Studio preset", "eq curve") { s, u ->
        if (s.studioEq) ChoiceRow("Preset", studioPresets.keys.toList(), studioPresets.entries.firstOrNull { it.value == s.studioBands }?.key.orEmpty(), { it }) { name ->
            u { it.copy(extra = it.extra.copy(studioBands = studioPresets.getValue(name))) }
        }
    })
    EQ_HZ.forEachIndexed { i, label ->
        add(slider("audio", "Studio equalizer", label, -12f..12f, db, "band equalizer", show = { it.studioEq }, get = { it.studioBands.getOrElse(i) { 0f } }) { v ->
            copy(extra = extra.copy(studioBands = List(10) { n -> if (n == i) (Math.round(v * 2) / 2f) else studioBands.getOrElse(n) { 0f } }))
        })
    }
    add(slider("audio", "Studio equalizer", "Band width (Q)", 0.5f..4f, { "%.1f".format(it) }, "parametric", show = { it.studioEq }, get = { it.studioQ }) { copy(extra = extra.copy(studioQ = it)) })
    add(slider("audio", "Tone and dynamics", "Bass shelf", -12f..12f, db, "low", get = { it.bassShelfDb }) { copy(extra = extra.copy(bassShelfDb = Math.round(it * 2) / 2f)) })
    add(slider("audio", "Tone and dynamics", "Treble shelf", -12f..12f, db, "high", get = { it.trebleShelfDb }) { copy(extra = extra.copy(trebleShelfDb = Math.round(it * 2) / 2f)) })
    add(slider("audio", "Tone and dynamics", "Compressor", 0f..1f, off, "night mode dynamic range", get = { it.compressor }) { copy(extra = extra.copy(compressor = it)) })
    add(slider("audio", "Tone and dynamics", "Vocal reducer", 0f..1f, off, "karaoke sing along", get = { it.vocalReduce }) { copy(extra = extra.copy(vocalReduce = it)) })

    // App lock
    add(choice("privacy", "Security", "Unlock with", LockMethod.entries, { it.label }, "pin password fingerprint", { it.appLock }, { it.lockMethod }) { copy(extra = extra.copy(lockMethod = it)) })
    add(block("privacy", "Security", "Cadence PIN", "password lock code") { s, u ->
        val app = LocalApp.current
        var editing by remember { mutableStateOf(false) }
        if (editing) TextPrompt("New PIN", "", "4 to 12 digits", onDismiss = { editing = false }) { pin ->
            if (pin.length in 4..12 && pin.all(Char::isDigit)) u { it.copy(extra = it.extra.copy(pinHash = AppLock.hash(pin))) }
            else app.toast("Use 4 to 12 digits")
        }
        if (s.appLock && s.lockMethod == LockMethod.PIN) ClickRow("Cadence PIN", if (s.pinHash.isEmpty()) "Not set, so the phone lock is used" else "Set. Tap to change") { editing = true }
    })
    add(slider("privacy", "Security", "Lock after leaving for", 0f..300f, { if (it == 0f) "Immediately" else "${it.toInt()} s" }, "auto lock delay", steps = 9, show = { it.appLock }, get = { it.lockAfterSeconds.toFloat() }) { copy(extra = extra.copy(lockAfterSeconds = it.toInt())) })

    // Catalogues
    add(slider("sources", "Accuracy", "Match strictness", 0.2f..0.8f, pct, "wrong song accurate matching", get = { it.matchStrictness }) { copy(extra = extra.copy(matchStrictness = it)) })
    add(text("sources", "Spotify catalogue", "Spotify client id", "From developer.spotify.com", "Not set", keywords = "spotify api", get = { it.spotifyClientId }) { copy(extra = extra.copy(spotifyClientId = it)) })
    add(text("sources", "Spotify catalogue", "Spotify client secret", "From developer.spotify.com", "Not set", secret = true, keywords = "spotify api", get = { it.spotifyClientSecret }) { copy(extra = extra.copy(spotifyClientSecret = it)) })

    // Always-on screen behaviour
    add(toggle("aod", "Behaviour", "Open when charging", "Shows the always-on screen when you plug in with Cadence open", "dock nightstand", get = { it.aodAutoCharging }) { copy(extra = extra.copy(aodAutoCharging = it)) })
    add(toggle("aod", "Behaviour", "Night dimming", "Extra dim and amber during sleeping hours", "night schedule", get = { it.aodNightDim }) { copy(extra = extra.copy(aodNightDim = it)) })
    add(slider("aod", "Behaviour", "Night starts", 0f..23f, { "%02d:00".format(it.toInt()) }, steps = 22, show = { it.aodNightDim }, get = { it.aodNightFrom.toFloat() }) { copy(extra = extra.copy(aodNightFrom = it.toInt())) })
    add(slider("aod", "Behaviour", "Night ends", 0f..23f, { "%02d:00".format(it.toInt()) }, steps = 22, show = { it.aodNightDim }, get = { it.aodNightTo.toFloat() }) { copy(extra = extra.copy(aodNightTo = it.toInt())) })

    // Android Auto
    add(slider("auto", "In the car", "Longest list", 10f..100f, whole, "android auto size", steps = 8, get = { it.autoListLimit.toFloat() }) { copy(extra = extra.copy(autoListLimit = it.toInt())) })
    add(toggle("auto", "In the car", "Playback speed button", "Cycles 1×, 1.25×, 1.5×", "android auto", get = { it.autoSpeedButton }) { copy(extra = extra.copy(autoSpeedButton = it)) })
    add(toggle("auto", "In the car", "Sleep timer button", "Cycles 15, 30, 60 minutes and off", "android auto", get = { it.autoSleepButton }) { copy(extra = extra.copy(autoSleepButton = it)) })

    // Sharing
    add(toggle("integrations", "Discord", "Post now playing to Discord", "Sends each new song to a channel webhook", "discord presence share", get = { it.discordWebhookOn }) { copy(extra = extra.copy(discordWebhookOn = it)) })
    add(text("integrations", "Discord", "Discord webhook address", "https://discord.com/api/webhooks/…", "Not set", secret = true, keywords = "discord", get = { it.discordWebhook }) { copy(extra = extra.copy(discordWebhook = it)) })

    // Cloud backup through Android's file providers
    add(block("backup", "Cloud drive", "Keep a backup in Drive, OneDrive or Dropbox", "google drive dropbox onedrive nextcloud cloud auto") { s, u ->
        val app = LocalApp.current
        val context = LocalContext.current
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            uri ?: return@rememberLauncherForActivityResult
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            u { it.copy(extra = it.extra.copy(backupFolder = uri.toString())) }
            app.graph.scope.launch {
                runCatching { app.graph.backup.syncChosenFile(force = true) }
                    .onSuccess { app.toast("Backup saved. It now updates automatically.") }
                    .onFailure { app.toast(it.message ?: "Couldn't write there") }
            }
        }
        ClickRow(
            "Keep a backup in Drive, OneDrive or Dropbox",
            if (s.backupFolder.isEmpty()) "Pick a place; Cadence keeps it up to date" else "Linked. Tap to move it",
        ) { picker.launch("cadence-backup.json") }
        if (s.backupFolder.isNotEmpty()) ClickRow("Stop updating the cloud copy", "The file stays where it is") { u { it.copy(extra = it.extra.copy(backupFolder = "")) } }
    })
    add(slider("backup", "Cloud drive", "Update every", 1f..72f, { "${it.toInt()} h" }, "schedule", show = { it.backupFolder.isNotEmpty() }, get = { it.backupEveryHours.toFloat() }) { copy(extra = extra.copy(backupEveryHours = it.toInt())) })
}
