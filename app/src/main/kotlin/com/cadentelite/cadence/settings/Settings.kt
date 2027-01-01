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
@Serializable enum class AccentSource(val label: String) { ARTWORK("Playing song"), WALLPAPER("Wallpaper"), CUSTOM("Custom") }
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
@Serializable enum class HomeSection(val label: String) {
    MOODS("Mood chips"), QUICK("Jump back in"), MIX("Your heavy rotation"), DISCOVER("Online shelves"),
    HERO("Resume hero card"), PICKS("Quick picks"), KEEP("Keep listening"), MADE("Made for you"), SIMILAR("Similar to what you play"),
    CHARTS("Trending charts"), RELEASES("New releases"), ARTISTS("Your artists"), FORGOTTEN("Forgotten favourites"),
    PLAYLISTS("Your playlists"), STATS("Your week")
}
val defaultHomeSections = listOf(
    HomeSection.MOODS, HomeSection.HERO, HomeSection.PICKS, HomeSection.KEEP, HomeSection.QUICK, HomeSection.MADE,
    HomeSection.CHARTS, HomeSection.SIMILAR, HomeSection.FORGOTTEN, HomeSection.MIX, HomeSection.ARTISTS,
    HomeSection.RELEASES, HomeSection.PLAYLISTS, HomeSection.STATS, HomeSection.DISCOVER,
)
@Serializable enum class HomeLogo(val label: String) { BOTH("Logo and name"), MARK("Logo only"), WORDMARK("Name only"), NONE("Hidden") }
@Serializable enum class ChartSource(val label: String) { APPLE("Apple Music"), DEEZER("Deezer") }
@Serializable enum class LockMethod(val label: String) { SYSTEM("Fingerprint / phone lock"), PIN("Cadence PIN") }
@Serializable enum class FullLyricsBackdrop(val label: String) { ART("Blurred artwork"), GRADIENT("Colour gradient"), BLACK("True black") }
@Serializable enum class AodVariant(val label: String) {
    CUSTOM("My layout"), MINIMAL("Minimal"), NOW_PLAYING("Now playing"), LYRIC_STAGE("Lyric stage"), NIGHTSTAND("Nightstand"), POSTER("Poster"), VINYL("Turntable")
}
@Serializable enum class WidgetPart(val label: String) { ART("Artwork"), TITLE("Title"), ARTIST("Artist"), PLAY("Play / pause"), PREVIOUS("Previous"), NEXT("Next"), LIKE("Like"), PROGRESS("Progress"), CLOCK("Clock"), DATE("Date"), LOGO("Cadence logo"), TEXT("Your text"), SEARCH("Search"), SHUFFLE("Shuffle"), BARS("Music bars") }
@Serializable enum class WidgetFill(val label: String) { ARTWORK("Blurred artwork"), PALETTE("Artwork colours"), SOLID("Solid colour"), GRADIENT("Two colours"), CLEAR("Transparent") }
/** x, y are the centre and size the height, all as fractions of the widget. */
@Serializable data class WidgetElement(val part: WidgetPart, val x: Float = 0.5f, val y: Float = 0.5f, val size: Float = 0.2f)
@Serializable data class CustomWidget(
    val id: String,
    val name: String,
    val fill: WidgetFill = WidgetFill.PALETTE,
    val color: Long = 0xFF15161C,
    val color2: Long = 0xFF5B3FD1,
    val ink: Long = 0xFFFFFFFF,
    val accent: Long = 0xFF9DB4FF,
    val corner: Float = 0.18f,
    val opacity: Float = 1f,
    val dim: Float = 0.35f,
    val text: String = "Cadence",
    val elements: List<WidgetElement> = listOf(
        WidgetElement(WidgetPart.ART, 0.2f, 0.5f, 0.76f), WidgetElement(WidgetPart.TITLE, 0.68f, 0.24f, 0.16f),
        WidgetElement(WidgetPart.ARTIST, 0.68f, 0.43f, 0.12f), WidgetElement(WidgetPart.PREVIOUS, 0.52f, 0.73f, 0.24f),
        WidgetElement(WidgetPart.PLAY, 0.68f, 0.73f, 0.32f), WidgetElement(WidgetPart.NEXT, 0.84f, 0.73f, 0.24f),
    ),
)

