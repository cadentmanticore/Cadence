package com.cadentelite.cadence.recognize

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64
import java.util.UUID

data class Match(val title: String, val artist: String, val art: String?)

class Shazam(private val http: OkHttpClient) {
    /** Returns null when the service does not know the sound. */
    suspend fun identify(samples: ShortArray): Match? = withContext(Dispatchers.IO) {
        val signature = Base64.getEncoder().encodeToString(Fingerprint.signature(samples))
        val now = System.currentTimeMillis()
        val millis = samples.size * 1000L / Fingerprint.SAMPLE_RATE
        val body = """{"geolocation":{"altitude":300,"latitude":0,"longitude":0},""" +
            """"signature":{"samplems":$millis,"timestamp":$now,"uri":"data:audio/vnd.shazam.sig;base64,$signature"},""" +
            """"timestamp":$now,"timezone":"Etc/UTC"}"""
        val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val request = Request.Builder().url(url)
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 8.1.0; Pixel 2)")
            .header("Content-Language", "en_US")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { r ->
            if (r.code == 429) throw IOException("Too many tries. Wait a minute and try again.")
            if (!r.isSuccessful) throw IOException("Recognition service answered ${r.code}")
            val track = Json.parseToJsonElement(r.body!!.string()).jsonObject["track"]?.jsonObject ?: return@use null
            Match(
                title = track["title"]?.jsonPrimitive?.content ?: return@use null,
                artist = track["subtitle"]?.jsonPrimitive?.content.orEmpty(),
                art = track["images"]?.jsonObject?.get("coverart")?.jsonPrimitive?.content,
            )
        }
    }
}
