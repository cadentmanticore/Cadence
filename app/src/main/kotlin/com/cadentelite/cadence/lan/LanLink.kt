package com.cadentelite.cadence.lan

import com.cadentelite.cadence.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The wire between phones on one network: one text line per message, everything after the greeting
 * sealed with AES-GCM under a key made from the pairing code. No Android types, so it is unit tested.
 */

/** What the host is playing right now. */
@Serializable data class LanState(val track: Track? = null, val positionMs: Long = 0, val playing: Boolean = false, val serverMs: Long = 0, val listeners: Int = 0)

@Serializable internal data class LanRequest(val nonce: Long)
@Serializable internal data class LanReply(val nonce: Long, val state: LanState)

private val json = Json { ignoreUnknownKeys = true }
private val random = SecureRandom()

object LanCrypto {
    // No 0/O or 1/I, so a code read aloud is typed correctly.
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun newCode(): String = String(CharArray(8) { ALPHABET[random.nextInt(ALPHABET.length)] })

    fun key(code: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(code.trim().uppercase().toCharArray(), salt, 60_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    /** The direction is authenticated, so a request can never be replayed back as a reply. */
    fun seal(key: SecretKey, text: String, direction: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)); updateAAD(direction.toByteArray()) }
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(text.toByteArray()))
    }

    fun open(key: SecretKey, line: String, direction: String): String {
        val raw = Base64.getDecoder().decode(line)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, raw, 0, 12)); updateAAD(direction.toByteArray()) }
        return String(cipher.doFinal(raw, 12, raw.size - 12))
    }
}

private fun OutputStream.line(text: String) {
    write((text + "\n").toByteArray())
    flush()
}

/** Reads one line but refuses to buffer without limit for a stranger. */
private fun BufferedReader.boundedLine(max: Int = 16_384): String? {
    val out = StringBuilder()
    while (true) {
        val c = read()
        if (c < 0) return null
        if (c == '\n'.code) return out.toString()
        if (out.length >= max) throw IOException("Line too long")
        out.append(c.toChar())
    }
}

class LanServer(private val code: String, private val state: () -> LanState) : Closeable {
    private val socket = ServerSocket(0)
    private val salt = ByteArray(16).also(random::nextBytes)
    private val key = LanCrypto.key(code, salt)
    private val pool = Executors.newCachedThreadPool()
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val failures = ConcurrentHashMap<String, Int>()

    val port: Int get() = socket.localPort
    val listeners: Int get() = clients.size

    init {
        pool.execute {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute { serve(client) }
            }
        }
    }

    private fun serve(client: Socket) {
        val from = client.inetAddress.hostAddress.orEmpty()
        client.use {
            // Ten wrong codes from one device and it is ignored until the party restarts.
            if (clients.size >= 32 || (failures[from] ?: 0) >= 10) return
            runCatching {
                client.soTimeout = 15_000
                val input = client.getInputStream().bufferedReader()
                val output = client.getOutputStream()
                output.line(Base64.getEncoder().encodeToString(salt))
                while (true) {
                    val sealed = input.boundedLine() ?: break
                    val request = try {
                        json.decodeFromString(LanRequest.serializer(), LanCrypto.open(key, sealed, "ask"))
                    } catch (e: Exception) {
                        failures.merge(from, 1, Int::plus)
                        break
                    }
                    clients.add(client)
                    output.line(LanCrypto.seal(key, json.encodeToString(LanReply.serializer(), LanReply(request.nonce, state())), "tell"))
                }
            }
            clients.remove(client)
        }
    }

    override fun close() {
        runCatching { socket.close() }
        clients.forEach { runCatching { it.close() } }
        pool.shutdownNow()
    }
}

class LanClient(host: String, port: Int, code: String) : Closeable {
    private val socket = Socket()
    private val input: BufferedReader
    private val key: SecretKey

    init {
        try {
            socket.connect(InetSocketAddress(host, port), 4_000)
            socket.soTimeout = 6_000
            input = socket.getInputStream().bufferedReader()
            val salt = input.boundedLine() ?: throw IOException("The host did not answer")
            key = LanCrypto.key(code, Base64.getDecoder().decode(salt))
        } catch (e: Exception) {
            socket.close()
            throw e
        }
    }

    fun ask(): LanState {
        val nonce = random.nextLong()
        socket.getOutputStream().line(LanCrypto.seal(key, json.encodeToString(LanRequest.serializer(), LanRequest(nonce)), "ask"))
        val sealed = input.boundedLine() ?: throw IOException("Wrong code, or the party ended")
        val reply = json.decodeFromString(LanReply.serializer(), LanCrypto.open(key, sealed, "tell"))
        if (reply.nonce != nonce) throw IOException("Unexpected reply")
        return reply.state
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
