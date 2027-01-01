package com.cadentelite.cadence.playback

import android.app.PendingIntent
import android.widget.Toast
import com.cadentelite.cadence.developer.DebugLog
import com.cadentelite.cadence.developer.Errors
import android.content.Context
import android.media.audiofx.PresetReverb
import android.os.SystemClock
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.cadentelite.cadence.settings.Codec
import com.cadentelite.cadence.settings.NotificationButton
import com.cadentelite.cadence.settings.Reverb
import com.cadentelite.cadence.settings.Settings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.MainActivity
import com.cadentelite.cadence.R
import com.cadentelite.cadence.data.PlayEvent
import com.cadentelite.cadence.graph
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Shelf
import com.cadentelite.cadence.model.Item
import com.cadentelite.cadence.model.PlaylistItem
import com.cadentelite.cadence.model.AlbumItem
import com.cadentelite.cadence.model.ArtistItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.widget.WidgetState
import com.cadentelite.cadence.widget.Widgets
import com.cadentelite.cadence.settings.AutoTab
import com.cadentelite.cadence.yt.SearchFilter
import com.cadentelite.cadence.yt.SkipSegment
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.pow

private const val CMD_LIKE = "cadence.like"
private const val CMD_SHUFFLE = "cadence.shuffle"
private const val CMD_REPEAT = "cadence.repeat"
private const val CMD_RADIO = "cadence.radio"
const val CMD_DISMISS = "cadence.dismiss"
private const val CMD_SPEED = "cadence.speed"
private const val CMD_SLEEP = "cadence.sleep"
private const val FOR_YOU = "foryou"
private const val CHART = "chart"
private const val CMD_BACK = "cadence.back"
private const val CMD_FORWARD = "cadence.forward"
private val carPackages = setOf("com.google.android.projection.gearhead", "com.google.android.apps.automotive.templates.host", "com.android.car.media")

private const val HOME = "home"
private const val LIBRARY = "library"
private const val DISCOVER = "discover"
private const val MOST = "most"

// Keys Android Auto reads to choose between list and grid layouts.
private const val STYLE_SUPPORTED = "android.media.browse.CONTENT_STYLE_SUPPORTED"
private const val STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
private const val STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
private const val STYLE_GROUP = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"
private const val STYLE_LIST = 1
private const val STYLE_GRID = 2

private const val ROOT = "root"
private const val RECENT = "recent"
private const val LIKED = "liked"
private const val PLAYLISTS = "playlists"
private const val DOWNLOADS = "downloads"
private const val PHONE = "phone"

/** Apps allowed to control playback besides the system and Cadence itself. */
private val trustedControllers = setOf(
    "com.google.android.projection.gearhead", "com.google.android.apps.automotive.templates.host",
    "com.google.android.carassistant", "com.google.android.googlequicksearchbox",
    "com.google.android.wearable.app", "com.google.android.apps.wearables.maestro.companion",
    "com.android.bluetooth", "com.android.car.media", "com.android.car.carlauncher", "com.android.systemui",
)

@Serializable
private data class SavedQueue(
    val tracks: List<Track>,
    val index: Int,
    val position: Long,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
)

class PlaybackService : MediaLibraryService() {
    private lateinit var graph: Graph
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fx = AudioFx()
    private val json = Json { ignoreUnknownKeys = true }
    private val queueFile by lazy { File(filesDir, "queue.json") }

    // One at a time, so a slow save can never overwrite a later delete.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val queueWrites = Dispatchers.IO.limitedParallelism(1)

    private var playingId: String? = null
    private var listenedMs = 0L
    private var startedAt = 0L
    private var segments: List<SkipSegment> = emptyList()
    private var segmentJob: Job? = null
    private var radioJob: Job? = null
    private var retries = 0
    private var consecutiveErrors = 0
    private var normalizeGain = 1f
    private var searchResults: List<Track> = emptyList()
    private var onlineShelves: List<Shelf> = emptyList()
    private var shelvesAt = 0L
    /** Online lists already opened in the car, so a tap can queue the whole list. */
    private val opened = java.util.concurrent.ConcurrentHashMap<String, List<Track>>()
    private val space = SpaceProcessor()
    private var reverb: PresetReverb? = null
    private var tail: ExoPlayer? = null
    private var tailFor: String? = null
    private var fading = false
    private var carLayout: List<Any>? = null

    override fun onCreate() {
        super.onCreate()
        graph = applicationContext.graph
        val s = graph.settings.value
        space.update(s)
        player = ExoPlayer.Builder(this, renderers())
            .setMediaSourceFactory(DefaultMediaSourceFactory(songDataSourceFactory(graph)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                s.audioFocus,
            )
            .setHandleAudioBecomingNoisy(s.pauseOnUnplug)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_stat) },
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra("openPlayer", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, player, Callback()).setSessionActivity(open).build()
        player.addListener(listener)
        fx.attach(player.audioSessionId, s)

