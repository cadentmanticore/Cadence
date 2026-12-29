package com.cadentelite.cadence.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.recognize.Fingerprint
import com.cadentelite.cadence.recognize.Match
import com.cadentelite.cadence.recognize.Shazam
import com.cadentelite.cadence.ui.AppActions
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Phase {
    data object Idle : Phase
    data object Listening : Phase
    data object NoMatch : Phase
    data class Found(val match: Match) : Phase
    data class Failed(val reason: String) : Phase
}

/** Records up to 12 seconds, asking for a match every 4. The audio stays in memory only. */
@SuppressLint("MissingPermission")
private suspend fun listen(shazam: Shazam): Match? = withContext(Dispatchers.IO) {
    val rate = Fingerprint.SAMPLE_RATE
    val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(minimum, rate),
    )
    try {
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "The microphone is busy" }
        recorder.startRecording()
        val audio = ShortArray(rate * 12)
        var filled = 0
        for (target in intArrayOf(rate * 4, rate * 8, rate * 12)) {
            while (filled < target) {
                ensureActive()
                val n = recorder.read(audio, filled, minOf(target - filled, rate / 4))
                check(n >= 0) { "Couldn't read from the microphone" }
                filled += n
            }
            shazam.identify(audio.copyOf(filled))?.let { return@withContext it }
        }
        null
    } finally {
        runCatching { recorder.stop() }
        recorder.release()
    }
}

private suspend fun play(app: AppActions, match: Match) {
    val track = runCatching { app.graph.music.search("${match.title} ${match.artist}", SearchFilter.SONGS) }
        .getOrNull()?.shelves?.flatMap { it.items }?.filterIsInstance<SongItem>()?.firstOrNull()?.track
    if (track == null) app.toast("Couldn't find it on YouTube Music") else {
        app.player.playRadio(track)
        app.expandPlayer()
    }
}

@Composable
fun RecognizeScreen() {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<Phase>(Phase.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    fun start() {
        job?.cancel()
        // Don't let Cadence's own audio be picked up.
        if (app.player.state.value.isPlaying) app.player.toggle()
        phase = Phase.Listening
        job = scope.launch {
            phase = try {
                listen(Shazam(app.graph.http))?.let { Phase.Found(it) } ?: Phase.NoMatch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Phase.Failed(e.message ?: "Something went wrong")
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else phase = Phase.Failed("Microphone access is needed to listen")
    }
    fun tap() {
        when {
            phase == Phase.Listening -> {
                job?.cancel()
                phase = Phase.Idle
            }
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> start()
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val listening = phase == Phase.Listening
    val transition = rememberInfiniteTransition(label = "pulse")
    val wave by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "wave")
    val color = MaterialTheme.colorScheme.primary

    Column(Modifier.fillMaxSize()) {
        TopBar("Identify a song")
        Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                if (listening) {
                    Canvas(Modifier.fillMaxSize()) {
                        repeat(3) { i ->
                            val t = (wave + i / 3f) % 1f
                            drawCircle(color.copy(alpha = (1 - t) * 0.35f), size.minDimension / 2 * (0.5f + t * 0.5f))
                        }
                    }
                }
                Box(
                    Modifier.size(132.dp).clip(CircleShape).background(color).clickable(onClick = ::tap),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, if (listening) "Stop" else "Listen",
                        Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            when (val p = phase) {
                Phase.Idle -> Text("Tap the mic, then bring your phone close to the music", textAlign = TextAlign.Center)
                Phase.Listening -> Text("Listening…", style = MaterialTheme.typography.titleMedium)
                Phase.NoMatch -> Text("No match. Try again closer to the speaker.", textAlign = TextAlign.Center)
                is Phase.Failed -> Text(p.reason, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                is Phase.Found -> {
                    Artwork(p.match.art, Modifier.size(140.dp), MaterialTheme.shapes.large)
                    Text(p.match.title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Text(p.match.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { app.graph.scope.launch { play(app, p.match) } }, Modifier.padding(top = 12.dp)) { Text("Play") }
                    TextButton(onClick = { com.cadentelite.cadence.ui.shareText(context, "${p.match.title} by ${p.match.artist}") }) { Text("Share") }
                }
            }
            Text(
                "Only a fingerprint of the sound is sent to Shazam, never the recording.",
                Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
    }
}
