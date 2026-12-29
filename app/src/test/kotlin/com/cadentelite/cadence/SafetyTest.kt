package com.cadentelite.cadence

import com.cadentelite.cadence.together.Safety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyTest {
    @Test
    fun blocksSexualContentAndDisguises() {
        assertFalse(Safety.isAllowed("free p0rn"))
        assertFalse(Safety.isAllowed("p o r n"))
        assertTrue(Safety.isAllowed("Sussex classics and Essex nights"))
        assertFalse(Safety.isAllowed("crypto giveaway", "crypto"))
        assertTrue(Safety.hasLink("see evil.xyz now"))
    }

    @Test
    fun passwordProofNeverShowsInNames() {
        val wire = Safety.doorName("@listener", "ABCD", "hunter2")
        assertFalse("hunter2" in wire)
        assertEquals("@listener", Safety.displayName(wire))
        assertTrue(Safety.proofMatches(wire, "abcd", "hunter2"))
        assertFalse(Safety.proofMatches(wire, "ABCD", "other"))
        assertFalse(Safety.proofMatches("@listener", "ABCD", "hunter2"))
    }
}
