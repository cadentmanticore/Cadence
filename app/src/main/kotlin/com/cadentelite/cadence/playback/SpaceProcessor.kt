package com.cadentelite.cadence.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.cadentelite.cadence.settings.Settings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Preamp, mono, balance, crossfeed and 8D panning on stereo 16 bit audio. Values apply live. */
class SpaceProcessor : BaseAudioProcessor() {
    @Volatile private var gain = 1f
    @Volatile private var mono = false
    @Volatile private var balance = 0f
    @Volatile private var spatial = false
    @Volatile private var circle = 10f
    @Volatile private var crossfeed = 0f

    private var frames = 0L
    private var lowLeft = 0f
    private var lowRight = 0f

    fun update(s: Settings) {
        gain = 10f.pow(s.preampDb / 20f)
        mono = s.mono
        balance = s.balance.coerceIn(-1f, 1f)
        spatial = s.spatial
        circle = s.spatialSeconds.coerceAtLeast(2f)
        crossfeed = s.crossfeed.coerceIn(0f, 1f)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val neutral = gain == 1f && !mono && balance == 0f && !spatial && crossfeed == 0f
        if (neutral) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        val rate = inputAudioFormat.sampleRate.toFloat()
        // A one pole low pass around 700 Hz: what one speaker leaks to the far ear.
        val alpha = (2 * PI.toFloat() * 700f / rate).let { it / (it + 1f) }
        var panLeft = 1f
        var panRight = 1f
        while (inputBuffer.remaining() >= 4) {
            var l = inputBuffer.short.toFloat()
            var r = inputBuffer.short.toFloat()
            if (mono) {
                val m = (l + r) / 2
                l = m
                r = m
            }
            if (crossfeed > 0f) {
                lowLeft += alpha * (l - lowLeft)
                lowRight += alpha * (r - lowRight)
                val mix = crossfeed * 0.45f
                val nl = (l + lowRight * mix) / (1f + mix)
                r = (r + lowLeft * mix) / (1f + mix)
                l = nl
            }
            if (spatial) {
                if (frames % 64 == 0L) {
                    val angle = (frames / rate / circle) * 2 * PI.toFloat()
                    val pan = sin(angle)
                    val distance = 0.85f + 0.15f * cos(angle)
                    panLeft = distance * (1f - 0.8f * pan.coerceAtLeast(0f))
                    panRight = distance * (1f + 0.8f * pan.coerceAtMost(0f))
                }
                l *= panLeft
                r *= panRight
                frames++
            }
            if (balance > 0) l *= 1 - balance else r *= 1 + balance
            output.putShort(limit(l * gain))
            output.putShort(limit(r * gain))
        }
        output.flip()
    }

    /** Soft knee near full scale so a boosted preamp doesn't crackle. */
    private fun limit(v: Float): Short {
        val knee = 29_000f
        val a = abs(v)
        if (a <= knee) return v.toInt().toShort()
        val over = (a - knee) / (32_767f - knee)
        val shaped = knee + (32_767f - knee) * (over / (1f + over))
        return (if (v < 0) -shaped else shaped).toInt().toShort()
    }

    override fun onReset() {
        frames = 0
        lowLeft = 0f
        lowRight = 0f
    }
}