        scope.launch {
            graph.settings.flow.collectLatest {
                player.skipSilenceEnabled = it.skipSilence
                player.playbackParameters = PlaybackParameters(it.speed, it.pitch)
                player.setHandleAudioBecomingNoisy(it.pauseOnUnplug)
                fx.apply(it)
                space.update(it)
                applyReverb(it)
                applyOffload(it)
                graph.streams.codec = when (it.codec) {
                    Codec.BEST -> ""
                    Codec.OPUS -> "opus"
                    Codec.AAC -> "mp4a"
                }
                updateButtons()
                updateGain()
                val layout = listOf<Any>(it.autoTabs, it.autoGridSongs, it.autoGridFolders, it.autoShuffleRow, it.autoHomeCount, it.autoOnlineShelves)
                if (carLayout != null && carLayout != layout) {
                    listOf(ROOT, HOME, LIBRARY, PLAYLISTS, DISCOVER).forEach { id -> session.notifyChildrenChanged(id, Int.MAX_VALUE, null) }
                }
                carLayout = layout
            }
        }
        scope.launch {
            graph.library.likedIds.collectLatest {
                updateButtons()
                updateWidget()
            }
        }
        scope.launch { ticker() }
        restoreQueue()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveQueue()
        if (graph.settings.value.stopOnSwipeAway || !player.playWhenReady || player.mediaItemCount == 0) {
            player.pause()
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveQueue()
        flushPlay()
        fx.release()
        session.release()
        tail?.release()
        reverb?.release()
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    /** Swiping the mini player away: stop, forget the queue and take the notification with it. */
    private fun closePlayback() {
        endFade()
        SleepTimer.cancel()
        player.pause()
        player.stop()
        player.clearMediaItems()
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(android.app.NotificationManager::class.java)
            .cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
        updateWidget()
        stopSelf()
    }

    // ---- Player events ----

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushPlay()
            retries = 0
            stallKicks = 0
            stalledSince = 0L
            if (mediaItem == null) endFade()
            val track = mediaItem?.toTrack()
            playingId = track?.id
            if (track != null) {
                DebugLog.debug("Playing ${track.title} [${track.id}]")
                com.cadentelite.cadence.data.DiscordShare.nowPlaying(graph, track)
            }
            startedAt = System.currentTimeMillis()
            segments = emptyList()
            segmentJob?.cancel()
            updateGain()
            if (track != null) {
                loadSegments(track)
                extendRadio()
            }
            val sleep = SleepTimer.state.value
            if (sleep.endOfSong &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                player.pause()
                SleepTimer.cancel()
            }
            saveQueue()
            updateButtons()
            updateWidget()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                consecutiveErrors = 0
                retries = 0
            } else {
                saveQueue()
            }
            updateWidget()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) updateGain()
            if (playbackState == Player.STATE_ENDED && SleepTimer.state.value.endOfSong) SleepTimer.cancel()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) = fx.attach(audioSessionId, graph.settings.value)
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = updateButtons()
        override fun onRepeatModeChanged(repeatMode: Int) = updateButtons()

        override fun onPlayerError(error: PlaybackException) {
            val item = player.currentMediaItem ?: return
            val track = item.toTrack() ?: return
            val rules = graph.settings.value.plus
            val code = Errors.fromPlayer(error.errorCode)
            val why = generateSequence<Throwable>(error) { it.cause }.last().message ?: error.errorCodeName
            DebugLog.error(code, "${track.title} [${track.id}] attempt ${retries + 1}: $why")
            when (val step = Errors.decide(code, retries, consecutiveErrors, player.hasNextMediaItem(), track.isLocal, rules)) {
                is Errors.Step.Retry -> {
                    retries++
                    forget(track.id)
                    val failed = item.mediaId
                    scope.launch {
                        delay(step.delayMs.toLong())
                        if (player.currentMediaItem?.mediaId == failed) player.prepare()
                    }
                }
                Errors.Step.Skip -> {
                    consecutiveErrors++
                    notifyError(code, "Skipping ${track.title}")
                    player.seekToNextMediaItem()
                    player.prepare()
                }
                Errors.Step.Stop -> {
                    player.pause()
                    notifyError(code, "Stopped on ${track.title}")
                }
                Errors.Step.Stay -> notifyError(code, "Could not play ${track.title}")
            }
        }
    }

    /** Drops the saved link and cached bytes so the next attempt starts clean. */
    private fun forget(id: String) {
        graph.streams.invalidate(id)
        runCatching {
            graph.mediaCache.removeResource("$id|high")
            graph.mediaCache.removeResource("$id|low")
        }
    }

    private fun notifyError(code: String, message: String) {
        if (graph.settings.value.plus.errorToast) Toast.makeText(this, "$message ($code)", Toast.LENGTH_SHORT).show()
    }

    private suspend fun ticker() {
        var sinceSave = 0
        while (scope.isActive) {
            delay(if (fading) 50L else 250L)
            val settings = graph.settings.value
            val sleep = SleepTimer.state.value
            var sleepGain = 1f
            if (sleep.endsAt > 0) {
                val left = sleep.remainingMs
                if (left <= 0) {
                    player.pause()
                    SleepTimer.cancel()
                } else if (left < 10_000) {
                    sleepGain = left / 10_000f
                }
            }
            if (settings.nerdStats) publishStats()
            watchdog(settings)
            var fadeGain = 1f
            if (player.isPlaying) {
                listenedMs += if (fading) 50 else 250
                val position = player.currentPosition
                segments.firstOrNull { position >= it.startMs && position < it.endMs - 800 }?.let { player.seekTo(it.endMs) }
                val duration = player.duration
                val fade = settings.fadeSeconds * 1000f
                if (fade > 0 && duration != C.TIME_UNSET && duration > fade * 3) {
                    fadeGain = minOf(1f, (position + 200) / fade, (duration - position) / fade).coerceIn(0f, 1f)
                }
                crossfade(settings, position, duration)
                if (sinceSave % 40 == 0) Widgets.tick(this, position, duration.coerceAtLeast(0))
                if (++sinceSave >= 40) {
                    sinceSave = 0
                    saveQueue()
                }
            }
            val out = tail
            if (fading && out != null) {
                val length = settings.crossfadeSeconds.coerceAtLeast(1) * 1000f
                val mix = ((SystemClock.elapsedRealtime() - fadeStart) / length).coerceIn(0f, 1f)
                fadeGain *= sin(mix * PI.toFloat() / 2)
                out.volume = (normalizeGain * cos(mix * PI.toFloat() / 2) * sleepGain).coerceIn(0f, 1f)
                if (!player.playWhenReady) out.pause()
                if (mix >= 1f || !player.playWhenReady) endFade()
            }
            player.volume = (normalizeGain * fadeGain * sleepGain * com.cadentelite.cadence.resonance.VoiceDuck.gain).coerceIn(0f, 1f)
        }
    }

    private var stalledSince = 0L
    private var stalledAt = -1L
    private var stalledBuffer = 0L
    private var stallKicks = 0

    /**
     * Rescues a song that sits loading (or claims to play while the position never moves).
     * First it flushes the audio path, then resolves a fresh link by another route, then moves on.
     */
    private fun watchdog(settings: com.cadentelite.cadence.settings.Settings) {
        val state = player.playbackState
        val wants = player.playWhenReady && player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        val position = player.currentPosition
        val waiting = wants && (state == Player.STATE_BUFFERING || (state == Player.STATE_READY && position == stalledAt))
        stalledAt = position
        // Data still arriving means a slow network, not a stuck song.
        val buffered = player.bufferedPosition
        val arriving = state == Player.STATE_BUFFERING && buffered > stalledBuffer
        stalledBuffer = buffered
        if (arriving) stalledSince = 0L
        if (!waiting || !settings.stallGuard) {
            stalledSince = 0L
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (stalledSince == 0L) stalledSince = now
        val limit = if (state == Player.STATE_READY) 4_000L else settings.stallSeconds.coerceIn(6, 40) * 1000L
        if (now - stalledSince < limit) return
        stalledSince = 0L
        val track = player.currentMediaItem?.toTrack() ?: return
        stallKicks++
        when {
            state == Player.STATE_READY && stallKicks == 1 -> player.seekTo(position)
            stallKicks <= 3 -> {
                if (!track.isLocal) {
                    graph.streams.invalidate(track.id)
                    runCatching {
                        graph.mediaCache.removeResource("${track.id}|high")
                        graph.mediaCache.removeResource("${track.id}|low")
                    }
                }
                player.stop()
                player.prepare()
                player.seekTo(position)
                player.play()
            }
            player.hasNextMediaItem() -> {
                stallKicks = 0
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    private fun publishStats() {
        val format = player.audioFormat
        val track = player.currentMediaItem?.toTrack()
        NerdStats.state.value = NerdInfo(
            codec = format?.sampleMimeType?.substringAfter('/')?.replace("mp4a-latm", "AAC")?.uppercase() ?: "—",
            bitrate = format?.let { maxOf(it.averageBitrate, it.peakBitrate, 0) } ?: 0,
            sampleRate = format?.sampleRate?.coerceAtLeast(0) ?: 0,
            channels = format?.channelCount?.coerceAtLeast(0) ?: 0,
            bufferedMs = player.totalBufferedDuration,
            source = when {
                track == null -> "—"
                track.isLocal -> "Phone"
                ':' in track.id -> track.id.substringBefore(':')
                else -> "youtube"
            },
            gainDb = 20f * kotlin.math.log10(normalizeGain.coerceAtLeast(0.001f)),
            session = player.audioSessionId,
        )
    }

    private fun updateGain() {
        val id = player.currentMediaItem?.mediaId
        val db = id?.let { graph.streams.loudness(it) }
        normalizeGain = if (graph.settings.value.normalize && db != null && db > 0) 10f.pow(-db / 20f) else 1f
    }

    private fun loadSegments(track: Track) {
        val s = graph.settings.value
        if (!s.sponsorBlock || track.isLocal || ':' in track.id) return
        segmentJob = scope.launch {
            val result = runCatching { graph.sponsorBlock.segments(track.id, s.sponsorCategories) }.getOrDefault(emptyList())
            if (playingId == track.id) segments = result
        }
    }

    /** Records a listen once enough of a song has actually been heard. */
    private fun flushPlay() {
        val id = playingId ?: return
        val ms = listenedMs
        listenedMs = 0
        if (ms < 5_000 || graph.settings.value.pauseHistory) return
        val at = startedAt
        val item = (0 until player.mediaItemCount).asSequence()
            .map { player.getMediaItemAt(it) }.firstOrNull { it.toTrack()?.id == id }?.toTrack()
        val threshold = graph.settings.value.historyThreshold * 1000L
        val counted = ms >= threshold || (item != null && item.durationSec > 0 && ms >= item.durationSec * 500L)
        graph.scope.launch {
            item?.let { graph.library.remember(it) }
            graph.library.dao.addPlay(id, if (counted) 1 else 0, ms, at)
            if (counted) graph.library.dao.addEvent(PlayEvent(songId = id, at = at, ms = ms))
            if (counted && item != null) graph.scrobbler.submit(item, at, graph.settings.value)
        }
    }

    /** Keeps music going by appending similar songs as the queue runs out. */
    private fun extendRadio() {
        if (graph.rooms.active) return
        if (player.currentMediaItem?.mediaId?.contains(':') == true) return
        if (!graph.settings.value.endlessRadio || radioJob?.isActive == true) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF) return
        if (player.currentMediaItemIndex < player.mediaItemCount - 2) return
        val seed = player.currentMediaItem?.toTrack() ?: return
        if (seed.isLocal) return
        radioJob = scope.launch {
            val queued = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            val more = runCatching { Mixer.queueFor(graph, seed, exclude = queued) }.getOrDefault(emptyList())
            val existing = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            val hide = graph.settings.value.hideExplicit
            val blocked = graph.settings.value.blockedArtists
            val fresh = more.filter { it.id !in existing && !(hide && it.explicit) && it.artist !in blocked }.take(20)
            if (fresh.isNotEmpty()) player.addMediaItems(fresh.map { it.toMediaItem() })
        }
    }

    // ---- Sound processing and crossfade ----

    private fun renderers() = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(space)).build()
    }

    private fun applyReverb(s: Settings) {
        runCatching {
            if (s.reverb == Reverb.OFF) {
                if (reverb != null) player.clearAuxEffectInfo()
                reverb?.release()
                reverb = null
                return
            }
            // Reverb is a send effect: it lives on the output mix and the player feeds it.
            val effect = reverb ?: PresetReverb(1, 0).also { reverb = it }
            effect.preset = s.reverb.ordinal.toShort()
            effect.enabled = true
            player.setAuxEffectInfo(AuxEffectInfo(effect.id, 1f))
        }
    }

    private fun applyOffload(s: Settings) {
        val mode = if (s.offload) TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        else TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(TrackSelectionParameters.AudioOffloadPreferences.Builder().setAudioOffloadMode(mode).build())
            .build()
    }

    private var fadeStart = 0L

    /**
     * The outgoing song continues on a second, quieter player while the main player moves on.
     * The second player is prepared a few seconds early so the hand over has no gap.
     */
    private fun crossfade(s: Settings, position: Long, duration: Long) {
        val length = s.crossfadeSeconds * 1000L
        if (fading || length <= 0 || duration == C.TIME_UNSET || duration < length * 3) return
        if (!player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ONE || SleepTimer.state.value.endOfSong) return
        val item = player.currentMediaItem ?: return
        val left = duration - position
        if (left > length + 8_000) return
        if (tailFor != item.mediaId) {
            val second = tail ?: ExoPlayer.Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(songDataSourceFactory(graph))).build().also { tail = it }
            second.setMediaItem(item, duration - length)
            second.playWhenReady = false
            second.prepare()
            tailFor = item.mediaId
        }
        val second = tail ?: return
        if (left <= length && second.playbackState == Player.STATE_READY) {
            second.seekTo(position)
            second.playbackParameters = player.playbackParameters
            second.volume = normalizeGain
            second.play()
            fading = true
            fadeStart = SystemClock.elapsedRealtime()
            player.volume = 0f
            player.seekToNextMediaItem()
        }
    }

    private fun endFade() {
        fading = false
        tailFor = null
        tail?.stop()
        tail?.clearMediaItems()
    }

    // ---- Queue persistence ----

    private fun saveQueue() {
        if (player.mediaItemCount == 0) {
            graph.scope.launch(queueWrites) { queueFile.delete() }
            return
        }
        val tracks = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack() }
        val saved = SavedQueue(tracks, player.currentMediaItemIndex, player.currentPosition, player.shuffleModeEnabled, player.repeatMode)
        graph.scope.launch(queueWrites) {
            runCatching {
                val temp = File(queueFile.path + ".tmp")
                temp.writeText(json.encodeToString(SavedQueue.serializer(), saved))
                temp.renameTo(queueFile)
            }
        }
    }

    private fun readQueue(): SavedQueue? =
        runCatching { json.decodeFromString(SavedQueue.serializer(), queueFile.readText()) }.getOrNull()

    private fun restoreQueue() {
        if (!graph.settings.value.resumeOnStart) return
        val saved = readQueue() ?: return
        if (player.mediaItemCount > 0 || saved.tracks.isEmpty()) return
        player.setMediaItems(saved.tracks.map { it.toMediaItem() }, saved.index.coerceIn(saved.tracks.indices), saved.position)
        player.shuffleModeEnabled = saved.shuffle
        player.repeatMode = saved.repeat
    }

    // ---- Notification and car buttons ----

    private fun buttons(): ImmutableList<CommandButton> {
        val liked = player.currentMediaItem?.mediaId in graph.library.likedIds.value
        fun button(name: String, icon: Int, command: String) = CommandButton.Builder()
            .setDisplayName(name).setIconResId(icon).setSessionCommand(SessionCommand(command, Bundle.EMPTY)).build()
        val s = graph.settings.value
        // The first two sit in the notification's extra slots, so the user's choices lead.
        val order = (listOf(s.notificationFirst, s.notificationSecond) + NotificationButton.entries).distinct()
        val radio = button("Start radio", R.drawable.ic_radio, CMD_RADIO)
        val seek = if (!s.autoSeekButtons) emptyList() else listOf(
            button("Back 10 seconds", R.drawable.ic_previous, CMD_BACK),
            button("Forward 10 seconds", R.drawable.ic_next, CMD_FORWARD),
        )
        return ImmutableList.copyOf(
            order.map {
                when (it) {
                    NotificationButton.LIKE ->
                        button(if (liked) "Unlike" else "Like", if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, CMD_LIKE)
                    NotificationButton.SHUFFLE ->
                        button("Shuffle", if (player.shuffleModeEnabled) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle, CMD_SHUFFLE)
                    NotificationButton.REPEAT -> button(
                        "Repeat",
                        when (player.repeatMode) {
                            Player.REPEAT_MODE_ONE -> R.drawable.ic_repeat_one
                            Player.REPEAT_MODE_ALL -> R.drawable.ic_repeat_on
                            else -> R.drawable.ic_repeat
                        },
                        CMD_REPEAT,
                    )
                }
            } + (if (s.autoRadioButton) listOf(radio) else emptyList()) + seek +
                (if (s.autoSpeedButton) listOf(button("Speed ${s.speed}×", R.drawable.ic_next, CMD_SPEED)) else emptyList()) +
                (if (s.autoSleepButton) listOf(button("Sleep timer", R.drawable.ic_stat, CMD_SLEEP)) else emptyList()),
        )
    }

    private var sleepStep = 15

    private fun updateButtons() {
        session.setCustomLayout(buttons())
    }

    private fun updateWidget() {
        val track = player.currentMediaItem?.toTrack()
        val next = if (player.hasNextMediaItem()) player.getMediaItemAt(player.nextMediaItemIndex).toTrack() else null
        Widgets.publish(
            this,
            WidgetState(
                track, player.isPlaying, player.currentPosition.coerceAtLeast(0),
                player.duration.coerceAtLeast(0), next, track?.id in graph.library.likedIds.value,
            ),
        )
    }

    // ---- Android Auto browse tree ----

    private fun folder(id: String, title: String, subtitle: String? = null, art: Uri? = null, group: String? = null, grid: Boolean = false) =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtworkUri(art).setIsBrowsable(true).setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(
                        Bundle().apply {
                            group?.let { putString(STYLE_GROUP, it) }
                            putInt(STYLE_BROWSABLE, if (grid) STYLE_GRID else STYLE_LIST)
                            putInt(STYLE_PLAYABLE, if (graph.settings.value.autoGridSongs) STYLE_GRID else STYLE_LIST)
                        },
                    )
                    .build(),
            )
            .build()

    private fun icon(id: Int): Uri = Uri.parse("android.resource://$packageName/$id")

    private suspend fun shelves(): List<Shelf> {
        if (!graph.settings.value.autoOnlineShelves) return emptyList()
        if (onlineShelves.isEmpty() || System.currentTimeMillis() - shelvesAt > 30 * 60_000) {
            runCatching { graph.music.home().shelves.filter { it.items.isNotEmpty() }.take(8) }.onSuccess {
                onlineShelves = it
                shelvesAt = System.currentTimeMillis()
            }
        }
        return onlineShelves
    }

    private fun card(item: Item, parent: String, group: String? = null): MediaItem? = when (item) {
        is SongItem -> item.track.toMediaItem("$parent|${item.track.id}").let { media ->
            if (group == null) media else media.buildUpon().setMediaMetadata(
                media.mediaMetadata.buildUpon().setExtras(Bundle(media.mediaMetadata.extras ?: Bundle.EMPTY).apply { putString(STYLE_GROUP, group) }).build(),
            ).build()
        }
        is PlaylistItem -> folder("yt:${item.id}", item.title, item.subtitle, item.art?.let(Uri::parse), group)
        is AlbumItem -> folder("al:${item.id}", item.title, item.subtitle, item.art?.let(Uri::parse), group)
        is ArtistItem -> null
    }

    private suspend fun children(parentId: String): List<MediaItem> {
        val dao = graph.library.dao
        return when {
            parentId == ROOT -> graph.settings.value.let { st ->
                st.autoTabs.ifEmpty { listOf(AutoTab.HOME) }.map {
                    when (it) {
                        AutoTab.FOR_YOU -> folder(FOR_YOU, "For you", art = icon(R.drawable.ic_radio), grid = true)
                        AutoTab.HOME -> folder(HOME, "Home", art = icon(R.drawable.ic_play))
                        AutoTab.LIKED -> folder(LIKED, "Liked", art = icon(R.drawable.ic_heart_filled))
                        AutoTab.LIBRARY -> folder(LIBRARY, "Library", art = icon(R.drawable.ic_repeat))
                        AutoTab.DISCOVER -> folder(DISCOVER, "Discover", art = icon(R.drawable.ic_shuffle), grid = st.autoGridFolders)
                    }
                }
            }
            parentId == HOME -> {
                val count = graph.settings.value.autoHomeCount
                val recent = tracksFor(RECENT).take(count).map { card(SongItem(it), RECENT, "Jump back in")!! }
                val top = tracksFor(MOST).take(count).map { card(SongItem(it), MOST, "Your heavy rotation")!! }
                (recent + top).ifEmpty { shelves().firstOrNull()?.items?.mapNotNull { card(it, "shelf:0") }.orEmpty() }
            }
            parentId == FOR_YOU -> {
                val since = System.currentTimeMillis() - 60L * 86_400_000
                val mixes = dao.topArtists(since).first().take(6).map {
                    folder("mix:${it.artist}", "${it.artist} mix", "Made for you", it.art?.let(Uri::parse), "Your mixes")
                }
                val picks = tracksFor(FOR_YOU).take(12).map { card(SongItem(it), FOR_YOU, "Quick picks")!! }
                mixes + picks + folder(CHART, "Trending now", "Charts", icon(R.drawable.ic_play), "Discover") +
                    folder("forgotten", "Forgotten favourites", "Songs you haven't played lately", icon(R.drawable.ic_heart), "Discover")
            }
            parentId == LIBRARY -> listOf(
                folder(PLAYLISTS, "Playlists"), folder(RECENT, "Recently played"), folder(MOST, "Most played"),
                folder(DOWNLOADS, "Offline"), folder(PHONE, "On phone"),
            )
            parentId == PLAYLISTS -> dao.playlists().first().map { folder("pl:${it.id}", it.name, grid = graph.settings.value.autoGridFolders) }
            parentId == DISCOVER -> shelves().mapIndexed { i, shelf ->
                folder("shelf:$i", shelf.title, art = shelf.items.firstOrNull()?.art?.let(Uri::parse), grid = true)
            }
            parentId.startsWith("shelf:") ->
                shelves().getOrNull(parentId.removePrefix("shelf:").toIntOrNull() ?: -1)?.items?.mapNotNull { card(it, parentId) }.orEmpty()
            else -> {
                val songs = tracksFor(parentId).take(graph.settings.value.autoListLimit).map { it.toMediaItem("$parentId|${it.id}") }
                if (songs.size > 1 && graph.settings.value.autoShuffleRow) listOf(shuffleRow(parentId)) + songs else songs
            }
        }
    }

    private fun shuffleRow(parent: String) = MediaItem.Builder()
        .setMediaId("shuffle|$parent")
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle("Shuffle all").setIsBrowsable(false).setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build(),
        )
        .build()

    private suspend fun tracksFor(parent: String): List<Track> {
        val dao = graph.library.dao
        return when {
            parent == RECENT -> dao.recent(50).first().map { it.toTrack() }
            parent == LIKED -> graph.library.likedTracks()
            parent == FOR_YOU -> opened[parent] ?: run {
                val seed = dao.recent(20).first().map { it.toTrack() }.firstOrNull { !it.isLocal && ':' !in it.id }
                val related = seed?.let { runCatching { graph.music.radio(it.id) }.getOrNull() }.orEmpty()
                related.ifEmpty { runCatching { graph.catalog.charts(graph.settings.value.chartSource, 30) }.getOrDefault(emptyList()) }
                    .also { if (it.isNotEmpty()) opened[parent] = it }
            }
            parent == CHART -> opened[parent] ?: runCatching { graph.catalog.charts(graph.settings.value.chartSource, 50) }
                .getOrDefault(emptyList()).also { if (it.isNotEmpty()) opened[parent] = it }
            parent == "forgotten" -> {
                val cutoff = System.currentTimeMillis() - 14L * 86_400_000
                dao.liked().first().filter { it.lastPlayed < cutoff }.map { it.toTrack() }
            }
            parent.startsWith("mix:") -> opened[parent] ?: searchSongs(parent.removePrefix("mix:"))
                .also { if (it.isNotEmpty()) opened[parent] = it }
            parent == DOWNLOADS -> dao.downloads().first().map { it.toTrack() }
            parent == PHONE -> {
                if (graph.library.local.value.isEmpty()) graph.library.scanLocal()
                graph.library.local.value
            }
            parent.startsWith("pl:") -> dao.playlistSongs(parent.removePrefix("pl:").toLong()).first().map { it.toTrack() }
            parent == "search" -> searchResults
            parent == MOST -> graph.library.dao.mostPlayed(50).first().map { it.toTrack() }
            parent.startsWith("shelf:") ->
                shelves().getOrNull(parent.removePrefix("shelf:").toIntOrNull() ?: -1)?.items?.filterIsInstance<SongItem>()?.map { it.track }.orEmpty()
            parent.startsWith("yt:") -> opened[parent] ?: runCatching { graph.music.playlist(parent.removePrefix("yt:"), 200).tracks }
                .getOrDefault(emptyList()).also { if (it.isNotEmpty()) opened[parent] = it }
            parent.startsWith("al:") -> opened[parent] ?: runCatching { graph.music.album(parent.removePrefix("al:")).tracks }
                .getOrDefault(emptyList()).also { if (it.isNotEmpty()) opened[parent] = it }
            else -> emptyList()
        }
    }

    private suspend fun searchSongs(query: String): List<Track> {
        val spoken = query.lowercase()
        // Common things people say in the car.
        if (listOf("my likes", "liked songs", "my favourites", "my favorites").any { it in spoken }) return graph.library.likedTracks().shuffled()
        if ("my music" in spoken || "something i like" in spoken) return tracksFor(MOST)
        if ("trending" in spoken || "charts" in spoken) return tracksFor(CHART)
        val online = if (!graph.settings.value.autoSearchOnline) emptyList() else runCatching {
            graph.music.search(query, SearchFilter.SONGS).shelves.flatMap { it.items }
                .filterIsInstance<SongItem>().map { it.track }
        }.getOrDefault(emptyList())
        if (online.isNotEmpty()) return online
        return tracksFor(PHONE).filter { it.title.contains(query, true) || it.artist.contains(query, true) }
    }

    private inner class Callback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val pkg = controller.packageName
            if (com.cadentelite.cadence.security.Integrity.problem(this@PlaybackService) != null) return MediaSession.ConnectionResult.reject()
            val allowed = pkg == packageName || pkg in trustedControllers || controller.isTrusted
            if (!allowed) return MediaSession.ConnectionResult.reject()
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_LIKE, Bundle.EMPTY))
                .add(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(CMD_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(CMD_RADIO, Bundle.EMPTY))
                .add(SessionCommand(CMD_DISMISS, Bundle.EMPTY))
                .add(SessionCommand(CMD_BACK, Bundle.EMPTY))
                .add(SessionCommand(CMD_SPEED, Bundle.EMPTY))
                .add(SessionCommand(CMD_SLEEP, Bundle.EMPTY))
                .add(SessionCommand(CMD_FORWARD, Bundle.EMPTY))
                .build()
            if (pkg in carPackages && graph.settings.value.autoPlayOnConnect && player.mediaItemCount > 0 && !player.isPlaying) {
                scope.launch {
                    player.prepare()
                    player.play()
                }
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(buttons())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> = scope.future {
            when (customCommand.customAction) {
                CMD_SPEED -> graph.settings.update {
                    it.copy(speed = when { it.speed < 1.2f -> 1.25f; it.speed < 1.4f -> 1.5f; else -> 1f })
                }
                CMD_SLEEP -> {
                    val minutes = sleepStep
                    sleepStep = when (sleepStep) { 15 -> 30; 30 -> 60; 60 -> 0; else -> 15 }
                    if (minutes == 0) SleepTimer.cancel() else SleepTimer.minutes(minutes)
                }
                CMD_LIKE -> player.currentMediaItem?.toTrack()?.let { graph.library.toggleLike(it) }
                CMD_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_REPEAT -> player.repeatMode = (player.repeatMode + 2) % 3
                CMD_BACK -> player.seekBack()
                CMD_FORWARD -> player.seekForward()
                CMD_DISMISS -> if (controller.packageName == packageName) closePlayback()
                CMD_RADIO -> player.currentMediaItem?.toTrack()?.let { seed ->
                    val more = runCatching { graph.music.radio(seed.id) }.getOrDefault(emptyList()).filter { it.id != seed.id }.take(30)
                    if (more.isNotEmpty()) {
                        val next = player.currentMediaItemIndex + 1
                        if (player.mediaItemCount > next) player.removeMediaItems(next, player.mediaItemCount)
                        player.addMediaItems(more.map { it.toMediaItem() })
                    }
                }
            }
            SessionResult(SessionResult.RESULT_SUCCESS)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            mediaItems.mapNotNull { rebuild(it) }.toMutableList()
        }

        private suspend fun rebuild(item: MediaItem): MediaItem? {
            item.toTrack()?.let { return it.toMediaItem() }
            val id = item.mediaId.substringAfter('|')
            return graph.library.dao.song(id)?.toTrack()?.toMediaItem()
                ?: searchResults.firstOrNull { it.id == id }?.toMediaItem()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val single = mediaItems.singleOrNull()
            val query = single?.requestMetadata?.searchQuery
            if (single != null && single.mediaId.startsWith("shuffle|")) {
                val list = tracksFor(single.mediaId.substringAfter('|')).shuffled()
                if (list.isNotEmpty()) return@future MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, 0, 0)
            }
            // A tap in the car arrives as one item: expand it to the whole list it belongs to.
            if (single != null && '|' in single.mediaId) {
                val parent = single.mediaId.substringBefore('|')
                val id = single.mediaId.substringAfter('|')
                val list = tracksFor(parent)
                val index = list.indexOfFirst { it.id == id }
                if (index >= 0) {
                    return@future MediaSession.MediaItemsWithStartPosition(list.map { it.toMediaItem() }, index, startPositionMs)
                }
            }
            if (query != null) {
                val found = if (query.isBlank()) tracksFor(RECENT) else searchSongs(query)
                return@future MediaSession.MediaItemsWithStartPosition(found.map { it.toMediaItem() }, 0, 0)
            }
            MediaSession.MediaItemsWithStartPosition(mediaItems.mapNotNull { rebuild(it) }, startIndex, startPositionMs)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val saved = withContext(Dispatchers.IO) { readQueue() } ?: error("Nothing to resume")
            MediaSession.MediaItemsWithStartPosition(saved.tracks.map { it.toMediaItem() }, saved.index, saved.position)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val style = Bundle().apply {
                putBoolean(STYLE_SUPPORTED, true)
                putInt(STYLE_BROWSABLE, STYLE_LIST)
                putInt(STYLE_PLAYABLE, if (graph.settings.value.autoGridSongs) STYLE_GRID else STYLE_LIST)
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
            }
            LibraryResult.ofItem(folder(ROOT, "Cadence"), LibraryParams.Builder().setExtras(style).build())
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items = children(parentId)
            val from = (page.toLong() * pageSize).coerceAtMost(items.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceAtMost(items.size.toLong()).toInt()
            LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from, to)), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val track = graph.library.dao.song(mediaId.substringAfter('|'))?.toTrack()
            if (track != null) LibraryResult.ofItem(track.toMediaItem(mediaId), null)
            else LibraryResult.ofError(SessionResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            searchResults = searchSongs(query)
            session.notifySearchResultChanged(browser, query, searchResults.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items = searchResults.map { it.toMediaItem("search|${it.id}") }
            LibraryResult.ofItemList(ImmutableList.copyOf(items.drop(page * pageSize).take(pageSize)), params)
        }
    }
}
