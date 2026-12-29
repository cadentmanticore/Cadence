package com.cadentelite.cadence.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cadentelite.cadence.settings.SurfaceStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.sin

/** The screen content that glass surfaces blur. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/** How the phone is being held, roughly -1..1 on each axis. Listens only while visible. */
@Composable
fun rememberTilt(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(enabled, owner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val target = Offset((-event.values[0] / 6f).coerceIn(-1f, 1f), ((event.values[1] - 5f) / 6f).coerceIn(-1f, 1f))
                val next = tilt.value + (target - tilt.value) * 0.18f
                if ((next - tilt.value).getDistanceSquared() > 0.0002f) tilt.value = next
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && enabled && sensor != null) {
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                manager?.unregisterListener(listener)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager?.unregisterListener(listener)
        }
    }
    return tilt
}

/** The material of bars and pills: solid, frosted, clear, or liquid with moving light. */
fun Modifier.cadenceSurface(shape: Shape, color: Color): Modifier = composed {
    val s = LocalSettings.current
    val style = s.surfaceStyle
    if (style == SurfaceStyle.SOLID) return@composed this.clip(shape).drawWithContent {
        drawRect(color.copy(alpha = 1f))
        drawContent()
    }
    val haze = LocalHaze.current
    val scheme = MaterialTheme.colorScheme
    val liquid = style == SurfaceStyle.LIQUID
    val tilt = rememberTilt(liquid && s.glassTilt)
    val flow = if (liquid && s.glassFlow > 0f) {
        rememberInfiniteTransition(label = "liquid").animateFloat(
            0f, 6.2832f, infiniteRepeatable(tween((14_000 - s.glassFlow * 9_000).toInt(), easing = LinearEasing)), label = "flow",
        )
    } else {
        null
    }
    val opacity = when (style) {
        SurfaceStyle.CLEAR -> s.glassOpacity * 0.45f
        SurfaceStyle.LIQUID -> s.glassOpacity * 0.65f
        else -> s.glassOpacity
    }
    var base: Modifier = this.clip(shape)
    if (haze != null) {
        base = base.hazeEffect(
            state = haze,
            style = HazeStyle(
                backgroundColor = scheme.background,
                tints = listOf(HazeTint(color.copy(alpha = opacity * 0.8f))),
                blurRadius = if (style == SurfaceStyle.CLEAR) 8.dp else 28.dp,
                noiseFactor = if (style == SurfaceStyle.FROSTED) 0.12f else 0.02f,
                fallbackTint = HazeTint(color.copy(alpha = opacity.coerceAtLeast(0.92f))),
            ),
        )
    }
    base.drawWithContent {
        if (haze == null) drawRect(color.copy(alpha = opacity))
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val lean = tilt.value
        clipPath(path) {
            if (liquid) {
                val t = flow?.value ?: 0f
                listOf(scheme.primary, scheme.tertiary).forEachIndexed { i, tint ->
                    val center = Offset(
                        size.width * (0.5f + 0.42f * sin(t * (i + 1) + i * 2.4f) + lean.x * 0.12f),
                        size.height * (0.5f + 0.55f * sin(t + i * 1.7f) + lean.y * 0.3f),
                    )
                    val radius = size.height * 1.5f
                    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = s.glassTint * 0.7f), Color.Transparent), center, radius), radius, center)
                }
            } else if (s.glassTint > 0f) {
                drawRect(scheme.primary.copy(alpha = s.glassTint * 0.12f))
            }
            // A soft specular sheen that slides as the phone tilts.
            val sheen = size.width * (0.35f + lean.x * 0.45f)
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.14f * s.glassShine), Color.Transparent),
                    start = Offset(sheen - size.width * 0.25f, 0f), end = Offset(sheen + size.width * 0.25f, size.height),
                ),
            )
        }
        drawContent()
        // Rim light: bright on the lit edge, fading around the curve.
        drawPath(
            path,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.55f * s.glassShine), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.22f * s.glassShine)),
                start = Offset(size.width * lean.x * 0.5f, 0f), end = Offset(size.width, size.height),
            ),
            style = Stroke(width = (if (liquid) 1.6f else 1f).dp.toPx() * 2),
        )
    }
}
