package com.cadentelite.cadence.resonance

import com.cadentelite.cadence.developer.DebugLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.coroutines.resume

@Serializable data class RealtimeInfo(val transports: List<String> = emptyList(), val socket: String? = null)

/**
 * "Something changed" signals for one channel over the best transport that works:
 * WebSocket (relay), then server-sent events, then long polling. When none works, [await]
 * simply times out and the caller polls on its old fixed interval, exactly as in 1.10.
 */
class Live(private val api: CadenceApi, private val channelId: Int, private val path: String) {
    private val changes = Channel<Unit>(Channel.CONFLATED)
    val typing = MutableStateFlow<Map<String, Long>>(emptyMap())
    @Volatile var connected = false
        private set
    @Volatile private var socket: WebSocket? = null

    fun changed(): Boolean = changes.tryReceive().isSuccess

    suspend fun await(fallbackMs: Long) {
        // While connected a slow refresh still runs, which keeps presence alive on the server.
        withTimeoutOrNull(if (connected) 25_000 else fallbackMs) { changes.receive() }
    }

    /** True when the typing notice went over the socket and needs no HTTP call. */
    fun sendTyping(): Boolean = socket?.send("typing") == true

    suspend fun run() = withContext(Dispatchers.IO) {
        var pause = 2_000L
        while (isActive) {
            try {
                val info = api.get<RealtimeInfo>("realtime?channel=$channelId")
                val used = info.socket?.let { web(it) } == true || events() || longPoll()
                pause = if (used) 2_000 else (pause * 2).coerceAtMost(60_000)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.warn("E_LIVE", e.message.orEmpty())
                pause = (pause * 2).coerceAtMost(60_000)
            } finally {
                connected = false
                socket = null
            }
            delay(pause)
        }
    }

    private suspend fun web(url: String): Boolean = suspendCancellableCoroutine { done ->
        var opened = false
        val ws = api.client().newBuilder().pingInterval(45, java.util.concurrent.TimeUnit.SECONDS).build()
            .newWebSocket(okhttp3.Request.Builder().url(url).build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened = true
                    connected = true
                    socket = webSocket
                    changes.trySend(Unit)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val event = parseLiveEvent(text) ?: return
                    if (event.first == "typing") typing.value = typing.value + (event.second to System.currentTimeMillis() + 5_000)
                    else if (event.first == "chat" || event.first == "room") changes.trySend(Unit)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (done.isActive) done.resume(opened) }
                // Includes the relay's daily quota error: fall through to the next transport.
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (done.isActive) done.resume(opened) }
            })
        done.invokeOnCancellation { ws.cancel() }
    }

    /** Runs a blocking call that is cancelled the moment the screen or room goes away. */
    private suspend fun <T> cancellable(call: Call, block: (Response) -> T): T = coroutineScope {
        // A socket read ignores thread interrupts, so cancelling the call is what ends it.
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use(block)
        } finally {
            watcher.cancel()
        }
    }

    private suspend fun events(): Boolean = try {
        cancellable(api.client().newCall(api.authorized("events?channel=$channelId").build())) { response ->
            val source = response.body?.source()
            if (!response.isSuccessful || source == null) return@cancellable false
            connected = true
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("data:")) changes.trySend(Unit)
            }
            true
        }
    } catch (e: java.io.IOException) {
        currentCoroutineContext().ensureActive()
        false
    }

    private suspend fun longPoll(): Boolean {
        var tag = ""
        var worked = false
        val client = api.client().newBuilder().readTimeout(40, java.util.concurrent.TimeUnit.SECONDS).build()
        while (true) {
            currentCoroutineContext().ensureActive()
            val request = api.authorized("$path?wait=25").header("If-None-Match", tag)
            val code = cancellable(client.newCall(request.build())) { response ->
                response.header("ETag")?.let { tag = it }
                response.code
            }
            // A server without ETags (1.10) would answer at once forever, so it keeps fixed polling.
            if ((code != 200 && code != 304) || tag.isEmpty()) return worked
            worked = true
            connected = true
            if (code == 200) {
                changes.trySend(Unit)
                delay(1_000)
            }
        }
    }
}

/** Returns the event type and, for typing, the name. */
fun parseLiveEvent(text: String): Pair<String, String>? {
    val type = Regex("\"type\":\"(\\w+)\"").find(text)?.groupValues?.get(1) ?: return null
    return type to Regex("\"name\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(text)?.groupValues?.get(1).orEmpty()
}
