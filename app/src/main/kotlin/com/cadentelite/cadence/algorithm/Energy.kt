package com.cadentelite.cadence.algorithm

/**
 * How energetic a song probably is, 0 (sleep) to 1 (peak club), read from the words around it.
 * This is an estimate, not audio analysis; the radio the song came from carries most of the mood.
 */
object Energy {
    private val hot = mapOf(
        "hardstyle" to 0.45f, "phonk" to 0.4f, "workout" to 0.4f, "gym" to 0.35f, "edm" to 0.35f, "club" to 0.3f, "party" to 0.3f,
        "dance" to 0.25f, "remix" to 0.2f, "sped up" to 0.3f, "nightcore" to 0.35f, "bass boosted" to 0.3f, "drill" to 0.25f,
        "trap" to 0.2f, "metal" to 0.35f, "punk" to 0.3f, "rock" to 0.15f, "banger" to 0.3f, "hype" to 0.3f, "dj " to 0.2f,
    )
    private val calm = mapOf(
        "sleep" to 0.4f, "lullaby" to 0.4f, "meditation" to 0.4f, "ambient" to 0.35f, "lofi" to 0.3f, "lo-fi" to 0.3f,
        "slowed" to 0.3f, "reverb" to 0.15f, "acoustic" to 0.25f, "unplugged" to 0.25f, "piano" to 0.25f, "chill" to 0.2f,
        "sad" to 0.2f, "ballad" to 0.25f, "instrumental" to 0.15f, "heartbreak" to 0.15f, "rain" to 0.15f, "soft" to 0.15f,
    )

    fun of(title: String, album: String? = null, durationSec: Int = 0): Float {
        val text = "$title ${album.orEmpty()} ".lowercase()
        var value = 0.55f
        for ((word, push) in hot) if (word in text) value += push
        for ((word, pull) in calm) if (word in text) value -= pull
        // Long tracks lean towards slower listening.
        if (durationSec > 330) value -= 0.08f
        return value.coerceIn(0f, 1f)
    }
}
