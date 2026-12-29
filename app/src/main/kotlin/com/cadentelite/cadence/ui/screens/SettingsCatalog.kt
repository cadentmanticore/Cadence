package com.cadentelite.cadence.ui.screens

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cadentelite.cadence.settings.*
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.TextPrompt

typealias Update = ((Settings) -> Settings) -> Unit

/** One setting. Pages and search are both built from this list, so nothing can be unsearchable. */
class Entry(
    val page: String,
    val group: String,
    val title: String,
    val keywords: String = "",
    val show: (Settings) -> Boolean = { true },
    /** Draws its own cards, so it is not wrapped and search links to its page instead. */
    val bare: Boolean = false,
    val content: @Composable (Settings, Update) -> Unit,
) {
    fun matches(words: List<String>): Boolean {
        val haystack = "$title $keywords $group ${settingsPages[page]?.first}".lowercase()
        return words.all { it in haystack }
    }
}

val settingsPages: Map<String, Pair<String, String>> = linkedMapOf(
    "appearance" to ("Themes & appearance" to "Gallery, theme studio, fonts, shapes"),
    "background" to ("App background" to "Solid color, live weather, blur, your own files"),
    "motion" to ("Animations & effects" to "Transitions, particles, haptics"),
    "icons" to ("App icon" to "The Cadence logo in 24 finishes"),
    "layout" to ("Navigation & home" to "Tabs, home sections, lists"),
    "player" to ("Player" to "Layout, mini player, notification"),
    "gestures" to ("Gestures" to "Swipes, taps and holds"),
    "lyrics" to ("Lyrics" to "Word by word, providers, translation"),
    "playback" to ("Playback" to "Queue, behaviour, skipping"),
    "audio" to ("Audio" to "Quality, crossfade, spatial, equalizer"),
    "sources" to ("Music sources & content" to "Providers, region, filters"),
    "together" to ("Listen together" to "Rooms, invites, shared queue"),
    "integrations" to ("Scrobbling" to "ListenBrainz and Last.fm"),
    "storage" to ("Downloads & storage" to "Offline quality, cache"),
    "privacy" to ("Privacy & security" to "App lock, history"),
    "backup" to ("Backup & restore" to "Auto save, export and import"),
    "account" to ("Account" to "Sign in and sync"),
    "updates" to ("Updates" to "Check for new releases"),
)

private fun toggle(
    page: String, group: String, title: String, subtitle: String? = null, keywords: String = "",
    show: (Settings) -> Boolean = { true }, get: (Settings) -> Boolean, set: Settings.(Boolean) -> Settings,
) = Entry(page, group, title, "$keywords ${subtitle.orEmpty()}", show) { s, update ->
    SwitchRow(title, subtitle, get(s)) { v -> update { it.set(v) } }
}

private fun <T> choice(
    page: String, group: String, title: String, options: List<T>, label: (T) -> String, keywords: String = "",
    show: (Settings) -> Boolean = { true }, get: (Settings) -> T, set: Settings.(T) -> Settings,
) = Entry(page, group, title, keywords + " " + options.joinToString(" ", transform = label), show) { s, update ->
    ChoiceRow(title, options, get(s), label) { v -> update { it.set(v) } }
}

private fun slider(
    page: String, group: String, title: String, range: ClosedFloatingPointRange<Float>, format: (Float) -> String,
    keywords: String = "", steps: Int = 0, live: Boolean = true,
    show: (Settings) -> Boolean = { true }, get: (Settings) -> Float, set: Settings.(Float) -> Settings,
) = Entry(page, group, title, keywords, show) { s, update ->
    SliderRow(title, get(s), range, format, steps, live) { v -> update { it.set(v) } }
}

private fun text(
    page: String, group: String, title: String, hint: String, empty: String, secret: Boolean = false, keywords: String = "",
    get: (Settings) -> String, set: Settings.(String) -> Settings,
) = Entry(page, group, title, keywords) { s, update ->
    var editing by remember { mutableStateOf(false) }
    if (editing) TextPrompt(title, get(s), hint, onDismiss = { editing = false }) { v -> update { it.set(v.trim()) } }
    val value = get(s)
    ClickRow(title, if (value.isBlank()) empty else if (secret) "Saved" else value) { editing = true }
}

