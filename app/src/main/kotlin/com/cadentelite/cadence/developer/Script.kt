package com.cadentelite.cadence.developer

import com.cadentelite.cadence.settings.ErrorAction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** What the console is allowed to touch. The app implements it; tests use a fake. */
interface ConsoleHost {
    fun settings(): JsonObject
    fun defaults(): JsonObject
    /** Returns false when the app rejects a value. */
    fun apply(settings: JsonObject): Boolean
    fun player(action: String, argument: String): String
    fun fix(target: String): String
    fun open(route: String): String
    fun logLines(count: Int): List<String>
    fun clearLog()
    fun isPlaying(): Boolean
    fun isOnline(): Boolean
    fun server(args: String): String = "error: not available here"
    fun node(args: String): String = "error: not available here"
}

/**
 * Cadence Script, the console language.
 *   command args ; command args      run in order
 *   # comment
 *   repeat 3 next                    run a command several times
 *   if playing : pause               conditions: playing, paused, online, offline
 *   alias night = set theme BLACK ; set speed 0.95
 */
class CadenceScript(private val host: ConsoleHost) {
    private var depth = 0

    fun run(source: String): String = source.lines().flatMap { line ->
        val code = line.substringBefore('#').trim()
        when {
            code.isEmpty() -> emptyList()
            // An alias keeps the whole rest of the line, separators included.
            code.startsWith("alias ") -> listOf(one(code))
            else -> code.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { one(it) }
        }
    }.filter { it.isNotEmpty() }.joinToString("\n")

    private fun one(command: String): String {
        val name = command.substringBefore(' ').lowercase()
        val rest = command.substringAfter(' ', "").trim()
        if (++depth > 40) return "error: too many nested commands".also { depth-- }
        return try {
            when (name) {
                "help" -> HELP
                "echo" -> rest
                "server" -> host.server(rest)
                "node" -> host.node(rest)
                "get" -> get(rest)
                "list" -> list(rest)
                "set" -> set(rest.substringBefore(' '), rest.substringAfter(' ', ""))
                "toggle" -> toggle(rest)
                "reset" -> reset(rest)
                "play", "pause", "resume", "next", "prev", "seek", "retry" -> host.player(name, rest)
                "fix" -> host.fix(rest.ifEmpty { "all" })
                "open" -> host.open(rest)
                "errors" -> Errors.all.joinToString("\n") { "${it.code}  ${it.title}" }
                "explain" -> Errors.find(rest)?.let { "${it.code} ${it.title}\n${it.meaning}\nFix: ${it.fix}\nRun: ${it.fixCommand}" } ?: "error: unknown code"
                "rule" -> rule(rest)
                "log" -> if (rest == "clear") "log cleared".also { host.clearLog() } else host.logLines(rest.toIntOrNull()?.coerceIn(1, 200) ?: 20).joinToString("\n").ifEmpty { "log is empty" }
                "repeat" -> {
                    val times = rest.substringBefore(' ').toIntOrNull()?.coerceIn(1, 20) ?: return "error: repeat <times> <command>"
                    List(times) { one(rest.substringAfter(' ')) }.joinToString("\n")
                }
                "if" -> {
                    val condition = rest.substringBefore(':').trim()
                    val yes = when (condition) {
                        "playing" -> host.isPlaying()
                        "paused" -> !host.isPlaying()
                        "online" -> host.isOnline()
                        "offline" -> !host.isOnline()
                        else -> return "error: unknown condition '$condition'"
                    }
                    if (yes) one(rest.substringAfter(':').trim()) else ""
                }
                "alias" -> alias(rest)
                else -> aliases()[name]?.let { run(it) } ?: "error: unknown command '$name'. Type help."
            }
        } finally {
            depth--
        }
    }

    // ---- Settings by name, wherever they live ----

    private val paths = listOf(emptyList(), listOf("extra"), listOf("extra", "plus"))

    private fun at(root: JsonObject, path: List<String>): JsonObject = path.fold(root) { node, key -> node[key] as? JsonObject ?: JsonObject(emptyMap()) }

    private fun locate(root: JsonObject, key: String): List<String>? {
        if (key in HIDDEN || SECRET.containsMatchIn(key)) return null
        return paths.firstOrNull { key in at(root, it) && at(root, it)[key] !is JsonObject }
    }

    private fun replace(node: JsonObject, path: List<String>, key: String, value: kotlinx.serialization.json.JsonElement): JsonObject =
        if (path.isEmpty()) JsonObject(node + (key to value))
        else JsonObject(node + (path[0] to replace(node[path[0]] as JsonObject, path.drop(1), key, value)))

    private fun show(value: kotlinx.serialization.json.JsonElement?) = when (value) {
        is JsonPrimitive -> value.content
        is JsonArray -> value.joinToString(",") { (it as? JsonPrimitive)?.content ?: it.toString() }
        else -> value.toString()
    }

