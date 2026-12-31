package com.cadentelite.cadence.developer

import com.cadentelite.cadence.settings.ErrorAction
import com.cadentelite.cadence.settings.Plus

data class CadenceError(val code: String, val title: String, val meaning: String, val fix: String, val fixCommand: String)

object Errors {
    val all = listOf(
        CadenceError("CAD-100", "Offline", "There is no internet connection.", "Play cached or downloaded songs until you are back online.", "open cached"),
        CadenceError("CAD-101", "Connection failed", "The music server could not be reached.", "Check the network, then retry.", "retry"),
        CadenceError("CAD-102", "Timed out", "The server took too long to answer.", "Give it more retries on slow networks.", "set errorRetries 4; retry"),
        CadenceError("CAD-103", "Link refused", "The stream link expired or was rejected.", "Throw away the saved link and fetch a new one.", "fix links; retry"),
        CadenceError("CAD-104", "File missing", "A song file is no longer where it was.", "Remove the broken download and stream it again.", "fix download; retry"),
        CadenceError("CAD-105", "Stuck loading", "Playback stopped moving.", "The stall guard restarts the stream.", "set stallGuard true; retry"),
        CadenceError("CAD-201", "Bad data", "The audio data is damaged or in an unknown container.", "Clear the cached copy.", "fix cache; retry"),
        CadenceError("CAD-301", "Cannot decode", "This phone cannot decode that format.", "Ask for AAC instead of Opus.", "set codec AAC; fix links; retry"),
        CadenceError("CAD-302", "Audio output", "The audio device refused to start.", "Turn off audio offload.", "set offload false; retry"),
        CadenceError("CAD-401", "Signed out", "Your Cadence session ended (E_AUTH, E_EXPIRED, E_REFRESH).", "Sign in again.", "open resonance"),
        CadenceError("CAD-429", "Slow down", "A server or music source received too many requests (E_RATE).", "Wait a minute, then retry.", "retry"),
        CadenceError("CAD-503", "Server unavailable", "The Cadence server is in maintenance or missing a provider (E_MAINTENANCE, E_NO_PROVIDER).", "Check which server you use.", "server status"),
        CadenceError("CAD-900", "Unknown", "Something unexpected happened.", "Retry, then check the log.", "retry; log 20"),
    )

    private val aliases = mapOf("E_AUTH" to "CAD-401", "E_EXPIRED" to "CAD-401", "E_REFRESH" to "CAD-401", "E_RATE" to "CAD-429", "E_MAINTENANCE" to "CAD-503", "E_NO_PROVIDER" to "CAD-503")

    fun find(code: String): CadenceError? {
        val wanted = aliases[code.uppercase()] ?: code
        return all.firstOrNull { it.code.equals(wanted, true) || it.code.endsWith("-$wanted") }
    }

    /** Maps a Media3 PlaybackException error code to a Cadence code. */
    fun fromPlayer(errorCode: Int): String = when (errorCode) {
        2001 -> "CAD-101"
        2002, 1003 -> "CAD-102"
        2004, 2007, 2008 -> "CAD-103"
        2005, 2006 -> "CAD-104"
        in 3000..3999 -> "CAD-201"
        in 4000..4999 -> "CAD-301"
        in 5000..5999 -> "CAD-302"
        else -> "CAD-900"
    }

    sealed interface Step {
        data class Retry(val delayMs: Int) : Step
        data object Skip : Step
        data object Stop : Step
        data object Stay : Step
    }

    /** What the player does next, entirely from the person's own rules. */
    fun decide(code: String, attempt: Int, skipsInARow: Int, hasNext: Boolean, isLocal: Boolean, rules: Plus): Step {
        if (!isLocal && attempt < rules.errorRetries) return Step.Retry(rules.errorRetryDelayMs)
        return when (rules.errorOverrides[code] ?: rules.errorAction) {
            ErrorAction.SKIP -> if (hasNext && skipsInARow < rules.errorMaxSkips) Step.Skip else Step.Stop
            ErrorAction.STOP -> Step.Stop
            ErrorAction.STAY -> Step.Stay
        }
    }
}