@Serializable enum class AppBackground(val label: String) {
    OFF("Off"), SOLID("Solid color"), SKY("Live weather"), ARTWORK("Current artwork"), VIDEO("Song video"), CUSTOM("My image, GIF or video"),
    MESH("Artwork colour flow"), DAYLIGHT("Time-of-day light"), PULSE("Playback pulse")
}
@Serializable enum class Effect(val label: String) {
    NONE("Off"), HORIZON("Sound horizon"), AURORA("Artwork aurora"), PULSE("Bass pulse"), RIBBONS("Melody ribbons"), EDGE("Edge glow"), PROGRESS("Song journey")
}
@Serializable enum class Transition(val label: String) { SLIDE("Slide"), FADE("Fade"), ZOOM("Zoom"), RISE("Rise"), NONE("None") }
@Serializable enum class LyricsSource(val label: String) {
    BETTERLYRICS("BetterLyrics"), LIMUSIC("Limusic"), LRCRED("lrc.red"), LRCLIB("LRCLIB"), LYRICSPLUS("LyricsPlus / YouLy+"), MUSIXMATCH("Musixmatch (your key)"), DEEZER("Deezer Lyrics"),
    BINIMUM("Binimum"), APPLE("Apple Music (Paxsenix)"), UNISON("Unison"), SIMPMUSIC("SimpMusic"), KUGOU("KuGou"),
    NETEASE("NetEase"), QQMUSIC("QQ Music"), YOUTUBE("YouTube Music"), LYRICSOVH("Lyrics.ovh")
}
@Serializable enum class MusicSource(val label: String) {
    YOUTUBE("YouTube Music"), JIOSAAVN("JioSaavn 320"), SOUNDCLOUD("SoundCloud"), BANDCAMP("Bandcamp"),
    AUDIUS("Audius"), DEEZER("Deezer catalogue"), APPLE("Apple catalogue"), SPOTIFY("Spotify catalogue"), QQ("QQ Music"), KUGOU("KuGou"), ARCHIVE("Archive lossless"), RADIO("Live radio"), SUBSONIC("My server")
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
@Serializable enum class AutoTab(val label: String) { FOR_YOU("For you"), HOME("Home"), LIKED("Liked"), LIBRARY("Library"), DISCOVER("Discover") }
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

/** Newer preferences, grouped because one class can't take more than 255 constructor arguments. */
@Serializable
data class Extra(
    val homeLogo: HomeLogo = HomeLogo.BOTH,
    val homeGreeting: Boolean = true,
    val quickPickRows: Int = 4,
    val chartSource: ChartSource = ChartSource.APPLE,
    val chartCount: Int = 20,
    val similarShelves: Int = 2,
    val sectionSpacing: Float = 8f,
    val matchStrictness: Float = 0.45f,
    val spotifyClientId: String = "",
    val spotifyClientSecret: String = "",
    val musixmatchKey: String = "",
    val lockMethod: LockMethod = LockMethod.SYSTEM,
    val pinHash: String = "",
    val lockAfterSeconds: Int = 30,
    val videoMode: Boolean = false,
    val videoQuality: Int = 480,
    val videoFill: Boolean = false,
    val headingFontSeparate: Boolean = false,
    val headingFont: AppFont = AppFont.OUTFIT,
    val headingScale: Float = 1f,
    val headingWeight: Int = 800,
    val letterSpacing: Float = 0f,
    val lineHeightScale: Float = 1f,
    val uppercaseSections: Boolean = false,
    val lyricsFontSeparate: Boolean = false,
    val lyricsFont: AppFont = AppFont.OUTFIT,
    val fullLyricsLogo: Boolean = true,
    val fullLyricsControls: Boolean = true,
    val fullLyricsKeepAwake: Boolean = true,
    val fullLyricsBackdrop: FullLyricsBackdrop = FullLyricsBackdrop.ART,
    val effectSpeed: Float = 1f,
    val effectReactivity: Float = 1f,
    val studioEq: Boolean = false,
    val studioBands: List<Float> = List(10) { 0f },
    val studioQ: Float = 1.2f,
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val compressor: Float = 0f,
    val vocalReduce: Float = 0f,
    val aodVariant: AodVariant = AodVariant.CUSTOM,
    val aodAutoCharging: Boolean = false,
    val aodNightDim: Boolean = true,
    val aodNightFrom: Int = 23,
    val aodNightTo: Int = 6,
    val resonanceUrl: String = "",
    val resonanceToken: String = "",
    val resonanceUser: String = "",
    val resonanceName: String = "",
    val resonanceShareActivity: Boolean = true,
    val resonanceToleranceMs: Int = 1500,
    val resonanceGuestsControl: Boolean = false,
    val discordWebhook: String = "",
    val discordWebhookOn: Boolean = false,
    val backupFolder: String = "",
    val backupEveryHours: Int = 24,
    val lastFolderBackup: Long = 0,
    val autoListLimit: Int = 50,
    val autoSpeedButton: Boolean = false,
    val autoSleepButton: Boolean = false,
    val customWidgets: List<CustomWidget> = emptyList(),
    val stallGuard: Boolean = true,
    val stallSeconds: Int = 12,
    val plus: Plus = Plus(),
)

@Serializable
data class Settings(
    // Appearance
    val theme: ThemeMode = ThemeMode.BLACK,
    val accent: AccentSource = AccentSource.CUSTOM,
    val accentHue: Float = 0f,
    val accentSaturation: Float = 0f,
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
    val homeSections: List<HomeSection> = defaultHomeSections,
    // App lock
    // Music video
    // Typography
    // Full screen lyrics
    // Visual effects
    // Studio EQ and dynamics (software, identical on every phone)
    // AOD behaviour
    // Resonance account
    // Sharing and backup
    // Android Auto extras
    // Custom widgets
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
    val stableVolume: Boolean = true,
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
    val widgetCorner: Float = 40f,
    val widgetFont: AppFont = AppFont.OUTFIT,
    val widgetTextScale: Float = 1.15f,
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
    val extra: Extra = Extra(),
) {
    val homeLogo: HomeLogo get() = extra.homeLogo
    val homeGreeting: Boolean get() = extra.homeGreeting
    val quickPickRows: Int get() = extra.quickPickRows
    val chartSource: ChartSource get() = extra.chartSource
    val chartCount: Int get() = extra.chartCount
    val similarShelves: Int get() = extra.similarShelves
    val sectionSpacing: Float get() = extra.sectionSpacing
    val matchStrictness: Float get() = extra.matchStrictness
    val spotifyClientId: String get() = extra.spotifyClientId
    val spotifyClientSecret: String get() = extra.spotifyClientSecret
    val musixmatchKey: String get() = extra.musixmatchKey
    val lockMethod: LockMethod get() = extra.lockMethod
    val pinHash: String get() = extra.pinHash
    val lockAfterSeconds: Int get() = extra.lockAfterSeconds
    val videoMode: Boolean get() = extra.videoMode
    val videoQuality: Int get() = extra.videoQuality
    val videoFill: Boolean get() = extra.videoFill
    val headingFontSeparate: Boolean get() = extra.headingFontSeparate
    val headingFont: AppFont get() = extra.headingFont
    val headingScale: Float get() = extra.headingScale
    val headingWeight: Int get() = extra.headingWeight
    val letterSpacing: Float get() = extra.letterSpacing
    val lineHeightScale: Float get() = extra.lineHeightScale
    val uppercaseSections: Boolean get() = extra.uppercaseSections
    val lyricsFontSeparate: Boolean get() = extra.lyricsFontSeparate
    val lyricsFont: AppFont get() = extra.lyricsFont
    val fullLyricsLogo: Boolean get() = extra.fullLyricsLogo
    val fullLyricsControls: Boolean get() = extra.fullLyricsControls
    val fullLyricsKeepAwake: Boolean get() = extra.fullLyricsKeepAwake
    val fullLyricsBackdrop: FullLyricsBackdrop get() = extra.fullLyricsBackdrop
    val effectSpeed: Float get() = extra.effectSpeed
    val effectReactivity: Float get() = extra.effectReactivity
    val studioEq: Boolean get() = extra.studioEq
    val studioBands: List<Float> get() = extra.studioBands
    val studioQ: Float get() = extra.studioQ
    val bassShelfDb: Float get() = extra.bassShelfDb
    val trebleShelfDb: Float get() = extra.trebleShelfDb
    val compressor: Float get() = extra.compressor
    val vocalReduce: Float get() = extra.vocalReduce
    val aodVariant: AodVariant get() = extra.aodVariant
    val aodAutoCharging: Boolean get() = extra.aodAutoCharging
    val aodNightDim: Boolean get() = extra.aodNightDim
    val aodNightFrom: Int get() = extra.aodNightFrom
    val aodNightTo: Int get() = extra.aodNightTo
    val resonanceUrl: String get() = extra.resonanceUrl
    val resonanceToken: String get() = extra.resonanceToken
    val resonanceUser: String get() = extra.resonanceUser
    val resonanceName: String get() = extra.resonanceName
    val resonanceShareActivity: Boolean get() = extra.resonanceShareActivity
    val resonanceToleranceMs: Int get() = extra.resonanceToleranceMs
    val resonanceGuestsControl: Boolean get() = extra.resonanceGuestsControl
    val discordWebhook: String get() = extra.discordWebhook
    val discordWebhookOn: Boolean get() = extra.discordWebhookOn
    val backupFolder: String get() = extra.backupFolder
    val backupEveryHours: Int get() = extra.backupEveryHours
    val lastFolderBackup: Long get() = extra.lastFolderBackup
    val autoListLimit: Int get() = extra.autoListLimit
    val autoSpeedButton: Boolean get() = extra.autoSpeedButton
    val autoSleepButton: Boolean get() = extra.autoSleepButton
    val customWidgets: List<CustomWidget> get() = extra.customWidgets
    val stallGuard: Boolean get() = extra.stallGuard
    val stallSeconds: Int get() = extra.stallSeconds
    val plus: Plus get() = extra.plus
    fun plus(change: Plus.() -> Plus): Settings = copy(extra = extra.copy(plus = extra.plus.change()))
}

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
    private fun migrate(s: Settings): Settings = calm(songColors(monochrome(older(s))))

