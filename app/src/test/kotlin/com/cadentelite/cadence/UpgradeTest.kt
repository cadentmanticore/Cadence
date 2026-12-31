package com.cadentelite.cadence

import com.cadentelite.cadence.lan.LanClient
import com.cadentelite.cadence.lan.LanServer
import com.cadentelite.cadence.lan.LanState
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.playback.Biquad
import com.cadentelite.cadence.playback.SoundEngine
import com.cadentelite.cadence.settings.PeqBand
import com.cadentelite.cadence.settings.PeqType
import com.cadentelite.cadence.ui.Swatch
import com.cadentelite.cadence.ui.emoji.cadenceEmoji
import com.cadentelite.cadence.ui.emoji.emojiPacks
import com.cadentelite.cadence.ui.mixHue
import com.cadentelite.cadence.ui.pickAccent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

class UpgradeTest {
    private fun peak(params: SoundEngine.Params, hz: Float, amplitude: Float, from: Int = 24_000, until: Int = 48_000): Float {
        val engine = SoundEngine()
        engine.params = params
        engine.configure(48_000)
        var top = 0f
        for (i in 0 until until) {
            val x = (sin(2 * PI * hz * i / 48_000) * amplitude).toFloat()
            engine.process(x, x)
            if (i >= from) top = max(top, abs(engine.left))
        }
        return top
    }

    @Test fun punchLiftsTheAttackNotTheSustain() {
        val punch = SoundEngine.Params(punch = 1f)
        assertTrue(peak(punch, 60f, 6000f, from = 0, until = 2400) > 6000f * 1.15f)
        assertTrue(peak(punch, 60f, 6000f, from = 36_000) < 6000f * 1.12f)
    }

    @Test fun heavyProcessingNeverClips() {
        val params = SoundEngine.Params(punch = 1f, sub = 1f, bass = 1f, parametric = listOf(PeqBand(60f, 12f, 1f)))
        assertTrue(peak(params, 60f, 30_000f, from = 0) <= 32_767f)
    }

    @Test fun parametricBandsDoWhatTheySay() {
        val bell = Biquad.of(48_000, PeqBand(1000f, 6f, 1f))
        assertEquals(6f, bell.response(48_000, 1000f), 0.1f)
        assertEquals(0f, bell.response(48_000, 30f), 0.2f)
        assertTrue(Biquad.of(48_000, PeqBand(200f, q = 0.7f, type = PeqType.HIGH_PASS)).response(48_000, 30f) < -20f)
        assertTrue(peak(SoundEngine.Params(parametric = listOf(PeqBand(1000f, 6f, 1f))), 1000f, 5000f) > 9000f)
    }

    @Test fun coverColoursPreferVividAndKeepGreyGrey() {
        val accent = pickAccent(listOf(Swatch(0f, 0.02f, 900), Swatch(210f, 0.7f, 300), Swatch(30f, 0.6f, 120)))
        assertEquals(210f, accent.hue)
        assertEquals(30f, accent.second)
        assertEquals(0f, pickAccent(listOf(Swatch(40f, 0.05f, 500))).saturation)
        assertEquals(0f, mixHue(350f, 10f, 0.5f), 0.01f)
    }

    @Test fun everyEmojiHasAPackAndTheServerAcceptsItsName() {
        val packed = emojiPacks.flatMap { it.second }.toSet()
        assertEquals(cadenceEmoji.toSet(), packed)
        assertTrue(cadenceEmoji.size >= 80)
        assertTrue(cadenceEmoji.all { Regex(":cd_[a-z]{2,16}:").matches(it) })
    }

    @Test fun nearbyPartySharesStateOnlyWithTheCode() {
        val song = Track(id = "abc", title = "Song", artist = "Artist")
        LanServer("ABCD2345") { LanState(song, 1234, true, 99) }.use { server ->
            LanClient("127.0.0.1", server.port, "abcd2345").use { client ->
                assertEquals(1234L, client.ask().positionMs)
                assertEquals("Song", client.ask().track?.title)
                assertEquals(1, server.listeners)
            }
            LanClient("127.0.0.1", server.port, "WRONG234").use { stranger -> assertThrows(Exception::class.java) { stranger.ask() } }
        }
    }
}
