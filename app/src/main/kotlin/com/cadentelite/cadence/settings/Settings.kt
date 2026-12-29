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
    MESH("Artwork colour flow"), DAYLIGHT("Time-of-day light"), PULSE("Playback pulse")
}
@Serializable enum class Effect(val label: String) { NONE("None"), SNOW("Snow"), RAIN("Rain"), PETALS("Petals"), FIREFLIES("Fireflies"), STARS("Twinkles"), BUBBLES("Bubbles") }
@Serializable enum class Transition(val label: String) { SLIDE("Slide"), FADE("Fade"), ZOOM("Zoom"), RISE("Rise"), NONE("None") }
@Serializable enum class LyricsSource(val label: String) {
    BETTERLYRICS("BetterLyrics"), LIMUSIC("Limusic"), LRCRED("lrc.red"), LRCLIB("LRCLIB"), LYRICSPLUS("LyricsPlus"),
    BINIMUM("Binimum"), APPLE("Apple Music (Paxsenix)"), UNISON("Unison"), SIMPMUSIC("SimpMusic"), KUGOU("KuGou"),
    NETEASE("NetEase"), QQMUSIC("QQ Music"), YOUTUBE("YouTube Music"), LYRICSOVH("Lyrics.ovh")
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

@Serializable enum class AppFont(val label: String) { JAKARTA("Jakarta"), FIGTREE("Figtree"), MANROPE("Manrope"), OUTFIT("Outfit"), NUNITO("Nunito Round"), SYSTEM("Phone font"), SERIF("Serif"), MONO("Mono") }
@Serializable enum class MotionStyle(val label: String, val damping: Float, val stiffness: Float) {
    SPRINGY("Springy", 0.6f, 380f), SMOOTH("Smooth", 0.9f, 300f), SNAPPY("Snappy", 0.85f, 900f), BOUNCY("Jelly", 0.45f, 320f), GENTLE("Gentle", 1f, 140f)
}
@Serializable enum class NavIndicator(val label: String) { PILL("Sliding pill"), BLOB("Liquid blob"), LINE("Top line"), DOT("Dot"), NONE("Colour only") }
@Serializable enum class SurfaceStyle(val label: String) { SOLID("Solid"), FROSTED("Frosted"), CLEAR("Clear glass"), LIQUID("Liquid 3D") }
@Serializable enum class SwipeDownAction(val label: String) { CLOSE("Stop and clear notification"), EXIT("Stop and exit Cadence"), OFF("Nothing") }
@Serializable enum class LyricsAnim(val label: String) { APPLE("Cupertino rise"), FLOW("Flowing fill"), GLOW("Neon glow"), BOUNCE("Bounce"), SLIDE("Slide in"), ZOOM("Spotlight zoom"), WAVE("Wave"), FADE("Soft fade"), CLASSIC("No motion") }
@Serializable enum class LyricsColor(val label: String) { ACCENT("Accent"), WHITE("Pure"), GRADIENT("Gradient") }
@Serializable enum class NerdField(val label: String) { CODEC("Codec"), BITRATE("Bitrate"), SAMPLE_RATE("Sample rate"), CHANNELS("Channels"), BUFFER("Buffer"), SOURCE("Source"), GAIN("Applied gain"), SESSION("Audio session"), DEVICE("Output device") }
@Serializable enum class PlayerBlock(val label: String) { HEADER("Top bar"), ART("Artwork"), TITLE("Title and like"), PROGRESS("Progress"), CONTROLS("Transport controls"), ACTIONS("Action row") }
@Serializable enum class AutoTab(val label: String) { HOME("Home"), LIKED("Liked"), LIBRARY("Library"), DISCOVER("Discover") }
@Serializable enum class WidgetTheme(val label: String) { ARTWORK("From artwork"), DARK("Dark"), LIGHT("Light"), ACCENT("Accent"), GLASS("Glass"), BLACK("Black") }
@Serializable enum class AodKind(val label: String) { CLOCK("Clock"), DATE("Date"), ART("Artwork"), TITLE("Song title"), ARTIST("Artist"), LYRIC("Live lyric"), PROGRESS("Progress"), CONTROLS("Controls"), BATTERY("Battery"), BARS("Music bars"), NEXT("Up next"), TEXT("Your text") }
@Serializable enum class AodClock(val label: String) { BOLD("Bold"), THIN("Thin"), STACKED("Stacked"), ANALOG("Analog"), WORDS("In words"), OUTLINE("Outline") }
@Serializable enum class AodColor(val label: String) { WHITE("White"), ACCENT("Accent"), AMBER("Night amber"), RED("Night red"), GREEN("Phosphor"), GRADIENT("Gradient") }
@Serializable enum class AodBackdrop(val label: String) { BLACK("True black"), ART("Faded artwork"), GLOW("Accent glow") }
@Serializable enum class AodTap(val label: String) { PLAY("Play / pause"), NEXT("Next song"), LIKE("Like song"), DIM("Dim / wake"), EXIT("Close AOD"), NONE("Nothing") }

/** One movable item on the always-on screen. x and y are the centre, as fractions of the screen. */
@Serializable data class AodItem(val kind: AodKind, val x: Float = 0.5f, val y: Float = 0.5f, val scale: Float = 1f, val visible: Boolean = true)

val defaultAodItems = listOf(
    AodItem(AodKind.CLOCK, 0.5f, 0.17f), AodItem(AodKind.DATE, 0.5f, 0.27f), AodItem(AodKind.ART, 0.5f, 0.47f),
    AodItem(AodKind.TITLE, 0.5f, 0.65f), AodItem(AodKind.ARTIST, 0.5f, 0.70f), AodItem(AodKind.PROGRESS, 0.5f, 0.76f),
    AodItem(AodKind.BATTERY, 0.5f, 0.93f), AodItem(AodKind.LYRIC, 0.5f, 0.82f, visible = false),
    AodItem(AodKind.CONTROLS, 0.5f, 0.85f, visible = false), AodItem(AodKind.BARS, 0.5f, 0.59f, visible = false),
    AodItem(AodKind.NEXT, 0.5f, 0.88f, visible = false), AodItem(AodKind.TEXT, 0.5f, 0.07f, visible = false),
)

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
    val appFont: AppFont = AppFont.JAKARTA,
    val textWeight: Int = 0,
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
    val updateRepo: String = "cadentmanticore/Cadence",
    // Feel
    val motionStyle: MotionStyle = MotionStyle.SPRINGY,
    val navIndicator: NavIndicator = NavIndicator.PILL,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.LIQUID,
    val glassOpacity: Float = 0.82f,
    val glassShine: Float = 0.6f,
    val glassTint: Float = 0.25f,
    val glassTilt: Boolean = true,
    val glassFlow: Float = 0.4f,
    val swipeDown: SwipeDownAction = SwipeDownAction.CLOSE,
    // Lyrics motion and type
    val lyricsAnim: LyricsAnim = LyricsAnim.APPLE,
    val lyricsColor: LyricsColor = LyricsColor.ACCENT,
    val lyricsWeight: Int = 800,
    val lyricsSpacing: Float = 1.22f,
    val lyricsGap: Float = 10f,
    val lyricsDim: Float = 0.32f,
    val lyricsBlurAmount: Float = 1.2f,
    val lyricsActiveScale: Float = 1.06f,
    val lyricsAnchor: Float = 0.3f,
    val lyricsScrollSpeed: Float = 1f,
    val lyricsGlow: Float = 0.6f,
    val lyricsLeadMs: Int = 150,
    // Sound
    val stableVolume: Boolean = false,
    val stableStrength: Float = 0.5f,
    val hissReduction: Float = 0f,
    val clarity: Float = 0f,
    val bassEnhance: Float = 0f,
    val stereoWidth: Float = 1f,
    val spatialDepth: Float = 0.7f,
    val spatialRoom: Float = 0.2f,
    val nerdStats: Boolean = false,
    val nerdFields: List<NerdField> = listOf(NerdField.CODEC, NerdField.BITRATE, NerdField.SAMPLE_RATE, NerdField.BUFFER),
    val nerdOpacity: Float = 0.8f,
    val nerdTop: Boolean = true,
    // Player layout
    val playerOrder: List<PlayerBlock> = PlayerBlock.entries,
    // Android Auto
    val autoTabs: List<AutoTab> = AutoTab.entries,
    val autoGridSongs: Boolean = false,
    val autoGridFolders: Boolean = true,
    val autoShuffleRow: Boolean = true,
    val autoHomeCount: Int = 12,
    val autoPlayOnConnect: Boolean = false,
    val autoSearchOnline: Boolean = true,
    val autoOnlineShelves: Boolean = true,
    val autoRadioButton: Boolean = true,
    val autoSeekButtons: Boolean = false,
    // Widgets
    val widgetTheme: WidgetTheme = WidgetTheme.ARTWORK,
    val widgetOpacity: Float = 0.96f,
    val widgetCorner: Float = 28f,
    val widgetFont: AppFont = AppFont.OUTFIT,
    val widgetTextScale: Float = 1f,
    // Always-on screen
    val aodItems: List<AodItem> = defaultAodItems,
    val aodClock: AodClock = AodClock.BOLD,
    val aodColor: AodColor = AodColor.WHITE,
    val aodBackdrop: AodBackdrop = AodBackdrop.BLACK,
    val aodBrightness: Float = 0.75f,
    val aodScreenBrightness: Float = 0.2f,
    val aodShift: Float = 16f,
    val aod24h: Boolean = false,
    val aodSeconds: Boolean = false,
    val aodText: String = "Stay in the music",
    val aodTap: AodTap = AodTap.PLAY,
    val aodDoubleTap: AodTap = AodTap.EXIT,
    val aodLongPress: AodTap = AodTap.LIKE,
    val aodSwipe: Boolean = true,
    val aodDimAfter: Int = 0,
    val aodExitOnPause: Int = 0,
    val aodLandscapeLock: Boolean = false,
    // Resonance
    val resonanceDirectory: String = "",
    val guestId: String = "",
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
        if (s.schema >= 600) s else s.copy(schema = 600, lyricsSources = (s.lyricsSources + LyricsSource.entries).distinct())

    fun encode(s: Settings): String = json.encodeToString(Settings.serializer(), s)

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value)
        if (next == state.value) return
        state.value = next
        scope.launch { context.store.edit { it[key] = encode(state.value) } }
    }
}
