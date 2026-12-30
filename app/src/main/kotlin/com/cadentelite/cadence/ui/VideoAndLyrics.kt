package com.cadentelite.cadence.ui

import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.cadentelite.cadence.R
import com.cadentelite.cadence.data.LyricsEntity
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.FullLyricsBackdrop
import com.cadentelite.cadence.yt.Matcher
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lyrics filling the whole screen: back button, the Cadence mark and, if wanted, small controls. */
@Composable
fun FullScreenLyrics(track: Track, entity: LyricsEntity, onBack: () -> Unit) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val state by app.graph.player.state.collectAsState()
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(settings.fullLyricsKeepAwake) {
            view.keepScreenOn = settings.fullLyricsKeepAwake
            onDispose { view.keepScreenOn = false }
        }
        val colors = MaterialTheme.colorScheme
        val black = settings.fullLyricsBackdrop == FullLyricsBackdrop.BLACK
        Box(Modifier.fillMaxSize().background(if (black) Color.Black else colors.background)) {
            when (settings.fullLyricsBackdrop) {
                FullLyricsBackdrop.ART -> {
                    Artwork(track.art, Modifier.fillMaxSize().blur(60.dp), androidx.compose.ui.graphics.RectangleShape)
                    Box(Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.72f)))
                }
                FullLyricsBackdrop.GRADIENT -> Box(
                    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.background, colors.tertiaryContainer))),
                )
                FullLyricsBackdrop.BLACK -> Unit
            }
            CompositionLocalProvider(LocalContentColor provides if (black) Color.White else colors.onBackground) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        if (settings.fullLyricsLogo) {
                            Image(painterResource(R.drawable.ic_launcher_monochrome), "Cadence", Modifier.size(64.dp), colorFilter = ColorFilter.tint(colors.primary))
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (entity.synced != null) SyncedLyrics(entity)
                        else androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                            item { Text(entity.plain.orEmpty(), style = MaterialTheme.typography.headlineSmall) }
                        }
                    }
                    if (settings.fullLyricsControls) {
                        var progress by remember { mutableFloatStateOf(0f) }
                        LaunchedEffect(track.id) {
                            while (true) {
                                val length = app.graph.player.duration
                                progress = if (length > 0) (app.graph.player.position.toFloat() / length).coerceIn(0f, 1f) else 0f
                                delay(400)
                            }
                        }
                        LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().padding(horizontal = 32.dp))
                        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { app.player.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(32.dp)) }
                            FilledIconButton(onClick = { app.player.toggle() }, Modifier.padding(horizontal = 24.dp).size(58.dp)) {
                                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(32.dp))
                            }
                            IconButton(onClick = { app.player.next() }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(32.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/** Remembers which audio-only song a video version replaced, so "Song" can bring it back. */
private val originals = HashMap<String, Track>()

fun canHaveVideo(track: Track) = !track.isLocal && (':' !in track.id || Matcher.handles(track.id))

/** The Song / Video switch shown on the artwork. */
@Composable
fun VideoSwitch(track: Track, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    var busy by remember { mutableStateOf(false) }
    fun choose(video: Boolean) {
        if (video == settings.videoMode && (!video || track.isVideo)) return
        app.graph.settings.update { it.copy(extra = it.extra.copy(videoMode = video)) }
        if (!video) {
            originals.remove(track.id)?.let { app.player.swapCurrent(it) }
            return
        }
        if (track.isVideo) return
        busy = true
        app.graph.scope.launch {
            val found = runCatching {
                app.graph.music.search("${track.title} ${track.artist}", SearchFilter.VIDEOS).shelves
                    .flatMap { it.items }.filterIsInstance<SongItem>().map { it.track }.take(8)
                    .map { it to Matcher.score(track.copy(durationSec = 0), it.copy(durationSec = 0)) }
                    .maxByOrNull { it.second }?.takeIf { it.second > 0.25f }?.first
            }.getOrNull()
            if (found != null) {
                val videoTrack = found.copy(title = track.title, artist = track.artist, isVideo = true)
                originals[videoTrack.id] = track
                app.player.swapCurrent(videoTrack)
            } else app.toast("No music video found for this song")
            busy = false
        }
    }
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(false to Icons.Rounded.MusicNote, true to Icons.Rounded.Videocam).forEach { (video, icon) ->
                val selected = video == (settings.videoMode && track.isVideo)
                Box(
                    Modifier.clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable(enabled = !busy) { choose(video) }.padding(horizontal = 18.dp, vertical = 7.dp),
                ) {
                    if (video && busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(icon, if (video) "Video" else "Song", Modifier.size(20.dp), tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** The picture of the song being played, muted and locked to the audio clock. */
@Composable
fun MusicVideo(track: Track, playing: Boolean, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val context = LocalContext.current
    var url by remember(track.id, settings.videoQuality) { mutableStateOf<String?>(null) }
    var failed by remember(track.id, settings.videoQuality) { mutableStateOf(false) }
    LaunchedEffect(track.id, settings.videoQuality) {
        val id = app.graph.streams.matchedId(track.id) ?: track.id
        url = runCatching { app.graph.streams.videoUrl(id, settings.videoQuality) }.getOrNull()
        failed = url == null
    }
    var ratio by remember(track.id) { mutableFloatStateOf(16f / 9f) }
    var ready by remember(url) { mutableStateOf(false) }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val source = url
        if (source != null) {
            val video = remember(source) {
                ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
                    setMediaItem(MediaItem.fromUri(source))
                    prepare()
                }
            }
            DisposableEffect(video) {
                video.addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.height > 0) ratio = videoSize.width.toFloat() / videoSize.height
                    }
                    override fun onRenderedFirstFrame() {
                        ready = true
                    }
                })
                onDispose { video.release() }
            }
            LaunchedEffect(video, playing) {
                video.playWhenReady = playing
                while (true) {
                    val drift = app.graph.player.position - video.currentPosition
                    // Small drift is absorbed by speeding up or slowing down; large drift seeks.
                    if (kotlin.math.abs(drift) > 1200) video.seekTo(app.graph.player.position + 150)
                    else video.playbackParameters = PlaybackParameters(settings.speed * if (drift > 120) 1.05f else if (drift < -120) 0.95f else 1f)
                    delay(700)
                }
            }
            AndroidView(
                factory = { TextureView(it) },
                modifier = if (settings.videoFill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(ratio),
                update = { video.setVideoTextureView(it) },
            )
        }
        if (!ready) {
            Artwork(track.art, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
            if (!failed) CircularProgressIndicator(color = Color.White)
        }
    }
}
