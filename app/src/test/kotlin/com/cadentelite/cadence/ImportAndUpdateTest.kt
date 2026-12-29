package com.cadentelite.cadence

import com.cadentelite.cadence.data.PlaylistImport
import com.cadentelite.cadence.data.Wanted
import com.cadentelite.cadence.data.isNewer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportAndUpdateTest {
    @Test fun versionsCompareByNumber() {
        assertTrue(isNewer("v5.10.0", "5.9.9"))
        assertTrue(isNewer("6", "5.0.0"))
        assertFalse(isNewer("v5.0.0", "5.0.0"))
        assertFalse(isNewer("v4.9", "5.0.0"))
    }

    @Test fun readsCsvExports() {
        val csv = "Track URI,Track Name,Artist Name(s)\nx,\"One, Two\",Alpha;Beta"
        assertEquals(listOf(Wanted("One, Two", "Alpha")), PlaylistImport.parse(csv))
    }

    @Test fun readsM3u() {
        val m3u = "#EXTM3U\n#EXTINF:120,Alpha - Song\nfile.mp3"
        assertEquals(listOf(Wanted("Song", "Alpha")), PlaylistImport.parse(m3u))
    }
}
