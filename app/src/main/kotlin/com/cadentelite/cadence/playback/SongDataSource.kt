package com.cadentelite.cadence.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.settings.Quality
import com.cadentelite.cadence.yt.AudioStream
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream

private const val CHUNK = 1L shl 20
const val SONG_SCHEME = "cadence"

fun prefersHigh(graph: Graph): Boolean {
    val metered = graph.context.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered
    val plus = graph.settings.value.plus
    // A per network ceiling can only lower what the general setting would pick.
    return (if (metered) plus.mobileQuality else plus.wifiQuality) != Quality.LOW && preferred(graph)
}

private fun preferred(graph: Graph): Boolean = when (graph.settings.value.quality) {
    Quality.HIGH -> true
    Quality.LOW -> false
    Quality.AUTO -> {
        val cm = graph.context.getSystemService(android.net.ConnectivityManager::class.java)
        !cm.isActiveNetworkMetered
    }
}

/**
 * Reads cadence://song/<id>. The real URL is resolved when bytes are needed, then fetched in
 * small ranges, which avoids server side throttling of long requests.
 */
private class StreamDataSource(private val graph: Graph) : DataSource {
    private var spec: DataSpec? = null
    private var stream: AudioStream? = null
    private var body: InputStream? = null
    private var response: okhttp3.Response? = null
    private var position = 0L
    private var end = Long.MAX_VALUE
    private var playlist = false

    override fun addTransferListener(transferListener: TransferListener) = Unit

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        val id = dataSpec.uri.lastPathSegment ?: throw IOException("Missing song id")
        val high = dataSpec.key?.endsWith("|low") != true
        stream = runBlocking { graph.streams.resolve(id, high) }
        position = dataSpec.position
        end = if (dataSpec.length != C.LENGTH_UNSET.toLong()) position + dataSpec.length else Long.MAX_VALUE
        if (com.cadentelite.cadence.yt.Hls.isPlaylist(stream!!.url)) {
            val input = com.cadentelite.cadence.yt.Hls.open(graph.http, stream!!.url, stream!!.userAgent)
            var skip = position
            val scratch = ByteArray(32 * 1024)
            while (skip > 0) {
                val n = input.read(scratch, 0, minOf(skip, scratch.size.toLong()).toInt())
                if (n < 0) break
                skip -= n
            }
            body = input
            playlist = true
            return C.LENGTH_UNSET.toLong()
        }
        val total = openChunk()
        if (total != null) end = minOf(end, total)
        return if (end == Long.MAX_VALUE) C.LENGTH_UNSET.toLong() else end - position
    }

    private fun openChunk(): Long? {
        val s = stream ?: throw IOException("Closed")
        closeChunk()
        val last = minOf(position + CHUNK, end) - 1
        val request = Request.Builder().url(s.url)
            .header("User-Agent", s.userAgent)
            .header("Range", "bytes=$position-$last")
            .build()
        val client = graph.http.newBuilder().readTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build()
        // One silent retry: mobile networks often drop the first connection after being idle.
        val r = try { client.newCall(request).execute() } catch (e: IOException) { client.newCall(request).execute() }
        if (!r.isSuccessful) {
            r.close()
            graph.streams.invalidate(spec!!.uri.lastPathSegment!!)
            throw IOException("Stream rejected (${r.code})")
        }
        response = r
        body = r.body!!.byteStream()
        if (r.code == 200) {
            var skip = position
            while (skip > 0) {
                val done = body!!.skip(skip)
                if (done <= 0) throw IOException("Cannot seek this stream")
                skip -= done
            }
            return r.body!!.contentLength().takeIf { it > 0 }
        }
        return r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        val want = minOf(length.toLong(), end - position).toInt()
        var read = body!!.read(buffer, offset, want)
        if (read == -1 && playlist) return C.RESULT_END_OF_INPUT
        if (read == -1) {
            if (end == Long.MAX_VALUE) return C.RESULT_END_OF_INPUT
            openChunk()
            read = body!!.read(buffer, offset, want)
            if (read == -1) throw IOException("Stream ended early")
        }
        position += read
        return read
    }

    override fun getUri(): Uri? = spec?.uri

    private fun closeChunk() {
        if (playlist) runCatching { body?.close() }
        playlist = false
        response?.close()
        response = null
        body = null
    }

    override fun close() {
        closeChunk()
        spec = null
    }
}

/** Sends every request to the right place: download, phone storage, stream cache or network. */
private class RouterDataSource(
    private val graph: Graph,
    private val local: DataSource,
    private val cached: DataSource,
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        local.addTransferListener(transferListener)
        cached.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (uri.scheme != SONG_SCHEME) {
            active = local
            return local.open(dataSpec)
        }
        if (uri.lastPathSegment?.startsWith("rad:") == true) {
            val live = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setUserAgent("Cadence/5.00").setAllowCrossProtocolRedirects(true).createDataSource()
            active = live
            return live.open(dataSpec.buildUpon().setUri(Uri.parse(uri.lastPathSegment!!.removePrefix("rad:"))).build())
        }
        val path = runBlocking { graph.library.dao.downloadPath(uri.lastPathSegment.orEmpty()) }
        if (path != null && File(path).exists()) {
            val file = FileDataSource()
            active = file
            return file.open(dataSpec.buildUpon().setUri(Uri.fromFile(File(path))).build())
        }
        active = cached
        return cached.open(dataSpec.buildUpon().setKey(cacheKey(uri.lastPathSegment.orEmpty())).build())
    }

    /** Each quality is cached separately. A song already cached in high quality is always reused. */
    private fun cacheKey(id: String): String {
        fun complete(key: String): Boolean {
            val length = ContentMetadata.getContentLength(graph.mediaCache.getContentMetadata(key))
            return length > 0 && graph.mediaCache.isCached(key, 0, length)
        }
        val high = "$id|high"
        val low = "$id|low"
        // Offline, a finished low quality copy beats an unfinished high quality one.
        return when {
            complete(high) -> high
            complete(low) && !com.cadentelite.cadence.developer.isOnline(graph.context) -> low
            prefersHigh(graph) -> high
            else -> low
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active!!.read(buffer, offset, length)
    override fun getUri(): Uri? = active?.uri
    override fun close() {
        active?.close()
        active = null
    }
}

fun songDataSourceFactory(graph: Graph): DataSource.Factory {
    val local = DefaultDataSource.Factory(graph.context)
    val cache = CacheDataSource.Factory()
        .setCache(graph.mediaCache)
        .setUpstreamDataSourceFactory { StreamDataSource(graph) }
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    return DataSource.Factory { RouterDataSource(graph, local.createDataSource(), cache.createDataSource()) }
}
