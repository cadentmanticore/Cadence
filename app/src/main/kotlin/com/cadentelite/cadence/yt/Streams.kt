package com.cadentelite.cadence.yt

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.stream.DeliveryMethod

private const val HEDGE_MS = 2_500L
private const val RESOLVE_LIMIT_MS = 30_000L

data class AudioStream(
    val url: String,
    val userAgent: String,
    val bitrate: Int,
    val mimeType: String,
    val loudnessDb: Float?,
    val expiresAt: Long,
    val length: Long = 0,
)

private class OkHttpDownloader(private val http: OkHttpClient) : Downloader() {
    override fun execute(request: org.schabi.newpipe.extractor.downloader.Request): Response {
        val body = request.dataToSend()?.toRequestBody()
        val builder = Request.Builder().url(request.url()).method(request.httpMethod(), body)
            .header("User-Agent", Clients.WEB_MUSIC.userAgent)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        http.newCall(builder.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("Rate limited", request.url())
            return Response(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
        }
    }
}

/**
 * Finds a playable audio URL. First a lightweight client that returns direct links, then
 * NewPipeExtractor, which solves signatures and is maintained against YouTube changes.
 */
class StreamResolver(private val tube: InnerTube, private val http: OkHttpClient, private val providers: Providers) {
    /** Every probe has a hard ceiling so a silent server can never freeze the player. */
    private val probe by lazy { http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build() }
    private val cache = ConcurrentHashMap<String, AudioStream>()
    private val rejected = ConcurrentHashMap<String, Set<String>>()
    private val lastRoute = ConcurrentHashMap<String, String>()

    init {
        NewPipe.init(OkHttpDownloader(http))
    }

    /** Finds the YouTube Music recording for a catalogue song ("mx:" ids). */
    var matcher: suspend (com.cadentelite.cadence.model.Track) -> com.cadentelite.cadence.model.Track? = { null }
    private val matches = ConcurrentHashMap<String, String>()

    fun matchedId(id: String) = matches[id]

    private suspend fun matched(id: String, high: Boolean): AudioStream {
        val videoId = matches[id] ?: Matcher.decode(id)?.let { matcher(it) }?.id
            ?: throw IOException("No good match was found for this song")
        matches[id] = videoId
        return resolve(videoId, high)
    }

    /** Called after the player rejects a URL: the next resolve takes the other route. */
    fun invalidate(videoId: String) {
        cache.keys.removeAll { it.startsWith("$videoId|") }
        matches.remove(videoId)?.let(::invalidate)
        lastRoute.remove(videoId)?.let { rejected[videoId] = rejected[videoId].orEmpty() + it }
    }

    fun loudness(videoId: String): Float? = cache.entries.firstOrNull { it.key.startsWith("$videoId|") }?.value?.loudnessDb

    /** Preferred audio codec: "" for the highest bitrate, else "opus" or "mp4a". */
    @Volatile var codec = ""

    /** A small video-only stream used as a moving background. */
    suspend fun videoUrl(videoId: String, height: Int = 480): String? = withContext(Dispatchers.IO) {
        val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
        extractor.fetchPage()
        extractor.videoOnlyStreams.filter { it.isUrl }
            .filter { it.height in 240..1080 }.minByOrNull { kotlin.math.abs(it.height - height) }?.content
    }

    private suspend fun other(id: String, high: Boolean): AudioStream = withContext(Dispatchers.IO) {
        val extractor = OtherSources.service(id)!!.getStreamExtractor(OtherSources.url(id))
        extractor.fetchPage()
        val all = extractor.audioStreams.filter { it.isUrl && it.content.isNotBlank() }
        // SoundCloud now serves most songs as HLS, so fall back to it when there is no direct file.
        val audio = all.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .ifEmpty { all.filter { it.deliveryMethod == DeliveryMethod.HLS } }
        if (audio.isEmpty()) throw IOException("This track has no playable stream")
        val pick = if (high) audio.maxBy { it.averageBitrate } else audio.minBy { it.averageBitrate }
        AudioStream(pick.content, Clients.WEB_MUSIC.userAgent, pick.averageBitrate * 1000, pick.format?.mimeType ?: "audio/mpeg", null, System.currentTimeMillis() + 600_000)
    }

    suspend fun resolve(videoId: String, high: Boolean): AudioStream {
        val key = "$videoId|$high"
        cache[key]?.let { if (it.expiresAt > System.currentTimeMillis() + 60_000) return it }
        if (Matcher.handles(videoId)) return matched(videoId, high).also { cache[key] = it }
        if (OtherSources.service(videoId) != null) return other(videoId, high).also { cache[key] = it }
        if (providers.handles(videoId)) return providers.stream(videoId, high).also { cache[key] = it }

        // Routes are raced: the preferred one starts at once, the others join if it is slow or fails.
        val routes: List<Pair<String, suspend () -> AudioStream>> = listOf(
            "visionos" to { direct(Clients.VISIONOS, videoId, high) },
            "androidvr" to { direct(Clients.ANDROID_VR, videoId, high) },
            "extractor" to { extractor(videoId, high) },
        )
        val skip = rejected[videoId].orEmpty()
        val (name, stream) = try {
            race(routes.sortedBy { it.first in skip })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            rejected.remove(videoId)
            // A stale visitor id is a common cause, so ask for a new one next time.
            tube.visitorData = null
            throw IOException(e.message ?: "This song can't be played right now", e)
        }
        cache[key] = stream
        lastRoute[videoId] = name
        return stream
    }

