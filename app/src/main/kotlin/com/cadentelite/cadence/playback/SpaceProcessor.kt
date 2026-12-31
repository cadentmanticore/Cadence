package com.cadentelite.cadence.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.cadentelite.cadence.settings.Settings
import java.nio.ByteBuffer

/** Runs [SoundEngine] inside ExoPlayer on stereo 16 bit audio. Values apply live. */
class SpaceProcessor : BaseAudioProcessor() {
    private val engine = SoundEngine()

    @Volatile private var dither = true
    private var seed = 0x2545F491

    /** Triangular noise of one step, which turns rounding distortion into a faint steady floor. */
    private fun noise(): Float {
        fun next(): Float {
            seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
            return (seed ushr 8) / 16_777_216f
        }
        return next() - next()
    }

    private fun sample(v: Float): Short = kotlin.math.floor(v + 0.5f + if (dither) noise() else 0f).toInt().coerceIn(-32_768, 32_767).toShort()

    fun update(s: Settings) {
        dither = s.plus.dither
        engine.params = SoundEngine.Params.from(s)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        AudioLevels.measure(inputBuffer, inputAudioFormat.sampleRate)
        if (engine.params.neutral) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        engine.configure(inputAudioFormat.sampleRate)
        while (inputBuffer.remaining() >= 4) {
            engine.process(inputBuffer.short.toFloat(), inputBuffer.short.toFloat())
            output.putShort(sample(engine.left))
            output.putShort(sample(engine.right))
        }
        output.flip()
    }

    override fun onFlush() = engine.reset()

    override fun onReset() = engine.reset()
}
