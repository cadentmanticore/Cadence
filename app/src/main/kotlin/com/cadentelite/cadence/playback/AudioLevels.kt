package com.cadentelite.cadence.playback

import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Loudness of the music actually being played, split into low, mid and high, for visuals that
 * follow the song. Writes are tiny and lock free; readers poll once per frame.
 */
object AudioLevels {
    const val HISTORY = 48

    @Volatile var bass = 0f
        private set
    @Volatile var mid = 0f
        private set
    @Volatile var high = 0f
        private set

    /** Recent overall energy, oldest first when read from [head]. */
    val history = FloatArray(HISTORY)
    @Volatile var head = 0
        private set

    private var low = 0f
    private var wide = 0f

    fun measure(input: ByteBuffer, rate: Int) {
        if (rate <= 0) return
        val block = rate / 30 * 4
        var at = input.position()
        while (at + block <= input.limit()) {
            var b = 0f
            var m = 0f
            var h = 0f
            var n = 0
            var i = at
            while (i < at + block) {
                val x = input.getShort(i) / 32768f
                low += 0.02f * (x - low)
                wide += 0.3f * (x - wide)
                b += abs(low)
                m += abs(wide - low)
                h += abs(x - wide)
                n++
                i += 16
            }
            bass = (b / n * 4f).coerceIn(0f, 1f)
            mid = (m / n * 4f).coerceIn(0f, 1f)
            high = (h / n * 6f).coerceIn(0f, 1f)
            history[head % HISTORY] = (bass + mid + high) / 3f
            head = (head + 1) % HISTORY
            at += block
        }
    }

    fun silence() {
        bass = 0f
        mid = 0f
        high = 0f
        history.fill(0f)
    }
}
