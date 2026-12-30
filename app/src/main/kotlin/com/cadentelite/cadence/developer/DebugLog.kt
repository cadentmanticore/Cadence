package com.cadentelite.cadence.developer

import com.cadentelite.cadence.settings.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

data class LogEntry(val at: Long, val level: LogLevel, val code: String, val message: String)

/** In-app log: a small ring buffer mirrored to a file, with links and tokens stripped. */
object DebugLog {
    private const val LIMIT = 400
    private var file: File? = null
    @Volatile var level: LogLevel = LogLevel.INFO
    private val state = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = state

    fun redact(text: String): String = text
        .replace(Regex("(https?://[^\\s?]+)\\?\\S+"), "$1?…")
        .replace(Regex("(?i)(bearer|token|key|password|secret|cookie)([=: ]+)[^\\s,&]+"), "$1$2•••")
        .replace(Regex("\\b(gh[opsu]_|github_pat_)[A-Za-z0-9_]+"), "•••")

    fun start(directory: File) {
        val f = File(directory, "debug.log")
        file = f
        state.value = runCatching {
            f.readLines().takeLast(LIMIT).mapNotNull { line ->
                val p = line.split('\t', limit = 4)
                if (p.size < 4) null else LogEntry(p[0].toLong(), LogLevel.valueOf(p[1]), p[2], p[3])
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(level: LogLevel, code: String, message: String, at: Long = System.currentTimeMillis()) {
        if (level.ordinal > this.level.ordinal) return
        val entry = LogEntry(at, level, code, redact(message).replace('\n', ' ').replace('\t', ' ').take(600))
        state.value = (state.value + entry).takeLast(LIMIT)
        val f = file ?: return
        runCatching {
            if (f.length() > 200_000) f.writeText(state.value.joinToString("") { line(it) }) else f.appendText(line(entry))
        }
    }

    private fun line(e: LogEntry) = "${e.at}\t${e.level.name}\t${e.code}\t${e.message}\n"

    fun error(code: String, message: String) = add(LogLevel.ERROR, code, message)
    fun warn(code: String, message: String) = add(LogLevel.WARN, code, message)
    fun info(message: String) = add(LogLevel.INFO, "", message)
    fun debug(message: String) = add(LogLevel.DEBUG, "", message)

    fun clear() {
        state.value = emptyList()
        runCatching { file?.writeText("") }
    }
}
