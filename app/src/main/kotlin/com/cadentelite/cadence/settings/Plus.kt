package com.cadentelite.cadence.settings

import com.cadentelite.cadence.algorithm.QueueStyle
import kotlinx.serialization.Serializable

@Serializable enum class LyricsEnter(val label: String) {
    NONE("None"), FADE("Fade"), RISE("Rise"), BLUR("Blur in"), FROST("Frosted"), CLEAR("Clear glass"),
    ZOOM("Zoom"), DROP("Drop"), SLIDE("Slide"), FLIP("Flip"), UNFOLD("Unfold"), DRIFT("Drift"),
}
@Serializable enum class ErrorAction(val label: String) { SKIP("Play the next song"), STOP("Stop"), STAY("Stay on this song") }
@Serializable enum class LogLevel(val label: String) { ERROR("Errors"), WARN("Warnings"), INFO("Info"), DEBUG("Debug") }

@Serializable enum class PeqType(val label: String) { PEAK("Bell"), LOW_SHELF("Low shelf"), HIGH_SHELF("High shelf"), LOW_PASS("Low cut-off"), HIGH_PASS("High cut-off") }

/** One band of the parametric equaliser. */
@Serializable data class PeqBand(val hz: Float = 1000f, val gainDb: Float = 0f, val q: Float = 1f, val type: PeqType = PeqType.PEAK)

/** Settings added in 1.00. Nested so the main class stays under the JVM argument limit. */
@Serializable
data class Plus(
    // Account role cached for badges; tokens live in the encrypted vault, never here.
    val role: String = "account",
    // Developer
    val developer: Boolean = false,
    val logLevel: LogLevel = LogLevel.INFO,
    val consoleStartup: String = "",
    val consoleAliases: Map<String, String> = emptyMap(),
    // What happens when a song will not play
    val errorRetries: Int = 2,
    val errorRetryDelayMs: Int = 0,
    val errorAction: ErrorAction = ErrorAction.SKIP,
    val errorMaxSkips: Int = 3,
    val errorToast: Boolean = true,
    val errorOverrides: Map<String, ErrorAction> = emptyMap(),
    // Lyrics entrance
    val lyricsEnter: LyricsEnter = LyricsEnter.BLUR,
    val lyricsEnterMs: Int = 450,
    val lyricsEnterAmount: Float = 1f,
    val lyricsStaggerMs: Int = 35,
    // Home and recommendations
    val tasteHome: Boolean = true,
    val showGenericShelves: Boolean = false,
    val discovery: Float = 0.25f,
    val artistVariety: Int = 3,
    val matchMyLanguages: Boolean = true,
    val heroScale: Float = 1f,
    val interests: List<String> = emptyList(),
    // Sound
    val warmth: Float = 0f,
    // Listening rooms: your own sound while inside a room
    val roomSound: Boolean = false,
    val roomBass: Float = 0f,
    val roomVocal: Float = 0f,
    val roomWarmth: Float = 0f,
    val roomWidth: Float = 1f,
    val roomRestore: List<Float> = emptyList(),
    val syncToleranceMs: Int = 60,
    val syncJumpMs: Int = 1200,
    // Community
    val countMyListening: Boolean = true,
    val animatedEmoji: Boolean = true,
    val chatTextSize: Float = 16f,
    val chatBubbles: Boolean = true,
    val chatAvatars: Boolean = true,
    val chatTimes: Boolean = true,
    val enterSends: Boolean = false,
    val quickReactions: List<String> = listOf(":cd_heart:", ":cd_fire:", ":cd_joy:", ":cd_clap:", ":cd_note:", ":cd_wow:"),
    val confirmDeletes: Boolean = true,
    val blockResonanceScreenshots: Boolean = false,
    // Added in 1.00
    val rotateSources: Boolean = true,
    val wifiQuality: Quality = Quality.AUTO,
    val mobileQuality: Quality = Quality.AUTO,
    // Added in 1.10
    val songColorStrength: Float = 1f,
    val soundPreset: String = "Reference",
    val punch: Float = 0f,
    val subBass: Float = 0f,
    val dither: Boolean = true,
    val parametric: List<PeqBand> = emptyList(),
    val shareTyping: Boolean = true,
    // Added in 2.00
    val queueStyle: QueueStyle = QueueStyle.BALANCED,
    val avoidRepeatHours: Int = 6,
    val languages: List<String> = emptyList(),
    val moreSources: Boolean = false,
    /** ARGB; 0 follows the theme. */
    val appBackground: Long = 0,
    val consoleBackground: Long = 0,
    val consoleText: Long = 0,
    val consoleTextSize: Float = 13f,
)
