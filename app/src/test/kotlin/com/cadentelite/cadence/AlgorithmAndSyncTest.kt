package com.cadentelite.cadence

import com.cadentelite.cadence.algorithm.Candidate
import com.cadentelite.cadence.algorithm.Listen
import com.cadentelite.cadence.algorithm.Ranker
import com.cadentelite.cadence.algorithm.Script
import com.cadentelite.cadence.algorithm.Source
import com.cadentelite.cadence.algorithm.Taste
import com.cadentelite.cadence.algorithm.Tuning
import com.cadentelite.cadence.algorithm.artistsOf
import com.cadentelite.cadence.algorithm.scriptOf
import com.cadentelite.cadence.resonance.Correction
import com.cadentelite.cadence.resonance.ServerClock
import com.cadentelite.cadence.resonance.correct
import com.cadentelite.cadence.resonance.expectedPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgorithmAndSyncTest {
    private val now = 1_800_000_000_000L
    private fun listen(id: String, artist: String, plays: Int = 5, share: Double = 0.9, title: String = "Song $id") =
        Listen(id, title, artist, 200, plays, (plays * 200_000 * share).toLong(), now - 3_600_000, false)

    private val taste = Taste.from(listOf(listen("1", "Ada"), listen("2", "Ada & Bo"), listen("3", "Cy", share = 0.05)), now)

    @Test fun learnsArtistsAndSkips() {
        assertEquals(listOf("ada", "bo", "cy"), artistsOf("Ada, Bo feat. Cy"))
        assertEquals(1.0, taste.affinity("Ada"), 0.001)
        assertTrue("3" in taste.skipped)
        assertEquals(0.0, taste.affinity("Cy"), 0.001)
    }

    @Test fun unrelatedChartsAndForeignScriptsAreDropped() {
        assertEquals(Script.DEVANAGARI, scriptOf("तुम ही हो"))
        assertNull(Ranker.score(Candidate("9", "Hit", "Nobody", Source.CHART), taste, Tuning()))
        assertNull(Ranker.score(Candidate("8", "तुम ही हो", "Nobody", Source.RELATED), taste, Tuning()))
        assertNull(Ranker.score(Candidate("3", "Skipped", "Ada", Source.LIBRARY), taste, Tuning()))
    }

    @Test fun oneArtistCannotFillTheList() {
        val many = (1..10).map { Candidate("a$it", "T$it", "Ada", Source.RELATED, it) } + Candidate("b", "Other", "Bo", Source.RELATED)
        val ranked = Ranker.rank(many, taste, Tuning(perArtist = 2), 10)
        assertEquals(2, ranked.count { it.artist == "Ada" })
        assertTrue(ranked.any { it.id == "b" })
    }

    @Test fun clockOffsetIgnoresSlowTrips() {
        val clock = ServerClock()
        clock.sample(1000, 6050, 1100)
        clock.sample(2000, 7040, 2080)
        clock.sample(3000, 9900, 7000)
        assertEquals(5000.0, clock.offset.toDouble(), 30.0)
    }

    @Test fun driftCorrectionTiers() {
        assertEquals(12_000, expectedPosition(10_000, true, 5_000, 7_000))
        assertEquals(10_000, expectedPosition(10_000, false, 5_000, 7_000))
        assertEquals(Correction.Keep, correct(1000, 970, 60, 1200))
        assertEquals(Correction.Nudge(1.04f), correct(2000, 1500, 60, 1200))
        assertEquals(Correction.Nudge(0.985f), correct(1000, 1200, 60, 1200))
        assertEquals(Correction.Jump(9250), correct(9000, 1000, 60, 1200))
    }
}
