package com.cadentelite.cadence.ui

import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.cadentelite.cadence.R
import com.cadentelite.cadence.settings.AppBackground
import com.cadentelite.cadence.settings.Effect
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Seconds since the scene appeared. Stops ticking while the app is not visible. */
@Composable
fun rememberSceneTime(moving: Boolean): androidx.compose.runtime.State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = lifecycle.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(moving, visible) {
        if (!moving || !visible) return@LaunchedEffect
        var last = withInfiniteAnimationFrameMillis { it }
        while (true) {
            val now = withInfiniteAnimationFrameMillis { it }
            // About 30 frames a second is plenty for slow scenery and saves battery.
            if (now - last >= 32) {
                time.floatValue += (now - last) / 1000f
                last = now
            }
        }
    }
    return time
}

internal class Dot(val x: Float, val y: Float, val size: Float, val speed: Float, val phase: Float)

internal fun dots(count: Int, seed: Int) = Random(seed).let { r ->
    List(count) { Dot(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat(), r.nextFloat() * 6.28f) }
}

private fun wrap(v: Float) = ((v % 1f) + 1f) % 1f

private fun DrawScope.stars(points: List<Dot>, t: Float, strength: Float, height: Float = size.height) {
    points.forEach {
        val twinkle = 0.55f + 0.45f * sin(t * it.speed * 1.6f + it.phase)
        drawCircle(Color.White.copy(alpha = twinkle * strength), 1f + it.size * it.size * 3f, Offset(it.x * size.width, it.y * height))
    }
}

private fun DrawScope.cloud(center: Offset, w: Float, color: Color) {
    listOf(Triple(0f, 0f, 0.28f), Triple(-0.26f, 0.06f, 0.2f), Triple(0.26f, 0.05f, 0.22f), Triple(0.1f, -0.1f, 0.2f), Triple(-0.1f, -0.07f, 0.18f))
        .forEach { (x, y, r) -> drawCircle(color, w * r, Offset(center.x + w * x, center.y + w * y)) }
}

/** The real time of day, plus the weather where you are when that is switched on. */
internal fun DrawScope.sky(t: Float, hour: Float, weather: Weather, points: List<Dot>) {
    val night = Color(0xFF050A1F) to Color(0xFF1B2350)
    val dawn = Color(0xFF3B4A8C) to Color(0xFFFF9E7A)
    val day = Color(0xFF2F7BD9) to Color(0xFFA9DCFF)
    val dusk = Color(0xFF2C2465) to Color(0xFFFF7A59)
    val stops = listOf(0f to night, 5f to night, 6.5f to dawn, 9f to day, 16.5f to day, 18.5f to dusk, 20.5f to night, 24f to night)
    val next = stops.indexOfFirst { it.first > hour }.coerceAtLeast(1)
    val (h0, a) = stops[next - 1]
    val (h1, b) = stops[next]
    val f = ((hour - h0) / (h1 - h0)).coerceIn(0f, 1f)
    var top = lerp(a.first, b.first, f)
    var bottom = lerp(a.second, b.second, f)
    val overcast = weather.cloud * if (weather.rain || weather.snow) 0.8f else 0.45f
    top = lerp(top, Color(0xFF3C4250), overcast)
    bottom = lerp(bottom, Color(0xFF8B919E), overcast)
    drawRect(Brush.verticalGradient(listOf(top, bottom)))

    val isDay = hour in 6f..19f
    if (!isDay) stars(points, t, 1f - weather.cloud, size.height * 0.75f)
    val progress = if (isDay) (hour - 6f) / 13f else wrap((hour - 19f) / 11f)
    val body = Offset(size.width * (0.12f + 0.76f * progress), size.height * (0.34f - 0.2f * sin(progress * PI.toFloat())))
    val radius = size.width * 0.09f
    val glow = if (isDay) Color(0xFFFFE08A) else Color(0xFFCFD8FF)
    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent), body, radius * 3.5f), radius * 3.5f, body)
    drawCircle(if (isDay) Color(0xFFFFEAA0) else Color(0xFFEEF0FA), radius, body)
    if (!isDay) drawCircle(lerp(top, bottom, 0.25f), radius * 0.85f, body + Offset(radius * 0.45f, -radius * 0.25f))

    val clouds = 2 + (weather.cloud * 9).toInt()
    val tint = if (isDay) Color.White.copy(alpha = 0.55f) else Color(0xFF8C93BD).copy(alpha = 0.3f)
    points.take(clouds).forEachIndexed { i, d ->
        val x = wrap(d.x + t * 0.006f * d.speed) * size.width * 1.6f - size.width * 0.3f
        cloud(Offset(x, size.height * (0.08f + 0.6f * d.y)), size.width * (0.3f + 0.3f * d.size), tint.copy(alpha = tint.alpha * (0.6f + 0.4f * (i % 2))))
    }
    if (weather.rain) points.forEach {
        val y = wrap(it.y + t * (0.9f + it.speed * 0.4f)) * size.height
        val x = it.x * size.width
        drawLine(Color(0xFFCFE6FF).copy(alpha = 0.45f), Offset(x, y), Offset(x - 8f, y + 38f), 2.5f)
    }
    if (weather.snow) points.forEach {
        val y = wrap(it.y + t * 0.06f * it.speed) * size.height
        drawCircle(Color.White.copy(alpha = 0.85f), 3f + it.size * 6f, Offset(it.x * size.width + sin(t + it.phase) * 24f, y))
    }
}

