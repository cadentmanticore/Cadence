package com.cadentelite.cadence.resonance

import android.os.Build
import com.cadentelite.cadence.BuildConfig
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.developer.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class ApiException(val status: Int, val code: String, message: String) : IOException(message)

/** Accepts only addresses that keep passwords encrypted in transit (plain http on home networks only). */
fun serverBase(url: String): String {
    val trimmed = url.trim().trimEnd('/')
    if (trimmed.isEmpty()) throw IOException("Enter your Cadence server address")
    val full = if ("://" in trimmed) trimmed else "https://$trimmed"
    val local = Regex("^http://(localhost|127\\.0\\.0\\.1|10\\.\\d+\\.\\d+\\.\\d+|192\\.168\\.\\d+\\.\\d+|172\\.(1[6-9]|2\\d|3[01])\\.\\d+\\.\\d+)(:\\d+)?($|/)")
    if (!full.startsWith("https://") && !local.containsMatchIn(full)) throw IOException("Use an https:// server address")
    return full
}

/** Client for cadence-server. Everything social in Cadence goes through a signed-in account. */
class CadenceApi(private val graph: Graph) {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val refreshing = Mutex()
    private val account = MutableStateFlow<User?>(null)
    val me: StateFlow<User?> = account

    val server: String get() = graph.settings.value.resonanceUrl.ifBlank { BuildConfig.RESONANCE_URL.ifBlank { Directory.cached(graph.context) } }

    val keychain = Keychain(object : Keys {
        override fun get(key: String) = graph.vault.get(key)
        override fun put(key: String, value: String) = graph.vault.put(key, value)
    }) { server }

    private var pinned: Pair<String, okhttp3.OkHttpClient>? = null

    /** The normal client, or one that only trusts the certificate of a paired LAN server. */
    fun client(): okhttp3.OkHttpClient {
        val address = server.trimEnd('/')
        val pin = graph.vault.get("pin@$address")
        if (pin.isEmpty()) return graph.http
        return pinned?.takeIf { it.first == pin }?.second ?: pinnedClient(graph.http, pin).also { pinned = pin to it }
    }

    fun pair(url: String, pin: String) {
        graph.vault.put("pin@${url.trimEnd('/')}", pin)
        setServer(url)
    }

    fun authorized(path: String): Request.Builder = Request.Builder().url("${serverBase(server)}/api/v1/$path")
        .header("Authorization", "Bearer ${graph.vault.get(name("access"))}")

    /** Keeps the current account signed in and makes room for another one. */
    suspend fun addAccount() {
        // Right after an upgrade from 1.10 the signed-in account has not been listed yet.
        if (keychain.current.isEmpty()) loadMe()
        graph.rooms.leave()
        refreshing.withLock {
            keychain.park()
            account.value = null
            graph.settings.update { it.plus { copy(role = "account") } }
        }
    }

    suspend fun switchAccount(handle: String): Boolean {
        graph.rooms.leave()
        val switched = refreshing.withLock {
            account.value = null
            keychain.switchTo(handle)
        }
        if (switched) loadMe()
        return switched
    }

    suspend fun signInWith(path: String, body: JsonObjectBuilder.() -> Unit): AuthReply =
        post<AuthReply>(path) { body(); put("device", device()) }.also(::keep)

    // Tokens are bound to the address they came from, so changing the server never leaks them.
    private fun name(kind: String) = "$kind@$server"
    val signedIn: Boolean get() = server.isNotBlank() && graph.vault.get(name("refresh")).isNotEmpty()

