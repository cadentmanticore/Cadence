package com.cadentelite.cadence.yt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

data class ClientProfile(
    val name: String,
    val version: String,
    val userAgent: String,
    val extra: Map<String, String> = emptyMap(),
    /** Numeric client id YouTube expects in X-YouTube-Client-Name. */
    val id: String = "67",
    val origin: String = "https://music.youtube.com",
)

object Clients {
    val WEB_MUSIC = ClientProfile(
        "WEB_REMIX", "1.20260707.12.00",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
    )

    /** Direct audio links that need no signature cipher or proof of origin token. */
    val VISIONOS = ClientProfile(
        "VISIONOS", "0.1",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
        mapOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice14,1", "osName" to "visionOS", "osVersion" to "1.3.21O771"),
        id = "101", origin = "https://www.youtube.com",
    )

    val ANDROID_VR = ClientProfile(
        "ANDROID_VR", "1.65.10",
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to "32"),
        id = "28", origin = "https://www.youtube.com",
    )
}

/** Where the signed in Google session comes from. Returns the raw cookie header or null. */
fun interface CookieSource {
    fun cookie(): String?
}

/**
 * Talks to the same internal endpoints the YouTube Music web app uses.
 * No developer API key, quota or server of our own is involved.
 */
class InnerTube(
    private val http: OkHttpClient,
    private val cookies: CookieSource = CookieSource { null },
    private val locale: () -> Pair<String, String> = { Locale.getDefault().language to Locale.getDefault().country },
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile var visitorData: String? = null

    val signedIn: Boolean get() = cookies.cookie()?.contains("SAPISID=") == true

    private fun authHeader(cookie: String, origin: String): String? {
        val map = cookie.split(";").mapNotNull {
            val i = it.indexOf('=')
            if (i < 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim()
        }.toMap()
        val sapisid = map["SAPISID"] ?: map["__Secure-3PAPISID"] ?: return null
        val time = System.currentTimeMillis() / 1000
        val hash = MessageDigest.getInstance("SHA-1").digest("$time $sapisid $origin".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${time}_$hash"
    }

    suspend fun post(
        endpoint: String,
        client: ClientProfile = Clients.WEB_MUSIC,
        authenticated: Boolean = true,
        body: JsonObjectBuilder.() -> Unit,
    ): JsonElement = withContext(Dispatchers.IO) {
        val origin = client.origin
        val (hl, gl) = locale()
        val payload = buildJsonObject {
            body()
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.name)
                    put("clientVersion", client.version)
                    put("hl", hl.ifBlank { "en" })
                    put("gl", gl.ifBlank { "US" })
                    client.extra.forEach { (k, v) ->
                        if (k == "androidSdkVersion") put(k, v.toInt()) else put(k, v)
                    }
                    visitorData?.let { put("visitorData", it) }
                }
            }
        }
        val builder = Request.Builder()
            .url("$origin/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .header("Origin", origin)
            .header("Referer", "$origin/")
        visitorData?.let { builder.header("X-Goog-Visitor-Id", it) }
        val cookie = cookies.cookie()
        if (authenticated && cookie != null && client.name == "WEB_REMIX") {
            builder.header("Cookie", cookie)
            authHeader(cookie, origin)?.let {
                builder.header("Authorization", it)
                builder.header("X-Goog-AuthUser", "0")
                builder.header("X-Origin", origin)
            }
        }
        http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube Music answered ${response.code}")
            val root = json.parseToJsonElement(response.body?.string().orEmpty()) as? JsonObject
                ?: throw IOException("Unexpected response")
            if (visitorData == null) visitorData = root.path("responseContext", "visitorData").str
            root
        }
    }
}
