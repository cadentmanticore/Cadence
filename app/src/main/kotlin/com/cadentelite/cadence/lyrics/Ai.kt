package com.cadentelite.cadence.lyrics

import com.cadentelite.cadence.settings.AiProvider
import com.cadentelite.cadence.settings.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Translation through the user's own AI or DeepL key. */
class Ai(client: OkHttpClient) {
    private val http = client.newBuilder().callTimeout(60, TimeUnit.SECONDS).build()
    private val type = "application/json".toMediaType()

    private fun send(request: Request) = http.newCall(request).execute().use {
        if (!it.isSuccessful) throw IOException("Translator answered ${it.code}")
        Json.parseToJsonElement(it.body!!.string()).jsonObject
    }

    fun configured(s: Settings) = s.deeplKey.isNotBlank() || s.aiKey.isNotBlank()

    fun translate(text: String, s: Settings): String? {
        if (s.deeplKey.isNotBlank()) return deepl(text, s)
        val system = "Translate each line into ${s.translateTo}. Reply with exactly the same number of lines and nothing else."
        val model = s.aiModel.ifBlank { s.aiProvider.model }
        val endpoint = if (s.aiProvider == AiProvider.CUSTOM) s.aiEndpoint else s.aiProvider.endpoint
        if (!endpoint.startsWith("https://")) return null
        val claude = s.aiProvider == AiProvider.CLAUDE
        val body = buildJsonObject {
            put("model", model)
            if (claude) {
                put("max_tokens", 4096)
                put("system", system)
            }
            putJsonArray("messages") {
                if (!claude) addJsonObject {
                    put("role", "system")
                    put("content", system)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", text)
                }
            }
        }
        val request = Request.Builder().url(endpoint).post(body.toString().toRequestBody(type))
        if (claude) request.header("x-api-key", s.aiKey).header("anthropic-version", "2023-06-01")
        else request.header("Authorization", "Bearer ${s.aiKey}")
        val root = send(request.build())
        return if (claude) {
            (root["content"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
        } else {
            (root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message") as? JsonObject)?.get("content")?.let { (it as JsonPrimitive).content }
        }
    }

    private fun deepl(text: String, s: Settings): String? {
        val host = if (s.deeplKey.endsWith(":fx")) "api-free.deepl.com" else "api.deepl.com"
        val body = buildJsonObject {
            putJsonArray("text") { add(JsonPrimitive(text)) }
            put("target_lang", s.translateTo.uppercase())
        }
        val request = Request.Builder().url("https://$host/v2/translate").header("Authorization", "DeepL-Auth-Key ${s.deeplKey}")
            .post(body.toString().toRequestBody(type)).build()
        return send(request)["translations"]?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
    }
}
