package com.cadentelite.cadence.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), BLACK("Pure black") }
@Serializable enum class AccentSource(val label: String) { ARTWORK("Artwork"), WALLPAPER("Wallpaper"), CUSTOM("Custom") }
@Serializable enum class FontStyleOption(val label: String) { DEFAULT("Modern"), SERIF("Serif"), MONO("Mono"), CONDENSED("Condensed") }
@Serializable enum class NavStyle(val label: String) { FLOATING("Floating pill"), DOCKED("Docked") }
@Serializable enum class PlayerStyle(val label: String) { CLASSIC("Classic"), IMMERSIVE("Immersive"), COMPACT("Minimal") }
@Serializable enum class PlayerBackground(val label: String) { GRADIENT("Gradient"), BLUR("Blurred art"), AURORA("Aurora"), SOLID("Solid") }
@Serializable enum class ArtShape(val label: String) { ROUNDED("Rounded"), SQUIRCLE("Squircle"), CIRCLE("Circle"), VINYL("Spinning vinyl") }
@Serializable enum class ProgressStyle(val label: String) { WAVY("Wave"), LINE("Line"), THICK("Capsule"), BARS("Waveform") }
@Serializable enum class ButtonStyle(val label: String) { FILLED("Filled"), TONAL("Soft"), OUTLINE("Outline") }
@Serializable enum class LyricsAlign(val label: String) { LEFT("Left"), CENTER("Center"), RIGHT("Right") }
@Serializable enum class SwipeAction(val label: String) { QUEUE("Add to queue"), PLAY_NEXT("Play next"), LIKE("Like"), DOWNLOAD("Download"), NONE("Nothing") }
@Serializable enum class Quality(val label: String) { AUTO("Auto (by network)"), HIGH("High"), LOW("Data saver") }
@Serializable enum class Tab(val label: String) { HOME("Home"), SEARCH("Search"), LIBRARY("Library"), STATS("Stats") }
@Serializable enum class HomeSection(val label: String) { MOODS("Mood chips"), QUICK("Jump back in"), MIX("Your heavy rotation"), DISCOVER("Online shelves") }