    fun setServer(url: String) {
        account.value = null
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceUrl = if (url.isBlank()) "" else serverBase(url))) }
    }

    private fun device() = "${Build.MANUFACTURER} ${Build.MODEL}".take(80)

    private fun keep(reply: AuthReply) {
        if (reply.access.isEmpty()) return
        graph.vault.put(name("access"), reply.access)
        graph.vault.put(name("refresh"), reply.refresh)
        reply.user?.let(::remember)
        // The owner stays on their own server through app updates and changes to the published address.
        if (reply.user?.role == "owner" && graph.settings.value.resonanceUrl.isBlank()) {
            val address = server
            graph.settings.update { it.copy(extra = it.extra.copy(resonanceUrl = address)) }
        }
    }

    private fun remember(user: User) {
        account.value = user
        keychain.remember(user.handle)
        graph.settings.update { it.copy(extra = it.extra.copy(resonanceUser = user.handle, resonanceName = user.name)).plus { copy(role = user.role) } }
    }

    fun forget() {
        keychain.drop()
        graph.vault.put(name("access"), "")
        graph.vault.put(name("refresh"), "")
        account.value = null
        graph.settings.update { it.plus { copy(role = "account") } }
    }

    private suspend fun raw(method: String, path: String, body: String?, token: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("${serverBase(server)}/api/v1/$path")
        if (token.isNotEmpty()) request.header("Authorization", "Bearer $token")
        val payload = body?.toRequestBody("application/json".toMediaType())
        request.method(method, payload ?: if (method == "POST" || method == "PATCH") "{}".toRequestBody("application/json".toMediaType()) else null)
        client().newCall(request.build()).execute().use { it.code to it.body?.string().orEmpty() }
    }

    private suspend fun renew(stale: String): Boolean = refreshing.withLock {
        // Another call may have renewed while this one waited for the lock.
        if (graph.vault.get(name("access")) != stale) return@withLock true
        val refresh = graph.vault.get(name("refresh"))
        if (refresh.isEmpty()) return@withLock false
        val (status, text) = raw("POST", "auth/refresh", buildJsonObject { put("refresh", refresh) }.toString(), "")
        if (status == 200) {
            keep(json.decodeFromString(AuthReply.serializer(), text))
            true
        } else {
            if (status == 401) forget()
            false
        }
    }

    suspend fun <T> request(serializer: DeserializationStrategy<T>, method: String, path: String, body: JsonObject? = null): T {
        var token = graph.vault.get(name("access"))
        var (status, text) = raw(method, path, body?.toString(), token)
        // Only an expired access token is worth renewing; a wrong password is also a 401.
        if (status == 401 && "E_EXPIRED" in text && renew(token)) {
            token = graph.vault.get(name("access"))
            raw(method, path, body?.toString(), token).let { status = it.first; text = it.second }
        }
        val tree = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: throw ApiException(status, "E_NOT_CADENCE", "That address is not a Cadence server ($status)")
        if (status !in 200..299) {
            val code = (tree["code"] as? JsonPrimitive)?.content ?: "E_SERVER"
            val message = (tree["error"] as? JsonPrimitive)?.content ?: "Server answered $status"
            DebugLog.warn(code, "$method $path: $message")
            throw ApiException(status, code, message)
        }
        return json.decodeFromJsonElement(serializer, tree)
    }

    suspend inline fun <reified T> get(path: String): T = request(json.serializersModule.serializer<T>(), "GET", path)
    suspend inline fun <reified T> post(path: String, noinline body: JsonObjectBuilder.() -> Unit = {}): T =
        request(json.serializersModule.serializer<T>(), "POST", path, buildJsonObject(body))
    suspend fun send(method: String, path: String, body: JsonObjectBuilder.() -> Unit = {}) {
        request(JsonObject.serializer(), method, path, if (method == "GET") null else buildJsonObject(body))
    }

    // ---- Signing in ----

    suspend fun info(): ServerInfo = get("info")

    suspend fun register(handle: String, password: String, display: String): AuthReply =
        post<AuthReply>("auth/register") { put("handle", handle); put("password", password); put("name", display); put("device", device()) }.also(::keep)

    suspend fun login(handle: String, password: String, totp: String): AuthReply =
        post<AuthReply>("auth/login") { put("handle", handle); put("password", password); put("totp", totp); put("device", device()) }.also(::keep)

    suspend fun recover(handle: String, code: String, password: String): AuthReply =
        post<AuthReply>("auth/recover") { put("handle", handle); put("code", code); put("password", password); put("device", device()) }.also(::keep)

    suspend fun githubStart(): DeviceCode = post("auth/github/start")

    suspend fun githubPoll(flow: String): AuthReply =
        post<AuthReply>("auth/github/poll") { put("flow", flow); put("device", device()) }.also(::keep)

    suspend fun loadMe(): User {
        @kotlinx.serialization.Serializable
        data class Wrapper(val user: User)
        return request(Wrapper.serializer(), "GET", "me").user.also(::remember)
    }

    suspend fun signOut() {
        graph.rooms.leave()
        runCatching { send("POST", "auth/logout") }
        forget()
    }

    suspend fun emailCodeRequest(email: String) = send("POST", "auth/magic/request") { put("email", email) }

    suspend fun emailSignIn(email: String, code: String, totp: String): AuthReply =
        post<AuthReply>("auth/magic/consume") { put("email", email); put("code", code); put("totp", totp); put("device", device()) }.also(::keep)

    // ---- Cloud backup, encrypted on the phone with a passphrase the server never sees ----

    suspend fun uploadBackup(passphrase: String) {
        val sealed = BackupCrypto.seal(graph.backup.snapshotText(), passphrase)
        send("POST", "me/backups") { put("blob", sealed); put("device", device()) }
    }

    suspend fun restoreBackup(id: Int, passphrase: String) {
        val blob = get<Blob>("me/backups/$id").blob
        graph.backup.restoreText(BackupCrypto.open(blob, passphrase))
    }
}

object BackupCrypto {
    private fun key(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 210_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    /** gzip, then AES-256-GCM. Layout: salt(16) iv(12) ciphertext. */
    fun seal(text: String, passphrase: String): String {
        require(passphrase.length >= 8) { "Use a passphrase of at least 8 characters" }
        val zipped = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(passphrase, salt), GCMParameterSpec(128, iv)) }
        return Base64.getEncoder().encodeToString(salt + iv + cipher.doFinal(zipped))
    }

    fun open(blob: String, passphrase: String): String {
        val raw = Base64.getDecoder().decode(blob)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(passphrase, raw.copyOfRange(0, 16)), GCMParameterSpec(128, raw, 16, 12))
        }
        val zipped = try {
            cipher.doFinal(raw, 28, raw.size - 28)
        } catch (e: java.security.GeneralSecurityException) {
            throw IOException("Wrong passphrase")
        }
        return java.util.zip.GZIPInputStream(zipped.inputStream()).use { it.readBytes().decodeToString() }
    }
}