    /**
     * Blocking network calls ignore coroutine cancellation, so the racers live in their own scope:
     * the winner is returned immediately and the losers finish (or time out) on their own.
     */
    private suspend fun race(routes: List<Pair<String, suspend () -> AudioStream>>): Pair<String, AudioStream> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val results = Channel<Pair<String, Result<AudioStream>>>(Channel.UNLIMITED)
        var started = 0
        var failed = 0
        var reason: Throwable? = null
        fun startNext() {
            if (started >= routes.size) return
            val (name, route) = routes[started++]
            scope.launch {
                results.send(name to runCatching {
                    val s = route()
                    if (!plays(s)) throw IOException("The stream link was refused")
                    s
                })
            }
        }
        try {
            startNext()
            val deadline = System.currentTimeMillis() + RESOLVE_LIMIT_MS
            while (failed < routes.size) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) break
                val next = withTimeoutOrNull(if (started < routes.size) minOf(HEDGE_MS, left) else left) { results.receive() }
                if (next == null) {
                    if (started < routes.size) startNext()
                    continue
                }
                next.second.onSuccess { return next.first to it }
                failed++
                reason = reason ?: next.second.exceptionOrNull()
                startNext()
            }
            throw IOException(reason?.message ?: "The server took too long. Check your connection.")
        } finally {
            scope.cancel()
        }
    }

    /** Fetches the visitor id and warms connections so the very first tap plays quickly. */
    suspend fun warmUp() = withContext(Dispatchers.IO) { visitor() }

    /** A link for a speaker or TV: AAC where possible, since few of them decode Opus. */
    suspend fun castable(videoId: String): AudioStream {
        if (OtherSources.service(videoId) != null || providers.handles(videoId)) return resolve(videoId, true)
        return runCatching { direct(Clients.VISIONOS, videoId, true, "mp4a") }.getOrElse { resolve(videoId, true) }
    }

    /** Some links answer for the first megabyte and then return 403, so test beyond it. */
    private suspend fun plays(stream: AudioStream): Boolean = withContext(Dispatchers.IO) {
        val at = if (stream.length > 0) minOf(stream.length - 2, 1_300_000L).coerceAtLeast(0) else 0L
        val request = Request.Builder().url(stream.url).header("User-Agent", stream.userAgent)
            .header("Range", "bytes=$at-${at + 1}").build()
        probe.newCall(request).execute().use { it.isSuccessful }
    }

    private suspend fun visitor() {
        if (tube.visitorData != null) return
        // Any answer from the music client carries a visitor id, which player requests want.
        runCatching { tube.post("music/get_search_suggestions", authenticated = false) { put("input", "a") } }
    }

    private suspend fun direct(client: ClientProfile, videoId: String, high: Boolean, want: String = codec): AudioStream {
        visitor()
        val root = tube.post("player", client, authenticated = false) {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val status = root.path("playabilityStatus", "status").str
        if (status != "OK") throw IOException(root.path("playabilityStatus", "reason").str ?: "Not playable")
        val formats = root.path("streamingData", "adaptiveFormats").list
            .filter { it["mimeType"].str?.startsWith("audio/") == true && it["url"].str != null }
            // Prefer the original language track when several dubs exist.
            .filter { it["audioTrack"] == null || it.path("audioTrack", "audioIsDefault").toString() == "true" }
        if (formats.isEmpty()) throw IOException("No audio formats")
        val preferred = formats.filter { want.isNotEmpty() && want in it["mimeType"].str.orEmpty() }
        val pick = if (high) {
            preferred.ifEmpty { formats }.maxBy { it["bitrate"].num ?: 0.0 }
        } else {
            formats.filter { (it["bitrate"].num ?: 0.0) >= 45_000 }.minByOrNull { it["bitrate"].num ?: 0.0 } ?: formats.first()
        }
        val expires = root.path("streamingData", "expiresInSeconds").str?.toLongOrNull() ?: 3600
        return AudioStream(
            url = pick["url"].str!!,
            userAgent = client.userAgent,
            bitrate = pick["bitrate"].num?.toInt() ?: 0,
            mimeType = pick["mimeType"].str.orEmpty(),
            loudnessDb = root.path("playerConfig", "audioConfig", "loudnessDb").num?.toFloat(),
            expiresAt = System.currentTimeMillis() + expires * 1000,
            length = pick["contentLength"].str?.toLongOrNull() ?: 0,
        )
    }

    private suspend fun extractor(videoId: String, high: Boolean): AudioStream = withContext(Dispatchers.IO) {
        val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
        extractor.fetchPage()
        val audio = extractor.audioStreams.filter { it.isUrl && it.content.isNotBlank() }
        if (audio.isEmpty()) throw IOException("No audio streams")
        val pick = if (high) audio.maxBy { it.averageBitrate } else audio.minBy { it.averageBitrate }
        val expire = Regex("[?&]expire=(\\d+)").find(pick.content)?.groupValues?.get(1)?.toLongOrNull()
        AudioStream(
            url = pick.content,
            userAgent = Clients.WEB_MUSIC.userAgent,
            bitrate = pick.averageBitrate * 1000,
            mimeType = pick.format?.mimeType ?: "audio/mp4",
            loudnessDb = null,
            expiresAt = expire?.times(1000) ?: (System.currentTimeMillis() + 3_600_000),
        )
    }
}
