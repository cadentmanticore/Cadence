package com.cadentelite.cadence.resonance

import kotlin.math.abs

/** Estimates how far the phone clock is from the server, using the median of recent round trips. */
class ServerClock(private val size: Int = 9) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    fun sample(sentAt: Long, serverAt: Long, receivedAt: Long) {
        val trip = receivedAt - sentAt
        if (trip < 0 || trip > 8000) return
        samples.addLast(serverAt - (sentAt + receivedAt) / 2 to trip)
        while (samples.size > size) samples.removeFirst()
    }

    /** Slow round trips are the least trustworthy, so only the faster half votes. */
    val offset: Long
        get() {
            if (samples.isEmpty()) return 0
            val best = samples.sortedBy { it.second }.take((samples.size + 1) / 2).map { it.first }.sorted()
            return best[best.size / 2]
        }
}

sealed interface Correction {
    data object Keep : Correction
    data class Nudge(val speed: Float) : Correction
    data class Jump(val toMs: Long) : Correction
}

fun expectedPosition(positionMs: Long, playing: Boolean, updatedMs: Long, serverNow: Long): Long =
    positionMs + if (playing) (serverNow - updatedMs).coerceAtLeast(0) else 0

/**
 * Small drift is inaudible, medium drift is closed by playing very slightly faster or slower
 * (pitch is kept), and large drift jumps a little ahead to absorb the buffering it causes.
 */
fun correct(expected: Long, actual: Long, toleranceMs: Int, jumpMs: Int, baseSpeed: Float = 1f): Correction {
    val drift = expected - actual
    return when {
        abs(drift) <= toleranceMs -> Correction.Keep
        abs(drift) <= jumpMs -> {
            val push = if (abs(drift) > 300) 0.04f else 0.015f
            Correction.Nudge(baseSpeed * (1f + if (drift > 0) push else -push))
        }
        else -> Correction.Jump(expected + 250)
    }
}