@Serializable enum class AppBackground(val label: String) {
    OFF("Off"), SOLID("Solid color"), SKY("Live weather"), ARTWORK("Current artwork"), VIDEO("Song video"), CUSTOM("My image, GIF or video"),
    MOONLIT("Moonlit hill"), BLOSSOM("Blossom train"), CAT("Sleepy cat"), RAIN_ROOM("Rainy window"), MEADOW("Summer meadow")
}
@Serializable enum class Effect(val label: String) { NONE("None"), SNOW("Snow"), RAIN("Rain"), PETALS("Petals"), FIREFLIES("Fireflies"), STARS("Twinkles"), BUBBLES("Bubbles") }
@Serializable enum class Transition(val label: String) { SLIDE("Slide"), FADE("Fade"), ZOOM("Zoom"), RISE("Rise"), NONE("None") }
@Serializable enum class WordStyle(val label: String) { FILL("Karaoke fill"), GLOW("Glow"), BOUNCE("Bounce"), COLOR("Color step"), LINE("Line only") }
@Serializable enum class LyricsSource(val label: String) {
    BETTERLYRICS("BetterLyrics"), LIMUSIC("Limusic"), LRCRED("lrc.red"), LRCLIB("LRCLIB"), LYRICSPLUS("LyricsPlus"),
    BINIMUM("Binimum"), APPLE("Apple Music (Paxsenix)"), UNISON("Unison"), SIMPMUSIC("SimpMusic"), KUGOU("KuGou"),
    NETEASE("NetEase"), YOUTUBE("YouTube Music"), LYRICSOVH("Lyrics.ovh")
}
@Serializable enum class MusicSource(val label: String) {
    YOUTUBE("YouTube Music"), JIOSAAVN("JioSaavn 320"), SOUNDCLOUD("SoundCloud"), BANDCAMP("Bandcamp"),
    AUDIUS("Audius"), ARCHIVE("Archive lossless"), RADIO("Live radio"), SUBSONIC("My server")
}
@Serializable enum class AiProvider(val label: String, val endpoint: String, val model: String) {
    OPENAI("OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
    CLAUDE("Claude", "https://api.anthropic.com/v1/messages", "claude-3-5-haiku-latest"),
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-2.0-flash"),
    PERPLEXITY("Perplexity", "https://api.perplexity.ai/chat/completions", "sonar"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1/chat/completions", "deepseek-chat"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "openai/gpt-4o-mini"),
    QWEN("Qwen", "https://openrouter.ai/api/v1/chat/completions", "qwen/qwen-2.5-72b-instruct"),
    CUSTOM("Custom", "", "")
}

/** A theme built in the theme studio. Colors are ARGB. */
@Serializable
data class CustomTheme(
    val id: String,
    val name: String,
    val background: Long = 0xFF101014,
    val surface: Long = 0xFF1B1B22,
    val accent: Long = 0xFF7C9CFF,
    val accent2: Long = 0xFFFF8AB3,
    val text: Long = 0xFFF2F2F5,
    val pill: Long = 0xFF262630,
)
@Serializable enum class Codec(val label: String) { BEST("Highest bitrate"), OPUS("Prefer Opus"), AAC("Prefer AAC") }
@Serializable enum class Reverb(val label: String) { OFF("Off"), SMALL_ROOM("Small room"), MEDIUM_ROOM("Room"), LARGE_ROOM("Large room"), MEDIUM_HALL("Hall"), LARGE_HALL("Concert hall"), PLATE("Plate") }
@Serializable enum class NotificationButton(val label: String) { REPEAT("Repeat"), SHUFFLE("Shuffle"), LIKE("Like") }

@Serializable
data class Settings(
    // Appearance
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: AccentSource = AccentSource.ARTWORK,
    val accentHue: Float = 262f,
    val accentSaturation: Float = 0.65f,
    val cornerRadius: Float = 20f,
    val fontStyle: FontStyleOption = FontStyleOption.DEFAULT,
    val fontScale: Float = 1f,
    val density: Float = 1f,
    val animationSpeed: Float = 1f,
    val haptics: Boolean = true,
    val navStyle: NavStyle = NavStyle.FLOATING,
    val navLabels: Boolean = true,
    val tabs: List<Tab> = listOf(Tab.HOME, Tab.SEARCH, Tab.LIBRARY, Tab.STATS),
    val startTab: Tab = Tab.HOME,
    val homeSections: List<HomeSection> = HomeSection.entries,
    val greetingName: String = "",
    val gridCards: Float = 148f,
    val compactRows: Boolean = false,
    val showDurations: Boolean = true,
    // Player
    val playerStyle: PlayerStyle = PlayerStyle.CLASSIC,
    val playerBackground: PlayerBackground = PlayerBackground.GRADIENT,
    val artShape: ArtShape = ArtShape.ROUNDED,
    val artPadding: Float = 24f,
    val progressStyle: ProgressStyle = ProgressStyle.WAVY,
    val buttonStyle: ButtonStyle = ButtonStyle.FILLED,
    val showUpNext: Boolean = true,
    val miniProgress: Boolean = true,
    val keepScreenOn: Boolean = false,
    // Gestures
    val swipeArtwork: Boolean = true,
    val doubleTapSeek: Int = 10,
    val holdForSpeed: Boolean = true,
    val miniSwipe: Boolean = true,
    val rowSwipeRight: SwipeAction = SwipeAction.QUEUE,
    val rowSwipeLeft: SwipeAction = SwipeAction.LIKE,
    // Lyrics
    val lyricsSize: Float = 26f,
    val lyricsAlign: LyricsAlign = LyricsAlign.LEFT,
    val lyricsBlur: Boolean = true,
    val lyricsOnlineFirst: Boolean = true,
    // Playback
    val quality: Quality = Quality.AUTO,
    val downloadQuality: Quality = Quality.HIGH,
    val downloadWifiOnly: Boolean = true,
    val autoDownloadLiked: Boolean = false,
    val endlessRadio: Boolean = true,
    val skipSilence: Boolean = false,
    val normalize: Boolean = true,
    val fadeSeconds: Int = 0,
    val pauseOnUnplug: Boolean = true,
    val resumeOnStart: Boolean = true,
    val stopOnSwipeAway: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val sponsorBlock: Boolean = true,
    val sponsorCategories: List<String> = listOf("music_offtopic", "sponsor", "selfpromo"),
    val cacheMb: Int = 512,
    // Equalizer
    val eqEnabled: Boolean = false,
    val eqBands: List<Int> = emptyList(),
    val eqPreset: String = "Flat",
    val eqCustom: Map<String, List<Int>> = emptyMap(),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val loudness: Int = 0,
    // Privacy and library
    val region: String = "",
    val language: String = "",
    val pauseHistory: Boolean = false,
    val pauseSearchHistory: Boolean = false,
    val hideExplicit: Boolean = false,
    val appLock: Boolean = false,
    val secureScreen: Boolean = false,
    val hideShortLocal: Boolean = true,
    val syncLikes: Boolean = true,
    val autoBackup: Boolean = true,
    val onboarded: Boolean = false,
    val blockedArtists: List<String> = emptyList(),
    // Themes
    val paletteId: String = "dynamic",
    val customPrimary: Float = 200f,
    val customSecondary: Float = 320f,
    val customTint: Float = 0.3f,
    // App background (off by default)
    val background: AppBackground = AppBackground.OFF,
    val backgroundUri: String = "",
    val backgroundIsVideo: Boolean = false,
    val backgroundDim: Float = 0.45f,
    val backgroundBlur: Float = 0f,
    val surfaceOpacity: Float = 0.78f,
    val backgroundMotion: Boolean = true,
    val weatherEnabled: Boolean = false,
    val weatherCity: String = "",
    val weatherLat: Float = 0f,
    val weatherLon: Float = 0f,
    val solidColor: Long = 0xFF10131C,
    // Theme studio
    val customThemes: List<CustomTheme> = emptyList(),
    // Shape of the bars
    val navCorner: Float = 30f,
    val navHeight: Float = 66f,
    val navSideMargin: Float = 16f,
    val miniCorner: Float = 34f,
    val miniDismiss: Boolean = true,
    val miniRoundArt: Boolean = true,
    // Providers
    val subsonicUrl: String = "",
    val subsonicUser: String = "",
    val subsonicPassword: String = "",
    val aiProvider: AiProvider = AiProvider.OPENAI,
    val deeplKey: String = "",
    val webdavUrl: String = "",
    val webdavUser: String = "",
    val webdavPassword: String = "",
    val schema: Int = 0,
    // Motion and effects
    val transition: Transition = Transition.SLIDE,
    val effect: Effect = Effect.NONE,
    val effectAmount: Float = 0.5f,
    val pressBounce: Boolean = true,
    val visualizer: Boolean = false,
    // Mini player and notification
    val miniPrevious: Boolean = true,
    val miniNext: Boolean = true,
    val miniLike: Boolean = true,
    val miniHeight: Float = 68f,
    val notificationFirst: NotificationButton = NotificationButton.REPEAT,
    val notificationSecond: NotificationButton = NotificationButton.LIKE,
    // Lyrics providers and word sync
    val lyricsSources: List<LyricsSource> = LyricsSource.entries,
    val wordStyle: WordStyle = WordStyle.FILL,
    val wordByWord: Boolean = true,
    val romanize: Boolean = false,
    val translate: Boolean = false,
    val translateTo: String = "en",
    val aiEndpoint: String = "",
    val aiKey: String = "",
    val aiModel: String = "",
    // Sources and audio
    val musicSource: MusicSource = MusicSource.YOUTUBE,
    val codec: Codec = Codec.BEST,
    val crossfadeSeconds: Int = 0,
    val mono: Boolean = false,
    val balance: Float = 0f,
    val spatial: Boolean = false,
    val spatialSeconds: Float = 10f,
    val crossfeed: Float = 0f,
    val preampDb: Float = 0f,
    val reverb: Reverb = Reverb.OFF,
    val audioFocus: Boolean = true,
    val offload: Boolean = false,
    val historyThreshold: Int = 30,
    // Scrobbling
    val listenBrainzToken: String = "",
    val lastFmKey: String = "",
    val lastFmSecret: String = "",
    val lastFmSession: String = "",
    val lastFmUser: String = "",
    // Listen together
    val togetherName: String = "",
    val togetherServer: String = "wss://metroserverx.meowery.eu/ws",
    val togetherNotify: Boolean = true,
    // Updates
    val updateAutoCheck: Boolean = true,
    val updatePrerelease: Boolean = false,
    val updateRepo: String = "cadentmanticore/cadence-android",
)

private val Context.store by preferencesDataStore("cadence_settings")

/** All preferences live in one JSON document, so every change is saved instantly and backups are trivial. */
class SettingsStore(private val context: Context, private val scope: CoroutineScope) {
    private val key = stringPreferencesKey("settings_json")
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

    private val state = MutableStateFlow(
        runBlocking { decode(context.store.data.first()[key]) },
    )
    val flow: StateFlow<Settings> = state.asStateFlow()
    val value: Settings get() = state.value

    fun decode(raw: String?): Settings =
        migrate(raw?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings())

    /** Settings written by older releases gain the lyrics providers added since. */
    private fun migrate(s: Settings): Settings =
        if (s.schema >= 500) s else s.copy(schema = 500, lyricsSources = (s.lyricsSources + LyricsSource.entries).distinct())

    fun encode(s: Settings): String = json.encodeToString(Settings.serializer(), s)

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value)
        if (next == state.value) return
        state.value = next
        scope.launch { context.store.edit { it[key] = encode(state.value) } }
    }
}
