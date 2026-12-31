package com.cadentelite.cadence

import android.app.Application
import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.cadentelite.cadence.data.Backup
import com.cadentelite.cadence.data.CadenceDatabase
import com.cadentelite.cadence.data.Library
import com.cadentelite.cadence.data.Session
import com.cadentelite.cadence.playback.PlayerConnection
import com.cadentelite.cadence.settings.SettingsStore
import com.cadentelite.cadence.yt.InnerTube
import com.cadentelite.cadence.yt.LrcLib
import com.cadentelite.cadence.yt.SponsorBlock
import com.cadentelite.cadence.yt.StreamResolver
import com.cadentelite.cadence.yt.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Hand written dependency graph: small, explicit and quick to start. */
class Graph(val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(context, scope)
    val session = Session(context)
    val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    val tube = InnerTube(http, session) {
        val s = settings.value
        s.language.ifBlank { Locale.getDefault().language } to s.region.ifBlank { Locale.getDefault().country }
    }
    val music = YouTubeMusic(tube)
    val providers by lazy { com.cadentelite.cadence.yt.Providers(http) { settings.value } }
    val streams by lazy {
        StreamResolver(tube, http, providers).also { resolver ->
            resolver.matcher = { com.cadentelite.cadence.yt.Matcher.find(music, it, settings.value.matchStrictness) }
        }
    }
    val catalog by lazy { com.cadentelite.cadence.discover.Catalog(http) { settings.value } }
    val lrclib = LrcLib(http)
    val lyrics = com.cadentelite.cadence.lyrics.LyricsRepository(http) { music.lyrics(it) }
    val sponsorBlock = SponsorBlock(http)
    val weather = com.cadentelite.cadence.ui.WeatherSource(context, http)
    val updater = com.cadentelite.cadence.data.Updater(context, http)
    val scrobbler = com.cadentelite.cadence.data.Scrobbler(http)
    private val database = CadenceDatabase.create(context)
    val library = Library(context, scope, database.dao(), settings, music)
    val backup = Backup(context, database.dao(), settings)
    val player by lazy { PlayerConnection(context, this) }
    val caster by lazy { com.cadentelite.cadence.cast.Caster(this) }
    val vault = com.cadentelite.cadence.security.Vault(context)
    val api = com.cadentelite.cadence.resonance.CadenceApi(this)
    val lan by lazy { com.cadentelite.cadence.lan.LanParty(this) }
    val voice by lazy { com.cadentelite.cadence.resonance.Voice(this) }
    val rooms = com.cadentelite.cadence.resonance.Rooms(this)

    val mediaCache by lazy {
        SimpleCache(
            // A fresh folder: partial songs cached by older releases must not be mixed with new links.
            File(context.cacheDir, "media5").also { File(context.cacheDir, "media").deleteRecursively() },
            LeastRecentlyUsedCacheEvictor(settings.value.cacheMb * 1024L * 1024L),
            StandaloneDatabaseProvider(context),
        )
    }

    fun signOut() {
        session.signOut()
        tube.visitorData = null
    }
}

val Context.graph: Graph get() = (applicationContext as CadenceApp).graph

class CadenceApp : Application(), ImageLoaderFactory {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
        com.cadentelite.cadence.developer.DebugLog.start(filesDir)
        com.cadentelite.cadence.developer.DebugLog.level = graph.settings.value.plus.logLevel
        // Record crashes before the system handles them, so they show up in the log next launch.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            com.cadentelite.cadence.developer.DebugLog.error("CAD-999", "Crash: $error at ${error.stackTrace.firstOrNull()}")
            previous?.uncaughtException(thread, error)
        }
        // A crash inside a room must not leave the room sound stuck on.
        graph.rooms.useRoomSound(false)
        graph.scope.launch { com.cadentelite.cadence.resonance.Directory.refresh(graph) }
        graph.scope.launch { com.cadentelite.cadence.resonance.reportListening(graph) }
        graph.scope.launch { graph.backup.autoSnapshot() }
        graph.scope.launch { runCatching { graph.backup.syncChosenFile() } }
        graph.scope.launch { runCatching { graph.streams.warmUp() } }
        val s = graph.settings.value
        if (s.updateAutoCheck) graph.scope.launch { graph.updater.check(com.cadentelite.cadence.data.RELEASE_REPO, s.updatePrerelease) }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(graph.http)
        .crossfade(true)
        .components {
            if (android.os.Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
        }
        .respectCacheHeaders(false)
        .build()
}
