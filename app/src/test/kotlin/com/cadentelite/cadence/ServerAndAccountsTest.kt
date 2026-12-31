package com.cadentelite.cadence

import com.cadentelite.cadence.developer.Errors
import com.cadentelite.cadence.developer.setupScript
import com.cadentelite.cadence.resonance.Directory
import com.cadentelite.cadence.resonance.Keychain
import com.cadentelite.cadence.resonance.Keys
import com.cadentelite.cadence.resonance.parseLiveEvent
import com.cadentelite.cadence.resonance.parsePairing
import com.cadentelite.cadence.yt.Rotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAndAccountsTest {
    private val pin = "a".repeat(64)

    @Test fun pairingAcceptsOnlyLocalHttpsServersWithAPin() {
        assertEquals("https://192.168.1.4:3443", parsePairing("cadence://pair?url=https%3A%2F%2F192.168.1.4%3A3443&pin=$pin")?.url)
        assertNull(parsePairing("cadence://pair?url=https://evil.example.com&pin=$pin"))
        assertNull(parsePairing("cadence://pair?url=http://192.168.1.4:3000&pin=$pin"))
        assertNull(parsePairing("cadence://pair?url=https://192.168.1.4&pin=short"))
        assertNull(parsePairing("https://192.168.1.4"))
    }

    @Test fun aServerFromTheRepositoryMustBeHttps() {
        assertEquals("https://c.example.org", Directory.parse("""{"url":"https://c.example.org/"}"""))
        assertNull(Directory.parse("""{"url":"http://c.example.org"}"""))
        assertNull(Directory.parse("404: Not Found"))
    }

    @Test fun switchingAccountsKeepsEveryTokenAndUpgradeSlotsStay() {
        val store = mutableMapOf("refresh@s" to "r1", "access@s" to "a1")
        val chain = Keychain(object : Keys {
            override fun get(key: String) = store[key].orEmpty()
            override fun put(key: String, value: String) { store[key] = value }
        }) { "s" }
        chain.remember("ann")
        chain.park()
        assertEquals("", store["refresh@s"])
        store["refresh@s"] = "r2"
        chain.remember("bob")
        assertTrue(chain.switchTo("ann"))
        assertEquals("r1", store["refresh@s"])
        assertTrue(chain.switchTo("bob"))
        assertEquals("r2", store["refresh@s"])
        assertFalse(chain.switchTo("nobody"))
        assertEquals(listOf("ann", "bob"), chain.list())
        chain.drop()
        assertEquals(listOf("ann"), chain.list())
    }

    @Test fun setupScriptRefusesAnythingThatCouldRunCommands() {
        val script = setupScript(listOf("tunnel", "port=4000", "url=https://me.example.org"))
        assertNotNull(script)
        assertTrue(script!!.contains("export CADENCE_EXPOSE='tunnel'"))
        assertTrue(script.contains("export PORT='4000'"))
        assertNull(setupScript(listOf("url=https://x.org';rm -rf ~'")))
        assertNull(setupScript(listOf("client=$(id)")))
        assertNull(setupScript(listOf("PATH=/tmp")))
    }

    @Test fun rateLimitedSourcesRest() {
        var time = 0L
        val rotation = Rotation(listOf("a", "b", "c"), restMs = 100) { time }
        assertEquals(listOf("b", "a", "c"), rotation.line("b"))
        rotation.rest("b")
        assertEquals(listOf("a", "c"), rotation.line("b"))
        time = 100
        assertEquals("b", rotation.line("b").first())
    }

    @Test fun thirteenErrorCodesAndServerCodesExplain() {
        assertEquals(13, Errors.all.size)
        assertEquals("CAD-429", Errors.find("E_RATE")?.code)
        assertEquals("CAD-401", Errors.find("401")?.code)
        assertEquals("typing" to "Ann", parseLiveEvent("""{"type":"typing","name":"Ann","until":5}"""))
    }
}
