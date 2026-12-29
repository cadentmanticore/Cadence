package com.cadentelite.cadence.together

import com.cadentelite.cadence.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable data class PublicRoom(val code: String, val name: String, val host: String, val description: String = "", val people: Int = 1, val max: Int = 10, val locked: Boolean = false)
@Serializable data class SharedSong(val id: String, val title: String, val artist: String = "")

/** Only structured data travels between listeners: song lists, a theme or a sound preset. */
@Serializable
data class Share(
    val kind: String,
    val title: String,
    val songs: List<SharedSong> = emptyList(),
    val data: Map<String, String> = emptyMap(),
)

@Serializable data class ChatMessage(val id: Long = 0, val from: String, val text: String = "", val share: Share? = null)
@Serializable private data class Listing(val code: String, val name: String, val host: String, val description: String, val people: Int, val max: Int, val listed: Boolean, val key: String, val slowMode: Int, val chat: Boolean, val sharing: Boolean, val blockLinks: Boolean, val token: String)
@Serializable private data class Token(val token: String)
@Serializable private data class Rooms(val rooms: List<PublicRoom> = emptyList())
@Serializable private data class Messages(val messages: List<ChatMessage> = emptyList())
@Serializable private data class Post(val from: String, val text: String, val share: Share?, val key: String, val token: String)

/** Talks to the optional Resonance hub (see server/resonance-hub.cjs) for room search and chat. */
class Hub(private val graph: Graph) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val type = "application/json".toMediaType()
    private var token = ""

    val configured get() = base() != null

    private fun base() = graph.settings.value.resonanceDirectory.trim().trimEnd('/')
        .takeIf { it.startsWith("https://") }

    private suspend fun call(path: String, body: String? = null, query: Map<String, String> = emptyMap(), method: String? = null): String =
        withContext(Dispatchers.IO) {
            val url = "${base() ?: error("No Resonance hub is set")}$path".toHttpUrl().newBuilder()
            query.forEach { (k, v) -> url.addQueryParameter(k, v) }
            val request = Request.Builder().url(url.build())
            if (method != null) request.method(method, body?.toRequestBody(type))
            else if (body != null) request.post(body.toRequestBody(type))
            graph.http.newCall(request.build()).execute().use {
                val text = it.body?.string().orEmpty()
                if (!it.isSuccessful) error(text.take(120).ifBlank { "Hub error ${it.code}" })
                text
            }
        }

    suspend fun search(query: String): List<PublicRoom> =
        json.decodeFromString<Rooms>(call("/rooms", query = mapOf("q" to query))).rooms

    /** Creates or refreshes the room. Called by the host as a heartbeat. */
    suspend fun announce(code: String, host: String, people: Int, rules: RoomRules) {
        val listing = Listing(
            code, rules.name.ifBlank { "$host's room" }, host, rules.description, people, rules.maxPeople,
            rules.access == Access.PUBLIC, Safety.accessKey(code, rules.password), rules.slowModeSeconds,
            rules.allowChat, rules.allowSharing, rules.blockLinks, token,
        )
        token = json.decodeFromString<Token>(call("/rooms", json.encodeToString(Listing.serializer(), listing))).token
    }

    suspend fun close(code: String) {
        if (token.isNotEmpty()) call("/rooms/$code", query = mapOf("token" to token), method = "DELETE")
        token = ""
    }

    suspend fun messages(code: String, after: Long, key: String): List<ChatMessage> =
        json.decodeFromString<Messages>(call("/rooms/$code/messages", query = mapOf("after" to after.toString(), "key" to key))).messages

    suspend fun post(code: String, from: String, text: String, share: Share?, key: String) {
        call("/rooms/$code/messages", json.encodeToString(Post.serializer(), Post(from, text, share, key, token)))
    }
}
