package com.cadentelite.cadence.ui.screens

import com.cadentelite.cadence.settings.ErrorAction
import com.cadentelite.cadence.settings.LyricsEnter

private val ms: (Float) -> String = { "${it.toInt()} ms" }

/** Settings introduced in 1.00. */
val plusEntries: List<Entry> = buildList {
    add(toggle("home", "Recommendations", "Built around my taste", "Ranks songs from your own listening", "algorithm suggestions", get = { it.plus.tasteHome }) { plus { copy(tasteHome = it) } })
    add(slider("home", "Recommendations", "Discovery", 0f..1f, pct, "new music unfamiliar", show = { it.plus.tasteHome }, get = { it.plus.discovery }) { plus { copy(discovery = it) } })
    add(slider("home", "Recommendations", "Songs per artist", 1f..8f, whole, "variety repeat", steps = 6, show = { it.plus.tasteHome }, get = { it.plus.artistVariety.toFloat() }) { plus { copy(artistVariety = it.toInt()) } })
    add(toggle("home", "Recommendations", "Only my languages", "Hides songs in scripts you never play", "region unrelated", show = { it.plus.tasteHome }, get = { it.plus.matchMyLanguages }) { plus { copy(matchMyLanguages = it) } })
    add(toggle("home", "Recommendations", "Show generic YouTube rows", "Charts and shelves that ignore your taste", "trending popular", get = { it.plus.showGenericShelves }) { plus { copy(showGenericShelves = it) } })
    add(text("home", "Recommendations", "Favourite artists", "Separate names with commas", "None yet", keywords = "interests seed", get = { it.plus.interests.joinToString(", ") }) { value ->
        plus { copy(interests = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(30)) }
    })
    add(slider("home", "Look", "Headline size", 0.6f..1.4f, pct, "typography hero title", get = { it.plus.heroScale }) { plus { copy(heroScale = it) } })

    add(choice("lyrics", "Entrance", "Line appearing animation", LyricsEnter.entries, { it.label }, "transition frosted clear blur", get = { it.plus.lyricsEnter }) { plus { copy(lyricsEnter = it) } })
    add(slider("lyrics", "Entrance", "Animation length", 120f..1400f, ms, "speed duration", get = { it.plus.lyricsEnterMs.toFloat() }) { plus { copy(lyricsEnterMs = it.toInt()) } })
    add(slider("lyrics", "Entrance", "Animation strength", 0.2f..2f, pct, "intensity distance blur amount", get = { it.plus.lyricsEnterAmount }) { plus { copy(lyricsEnterAmount = it) } })
    add(slider("lyrics", "Entrance", "Delay between lines", 0f..150f, ms, "stagger cascade", get = { it.plus.lyricsStaggerMs.toFloat() }) { plus { copy(lyricsStaggerMs = it.toInt()) } })

    add(slider("audio", "Character", "Warmth", 0f..1f, pct, "tape saturation analog", get = { it.plus.warmth }) { plus { copy(warmth = it) } })

    add(link("github", "GitHub", "Token and Codespaces", "Run your own Cadence server from the phone", "github", "codespace server pat"))

    add(link("developer", "Tools", "Console", "Cadence Script, with a tutorial", "console", "command script terminal"))
    add(link("developer", "Tools", "Debug log", "Errors, codes and one-tap fixes", "debuglog", "errors crash"))
    add(choice("developer", "When a song will not play", "Then", ErrorAction.entries, { it.label }, "skip next stop error", get = { it.plus.errorAction }) { plus { copy(errorAction = it) } })
    add(slider("developer", "When a song will not play", "Retries first", 0f..6f, whole, "attempts", steps = 5, get = { it.plus.errorRetries.toFloat() }) { plus { copy(errorRetries = it.toInt()) } })
    add(slider("developer", "When a song will not play", "Wait between retries", 0f..5000f, ms, "delay", get = { it.plus.errorRetryDelayMs.toFloat() }) { plus { copy(errorRetryDelayMs = it.toInt()) } })
    add(slider("developer", "When a song will not play", "Most skips in a row", 1f..10f, whole, "limit", steps = 8, get = { it.plus.errorMaxSkips.toFloat() }) { plus { copy(errorMaxSkips = it.toInt()) } })
    add(toggle("developer", "When a song will not play", "Show the error code", get = { it.plus.errorToast }) { plus { copy(errorToast = it) } })
    add(toggle("developer", "Stall guard", "Restart songs stuck loading", get = { it.stallGuard }) { copy(extra = extra.copy(stallGuard = it)) })
    add(slider("developer", "Stall guard", "Seconds before stepping in", 5f..40f, whole, "timeout", get = { it.stallSeconds.toFloat() }) { copy(extra = extra.copy(stallSeconds = it.toInt())) })
    add(text("developer", "Console", "Run at startup", "Cadence Script commands", "Nothing", keywords = "autoexec", get = { it.plus.consoleStartup }) { plus { copy(consoleStartup = it) } })
    add(toggle("developer", "Developer mode", "Developer options enabled", "Turn off to hide this page", get = { it.plus.developer }) { plus { copy(developer = it) } })
}
