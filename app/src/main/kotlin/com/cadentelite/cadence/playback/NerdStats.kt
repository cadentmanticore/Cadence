package com.cadentelite.cadence.playback

import kotlinx.coroutines.flow.MutableStateFlow

/** Facts about the stream being played, published by the service only while nerd stats are on. */
data class NerdInfo(
    val codec: String = "—",
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val channels: Int = 0,
    val bufferedMs: Long = 0,
    val source: String = "—",
    val gainDb: Float = 0f,
    val session: Int = 0,
)

object NerdStats {
    val state = MutableStateFlow(NerdInfo())
}
