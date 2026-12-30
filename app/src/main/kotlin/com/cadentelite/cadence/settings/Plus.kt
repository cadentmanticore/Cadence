package com.cadentelite.cadence.settings

import kotlinx.serialization.Serializable

@Serializable enum class LyricsEnter(val label: String) {
    NONE("None"), FADE("Fade"), RISE("Rise"), BLUR("Blur in"), FROST("Frosted"), CLEAR("Clear glass"),
    ZOOM("Zoom"), DROP("Drop"), SLIDE("Slide"), FLIP("Flip"), UNFOLD("Unfold"), DRIFT("Drift"),
}
@Serializable enum class ErrorAction(val label: String) { SKIP("Play the next song"), STOP("Stop"), STAY("Stay on this song") }
@Serializable enum class LogLevel(val label: String) { ERROR("Errors"), WARN("Warnings"), INFO("Info"), DEBUG("Debug") }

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
)
