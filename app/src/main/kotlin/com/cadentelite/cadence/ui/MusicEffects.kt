package com.cadentelite.cadence.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.cadentelite.cadence.playback.AudioLevels
import com.cadentelite.cadence.settings.Effect
import kotlin.math.PI
import kotlin.math.sin

/** Smoothed levels, so visuals rise quickly on a beat and fall gently. */
private class Motion {
    var bass = 0f
    var mid = 0f
    var high = 0f
    var last = 0L
    var beatAt = -10f
    fun follow(now: Float, target: Float, current: Float) = current + (target - current) * if (target > current) 0.45f else 0.08f
}

/**
 * Visuals that follow the music. Each one shows something real (energy, beat, bands or progress)
 * rather than decorating the screen with unrelated particles. Never intercepts touches.
 */
@Composable
fun MusicEffects(effect: Effect, amount: Float) {
    if (effect == Effect.NONE) return
    val app = LocalApp.current
    val settings = LocalSettings.current
    val state by app.graph.player.state.collectAsState()
    val playing by rememberUpdatedState(state.isPlaying)
    val time = remember { mutableFloatStateOf(0f) }
    val motion = remember { Motion() }
    LaunchedEffect(effect) {
        var previous = 0L
        while (true) {
            withFrameNanos { now ->
                if (previous != 0L) time.floatValue += (now - previous) / 1e9f * settings.effectSpeed
                previous = now
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val a = colors.primary
    val b = colors.tertiary
    val c = colors.secondary
    Canvas(Modifier.fillMaxSize()) {
        val t = time.floatValue
        val react = settings.effectReactivity
        val bass = if (playing) (AudioLevels.bass * react).coerceIn(0f, 1f) else 0f
        motion.mid = motion.follow(t, if (playing) (AudioLevels.mid * react).coerceIn(0f, 1f) else 0f, motion.mid)
        motion.high = motion.follow(t, if (playing) (AudioLevels.high * react).coerceIn(0f, 1f) else 0f, motion.high)
        if (bass - motion.bass > 0.12f && t - motion.beatAt > 0.25f) motion.beatAt = t
        motion.bass = motion.follow(t, bass, motion.bass)
        when (effect) {
            Effect.HORIZON -> horizon(a, b, amount, react, playing)
            Effect.AURORA -> aurora(listOf(a, b, c), t, amount, motion)
            Effect.PULSE -> pulse(a, b, t - motion.beatAt, amount, motion)
            Effect.RIBBONS -> ribbons(listOf(a, b, c), t, amount, motion)
            Effect.EDGE -> edge(a, b, amount, motion)
            Effect.PROGRESS -> journey(a, b, amount, motion, if (app.graph.player.duration > 0) (app.graph.player.position.toFloat() / app.graph.player.duration).coerceIn(0f, 1f) else 0f)
            Effect.NONE -> Unit
        }
    }
}

/** The last second and a half of the song as a skyline along the bottom. */
private fun DrawScope.horizon(a: Color, b: Color, amount: Float, react: Float, playing: Boolean) {
    val n = AudioLevels.HISTORY
    val head = AudioLevels.head
    val tall = size.height * 0.22f * amount
    val path = Path().apply {
        moveTo(0f, size.height)
        for (i in 0 until n) {
            val v = if (playing) AudioLevels.history[(head + i) % n] * react else 0.02f
            lineTo(size.width * i / (n - 1), size.height - (v.coerceIn(0f, 1f) * tall) - 2f)
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(a.copy(alpha = 0.45f), b.copy(alpha = 0.05f)), size.height - tall, size.height))
}

private fun DrawScope.aurora(tints: List<Color>, t: Float, amount: Float, m: Motion) {
    val levels = floatArrayOf(m.bass, m.mid, m.high)
    tints.forEachIndexed { i, tint ->
        val x = size.width * (0.5f + 0.45f * sin(t * 0.13f + i * 2.1f))
        val y = size.height * (0.08f + 0.1f * sin(t * 0.09f + i))
        val r = size.width * (0.65f + levels[i] * 0.35f)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = (0.14f + levels[i] * 0.2f) * amount), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
    }
}

/** A ring leaves the bottom of the screen on every beat. */
private fun DrawScope.pulse(a: Color, b: Color, age: Float, amount: Float, m: Motion) {
    val origin = Offset(size.width / 2, size.height * 0.92f)
    drawCircle(Brush.radialGradient(listOf(a.copy(alpha = 0.35f * amount * m.bass), Color.Transparent), origin, size.width * 0.7f), size.width * 0.7f, origin)
    if (age in 0f..1.2f) {
        val p = age / 1.2f
        drawCircle(b.copy(alpha = (1f - p) * 0.5f * amount), size.width * (0.1f + p), origin, style = Stroke(6f * (1f - p) + 1f))
    }
}

private fun DrawScope.ribbons(tints: List<Color>, t: Float, amount: Float, m: Motion) {
    val levels = floatArrayOf(m.bass, m.mid, m.high)
    tints.forEachIndexed { i, tint ->
        val path = Path()
        val base = size.height * (0.78f + i * 0.055f)
        val height = 8f + levels[i] * size.height * 0.07f
        for (step in 0..60) {
            val x = step / 60f
            val y = base + sin(x * PI.toFloat() * (2 + i) * 1.3f + t * (1.2f + i * 0.7f)) * height * sin(x * PI.toFloat())
            if (step == 0) path.moveTo(0f, y) else path.lineTo(size.width * x, y)
        }
        drawPath(path, tint.copy(alpha = 0.25f + 0.4f * amount), style = Stroke(3f + levels[i] * 6f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.edge(a: Color, b: Color, amount: Float, m: Motion) {
    val w = size.width * (0.05f + 0.16f * m.bass) * (0.4f + amount)
    val glow = (0.15f + 0.55f * m.bass) * amount
    drawRect(Brush.horizontalGradient(listOf(a.copy(alpha = glow), Color.Transparent), 0f, w), size = Size(w, size.height))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, b.copy(alpha = glow)), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height))
}

/** A line travels round the screen as the song plays, so progress is visible from any page. */
private fun DrawScope.journey(a: Color, b: Color, amount: Float, m: Motion, progress: Float) {
    val inset = 5f
    val radius = 70f
    val outline = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(inset, inset, size.width - inset, size.height - inset, CornerRadius(radius)))
    }
    val measure = PathMeasure().apply { setPath(outline, false) }
    val done = Path()
    measure.getSegment(0f, measure.length * progress, done, true)
    val width = 3f + 5f * amount + 6f * m.bass
    drawPath(done, Brush.sweepGradient(listOf(a, b, a)), style = Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.cornerPathEffect(radius)))
    val tip = measure.getPosition(measure.length * progress)
    if (tip != Offset.Unspecified) drawCircle(a.copy(alpha = 0.9f), width * 1.4f, tip)
}