private fun link(page: String, group: String, title: String, subtitle: String, route: String, keywords: String = "") =
    Entry(page, group, title, "$keywords $subtitle") { _, _ ->
        val app = LocalApp.current
        ClickRow(title, subtitle) { app.navigate(route) }
    }

private fun block(page: String, group: String, title: String, keywords: String, content: @Composable (Settings, Update) -> Unit) =
    Entry(page, group, title, keywords, content = content)

private fun own(page: String, group: String, title: String, keywords: String, content: @Composable (Settings, Update) -> Unit) =
    Entry(page, group, title, keywords, bare = true, content = content)

private val pct: (Float) -> String = { "${(it * 100).toInt()}%" }
private val whole: (Float) -> String = { "${it.toInt()}" }

val settingsEntries: List<Entry> = buildList {
    // Themes
    add(block("appearance", "Theme gallery", "Themes", "basic advanced cozy azure toxic inferno water celestial sakura color palette") { s, u -> ThemeGallery(s, u) })
    val dynamic: (Settings) -> Boolean = { it.paletteId == "dynamic" }
    add(choice("appearance", "Dynamic colors", "Mode", ThemeMode.entries, { it.label }, "dark light amoled black", dynamic, { it.theme }) { copy(theme = it) })
    add(choice("appearance", "Dynamic colors", "Color comes from", AccentSource.entries.filter { it != AccentSource.WALLPAPER || Build.VERSION.SDK_INT >= 31 }, { it.label }, "accent material you", dynamic, { it.accent }) { copy(accent = it) })
    add(slider("appearance", "Dynamic colors", "Accent hue", 0f..360f, { "${it.toInt()}°" }, "color", show = dynamic, get = { it.accentHue }) { copy(accentHue = it, accent = AccentSource.CUSTOM) })
    add(slider("appearance", "Dynamic colors", "Accent strength", 0f..1f, pct, "saturation", show = dynamic, get = { it.accentSaturation }) { copy(accentSaturation = it) })
    add(slider("appearance", "Shape and type", "Corner roundness", 0f..36f, whole, "radius", get = { it.cornerRadius }) { copy(cornerRadius = it) })
    add(choice("appearance", "Shape and type", "Font", FontStyleOption.entries, { it.label }, get = { it.fontStyle }) { copy(fontStyle = it) })
    add(slider("appearance", "Shape and type", "Text size", 0.8f..1.4f, pct, "font scale", live = false, get = { it.fontScale }) { copy(fontScale = it) })
    add(slider("appearance", "Shape and type", "Interface scale", 0.8f..1.2f, pct, "density zoom", live = false, get = { it.density }) { copy(density = it) })

    // Background
    add(block("background", "Background", "Choose background", "wallpaper scene sky anime cat clouds sun moon video image gif thumbnail off") { s, u -> BackgroundPicker(s, u) })
    val on: (Settings) -> Boolean = { it.background != AppBackground.OFF }
    add(slider("background", "Look", "Dim background", 0f..0.9f, pct, "darkness", show = on, get = { it.backgroundDim }) { copy(backgroundDim = it) })
    add(slider("background", "Look", "Blur background", 0f..40f, whole, "soft", show = { on(it) && it.background != AppBackground.SOLID && it.background != AppBackground.SKY }, get = { it.backgroundBlur }) { copy(backgroundBlur = it) })
    add(slider("background", "Look", "Card opacity", 0.2f..1f, pct, "transparency surface", show = on, get = { it.surfaceOpacity }) { copy(surfaceOpacity = it) })
    add(toggle("background", "Look", "Moving scenes", "Turn off to save battery", "animation", on, { it.backgroundMotion }) { copy(backgroundMotion = it) })
    add(text("background", "Live weather", "City if location is off", "London, Mumbai, Tokyo…", "Not set", keywords = "location", get = { it.weatherCity }) { copy(weatherCity = it) })

    // Liquid glass

    // Motion
    add(choice("motion", "Transitions", "Page transition", Transition.entries, { it.label }, "animation", get = { it.transition }) { copy(transition = it) })
    add(slider("motion", "Transitions", "Animation speed", 0.5f..2f, { "%.1f×".format(it) }, steps = 5, get = { it.animationSpeed }) { copy(animationSpeed = it) })
    add(toggle("motion", "Transitions", "Bouncy touches", "Buttons and tabs spring when pressed", "press scale", get = { it.pressBounce }) { copy(pressBounce = it) })
    add(choice("motion", "Effects", "Screen effect", Effect.entries, { it.label }, "particles snow rain petals", get = { it.effect }) { copy(effect = it) })
    add(slider("motion", "Effects", "Effect amount", 0.1f..1f, pct, "density", show = { it.effect != Effect.NONE }, get = { it.effectAmount }) { copy(effectAmount = it) })
    add(toggle("motion", "Effects", "Dancing bars in player", "Animated while music plays", "visualizer", get = { it.visualizer }) { copy(visualizer = it) })
    add(toggle("motion", "Touch", "Haptic feedback", keywords = "vibration", get = { it.haptics }) { copy(haptics = it) })

    add(block("icons", "App icon", "App icon", "logo launcher black white") { _, _ -> IconGallery() })

    // Navigation and home
    add(choice("layout", "Navigation bar", "Style", NavStyle.entries, { it.label }, "tabs bottom", get = { it.navStyle }) { copy(navStyle = it) })
    add(toggle("layout", "Navigation bar", "Show labels", keywords = "tabs", get = { it.navLabels }) { copy(navLabels = it) })
    add(block("layout", "Navigation bar", "Tabs", "order reorder navigation") { s, u ->
        OrderEditor(Tab.entries, s.tabs, { it.label }, minimum = 2) { v -> u { it.copy(tabs = v) } }
    })
    add(block("layout", "Navigation bar", "Open on", "start tab") { s, u -> ChoiceRow("Open on", s.tabs, s.startTab, { it.label }) { v -> u { it.copy(startTab = v) } } })
    add(text("layout", "Home screen", "Greeting name", "Your name", "From your account", get = { it.greetingName }) { copy(greetingName = it) })
    add(block("layout", "Home screen", "Home sections", "order reorder shelves") { s, u ->
        OrderEditor(HomeSection.entries, s.homeSections, { it.label }) { v -> u { it.copy(homeSections = v) } }
    })
    add(slider("layout", "Lists", "Grid card size", 110f..210f, whole, get = { it.gridCards }) { copy(gridCards = it) })
    add(toggle("layout", "Lists", "Compact song rows", get = { it.compactRows }) { copy(compactRows = it) })
    add(toggle("layout", "Lists", "Show durations", get = { it.showDurations }) { copy(showDurations = it) })

    // Player
    add(choice("player", "Layout", "Style", PlayerStyle.entries, { it.label }, "player design", get = { it.playerStyle }) { copy(playerStyle = it) })
    add(choice("player", "Layout", "Player background", PlayerBackground.entries, { it.label }, get = { it.playerBackground }) { copy(playerBackground = it) })
    add(choice("player", "Layout", "Artwork shape", ArtShape.entries, { it.label }, "cover vinyl", get = { it.artShape }) { copy(artShape = it) })
    add(slider("player", "Layout", "Artwork margin", 8f..64f, whole, "size cover", get = { it.artPadding }) { copy(artPadding = it) })
    add(choice("player", "Controls", "Progress bar", ProgressStyle.entries, { it.label }, "seek slider", get = { it.progressStyle }) { copy(progressStyle = it) })
    add(choice("player", "Controls", "Play button", ButtonStyle.entries, { it.label }, get = { it.buttonStyle }) { copy(buttonStyle = it) })
    add(toggle("player", "Controls", "Show “Up next”", get = { it.showUpNext }) { copy(showUpNext = it) })
    add(toggle("player", "Controls", "Keep screen on", "While the full player is open", get = { it.keepScreenOn }) { copy(keepScreenOn = it) })
    add(toggle("player", "Mini player", "Previous button", keywords = "pill", get = { it.miniPrevious }) { copy(miniPrevious = it) })
    add(toggle("player", "Mini player", "Next button", keywords = "pill", get = { it.miniNext }) { copy(miniNext = it) })
    add(toggle("player", "Mini player", "Like button", keywords = "pill heart", get = { it.miniLike }) { copy(miniLike = it) })
    add(toggle("player", "Mini player", "Progress line", keywords = "pill", get = { it.miniProgress }) { copy(miniProgress = it) })
    add(slider("player", "Mini player", "Mini player height", 60f..84f, whole, "pill size", get = { it.miniHeight }) { copy(miniHeight = it) })
    add(choice("player", "Notification (Android shows two extras)", "First extra button", NotificationButton.entries, { it.label }, "notification repeat shuffle like", get = { it.notificationFirst }) { copy(notificationFirst = it) })
    add(choice("player", "Notification (Android shows two extras)", "Second extra button", NotificationButton.entries, { it.label }, "notification repeat shuffle like", get = { it.notificationSecond }) { copy(notificationSecond = it) })

    // Gestures
    add(toggle("gestures", "Player", "Swipe artwork to skip", get = { it.swipeArtwork }) { copy(swipeArtwork = it) })
    add(choice("gestures", "Player", "Double tap to seek", listOf(0, 5, 10, 15, 30), { if (it == 0) "Off" else "${it}s" }, get = { it.doubleTapSeek }) { copy(doubleTapSeek = it) })
    add(toggle("gestures", "Player", "Hold artwork for 2× speed", get = { it.holdForSpeed }) { copy(holdForSpeed = it) })
    add(toggle("gestures", "Player", "Swipe mini player to skip", "Swipe it up to open the full player", "pill", get = { it.miniSwipe }) { copy(miniSwipe = it) })
    add(choice("gestures", "Song lists", "Swipe right", SwipeAction.entries, { it.label }, get = { it.rowSwipeRight }) { copy(rowSwipeRight = it) })
    add(choice("gestures", "Song lists", "Swipe left", SwipeAction.entries, { it.label }, get = { it.rowSwipeLeft }) { copy(rowSwipeLeft = it) })

    // Lyrics
    add(toggle("lyrics", "Word by word", "Word by word lyrics", "When the provider has word timing", "karaoke", get = { it.wordByWord }) { copy(wordByWord = it) })
    add(choice("lyrics", "Word by word", "Word animation", WordStyle.entries, { it.label }, "karaoke glow bounce", { it.wordByWord }, { it.wordStyle }) { copy(wordStyle = it) })
    add(slider("lyrics", "Look", "Lyrics text size", 16f..44f, whole, "font", get = { it.lyricsSize }) { copy(lyricsSize = it) })
    add(choice("lyrics", "Look", "Alignment", LyricsAlign.entries, { it.label }, get = { it.lyricsAlign }) { copy(lyricsAlign = it) })
    add(toggle("lyrics", "Look", "Blur other lines", show = { Build.VERSION.SDK_INT >= 31 }, get = { it.lyricsBlur }) { copy(lyricsBlur = it) })
    add(block("lyrics", "Providers (tried top to bottom)", "Lyrics providers", "betterlyrics lrclib kugou simpmusic unison lyricsplus youtube order source") { s, u ->
        OrderEditor(LyricsSource.entries, s.lyricsSources, { it.label }, minimum = 1) { v -> u { it.copy(lyricsSources = v) } }
    })
    add(toggle("lyrics", "Languages", "Romanize lyrics", "Latin letters for other scripts (Android 10+)", "romaji pinyin", get = { it.romanize }) { copy(romanize = it) })
    add(toggle("lyrics", "Languages", "Translate lyrics", "Sends the lyrics text to a translator", "translation", get = { it.translate }) { copy(translate = it) })
    add(text("lyrics", "Languages", "Translate into", "en, es, hi, ja…", "en", keywords = "language", get = { it.translateTo }) { copy(translateTo = it.ifBlank { "en" }) })
    add(choice("lyrics", "AI translation (optional)", "AI provider", AiProvider.entries, { it.label }, "openai claude gemini perplexity deepseek openrouter qwen", get = { it.aiProvider }) { copy(aiProvider = it, aiModel = "") })
    add(text("lyrics", "AI translation (optional)", "AI key", "API key", "Not set", secret = true, get = { it.aiKey }) { copy(aiKey = it) })
    add(text("lyrics", "AI translation (optional)", "AI model", "Model name", "Provider default", get = { it.aiModel }) { copy(aiModel = it) })
    add(text("lyrics", "AI translation (optional)", "AI endpoint", "https://…/v1/chat/completions", "Only for Custom", keywords = "custom url", get = { it.aiEndpoint }) { copy(aiEndpoint = it) })
    add(text("lyrics", "AI translation (optional)", "DeepL key", "DeepL API key (used first if set)", "Not set", secret = true, keywords = "deepl translate", get = { it.deeplKey }) { copy(deeplKey = it) })

    // Playback
    add(toggle("playback", "Queue", "Endless radio", "Add similar songs when the queue ends", "autoplay", get = { it.endlessRadio }) { copy(endlessRadio = it) })
    add(toggle("playback", "Queue", "Remember the queue", "Restore it where you left off", "resume", get = { it.resumeOnStart }) { copy(resumeOnStart = it) })
    add(toggle("playback", "Behaviour", "Pause when headphones unplug", keywords = "bluetooth", get = { it.pauseOnUnplug }) { copy(pauseOnUnplug = it) })
    add(toggle("playback", "Behaviour", "Pause for calls and other apps", "Audio focus. Applies after restart", get = { it.audioFocus }) { copy(audioFocus = it) })
    add(toggle("playback", "Behaviour", "Stop when app is swiped away", get = { it.stopOnSwipeAway }) { copy(stopOnSwipeAway = it) })
    add(slider("playback", "History", "Count a play after", 10f..90f, { "${it.toInt()}s" }, "stats scrobble", get = { it.historyThreshold.toFloat() }) { copy(historyThreshold = it.toInt()) })
    add(toggle("playback", "SponsorBlock", "Skip non-music parts", "Community data from SponsorBlock", "sponsor skip", get = { it.sponsorBlock }) { copy(sponsorBlock = it) })
    listOf(
        "music_offtopic" to "Skip talking in music videos", "sponsor" to "Skip sponsors", "selfpromo" to "Skip self promotion",
        "intro" to "Skip intros", "outro" to "Skip outros", "interaction" to "Skip subscribe reminders",
    ).forEach { (id, label) ->
        add(toggle("playback", "SponsorBlock", label, keywords = "sponsorblock", show = { it.sponsorBlock }, get = { id in it.sponsorCategories }) {
            copy(sponsorCategories = if (it) sponsorCategories + id else sponsorCategories - id)
        })
    }

    // Audio
    add(choice("audio", "Quality", "Streaming quality", Quality.entries, { it.label }, "bitrate data saver", get = { it.quality }) { copy(quality = it) })
    add(choice("audio", "Quality", "Preferred format", Codec.entries, { it.label }, "codec opus aac", get = { it.codec }) { copy(codec = it) })
    add(toggle("audio", "Quality", "Hardware audio offload", "Saves battery on some phones. Disables effects and speed changes", get = { it.offload }) { copy(offload = it) })
    add(toggle("audio", "Levels", "Even out loudness", "Turn down tracks mastered too loud", "normalize volume", get = { it.normalize }) { copy(normalize = it) })
    add(slider("audio", "Levels", "Preamp", -12f..6f, { "%+.0f dB".format(it) }, "gain volume", get = { it.preampDb }) { copy(preampDb = it) })
    add(toggle("audio", "Levels", "Skip silence", get = { it.skipSilence }) { copy(skipSilence = it) })
    add(slider("audio", "Transitions", "Crossfade", 0f..12f, { if (it < 1) "Off" else "${it.toInt()}s" }, "mix overlap", steps = 11, get = { it.crossfadeSeconds.toFloat() }) { copy(crossfadeSeconds = it.toInt()) })
    add(slider("audio", "Transitions", "Fade in and out", 0f..10f, { if (it < 1) "Off" else "${it.toInt()}s" }, steps = 9, get = { it.fadeSeconds.toFloat() }) { copy(fadeSeconds = it.toInt()) })
    add(toggle("audio", "Space", "8D spatial audio", "Slowly circles the sound. Use headphones", "surround", get = { it.spatial }) { copy(spatial = it) })
    add(slider("audio", "Space", "8D circle time", 4f..30f, { "${it.toInt()}s" }, "spatial", show = { it.spatial }, get = { it.spatialSeconds }) { copy(spatialSeconds = it) })
    add(slider("audio", "Space", "Headphone crossfeed", 0f..1f, pct, "speaker like", get = { it.crossfeed }) { copy(crossfeed = it) })
    add(slider("audio", "Space", "Left / right balance", -1f..1f, { if (it == 0f) "Center" else if (it < 0) "Left ${(-it * 100).toInt()}%" else "Right ${(it * 100).toInt()}%" }, get = { it.balance }) { copy(balance = it) })
    add(toggle("audio", "Space", "Mono audio", keywords = "accessibility one ear", get = { it.mono }) { copy(mono = it) })
    add(choice("audio", "Space", "Reverb", Reverb.entries, { it.label }, "room hall echo", get = { it.reverb }) { copy(reverb = it) })
    add(slider("audio", "Speed", "Playback speed", 0.5f..2f, { "%.2f×".format(it) }, "tempo nightcore slowed", get = { it.speed }) { copy(speed = it) })
    add(slider("audio", "Speed", "Pitch", 0.5f..2f, { "%.2f×".format(it) }, "nightcore", get = { it.pitch }) { copy(pitch = it) })
    add(link("audio", "Equalizer", "Equalizer", "Presets, bands, bass, space and loudness", "equalizer", "eq bass boost virtualizer"))

    // Sources
    add(choice("sources", "Search in", "Music source", MusicSource.entries, { it.label }, "provider soundcloud bandcamp youtube", get = { it.musicSource }) { copy(musicSource = it) })
    add(text("sources", "Content", "Content country", "US, GB, IN…", "Same as phone", keywords = "region", get = { it.region }) { copy(region = it.take(2).uppercase()) })
    add(text("sources", "Content", "Content language", "en, es, hi…", "Same as phone", get = { it.language }) { copy(language = it.take(5).lowercase()) })
    add(toggle("sources", "Content", "Hide explicit songs", "Skips them when building queues", get = { it.hideExplicit }) { copy(hideExplicit = it) })

    add(block("sources", "Content", "Blocked artists", "hide dont play block") { s, u ->
        if (s.blockedArtists.isEmpty()) ClickRow("Blocked artists", "None. Block one from any song's menu", chevron = false) {}
        s.blockedArtists.forEach { name ->
            ClickRow(name, "Blocked. Tap to allow", chevron = false) { u { it.copy(blockedArtists = it.blockedArtists - name) } }
        }
    })
    add(block("backup", "Import", "Import a playlist file", "csv m3u spotify transfer migrate") { _, _ -> ImportPlaylistRow() })

    add(slider("layout", "Navigation bar", "Bar roundness", 0f..40f, whole, "corner radius", get = { it.navCorner }) { copy(navCorner = it) })
    add(slider("layout", "Navigation bar", "Bar height", 58f..86f, whole, "size", get = { it.navHeight }) { copy(navHeight = it) })
    add(slider("layout", "Navigation bar", "Space at the sides", 0f..48f, whole, "width margin", get = { it.navSideMargin }) { copy(navSideMargin = it) })
    add(slider("player", "Mini player", "Pill roundness", 0f..42f, whole, "corner radius", get = { it.miniCorner }) { copy(miniCorner = it) })
    add(toggle("player", "Mini player", "Round artwork in the pill", keywords = "circle", get = { it.miniRoundArt }) { copy(miniRoundArt = it) })
    add(toggle("gestures", "Player", "Swipe the pill down to close it", "Stops playback and removes the notification", "dismiss", get = { it.miniDismiss }) { copy(miniDismiss = it) })
    add(text("sources", "My server (Subsonic / Navidrome)", "Server URL", "https://music.example.com", "Not set", keywords = "lossless flac self hosted", get = { it.subsonicUrl }) { copy(subsonicUrl = it) })
    add(text("sources", "My server (Subsonic / Navidrome)", "Server user", "Username", "Not set", get = { it.subsonicUser }) { copy(subsonicUser = it) })
    add(text("sources", "My server (Subsonic / Navidrome)", "Server password", "Password", "Not set", secret = true, get = { it.subsonicPassword }) { copy(subsonicPassword = it) })
    add(block("backup", "Import and cloud", "Links, other apps and WebDAV", "spotify apple deezer vimusic innertune kreate simpmusic nextcloud cloud") { _, _ -> TransferRows() })
    add(text("backup", "WebDAV", "WebDAV folder", "https://cloud.example.com/remote.php/dav/files/you", "Not set", keywords = "nextcloud cloud", get = { it.webdavUrl }) { copy(webdavUrl = it) })
    add(text("backup", "WebDAV", "WebDAV user", "Username", "Not set", get = { it.webdavUser }) { copy(webdavUser = it) })
    add(text("backup", "WebDAV", "WebDAV password", "App password", "Not set", secret = true, get = { it.webdavPassword }) { copy(webdavPassword = it) })
    // Listen together
    add(link("together", "Listen together", "Open Listen together", "Start or join a room", "together", "friends room sync party"))
    add(text("together", "Listen together", "Your name", "What friends see", "Cadence listener", get = { it.togetherName }) { copy(togetherName = it.take(30)) })
    add(toggle("together", "Listen together", "Tell me about join requests", get = { it.togetherNotify }) { copy(togetherNotify = it) })
    add(text("together", "Server", "Server address", "wss://…/ws", "Default", keywords = "metroserver relay", get = { it.togetherServer }) {
        copy(togetherServer = it.ifBlank { Settings().togetherServer })
    })

    // Scrobbling
    add(text("integrations", "ListenBrainz", "ListenBrainz token", "From listenbrainz.org settings", "Off", secret = true, keywords = "scrobble", get = { it.listenBrainzToken }) { copy(listenBrainzToken = it) })
    add(text("integrations", "Last.fm", "Last.fm API key", "Your own API account key", "Not set", secret = true, keywords = "scrobble", get = { it.lastFmKey }) { copy(lastFmKey = it) })
    add(text("integrations", "Last.fm", "Last.fm shared secret", "From the same API account", "Not set", secret = true, keywords = "scrobble", get = { it.lastFmSecret }) { copy(lastFmSecret = it) })
    add(block("integrations", "Last.fm", "Last.fm sign in", "scrobble account login") { s, u -> LastFmLogin(s, u) })

    // Data pages with their own screens, listed so search finds them.
    add(own("storage", "Offline", "Downloads and cache", "download wifi quality delete storage liked") { s, u -> StoragePage(s, u) })
    add(block("privacy", "Security", "App lock", "fingerprint face biometric password") { s, u ->
        val app = LocalApp.current
        val context = LocalContext.current
        SwitchRow("App lock", "Require fingerprint, face or screen lock", s.appLock) { wanted ->
            val can = BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            if (wanted && can != BiometricManager.BIOMETRIC_SUCCESS) app.toast("Set up a screen lock on your phone first")
            else u { it.copy(appLock = wanted) }
        }
    })
    add(toggle("privacy", "Security", "Hide from screenshots and recents", keywords = "secure screen", get = { it.secureScreen }) { copy(secureScreen = it) })
    add(toggle("privacy", "History", "Pause listening history", keywords = "incognito", get = { it.pauseHistory }) { copy(pauseHistory = it) })
    add(toggle("privacy", "History", "Pause search history", keywords = "incognito", get = { it.pauseSearchHistory }) { copy(pauseSearchHistory = it) })
    add(block("privacy", "History", "Clear search history", "delete") { _, _ -> ClearSearchRow() })
    add(own("backup", "Backup", "Backup and restore", "export import auto save file") { s, u -> BackupPage(s, u) })
    add(own("account", "Account", "Account", "sign in google youtube sync likes library login") { s, u -> AccountPage(s, u) })
    add(toggle("updates", "Automatic", "Check when Cadence opens", keywords = "update release", get = { it.updateAutoCheck }) { copy(updateAutoCheck = it) })
    add(toggle("updates", "Automatic", "Include pre-releases", keywords = "update beta", get = { it.updatePrerelease }) { copy(updatePrerelease = it) })
    add(text("updates", "Source", "Release repository", "owner/name", "Default", keywords = "update github", get = { it.updateRepo }) { copy(updateRepo = it.ifBlank { Settings().updateRepo }) })
    add(block("updates", "This version", "Check for updates", "update install download release version") { _, _ -> UpdatePanel() })
}
