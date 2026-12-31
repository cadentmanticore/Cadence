package com.cadentelite.cadence.developer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.cadentelite.cadence.BuildConfig
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.resonance.Directory
import com.cadentelite.cadence.resonance.findLanServers
import com.cadentelite.cadence.resonance.parsePairing
import com.cadentelite.cadence.resonance.pinnedClient
import com.cadentelite.cadence.resonance.serverBase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Request

const val SERVER_HELP = """server status            which server this app uses
server install [mode]    write the setup script (mode: lan, quick, tunnel, proxy)
                         extras: port=3000 client=<oauth id> owner=<github> url=https://...
server find              look for servers on this Wi-Fi
server verify <address>  check that an address is a claimed Cadence server
server use <address>     verify, then connect this app to it
server publish <address> (owner) make it the default for everyone
node on|off              offer this phone as your Always-On node"""

private val OPTION_KEYS = mapOf("port" to "PORT", "client" to "GITHUB_CLIENT_ID", "owner" to "CADENCE_OWNER", "url" to "CADENCE_PUBLIC_URL")

/** The script the console writes. Values are restricted so nothing typed here can inject shell commands. */
fun setupScript(args: List<String>): String? {
    val env = mutableListOf<String>()
    for (arg in args) {
        val (key, value) = if ('=' in arg) arg.substringBefore('=') to arg.substringAfter('=') else "mode" to arg
        val name = if (key == "mode") "CADENCE_EXPOSE" else OPTION_KEYS[key] ?: return null
        if (name == "CADENCE_EXPOSE" && value !in listOf("lan", "quick", "tunnel", "proxy")) return null
        if (!value.matches(Regex("[A-Za-z0-9._:/-]{1,200}"))) return null
        env += "export $name='$value'"
    }
    return (listOf("#!/usr/bin/env bash", "# Cadence Server setup, written by the Cadence console.", "set -e") + env + listOf(
        "command -v curl >/dev/null || pkg install -y curl",
        "curl -fsSL https://raw.githubusercontent.com/cadentmanticore/cadence-server/main/scripts/install.sh -o \"\$HOME/cadence-install.sh\"",
        "exec bash \"\$HOME/cadence-install.sh\"",
    )).joinToString("\n", postfix = "\n")
}

class ServerCommands(private val graph: Graph, private val emit: (String) -> Unit) {
    fun run(args: String): String {
        val parts = args.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val rest = parts.drop(1)
        return when (parts.firstOrNull()) {
            null, "help" -> SERVER_HELP
            "status" -> "server: ${graph.api.server.ifBlank { "none yet" }}\nsigned in: ${if (graph.api.signedIn) graph.settings.value.resonanceUser else "no"}\nnode: ${if (nodeJob?.isActive == true) "on" else "off"}"
            "install" -> install(rest)
            "find" -> later("looking for servers on this Wi-Fi…") {
                val found = findLanServers(graph.context)
                if (found.isEmpty()) "none found. Start one with 'cadence start', or scan its QR with the camera."
                else found.joinToString("\n") { "server use $it" }
            }
            "verify" -> address(rest) { url, pin -> verify(url, pin).second }
            "use" -> address(rest) { url, pin ->
                val (ok, text) = verify(url, pin)
                if (ok) {
                    if (pin != null) graph.api.pair(url, pin) else graph.api.setServer(url)
                    "$text\nThis app now uses $url. Open Resonance to sign in."
                } else text
            }
            "publish" -> address(rest) { url, pin ->
                val (ok, text) = verify(url, pin)
                when {
                    !ok -> text
                    pin != null || !url.startsWith("https://") -> "error: only a public https:// server can be published"
                    !graph.api.signedIn || graph.settings.value.plus.role != "owner" || serverBase(graph.api.server) != url ->
                        "error: run 'server use $url' and sign in there as the owner first"
                    graph.api.loadMe().role != "owner" -> "error: that account is not the owner"
                    else -> {
                        val file = "{\"url\":\"$url\"}"
                        copy(file)
                        "$text\nVerified. Commit this as server.json (copied):\n$file\nhttps://github.com/cadentmanticore/Cadence/new/main?filename=server.json\nEvery app without its own server setting will then use it."
                    }
                }
            }
            else -> "error: unknown. Type: server help"
        }
    }

