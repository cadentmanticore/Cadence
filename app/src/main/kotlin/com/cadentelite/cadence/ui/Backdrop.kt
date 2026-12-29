package com.cadentelite.cadence.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.cadentelite.cadence.R
import com.cadentelite.cadence.settings.AppBackground
import com.cadentelite.cadence.settings.Effect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar

private val blurred = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Three box blur passes, close to a gaussian. Runs once per picture, off the main thread. */
private fun boxBlur(source: Bitmap, radius: Int): Bitmap {
    val w = source.width
    val h = source.height
    var from = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
    var to = IntArray(w * h)
    fun pass(lines: Int, length: Int, lineStep: Int, step: Int) {
        val window = radius * 2 + 1
        for (line in 0 until lines) {
            val start = line * lineStep
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = from[start + i.coerceIn(0, length - 1) * step]
                r += c shr 16 and 255
                g += c shr 8 and 255
                b += c and 255
            }
            for (i in 0 until length) {
                to[start + i * step] = -0x1000000 or (r / window shl 16) or (g / window shl 8) or (b / window)
                val add = from[start + (i + radius + 1).coerceAtMost(length - 1) * step]
                val drop = from[start + (i - radius).coerceAtLeast(0) * step]
                r += (add shr 16 and 255) - (drop shr 16 and 255)
                g += (add shr 8 and 255) - (drop shr 8 and 255)
                b += (add and 255) - (drop and 255)
            }
        }
        from = to.also { to = from }
    }
    repeat(3) {
        pass(h, w, w, 1)
        pass(w, h, 1, w)
    }
    return Bitmap.createBitmap(from, w, h, Bitmap.Config.ARGB_8888)
}

/**
 * A picture with a smooth blur that costs nothing per frame: the blurred copy is computed once
 * from a small version of the image and then drawn like any other bitmap.
 */
@Composable
fun SmoothBlurImage(model: Any, blur: Float, modifier: Modifier) {
    if (blur < 1f) {
        AsyncImage(model, null, modifier, contentScale = ContentScale.Crop)
        return
    }
    val context = LocalContext.current
    var image by remember { mutableStateOf<Bitmap?>(null) }
    val step = (blur / 4).toInt()
    LaunchedEffect(model, step) {
        val key = "$model@$step"
        image = blurred.get(key) ?: run {
            // Stronger blur works on a smaller copy, which is both softer and cheaper.
            val size = (360 - step * 18).coerceAtLeast(120)
            val request = ImageRequest.Builder(context).data(model).size(size).allowHardware(false).build()
            val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
            withContext(Dispatchers.Default) {
                boxBlur(bitmap.copy(Bitmap.Config.ARGB_8888, false), (step * 0.8f).toInt().coerceIn(1, 14))
            }.also { blurred.put(key, it) }
        }
    }
    Crossfade(image, modifier, animationSpec = tween(350), label = "blur") {
        if (it != null) Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun AppBackdrop() {
    val settings = LocalSettings.current
    val app = LocalApp.current
    val state by app.graph.player.state.collectAsState()
    val kind = settings.background
    if (kind == AppBackground.OFF) return
    val art = state.track?.art
    val fill = Modifier.fillMaxSize()
    val blur = settings.backgroundBlur
    Box(fill) {
        @Composable
        fun picture(id: Int) = SmoothBlurImage(id, blur, fill)
        when (kind) {
            AppBackground.OFF -> Unit
            AppBackground.SOLID -> Box(fill.background(Color(settings.solidColor)))
            AppBackground.SKY -> LiveSky()
            AppBackground.ARTWORK -> if (art != null) SmoothBlurImage(art, blur, fill)
            AppBackground.VIDEO -> {
                if (art != null) SmoothBlurImage(art, blur, fill)
                SongVideo()
            }
            AppBackground.CUSTOM -> if (settings.backgroundUri.isNotBlank()) {
                if (settings.backgroundIsVideo) LoopingVideo(settings.backgroundUri, settings.backgroundMotion, blur)
                else SmoothBlurImage(Uri.parse(settings.backgroundUri), blur, fill)
            }
            AppBackground.MOONLIT -> picture(R.drawable.scene_moonlit)
            AppBackground.BLOSSOM -> picture(R.drawable.scene_blossom)
            AppBackground.CAT -> picture(R.drawable.scene_cat)
            AppBackground.RAIN_ROOM -> picture(R.drawable.scene_rain_room)
            AppBackground.MEADOW -> picture(R.drawable.scene_meadow)
        }
        if (settings.backgroundMotion && blur < 1f) {
            when (kind) {
                AppBackground.BLOSSOM -> Particles(Effect.PETALS, 0.3f)
                AppBackground.RAIN_ROOM -> Particles(Effect.RAIN, 0.15f)
                AppBackground.MOONLIT -> Particles(Effect.FIREFLIES, 0.3f)
                else -> Unit
            }
        }
    }
    // A solid color is shown exactly as picked.
    if (kind != AppBackground.SOLID) {
        Box(fill.background(androidx.compose.material3.MaterialTheme.colorScheme.background.copy(alpha = settings.backgroundDim)))
    }
}

private fun currentHour(): Float = Calendar.getInstance().let { it[Calendar.HOUR_OF_DAY] + it[Calendar.MINUTE] / 60f }

@Composable
private fun LiveSky() {
    val settings = LocalSettings.current
    val app = LocalApp.current
    val time = rememberSceneTime(settings.backgroundMotion)
    val points = remember { dots(90, 7) }
    val weather by app.graph.weather.state.collectAsState()
    LaunchedEffect(settings.weatherCity) {
        while (true) {
            app.graph.weather.refresh(settings.weatherCity)
            delay(15 * 60_000)
        }
    }
    var hour by remember { mutableFloatStateOf(currentHour()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            hour = currentHour()
        }
    }
    // The service says whether it is day or night where the user is.
    val shown = when (weather.isDay) {
        true -> if (hour < 7f || hour > 18f) 12f else hour
        false -> if (hour in 5f..20f) 23f else hour
        null -> hour
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            sky(t, shown, weather, points)
            if (weather.fog) drawRect(Color.White.copy(alpha = 0.28f))
            // Two quick flashes every few seconds during a storm.
            val beat = t % 7f
            if (weather.thunder && settings.backgroundMotion && (beat < 0.08f || beat in 0.2f..0.26f)) drawRect(Color.White.copy(alpha = 0.35f))
        }
    }
}
