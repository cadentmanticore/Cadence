package com.cadentelite.cadence.resonance

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.cadentelite.cadence.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** The official server address, published by the owner as server.json in the app's repository. */
object Directory {
    private const val SOURCE = "https://raw.githubusercontent.com/cadentmanticore/Cadence/main/server.json"

    fun cached(context: Context): String = context.getSharedPreferences("cadence_directory", Context.MODE_PRIVATE).getString("url", "").orEmpty()

    fun parse(body: String): String? = runCatching { (Json.parseToJsonElement(body).jsonObject["url"] as JsonPrimitive).content.trim().trimEnd('/') }
        .getOrNull()?.takeIf { it.startsWith("https://") && it.length < 200 }

    /** Quietly does nothing when offline or before the owner has published a server. */
    suspend fun refresh(graph: Graph) = withContext(Dispatchers.IO) {
        runCatching {
            graph.http.newCall(Request.Builder().url(SOURCE).build()).execute().use { response ->
                if (!response.isSuccessful) return@use
                val url = parse(response.body?.string().orEmpty()) ?: return@use
                graph.context.getSharedPreferences("cadence_directory", Context.MODE_PRIVATE).edit().putString("url", url).apply()
            }
        }
        Unit
    }
}

data class Pairing(val url: String, val pin: String)

/**
 * Reads a cadence://pair link. Only addresses on a local network are accepted, so a link on a web page
 * cannot point the app (and the password typed into it) at a stranger's server.
 */
fun parsePairing(link: String): Pairing? = runCatching {
    val uri = URI(link)
    require(uri.scheme == "cadence" && uri.host == "pair")
    val query = uri.rawQuery.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    val target = URI(query.getValue("url"))
    val pin = query.getValue("pin").lowercase()
    require(target.scheme == "https" && isLocalHost(target.host) && target.userInfo == null)
    require(pin.matches(Regex("[0-9a-f]{64}")))
    Pairing("https://${target.host}:${if (target.port > 0) target.port else 443}", pin)
}.getOrNull()

fun isLocalHost(host: String): Boolean =
    host.endsWith(".local") || host.matches(Regex("(10\\.\\d+|192\\.168|172\\.(1[6-9]|2\\d|3[01]))\\.\\d+\\.\\d+"))

fun fingerprint(certificate: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(certificate).joinToString("") { "%02x".format(it) }

/** A client that trusts exactly one self-signed certificate, the one shown in the pairing QR. */
fun pinnedClient(base: OkHttpClient, pin: String): OkHttpClient {
    val trust = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = throw CertificateException("Not a server")
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            if (chain.isEmpty() || fingerprint(chain[0].encoded) != pin) throw CertificateException("This is not the paired server. Pair again.")
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
    return base.newBuilder().sslSocketFactory(tls.socketFactory, trust)
        .hostnameVerifier { _, session -> fingerprint(session.peerCertificates[0].encoded) == pin }.build()
}

/** Finds cadence-server instances advertising _cadence._tcp on this Wi-Fi for a few seconds. */
@Suppress("DEPRECATION")
suspend fun findLanServers(context: Context, waitMs: Long = 5_000): List<String> {
    val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val found = java.util.concurrent.ConcurrentLinkedQueue<NsdServiceInfo>()
    val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, error: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onServiceFound(service: NsdServiceInfo) { found.add(service) }
        override fun onServiceLost(service: NsdServiceInfo) { found.remove(service) }
    }
    nsd.discoverServices("_cadence._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
    delay(waitMs)
    runCatching { nsd.stopServiceDiscovery(listener) }
    val out = mutableListOf<String>()
    // Android resolves one service at a time.
    for (service in found) {
        var done = false
        nsd.resolveService(service, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) { done = true }
            override fun onServiceResolved(info: NsdServiceInfo) {
                val host = info.host?.hostAddress
                val pin = info.attributes["pin"]?.decodeToString().orEmpty()
                if (host != null && pin.isNotEmpty()) synchronized(out) { out += "cadence://pair?url=https://$host:${info.port}&pin=$pin" }
                done = true
            }
        })
        var waited = 0
        while (!done && waited < 3_000) { delay(100); waited += 100 }
    }
    return synchronized(out) { out.distinct() }
}
