package com.cadentelite.cadence.yt

/** When a source says "too many requests" it rests, and the next one in line answers instead. */
class Rotation<T>(private val order: List<T>, private val restMs: Long = 600_000, private val now: () -> Long = System::currentTimeMillis) {
    private val resting = java.util.concurrent.ConcurrentHashMap<Any, Long>()

    fun rest(source: T) { resting[source as Any] = now() + restMs }

    fun ready(source: T) = (resting[source as Any] ?: 0) <= now()

    /** The chosen source first, then the rest of the line, skipping the ones resting. */
    fun line(chosen: T): List<T> = (listOf(chosen) + order.filter { it != chosen }).filter(::ready).ifEmpty { listOf(chosen) }
}

fun isRateLimit(error: Throwable) = error.message?.contains("429") == true
