package com.cadentelite.cadence.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.cadentelite.cadence.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.ln

data class EqInfo(val frequencies: List<Int> = emptyList(), val minLevel: Int = -1500, val maxLevel: Int = 1500)

object EqPresets {
    private val reference = listOf(60, 230, 910, 3600, 14000)
    val presets: Map<String, List<Float>> = linkedMapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
        "Bass lift" to listOf(6f, 4f, 0f, 0f, 1f),
        "Deep" to listOf(8f, 3f, -1f, -1f, 0f),
        "Vocal" to listOf(-2f, 0f, 4f, 3f, 0f),
        "Acoustic" to listOf(3f, 1f, 1f, 2f, 3f),
        "Electronic" to listOf(5f, 2f, -1f, 2f, 5f),
        "Rock" to listOf(5f, 2f, -1f, 2f, 4f),
        "Pop" to listOf(-1f, 2f, 4f, 2f, -1f),
        "Treble lift" to listOf(0f, 0f, 1f, 4f, 6f),
        "Night" to listOf(-4f, 0f, 2f, 1f, -3f),
    )

    /** Maps a five point curve (in dB) onto however many bands the phone has (in millibels). */
    fun levels(curve: List<Float>, info: EqInfo): List<Int> = info.frequencies.map { f ->
        val x = ln(f.toFloat().coerceAtLeast(20f))
        val xs = reference.map { ln(it.toFloat()) }
        val db = when {
            x <= xs.first() -> curve.first()
            x >= xs.last() -> curve.last()
            else -> {
                val i = xs.indexOfLast { it <= x }
                curve[i] + (curve[i + 1] - curve[i]) * (x - xs[i]) / (xs[i + 1] - xs[i])
            }
        }
        (db * 100).toInt().coerceIn(info.minLevel, info.maxLevel)
    }
}

/** Android's built in effects attached to the player's audio session. */
class AudioFx {
    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var session = 0

    fun attach(sessionId: Int, settings: Settings) {
        if (sessionId == 0) return
        if (sessionId != session) {
            release()
            session = sessionId
            equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
            bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
            virtualizer = runCatching { Virtualizer(0, sessionId) }.getOrNull()
            loudness = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
            equalizer?.let { eq ->
                runCatching {
                    val range = eq.bandLevelRange
                    info.value = EqInfo(
                        (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 },
                        range[0].toInt(), range[1].toInt(),
                    )
                }
            }
        }
        apply(settings)
    }

    fun apply(s: Settings) {
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = s.eqEnabled
                if (s.eqEnabled) {
                    val levels = s.eqBands.takeIf { it.size == eq.numberOfBands.toInt() }
                        ?: EqPresets.levels(EqPresets.presets[s.eqPreset] ?: EqPresets.presets.getValue("Flat"), info.value)
                    levels.forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.toShort()) }
                }
            }
        }
        runCatching {
            bass?.enabled = s.eqEnabled && s.bassBoost > 0
            if (s.eqEnabled) bass?.setStrength((s.bassBoost * 10).toShort())
        }
        runCatching {
            virtualizer?.enabled = s.eqEnabled && s.virtualizer > 0
            if (s.eqEnabled) virtualizer?.setStrength((s.virtualizer * 10).toShort())
        }
        runCatching {
            loudness?.setTargetGain(s.loudness * 10)
            loudness?.enabled = s.eqEnabled && s.loudness > 0
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bass?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bass = null
        virtualizer = null
        loudness = null
        session = 0
    }

    companion object {
        /** Band layout of this device, read by the equalizer screen. */
        val info = MutableStateFlow(EqInfo(listOf(60, 230, 910, 3600, 14000)))
    }
}
