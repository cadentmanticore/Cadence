package com.cadentelite.cadence

import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.formatDuration
import com.cadentelite.cadence.recognize.Fingerprint
import com.cadentelite.cadence.yt.LrcLib
import com.cadentelite.cadence.yt.Parser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ParserTest {
    @Test
    fun parsesLrcTimestamps() {
        val lines = LrcLib.parse("[00:12.50]Hello\n[01:02.030][00:01.00]Again")
        assertEquals(listOf(1000L, 12500L, 62030L), lines.map { it.timeMs })
        assertEquals("Hello", lines[1].text)
    }

    @Test
    fun parsesSongRow() {
        val json = """{"musicShelfRenderer":{"title":{"runs":[{"text":"Songs"}]},"contents":[{"musicResponsiveListItemRenderer":{
          "playlistItemData":{"videoId":"abc"},
          "flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Some Artist","navigationEndpoint":{"browseEndpoint":{"browseId":"UC1","x":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}},{"text":" • "},{"text":"3:25"}]}}}
          ]}}]}}"""
        val shelf = Parser.shelves(Json.parseToJsonElement(json)).single()
        val track = (shelf.items.single() as SongItem).track
        assertEquals("abc", track.id)
        assertEquals("Some Artist", track.artist)
        assertEquals("UC1", track.artistId)
        assertEquals(205, track.durationSec)
    }

    @Test
    fun fingerprintHasValidHeader() {
        val tone = ShortArray(Fingerprint.SAMPLE_RATE * 3) { (kotlin.math.sin(it * 0.6) * 8000 * ((it / 800) % 2)).toInt().toShort() }
        val bytes = Fingerprint.signature(tone)
        assertEquals(listOf(0x80, 0x25, 0xfe, 0xca), bytes.take(4).map { it.toInt() and 0xff })
    }

    @Test
    fun formatsDurations() {
        assertEquals("3:05", formatDuration(185))
        assertEquals("1:00:01", formatDuration(3601))
    }
}