    private fun get(key: String): String {
        val root = host.settings()
        val path = locate(root, key) ?: return "error: no setting called '$key'. Try: list $key"
        return "$key = ${show(at(root, path)[key])}"
    }

    private fun list(filter: String): String {
        val root = host.settings()
        val names = paths.flatMap { path -> at(root, path).entries.filter { it.value !is JsonObject }.map { it.key } }
            .filter { locate(root, it) != null && it.contains(filter, ignoreCase = true) }.sorted()
        return if (names.isEmpty()) "nothing matches" else names.take(60).joinToString("\n") { get(it) } + if (names.size > 60) "\n… ${names.size - 60} more, narrow with: list <word>" else ""
    }

    private fun set(key: String, raw: String): String {
        val root = host.settings()
        val path = locate(root, key) ?: return "error: no setting called '$key'"
        val old = at(root, path)[key]
        val value = when {
            old is JsonArray -> JsonArray(raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { JsonPrimitive(it) })
            old is JsonPrimitive && old.isString -> JsonPrimitive(raw)
            old is JsonPrimitive && old.booleanOrNull != null -> JsonPrimitive(raw.toBooleanStrictOrNull() ?: return "error: use true or false")
            old is JsonPrimitive && old.longOrNull != null && !old.content.contains('.') -> JsonPrimitive(raw.toLongOrNull() ?: return "error: use a whole number")
            old is JsonPrimitive && old.doubleOrNull != null -> JsonPrimitive(raw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return "error: use a number")
            else -> return "error: '$key' cannot be changed from the console"
        }
        return if (host.apply(replace(root, path, key, value))) get(key) else "error: '$raw' is not allowed for $key"
    }

    private fun toggle(key: String): String {
        val now = get(key).substringAfter(" = ").toBooleanStrictOrNull() ?: return "error: '$key' is not on/off"
        return set(key, (!now).toString())
    }

    private fun reset(key: String): String {
        val path = locate(host.settings(), key) ?: return "error: no setting called '$key'"
        val value = at(host.defaults(), path)[key] ?: return "error: no default"
        return if (host.apply(replace(host.settings(), path, key, value))) get(key) else "error: could not reset"
    }

    private fun rule(rest: String): String {
        val code = rest.substringBefore(' ')
        val action = ErrorAction.entries.firstOrNull { it.name.equals(rest.substringAfter(' ', ""), true) } ?: return "usage: rule <code|default> skip|stop|stay"
        if (code == "default") return set("errorAction", action.name)
        val error = Errors.find(code) ?: return "error: unknown code"
        val root = host.settings()
        val plus = at(root, listOf("extra", "plus"))
        val rules = (plus["errorOverrides"] as? JsonObject ?: JsonObject(emptyMap())) + (error.code to JsonPrimitive(action.name))
        return if (host.apply(replace(root, listOf("extra", "plus"), "errorOverrides", JsonObject(rules)))) "${error.code} now: ${action.label}" else "error: could not save"
    }

    private fun aliases(): Map<String, String> =
        (at(host.settings(), listOf("extra", "plus"))["consoleAliases"] as? JsonObject)?.mapValues { (it.value as JsonPrimitive).content } ?: emptyMap()

    private fun alias(rest: String): String {
        if (rest.isEmpty()) return aliases().entries.joinToString("\n") { "${it.key} = ${it.value}" }.ifEmpty { "no aliases" }
        val name = rest.substringBefore('=').trim().lowercase()
        val body = rest.substringAfter('=', "").trim()
        if (!name.matches(Regex("[a-z][a-z0-9_]{0,19}"))) return "usage: alias name = command ; command"
        val next = if (body.isEmpty()) aliases() - name else aliases() + (name to body)
        val value = JsonObject(next.mapValues { JsonPrimitive(it.value) })
        return if (host.apply(replace(host.settings(), listOf("extra", "plus"), "consoleAliases", value))) "alias $name ${if (body.isEmpty()) "removed" else "saved"}" else "error: could not save"
    }

    companion object {
        /** Never readable or writable from a script, so a pasted script cannot weaken security. */
        private val SECRET = Regex("(?i)password|token|secret|pinhash|apikey|key$|webhook|session")
        private val HIDDEN = setOf("appLock", "lockMethod", "lockAfterSeconds", "secureScreen", "updateRepo", "role", "developer", "resonanceUrl", "schema")

        const val HELP = """server help              set up, verify and publish Cadence servers
get <name>            read a setting
set <name> <value>    change a setting
list [word]           find settings
toggle <name>         flip on/off
reset <name>          back to default
play [song] | pause | resume | next | prev | seek 1:30 | retry
errors                all error codes
explain <code>        what a code means
rule <code|default> skip|stop|stay
fix all|cache|links|queue|images|download
log [n] | log clear
open home|cached|library|settings|leaderboard|resonance
alias name = cmd ; cmd
repeat <n> <cmd>
if playing|paused|online|offline : <cmd>
# comment"""
    }
}
