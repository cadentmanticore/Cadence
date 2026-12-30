package com.cadentelite.cadence.algorithm

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/** One song the person has history with. Pure data, so the whole engine is unit tested. */
data class Listen(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val plays: Int,
    val listenedMs: Long,
    val lastPlayed: Long,
    val liked: Boolean,
)

enum class Script { LATIN, CYRILLIC, ARABIC, HEBREW, DEVANAGARI, BENGALI, TAMIL, TELUGU, THAI, HANGUL, KANA, HAN, OTHER }

fun scriptOf(text: String): Script {
    val counts = HashMap<Script, Int>()
    for (c in text) {
        if (!c.isLetter()) continue
        val s = when (c.code) {
            in 0x0000..0x024F, in 0x1E00..0x1EFF -> Script.LATIN
            in 0x0400..0x052F -> Script.CYRILLIC
            in 0x0600..0x06FF, in 0x0750..0x077F -> Script.ARABIC
            in 0x0590..0x05FF -> Script.HEBREW
            in 0x0900..0x097F -> Script.DEVANAGARI
            in 0x0980..0x09FF -> Script.BENGALI
            in 0x0B80..0x0BFF -> Script.TAMIL
            in 0x0C00..0x0C7F -> Script.TELUGU
            in 0x0E00..0x0E7F -> Script.THAI
            in 0xAC00..0xD7AF, in 0x1100..0x11FF -> Script.HANGUL
            in 0x3040..0x30FF -> Script.KANA
            in 0x4E00..0x9FFF -> Script.HAN
            else -> Script.OTHER
        }
        counts[s] = (counts[s] ?: 0) + 1
    }
    return counts.maxByOrNull { it.value }?.key ?: Script.LATIN
}

/** "A, B & C feat. D" counts for every name in it. */
fun artistsOf(line: String): List<String> =
    line.split(Regex("\\s*(?:,|&| x | feat\\.? | ft\\.? |•| and )\\s*", RegexOption.IGNORE_CASE))
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() }

/**
 * What the person actually listens to. Affinity decays with a 21 day half life, so last week
 * matters more than last year, and songs that are usually abandoned early count against.
 */
class Taste private constructor(
    private val artists: Map<String, Double>,
    private val scripts: Map<Script, Double>,
    val skipped: Set<String>,
    val known: Set<String>,
) {
    val isEmpty get() = artists.isEmpty()

    /** 0..1 */
    fun affinity(artistLine: String): Double = artistsOf(artistLine).maxOfOrNull { artists[it] ?: 0.0 } ?: 0.0

    /** Share of listening done in the script of this text, 0..1. */
    fun scriptShare(text: String): Double = scripts[scriptOf(text)] ?: 0.0

    fun topArtists(limit: Int): List<String> = artists.entries.sortedByDescending { it.value }.take(limit).map { it.key }

    companion object {
        private const val HALF_LIFE_DAYS = 21.0

        fun from(history: List<Listen>, now: Long, interests: List<String> = emptyList()): Taste {
            val artists = HashMap<String, Double>()
            val scripts = HashMap<Script, Double>()
            val skipped = HashSet<String>()
            for (listen in history.distinctBy { it.id }) {
                val days = if (listen.lastPlayed > 0) (now - listen.lastPlayed).coerceAtLeast(0) / 86_400_000.0 else 60.0
                val recency = exp(-ln(2.0) * days / HALF_LIFE_DAYS)
                val completion = if (listen.plays > 0 && listen.durationSec > 0) {
                    min(1.0, listen.listenedMs / 1000.0 / (listen.durationSec.toDouble() * listen.plays))
                } else {
                    0.0
                }
                if (listen.plays >= 1 && completion < 0.25 && !listen.liked) {
                    skipped += listen.id
                    continue
                }
                val weight = (ln(1.0 + listen.plays) * (0.4 + completion) + if (listen.liked) 1.5 else 0.0) * (0.25 + 0.75 * recency)
                artistsOf(listen.artist).forEach { artists[it] = (artists[it] ?: 0.0) + weight }
                val script = scriptOf(listen.title)
                scripts[script] = (scripts[script] ?: 0.0) + weight
            }
            val strongest = artists.values.maxOrNull() ?: 1.0
            // Artists named during setup stand in until there is history.
            interests.forEach { name ->
                val key = name.trim().lowercase()
                if (key.isNotEmpty()) artists[key] = maxOf(artists[key] ?: 0.0, strongest * 0.6)
            }
            val top = artists.values.maxOrNull() ?: 1.0
            val total = scripts.values.sum().takeIf { it > 0 } ?: 1.0
            return Taste(
                artists.mapValues { it.value / top },
                scripts.mapValues { it.value / total },
                skipped,
                history.filter { it.plays > 0 }.map { it.id }.toSet(),
            )
        }
    }
}
