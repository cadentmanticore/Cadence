package com.cadentelite.cadence.data

import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Posts "now playing" to a Discord channel webhook the user created themselves. */
object DiscordShare {
    private var last = ""

    fun nowPlaying(graph: Graph, track: Track) {
        val s = graph.settings.value
        val url = s.discordWebhook
        if (!s.discordWebhookOn || s.pauseHistory || track.id == last) return
        if (!url.startsWith("https://discord.com/api/webhooks/") && !url.startsWith("https://discordapp.com/api/webhooks/")) return
        last = track.id
        val body = buildJsonObject {
            put("username", "Cadence")
            putJsonArray("embeds") {
                addJsonObject {
                    put("title", track.title)
                    put("description", "by ${track.artist}")
                    put("color", 8146431)
                    track.art?.takeIf { it.startsWith("https://") }?.let { art -> putJsonObject("thumbnail") { put("url", art) } }
                    if (':' !in track.id) put("url", "https://music.youtube.com/watch?v=${track.id}")
                }
            }
            // Song titles must never ping anyone.
            putJsonObject("allowed_mentions") { putJsonArray("parse") {} }
        }.toString()
        graph.scope.launch(Dispatchers.IO) {
            runCatching { graph.http.newCall(Request.Builder().url(url).post(body.toRequestBody("application/json".toMediaType())).build()).execute().close() }
        }
    }
}
