package com.cadentelite.cadence.ui

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

/** The colours of one cover: its main tone and, when the art really has one, a second. */
data class Swatch(val hue: Float, val saturation: Float, val population: Int)

/** Picks the colour a person would name: plentiful and vivid beats merely plentiful. */
fun pickAccent(swatches: List<Swatch>): Accent {
    if (swatches.isEmpty()) return Accent(0f, 0f)
    val total = swatches.sumOf { it.population }.coerceAtLeast(1).toFloat()
    fun weight(s: Swatch) = (s.population / total) * (0.15f + s.saturation)
    val colourful = swatches.filter { it.saturation >= 0.14f && it.population / total >= 0.02f }
    // Black and white covers stay black and white.
    val main = colourful.maxByOrNull(::weight) ?: return Accent(0f, 0f)
    val second = colourful.filter { hueDistance(it.hue, main.hue) >= 35f }.maxByOrNull(::weight)
    return Accent(main.hue, main.saturation.coerceIn(0.35f, 0.8f), second?.hue)
}

fun hueDistance(a: Float, b: Float): Float = abs(((a - b) % 360f + 540f) % 360f - 180f)

/** Goes the short way round the colour wheel. */
fun mixHue(from: Float, to: Float, amount: Float): Float {
    val step = ((to - from) % 360f + 540f) % 360f - 180f
    return ((from + step * amount) % 360f + 360f) % 360f
}

/** A calm colour that moves with the day, for moments with no song and no wallpaper colours. */
fun timeOfDayAccent(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Accent = when (hour) {
    in 5..8 -> Accent(24f, 0.55f)
    in 9..16 -> Accent(205f, 0.5f)
    in 17..20 -> Accent(330f, 0.45f)
    else -> Accent(250f, 0.4f)
}

/** The accent of the playing cover, gliding from one song to the next. Null when nothing has art. */
@Composable
fun songAccent(url: String?, strength: Float): Accent? {
    val context = LocalContext.current
    var target by remember { mutableStateOf<Accent?>(null) }
    var shown by remember { mutableStateOf<Accent?>(null) }
    LaunchedEffect(url) {
        if (url == null) {
            target = null
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val found = withContext(Dispatchers.Default) {
            pickAccent(Palette.from(bitmap).maximumColorCount(24).generate().swatches.map { Swatch(it.hsl[0], it.hsl[1], it.population) })
        }
        target = found
    }
    LaunchedEffect(target) {
        val to = target
        val from = shown
        if (to == null || from == null) {
            shown = to
            return@LaunchedEffect
        }
        // A handful of steps: smooth to the eye without rebuilding every screen on every frame.
        val progress = Animatable(0f)
        var last = 0
        progress.animateTo(1f, tween(600)) {
            val step = (value * 10).toInt()
            if (step != last) {
                last = step
                val t = step / 10f
                val hue = if (from.saturation < 0.01f) to.hue else if (to.saturation < 0.01f) from.hue else mixHue(from.hue, to.hue, t)
                shown = Accent(hue, from.saturation + (to.saturation - from.saturation) * t, to.second)
            }
        }
        shown = to
    }
    return shown?.let { it.copy(saturation = (it.saturation * strength).coerceIn(0f, 0.95f)) }
}
