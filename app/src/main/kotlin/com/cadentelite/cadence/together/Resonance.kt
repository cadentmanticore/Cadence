package com.cadentelite.cadence.together

import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.yt.get
import com.cadentelite.cadence.yt.list
import com.cadentelite.cadence.yt.num
import com.cadentelite.cadence.yt.path
import com.cadentelite.cadence.yt.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import kotlin.math.abs

data class CloudMember(val username: String, val name: String, val host: Boolean)
data class CloudMessage(val id: Int, val from: String, val body: String)
data class CloudQueued(val id: Int, val track: Track, val by: String)
data class CloudRoom(
    val code: String, val name: String, val isHost: Boolean, val canControl: Boolean, val guestsControl: Boolean,
    val members: List<CloudMember> = emptyList(), val messages: List<CloudMessage> = emptyList(), val queue: List<CloudQueued> = emptyList(),
    val problem: String? = null,
)
data class CloudFriend(val username: String, val name: String, val listening: Track?)
data class CloudSocial(
    val friends: List<CloudFriend> = emptyList(), val requests: List<String> = emptyList(),
    val invites: List<Pair<String, String>> = emptyList(),
)
data class CloudPublicRoom(val code: String, val name: String, val listeners: Int, val playing: String?, val locked: Boolean)

/** Client for cadence-server: account, friends and rooms that stay in step over plain HTTPS. */
class Resonance(private val graph: Graph) {
    private val room = MutableStateFlow<CloudRoom?>(null)
    val current: StateFlow<CloudRoom?> = room.asStateFlow()
    private var loop: Job? = null

    val signedIn: Boolean get() = graph.settings.value.resonanceToken.isNotEmpty()