/** A light particle layer that can sit over anything without catching touches. */
@Composable
fun Particles(effect: Effect, amount: Float) {
    if (effect == Effect.NONE) return
    val time = rememberSceneTime(true)
    val points = remember(effect, amount) { dots((20 + 90 * amount).toInt(), effect.ordinal * 31) }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        points.forEach { d ->
            val sway = sin(t * d.speed + d.phase)
            fun falling(speed: Float) = Offset(d.x * size.width + sway * 30f, wrap(d.y + t * speed * d.speed) * size.height)
            when (effect) {
                Effect.SNOW -> drawCircle(Color.White.copy(alpha = 0.7f), 2f + d.size * 6f, falling(0.05f))
                Effect.RAIN -> {
                    val at = Offset(d.x * size.width, wrap(d.y + t * (0.8f + d.speed * 0.5f)) * size.height)
                    drawLine(Color(0xFFBFDFFF).copy(alpha = 0.35f), at, at + Offset(-6f, 32f), 2f)
                }
                Effect.PETALS -> {
                    val at = falling(0.045f)
                    val w = 8f + d.size * 14f
                    drawOval(Color(0xFFFFC1D9).copy(alpha = 0.75f), at, Size(w * (0.4f + 0.6f * kotlin.math.abs(sway)), w * 0.62f))
                }
                Effect.FIREFLIES -> {
                    val at = Offset(
                        d.x * size.width + sin(t * 0.3f * d.speed + d.phase) * 60f,
                        (0.45f + d.y * 0.55f) * size.height + cos(t * 0.4f * d.speed + d.phase) * 50f,
                    )
                    val glow = 0.5f + 0.5f * sin(t * 2f * d.speed + d.phase)
                    drawCircle(Color(0xFFE8FF8A).copy(alpha = 0.18f * glow), 16f, at)
                    drawCircle(Color(0xFFF4FFB8).copy(alpha = glow), 3f, at)
                }
                Effect.STARS -> {
                    val glow = (0.5f + 0.5f * sin(t * 1.8f * d.speed + d.phase)).let { it * it * it }
                    val at = Offset(d.x * size.width, d.y * size.height)
                    val r = 4f + d.size * 10f
                    drawLine(Color.White.copy(alpha = glow), at - Offset(r, 0f), at + Offset(r, 0f), 2f)
                    drawLine(Color.White.copy(alpha = glow), at - Offset(0f, r), at + Offset(0f, r), 2f)
                }
                Effect.BUBBLES -> {
                    val at = Offset(d.x * size.width + sway * 24f, (1f - wrap(d.y + t * 0.04f * d.speed)) * size.height)
                    drawCircle(Color.White.copy(alpha = 0.3f), 6f + d.size * 22f, at, style = Stroke(2f))
                }
                Effect.NONE -> Unit
            }
        }
    }
}

/** The video of the current song, muted and kept roughly in step with the audio. */
@Composable
internal fun SongVideo() {
    val app = LocalApp.current
    val state by app.graph.player.state.collectAsState()
    val track = state.track?.takeIf { !it.isLocal && ':' !in it.id }
    var url by remember(track?.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(track?.id) {
        url = track?.let { runCatching { app.graph.streams.videoUrl(it.id) }.getOrNull() }
    }
    url?.let { LoopingVideo(it, state.isPlaying, LocalSettings.current.backgroundBlur) { app.graph.player.position } }
}

@Composable
fun LoopingVideo(uri: String, playing: Boolean, blur: Float = 0f, follow: (() -> Long)? = null) {
    val context = LocalContext.current
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var ratio by remember(uri) { mutableFloatStateOf(16f / 9f) }
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true).build()
            repeatMode = Player.REPEAT_MODE_ALL
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) ratio = videoSize.width.toFloat() / videoSize.height
            }
        })
        onDispose { player.release() }
    }
    LaunchedEffect(player, playing, lifecycle) {
        player.playWhenReady = playing && lifecycle.isAtLeast(Lifecycle.State.STARTED)
        while (follow != null && player.playWhenReady) {
            val want = follow()
            if (kotlin.math.abs(player.currentPosition - want) > 2_500 && (player.duration <= 0 || want < player.duration)) player.seekTo(want)
            delay(2_000)
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        // Fill the screen and crop the overflow.
        val screen = constraints.maxWidth.toFloat() / constraints.maxHeight
        val scaleX = if (ratio > screen) ratio / screen else 1f
        val scaleY = if (ratio > screen) 1f else screen / ratio
        AndroidView(
            factory = { TextureView(it) },
            modifier = Modifier.fillMaxSize(),
            update = {
                player.setVideoTextureView(it)
                // The GPU blurs the video layer; Android 12 and newer.
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    val radius = blur * it.resources.displayMetrics.density
                    it.setRenderEffect(
                        if (radius < 1f) null
                        else android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP),
                    )
                }
                it.scaleX = scaleX
                it.scaleY = scaleY
            },
        )
    }
}
