package com.cadentelite.cadence

import com.cadentelite.cadence.algorithm.Energy
import com.cadentelite.cadence.algorithm.QueueBuilder
import com.cadentelite.cadence.algorithm.QueueRules
import com.cadentelite.cadence.algorithm.QueueStyle
import com.cadentelite.cadence.algorithm.Relevance
import com.cadentelite.cadence.algorithm.Taste
import com.cadentelite.cadence.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueAndSearchTest {
    private val now = 1_000_000_000L
    private val taste = Taste.from(emptyList(), now)
    private fun track(id: String, title: String = "Song $id", artist: String = "Artist $id") = Track(id, title, artist, durationSec = 200)
    private fun build(seed: Track, radio: List<Track>, played: Map<String, Long> = emptyMap(), rules: QueueRules = QueueRules(), seedRandom: Int = 1) =
        QueueBuilder.build(seed, radio, emptyList(), taste, played, rules, now, Random(seedRandom), 20)

    @Test fun energyReadsTheTitle() {
        assertTrue(Energy.of("Club Remix") > Energy.of("Quiet song"))
        assertTrue(Energy.of("Rain (lofi slowed)") < 0.3f)
    }

    @Test fun queueStaysOnTheMoodOfTheSeed() {
        val calm = (1..10).map { track("c$it", "Lofi piano $it") }
        val loud = (1..10).map { track("l$it", "Workout hardstyle $it") }
        val queue = build(track("seed", "Lofi sleep"), loud + calm, rules = QueueRules(style = QueueStyle.MATCH))
        assertTrue(queue.take(8).count { it.id.startsWith("c") } >= 7)
    }

    @Test fun queuesDifferFromRunToRun() {
        val radio = (1..40).map { track("$it") }
        val first = build(track("seed"), radio, seedRandom = 1).map { it.id }
        val second = build(track("seed"), radio, seedRandom = 2).map { it.id }
        assertFalse(first == second)
    }

    @Test fun justPlayedSongsGoToTheBackAndBlockedArtistsNeverAppear() {
        val radio = (1..12).map { track("$it") }
        val queue = build(track("seed"), radio, played = mapOf("1" to now - 60_000), rules = QueueRules(blockedArtists = setOf("Artist 2")))
        assertFalse(queue.any { it.id == "2" })
        assertEquals("1", queue.last().id)
    }

    @Test fun oneArtistCannotFillTheQueue() {
        val radio = (1..10).map { track("a$it", artist = "Same") } + (1..10).map { track("b$it") }
        val queue = build(track("seed"), radio, rules = QueueRules(perArtist = 2))
        assertEquals(2, queue.count { it.artist == "Same" })
    }

    @Test fun baitIsRemovedUnlessAskedFor() {
        val results = listOf(
            track("1", "Blinding Lights", "The Weeknd"),
            track("2", "Blinding Lights ringtone", "Tones4U"),
            track("3", "Blinding Lights 1 hour loop", "Loops"),
            track("4", "my blinding video status video", "x"),
        )
        assertEquals(listOf("1"), Relevance.clean(results, "blinding lights").map { it.id })
        assertTrue(Relevance.clean(results, "blinding lights ringtone").any { it.id == "2" })
    }

    @Test fun aWeakAnswerBeatsNoAnswer() {
        assertEquals(1, Relevance.clean(listOf(track("1", "Something else")), "zzz").size)
    }
}
