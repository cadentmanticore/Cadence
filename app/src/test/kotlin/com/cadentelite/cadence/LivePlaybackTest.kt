package com.cadentelite.cadence

import com.cadentelite.cadence.settings.MusicSource
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.yt.AudioStream
import com.cadentelite.cadence.yt.InnerTube
import com.cadentelite.cadence.yt.Providers
import com.cadentelite.cadence.yt.StreamResolver
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Talks to the real services; each check is skipped when a service can't be reached at all. */
class LivePlaybackTest {
    @org.junit.Before fun onlyOnRequest() = assumeTrue(System.getenv("CADENCE_LIVE_TESTS") == "1")

    private val http = OkHttpClient()
    private val providers = Providers(http) { Settings() }
    private val resolver = StreamResolver(InnerTube(http), http, providers)

    private fun bytes(s: AudioStream, from: Long): Int {
        val request = Request.Builder().url(s.url).header("User-Agent", s.userAgent).header("Range", "bytes=$from-${from + 4095}").build()
        return http.newCall(request).execute().use { if (it.isSuccessful) it.body!!.source().let { b -> b.request(4096); b.buffer.size.toInt() } else 0 }
    }

    @Test fun youtubeStreamsPastTheFirstMegabyte() = runBlocking {
        val stream = runCatching { resolver.resolve("dQw4w9WgXcQ", true) }
        assumeTrue("YouTube unreachable or blocking this machine: ${stream.exceptionOrNull()?.message}", stream.isSuccess)
        assertTrue(bytes(stream.getOrThrow(), 2_000_000) > 0)
    }

    private fun source(source: MusicSource, query: String) = runBlocking {
        val found = runCatching { providers.search(source, query) }
        assumeTrue("$source unreachable", found.getOrNull()?.isNotEmpty() == true)
        val stream = resolver.resolve(found.getOrThrow().first().id, true)
        assertTrue("$source returned no audio", bytes(stream, 0) > 0)
    }

    @Test fun jioSaavnPlays() = source(MusicSource.JIOSAAVN, "tum hi ho")
    @Test fun audiusPlays() = source(MusicSource.AUDIUS, "lofi")
    @Test fun archivePlays() = source(MusicSource.ARCHIVE, "grateful dead")
    @Test fun radioPlays() = source(MusicSource.RADIO, "jazz")
}