    private fun base(url: String = graph.settings.value.resonanceUrl): String {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isEmpty()) throw IOException("Enter your Resonance server address")
        val full = if ("://" in trimmed) trimmed else "https://$trimmed"
        // Passwords must not cross the internet unencrypted; plain http is for home networks only.
        val local = Regex("^http://(localhost|10\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[01])\\.)").containsMatchIn(full)
        if (!full.startsWith("https://") && !local) throw IOException("Use an https:// server address")
        return "$full/api/resonance"
    }

    private suspend fun call(path: String, body: (JsonObjectBuilder.() -> Unit)? = null, delete: Boolean = false): JsonElement =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url("${base()}/$path")
            val token = graph.settings.value.resonanceToken
            if (token.isNotEmpty()) request.header("Authorization", "Bearer $token")
            if (delete) request.delete()
            else if (body != null) request.post(buildJsonObject(body).toString().toRequestBody("application/json".toMediaType()))
            graph.http.newCall(request.build()).execute().use { response ->
                val json = runCatching { Json.parseToJsonElement(response.body?.string().orEmpty()) }.getOrNull()
                    ?: throw IOException("That address doesn't look like a Resonance server (${response.code})")
                if (response.code == 401 && token.isNotEmpty()) graph.settings.update { it.copy(extra = it.extra.copy(resonanceToken = "")) }
                if (!response.isSuccessful) throw IOException(json["error"].str ?: "Server answered ${response.code}")
                json
            }
        }

    private fun JsonObjectBuilder.song(key: String, track: Track?) {
        if (track == null) put(key, JsonPrimitive(null as String?))
        else putJsonObject(key) {
            put("id", track.id)
            put("title", track.title)
            put("artist", track.artist)
            put("art", track.art)
            put("durationSec", track.durationSec)
        }
    }

    private fun track(json: JsonElement?): Track? {
        if (json !is JsonObject) return null
        return Track(
            id = json["id"].str ?: return null, title = json["title"].str.orEmpty(), artist = json["artist"].str.orEmpty(),
            art = json["art"].str, durationSec = json["durationSec"].num?.toInt() ?: 0,
        )
    }

    // ---- Account ----

    suspend fun authenticate(server: String, username: String, password: String, name: String, register: Boolean) {
        base(server)
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceUrl = server.trim(), resonanceToken = "")) }
        val answer = call(if (register) "auth/register" else "auth/login", {
            put("username", username)
            put("password", password)
            if (register) put("name", name)
        })
        graph.settings.update {
            it.copy(extra = it.extra.copy(resonanceToken = answer["token"].str.orEmpty(), resonanceUser = answer.path("user", "username").str.orEmpty(), resonanceName = answer.path("user", "name").str.orEmpty()))
        }
    }

    suspend fun signOut() {
        leave()
        runCatching { call("auth/logout", {}) }
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceToken = "")) }
    }

    suspend fun deleteAccount() {
        leave()
        call("me", delete = true)
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceToken = "", resonanceUser = "", resonanceName = "")) }
    }

    suspend fun setShareActivity(share: Boolean) {
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceShareActivity = share)) }
        call("me", { put("shareActivity", share) })
    }

    fun publishNowPlaying(track: Track) {
        val s = graph.settings.value
        if (s.resonanceToken.isEmpty() || !s.resonanceShareActivity || s.pauseHistory) return
        graph.scope.launch { runCatching { call("activity", { song("track", track) }) } }
    }

    // ---- Friends ----

    suspend fun social(): CloudSocial {
        val root = call("friends")
        return CloudSocial(
            friends = root["friends"].list.map { CloudFriend(it["username"].str.orEmpty(), it["name"].str.orEmpty(), track(it["listening"])) },
            requests = root["requests"].list.mapNotNull { it["username"].str },
            invites = root["invites"].list.map { it["from"].str.orEmpty() to it["code"].str.orEmpty() },
        )
    }

    suspend fun addFriend(username: String) { call("friends/add", { put("username", username) }) }
    suspend fun removeFriend(username: String) { call("friends/remove", { put("username", username) }) }

    // ---- Rooms ----

    suspend fun publicRooms(): List<CloudPublicRoom> = call("rooms")["rooms"].list.map {
        CloudPublicRoom(
            it["code"].str.orEmpty(), it["name"].str.orEmpty(), it["listeners"].num?.toInt() ?: 0,
            track(it["track"])?.let { t -> "${t.title} • ${t.artist}" }, it["locked"].toString() == "true",
        )
    }

    suspend fun create(name: String, password: String, isPublic: Boolean) {
        leave()
        val info = call("rooms", {
            put("name", name)
            put("password", password)
            put("isPublic", isPublic)
            put("guestsControl", graph.settings.value.resonanceGuestsControl)
        })["room"]
        enter(info)
    }

    suspend fun join(code: String, password: String = "") {
        leave()
        enter(call("rooms/${code.trim().uppercase().filter(Char::isLetterOrDigit)}/join", { put("password", password) })["room"])
    }

    private fun flag(json: JsonElement?) = json.toString() == "true"

    private fun enter(info: JsonElement?) {
        val joined = CloudRoom(
            code = info["code"].str ?: throw IOException("The server sent no room"), name = info["name"].str.orEmpty(),
            isHost = flag(info["isHost"]), canControl = flag(info["canControl"]), guestsControl = flag(info["guestsControl"]),
        )
        room.value = joined
        loop?.cancel()
        loop = graph.scope.launch { follow(joined.code) }
    }

    suspend fun leave() {
        val code = room.value?.code ?: return
        loop?.cancel()
        loop = null
        room.value = null
        runCatching { call("rooms/$code/leave", {}) }
    }

    private suspend fun act(action: String, body: JsonObjectBuilder.() -> Unit) {
        val code = room.value?.code ?: return
        call("rooms/$code/$action", body)
    }

    suspend fun chat(text: String) = act("chat") { put("text", text) }
    suspend fun enqueue(track: Track) = act("queue") { song("track", track) }
    suspend fun dequeue(id: Int) = act("unqueue") { put("id", id) }
    suspend fun invite(username: String) = act("invite") { put("username", username) }
    suspend fun kick(username: String) = act("kick") { put("username", username) }
    suspend fun makeHost(username: String) = act("host") { put("username", username) }

    /**
     * The sync loop. Whoever may control sends changes they made; everyone else follows the room.
     * Positions from the server are already projected to "now", so phone clocks don't matter.
     */
    private suspend fun follow(code: String) {
        var version = -1
        var since = 0
        var syncedId: String? = null
        var syncedPlaying = false
        var expected = 0L
        var expectedAt = 0L
        var lastPush = 0L
        while (true) {
            try {
                val state = graph.player.state.value
                val info = room.value ?: return
                val position = graph.player.position
                val now = android.os.SystemClock.elapsedRealtime()
                val predicted = expected + if (syncedPlaying) now - expectedAt else 0L
                val changed = version >= 0 && state.track != null && !state.buffering &&
                    (state.track.id != syncedId || state.isPlaying != syncedPlaying || abs(position - predicted) > 4000)
                val first = version < 0 && info.isHost && state.track != null
                val heartbeat = info.isHost && !info.guestsControl && now - lastPush > 5000 && state.track != null
                val push = info.canControl && (changed || first || heartbeat)
                val started = now
                val answer = call("rooms/$code/sync", {
                    put("since", since)
                    if (push) putJsonObject("state") {
                        song("track", state.track)
                        put("playing", state.isPlaying)
                        put("positionMs", position)
                    }
                })
                val lag = (android.os.SystemClock.elapsedRealtime() - started) / 2
                if (push) lastPush = now
                val rv = answer.path("state", "version").num?.toInt() ?: 0
                val remote = track(answer.path("state", "track"))
                val playing = flag(answer.path("state", "playing"))
                val target = (answer.path("state", "positionMs").num?.toLong() ?: 0) + if (playing) lag else 0
                val tolerance = graph.settings.value.resonanceToleranceMs.coerceIn(500, 6000)
                if (!push && remote != null && !(info.isHost && !info.guestsControl)) {
                    if (graph.player.state.value.track?.id != remote.id) {
                        if (rv != version) {
                            graph.player.play(listOf(remote))
                            delay(900)
                            graph.player.seekTo(target + 900)
                        }
                    } else {
                        if (playing != graph.player.state.value.isPlaying) graph.player.toggle()
                        if (abs(graph.player.position - target) > tolerance && !graph.player.state.value.buffering) graph.player.seekTo(target)
                    }
                }
                version = rv
                delay(if (push || remote == null) 0 else 150)
                val after = graph.player.state.value
                syncedId = after.track?.id
                syncedPlaying = after.isPlaying
                expected = graph.player.position
                expectedAt = android.os.SystemClock.elapsedRealtime()

                val fresh = answer["messages"].list.map { CloudMessage(it["id"].num?.toInt() ?: 0, it["from"].str.orEmpty(), it["body"].str.orEmpty()) }
                since = maxOf(since, fresh.maxOfOrNull { it.id } ?: 0)
                val meta = answer["room"]
                room.update { old ->
                    old?.copy(
                        isHost = flag(meta["isHost"]), canControl = flag(meta["canControl"]),
                        members = answer["members"].list.map { CloudMember(it["username"].str.orEmpty(), it["name"].str.orEmpty(), flag(it["host"])) },
                        messages = (old.messages + fresh).distinctBy { it.id }.takeLast(100),
                        queue = answer["queue"].list.mapNotNull { q ->
                            CloudQueued(q["id"].num?.toInt() ?: 0, track(q["track"]) ?: return@mapNotNull null, q["by"].str.orEmpty())
                        },
                        problem = null,
                    )
                }
                // The controller plays the next shared request when their song is about to end.
                val next = room.value?.queue?.firstOrNull()
                if (info.isHost && next != null && after.track != null && after.queue.size <= after.index + 1) {
                    graph.player.addToQueue(listOf(next.track))
                    runCatching { dequeue(next.id) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Connection problem"
                if ("closed" in message || "removed you" in message || "Join the room" in message || !signedIn) {
                    room.value = null
                    return
                }
                room.update { it?.copy(problem = message) }
            }
            delay(1500)
        }
    }
}
