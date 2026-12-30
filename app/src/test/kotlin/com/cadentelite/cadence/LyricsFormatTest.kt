package com.cadentelite.cadence

import com.cadentelite.cadence.lyrics.LyricsFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsFormatTest {
    @Test fun wordTimedLyricsSurviveStorage() {
        val ttml = """<tt xmlns:ttm="x"><body><div><p begin="1.000" end="3.000" ttm:agent="v1"><span begin="1.000" end="1.500">al</span><span begin="1.500" end="2.000">pha</span> <span begin="2.000" end="3.000">beta</span></p></div></body></tt>"""
        val lines = LyricsFormat.ttml(ttml)
        assertEquals("alpha beta", lines.single().text)
        val again = LyricsFormat.parse(LyricsFormat.write(lines)).single()
        assertEquals(3, again.words.size)
        assertEquals(1500L, again.words[1].startMs)
        assertEquals(3000L, again.words.last().endMs)
    }

    @Test fun plainLrcStillParses() {
        val lines = LyricsFormat.parse("[00:02.50]second\n[00:01.00]first")
        assertEquals(listOf("first", "second"), lines.map { it.text })
        assertEquals(2500L, lines[0].endMs)
    }
}
