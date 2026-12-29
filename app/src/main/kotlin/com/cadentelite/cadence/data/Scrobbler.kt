package com.cadentelite.cadence.data

import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest

/** Sends finished listens to ListenBrainz and Last.fm when the user has set them up. */
class Scrobbler(private val http: OkHttpClient) {
    suspend fun submit(track: Track, startedAt: Long, s: Settings) = withContext(Dispatchers.IO) {
        if (s.listenBrainzToken.isNotBlank()) runCatching { listenBrainz(track, startedAt / 1000, s.listenBrainzToken) }
        if (s.lastFmSession.isNotBlank()) {
            runCatching {
                lastFm(
                    mapOf(
                        "method" to "track.scrobble", "artist" to track.artist, "track" to track.title,
                        "timestamp" to (startedAt / 1000).toString(), "album" to track.album.orEmpty(), "sk" to s.lastFmSession,
                    ),
                    s.lastFmKey, s.lastFmSecret,
                )
            }
        }
        Unit
    }

    private fun listenBrainz(track: Track, at: Long, token: String) {
        val body = buildJsonObject {
            put("listen_type", "single")
            putJsonArray("payload") {
                addJsonObject {
                    put("listened_at", at)
                    putJsonObject("track_metadata") {
                        put("artist_name", track.artist)
                        put("track_name", track.title)
                        track.album?.let { put("release_name", it) }
                    }
                }
            }
        }
        val request = Request.Builder().url("https://api.listenbrainz.org/1/submit-listens")
            .header("Authorization", "Token $token")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().close()
    }

    private fun lastFm(params: Map<String, String>, key: String, secret: String): String {
        val all = (params + ("api_key" to key)).filterValues { it.isNotEmpty() }.toSortedMap()
        val signature = MessageDigest.getInstance("MD5")
            .digest((all.entries.joinToString("") { it.key + it.value } + secret).toByteArray())
            .joinToString("") { "%02x".format(it) }
        val form = FormBody.Builder()
        all.forEach { (k, v) -> form.add(k, v) }
        form.add("api_sig", signature).add("format", "json")
        val request = Request.Builder().url("https://ws.audioscrobbler.com/2.0/").post(form.build()).build()
        return http.newCall(request).execute().use { it.body?.string().orEmpty() }
    }

    /** Returns a session key. The password is sent once over HTTPS and never stored. */
    suspend fun lastFmLogin(user: String, password: String, s: Settings): String? = withContext(Dispatchers.IO) {
        runCatching {
            val reply = lastFm(mapOf("method" to "auth.getMobileSession", "username" to user, "password" to password), s.lastFmKey, s.lastFmSecret)
            Json.parseToJsonElement(reply).jsonObject["session"]!!.jsonObject["key"]!!.jsonPrimitive.content
        }.getOrNull()
    }
}