    /**
     * 2.00: colour no longer changes on its own unless chosen, and the ribbon and glow screen effects are gone.
     * Nothing else you set is touched.
     */
    private fun calm(s: Settings): Settings {
        if (s.schema >= 1200) return s
        val automatic = s.paletteId == "dynamic" && s.accent == AccentSource.ARTWORK && s.accentSaturation == 0f
        return s.copy(schema = 1200, effect = Effect.NONE, accent = if (automatic) AccentSource.CUSTOM else s.accent)
    }

    /** 1.10: the untouched black and white default now takes its colour from the song. */
    private fun songColors(s: Settings): Settings {
        if (s.schema >= 1100) return s
        val untouched = s.paletteId == "dynamic" && s.accent == AccentSource.CUSTOM && s.accentSaturation == 0f
        return s.copy(schema = 1100, accent = if (untouched) AccentSource.ARTWORK else s.accent)
    }

    /** 1.00 moves the old purple default to black and white. A theme you picked yourself is kept. */
    private fun monochrome(s: Settings): Settings {
        if (s.schema >= 1000) return s
        val untouched = s.paletteId == "dynamic" && s.accentHue == 262f && s.accent != AccentSource.WALLPAPER
        return if (!untouched) s.copy(schema = 1000)
        else s.copy(schema = 1000, theme = ThemeMode.BLACK, accent = AccentSource.CUSTOM, accentHue = 0f, accentSaturation = 0f)
    }

    private fun older(s: Settings): Settings =
        if (s.schema >= 700) s else s.copy(
            schema = 700,
            lyricsSources = (s.lyricsSources + LyricsSource.entries).distinct(),
            // Older installs get the fix for songs stuck on loading, and the new home layout.
            stableVolume = true,
            autoTabs = (listOf(AutoTab.FOR_YOU) + s.autoTabs).distinct().take(4),
            homeSections = defaultHomeSections,
        )

    fun encode(s: Settings): String = json.encodeToString(Settings.serializer(), s)

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value)
        if (next == state.value) return
        state.value = next
        scope.launch { context.store.edit { it[key] = encode(state.value) } }
    }
}
