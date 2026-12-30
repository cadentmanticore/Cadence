package com.cadentelite.cadence

import com.cadentelite.cadence.playback.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundEngineTest {
    private val rate = 44_100

    private fun run(params: SoundEngine.Params, seconds: Int, amplitude: Float, check: (Int, SoundEngine) -> Unit) {
        val engine = SoundEngine().apply { this.params = params; configure(rate) }
        for (i in 0 until rate * seconds) {
            val x = (sin(2 * PI * 440 * i / rate) * amplitude).toFloat()
            engine.process(x, x)
            check(i, engine)
        }
    }

    /** The old 8D effect jumped in volume at every buffer, which sounded like a fan or rain. */
    @Test
    fun eightDHasNoJumps() {
        var lastL = 0f
        var lastR = 0f
        var worst = 0f
        run(SoundEngine.Params(spatial = true, circleSeconds = 4f, depth = 1f, room = 0f), 9, 10_000f) { i, e ->
            if (i > rate) worst = max(worst, max(abs(e.left - lastL), abs(e.right - lastR)))
            lastL = e.left
            lastR = e.right
        }
        // A clean 440 Hz tone at this level moves about 630 per sample.
        assertTrue("largest step was $worst", worst < 700f)
    }

    @Test
    fun loudBoostNeverClips() {
        var peak = 0f
        run(SoundEngine.Params(gain = 2f, bass = 1f, clarity = 1f, width = 2f, stable = true), 2, 30_000f) { _, e ->
            peak = max(peak, max(abs(e.left), abs(e.right)))
        }
        assertTrue(peak <= 32_767f)
    }

    @Test
    fun stableVolumeLiftsQuietSongs() {
        var peak = 0f
        run(SoundEngine.Params(stable = true, stableStrength = 1f), 6, 1_500f) { i, e ->
            if (i > rate * 5) peak = max(peak, abs(e.left))
        }
        assertTrue("peak $peak", peak > 2_500f)
    }

    @Test
    fun warmthSaturatesWithoutClippingOrOffset() {
        var loudest = 0f
        run(SoundEngine.Params(warmth = 1f), 1, 30_000f) { _, e -> loudest = maxOf(loudest, kotlin.math.abs(e.left)) }
        org.junit.Assert.assertTrue("too loud: $loudest", loudest <= 32767f)
        run(SoundEngine.Params(warmth = 1f), 1, 0f) { _, e -> org.junit.Assert.assertEquals(0f, e.left, 1f) }
    }
}