    private fun install(args: List<String>): String {
        // Once an official server exists, making another one needs a Cadence account on it.
        val official = BuildConfig.RESONANCE_URL.ifBlank { Directory.cached(graph.context) }
        if (official.isNotBlank() && !graph.api.signedIn) return "error: sign in to your Cadence account first (Resonance tab)"
        val script = setupScript(args) ?: return "error: server install [lan|quick|tunnel|proxy] [port=] [client=] [owner=] [url=]"
        return runCatching {
            val where = save("cadence-setup.sh", script)
            copy("termux-setup-storage; bash ~/storage/downloads/cadence-setup.sh")
            "saved $where\nOpen Termux and paste (copied):\n  termux-setup-storage\n  bash ~/storage/downloads/cadence-setup.sh\nThen: cadence start\nOn a computer, copy the file over and run: bash cadence-setup.sh"
        }.getOrElse { "error: could not save the script: ${it.message}" }
    }

    private fun save(name: String, text: String): String {
        val context = graph.context
        if (Build.VERSION.SDK_INT < 29) {
            val file = java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name)
            file.writeText(text)
            return file.absolutePath
        }
        val resolver = context.contentResolver
        resolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${MediaStore.Downloads.DISPLAY_NAME}=?", arrayOf(name))
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Downloads is not available")
        resolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("Downloads is not writable")
        return "Downloads/$name"
    }

    private fun copy(text: String) {
        (graph.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Cadence", text))
    }

    private fun later(first: String, work: suspend () -> String): String {
        graph.scope.launch { emit(runCatching { work() }.getOrElse { "error: ${it.message}" }) }
        return first
    }

    private fun address(args: List<String>, work: suspend (String, String?) -> String): String {
        val raw = args.firstOrNull() ?: return "error: give an address"
        val pairing = if (raw.startsWith("cadence://")) parsePairing(raw) ?: return "error: that pairing link is not valid" else null
        val url = runCatching { serverBase(pairing?.url ?: raw) }.getOrElse { return "error: ${it.message}" }
        return later("checking $url…") { work(url, pairing?.pin) }
    }

    private suspend fun verify(url: String, pin: String?): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val client = if (pin != null) pinnedClient(graph.http, pin) else graph.http
        client.newCall(Request.Builder().url("$url/api/v1/info").build()).execute().use { response ->
            val info = runCatching { graph.api.json.parseToJsonElement(response.body!!.string()).jsonObject }.getOrNull()
            fun field(name: String) = (info?.get(name) as? JsonPrimitive)
            if (field("name")?.content != "cadence-server") return@use false to "error: that is not a Cadence server"
            val claimed = field("claimed")?.booleanOrNull ?: true
            val text = "cadence-server ${field("version")?.content} · owner ${field("owner")?.content ?: "unknown"} · ${if (claimed) "claimed" else "NOT claimed yet"}"
            true to if (claimed) text else "$text\nThe owner must sign in with GitHub before anyone can join."
        }
    }

    // ---- Always-On node: a heartbeat every 30 seconds while the app is alive ----

    fun node(args: String): String = when (args.trim()) {
        "on" -> if (!graph.api.signedIn) "error: sign in first" else {
            nodeJob?.cancel()
            nodeJob = graph.scope.launch {
                var last = ""
                while (isActive) {
                    val state = runCatching { beat() }.getOrElse { "offline: ${it.message}" }
                    if (state != last) emit("node: $state")
                    last = state
                    delay(30_000)
                }
            }
            "node on. It stops when the app is closed by Android."
        }
        "off" -> "node off".also { nodeJob?.cancel() }
        else -> "node ${if (nodeJob?.isActive == true) "on" else "off"}. Use: node on|off"
    }

    private suspend fun beat(): String {
        val battery = graph.context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val vault = graph.vault
        val id = vault.get("device-id").ifEmpty { java.util.UUID.randomUUID().toString().also { vault.put("device-id", it) } }
        val reply = graph.api.post<kotlinx.serialization.json.JsonObject>("node/heartbeat") {
            put("deviceId", id)
            put("name", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("battery", battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100))
            put("charging", battery.isCharging)
        }
        val notice = (reply["notice"] as? JsonPrimitive)?.content.orEmpty()
        return notice.ifEmpty { if ((reply["elected"] as? JsonPrimitive)?.booleanOrNull == true) "elected" else "standing by" }
    }

    private companion object {
        var nodeJob: Job? = null
    }
}
