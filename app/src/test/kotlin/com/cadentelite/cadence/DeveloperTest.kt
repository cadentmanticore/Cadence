package com.cadentelite.cadence

import com.cadentelite.cadence.developer.CadenceScript
import com.cadentelite.cadence.developer.ConsoleHost
import com.cadentelite.cadence.developer.DebugLog
import com.cadentelite.cadence.developer.Errors
import com.cadentelite.cadence.settings.ErrorAction
import com.cadentelite.cadence.settings.Plus
import com.cadentelite.cadence.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

    private inner class Fake : ConsoleHost {
        var current = Settings()
        val actions = mutableListOf<String>()
        private fun tree(s: Settings) = json.encodeToJsonElement(Settings.serializer(), s).jsonObject
        override fun settings() = tree(current)
        override fun defaults() = tree(Settings())
        override fun apply(settings: JsonObject): Boolean {
            val next = json.decodeFromJsonElement(Settings.serializer(), settings)
            if (tree(next) != settings) return false
            current = next
            return true
        }
        override fun player(action: String, argument: String) = action.also { actions += "$action $argument".trim() }
        override fun fix(target: String) = "fixed $target"
        override fun open(route: String) = "open $route"
        override fun logLines(count: Int) = listOf("line")
        override fun clearLog() = Unit
        override fun isPlaying() = false
        override fun isOnline() = true
    }

    private val host = Fake()
    private val script = CadenceScript(host)

    @Test fun readsAndWritesSettingsAtAnyDepth() {
        script.run("set speed 1.25; set errorRetries 5; set stallGuard false; set theme LIGHT")
        assertEquals(1.25f, host.current.speed)
        assertEquals(5, host.current.plus.errorRetries)
        assertFalse(host.current.stallGuard)
        script.run("reset speed")
        assertEquals(1f, host.current.speed)
    }

    @Test fun rejectsBadValuesAndProtectsSecrets() {
        assertTrue(script.run("set theme PINK").startsWith("error"))
        assertTrue(script.run("set errorRetries many").startsWith("error"))
        for (name in listOf("pinHash", "appLock", "aiKey", "updateRepo", "subsonicPassword")) {
            assertTrue(name, script.run("get $name").startsWith("error"))
        }
    }

    @Test fun aliasesConditionsAndRules() {
        script.run("alias go = next ; next")
        script.run("go")
        script.run("if paused : play\nif playing : pause # not run")
        assertEquals(listOf("next", "next", "play"), host.actions)
        script.run("rule 103 stop")
        assertEquals(ErrorAction.STOP, host.current.plus.errorOverrides["CAD-103"])
        script.run("alias loop = loop")
        assertTrue(script.run("loop").contains("too many"))
    }

    @Test fun errorRulesDecideWhatHappens() {
        val rules = Plus(errorRetries = 2, errorMaxSkips = 3)
        assertEquals(Errors.Step.Retry(0), Errors.decide("CAD-103", 0, 0, true, false, rules))
        assertEquals(Errors.Step.Skip, Errors.decide("CAD-103", 2, 0, true, false, rules))
        assertEquals(Errors.Step.Stop, Errors.decide("CAD-103", 2, 3, true, false, rules))
        assertEquals(Errors.Step.Stay, Errors.decide("CAD-103", 2, 0, true, false, rules.copy(errorOverrides = mapOf("CAD-103" to ErrorAction.STAY))))
    }

    @Test fun logHidesSecrets() {
        val cleaned = DebugLog.redact("GET https://x.test/a?sig=abc token=xyz Bearer qwe ghp_abcdef123")
        for (secret in listOf("abc ", "xyz", "qwe", "ghp_abc")) assertFalse(cleaned, cleaned.contains(secret))
    }
}
