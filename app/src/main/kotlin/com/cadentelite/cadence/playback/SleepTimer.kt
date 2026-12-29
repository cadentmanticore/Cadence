package com.cadentelite.cadence.playback

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

data class Sleep(val endsAt: Long = 0, val endOfSong: Boolean = false) {
    val active get() = endsAt > 0 || endOfSong
    val remainingMs get() = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
}

object SleepTimer {
    val state = MutableStateFlow(Sleep())

    fun minutes(value: Int) {
        state.value = Sleep(endsAt = SystemClock.elapsedRealtime() + value * 60_000L)
    }

    fun endOfSong() {
        state.value = Sleep(endOfSong = true)
    }

    fun cancel() {
        state.value = Sleep()
    }
}
