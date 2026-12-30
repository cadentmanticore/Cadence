package com.cadentelite.cadence.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.cadentelite.cadence.settings.Settings
import java.nio.ByteBuffer

/** Runs [SoundEngine] inside ExoPlayer on stereo 16 bit audio. Values apply live. */
class SpaceProcessor : BaseAudioProcessor() {
    private val engine = SoundEngine()

    fun update(s: Settings) {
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
            output.putShort(engine.left.toInt().toShort())
            output.putShort(engine.right.toInt().toShort())
        }
        output.flip()
    }

    override fun onFlush() = engine.reset()

    override fun onReset() = engine.reset()
}
