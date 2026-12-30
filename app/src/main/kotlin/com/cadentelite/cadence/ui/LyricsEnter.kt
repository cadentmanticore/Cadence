package com.cadentelite.cadence.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.LyricsEnter
import kotlinx.coroutines.delay

/**
 * How a lyric line arrives. Progress is only read while drawing, so no line is recomposed
 * during the animation. Blur needs Android 12; older phones get the movement and fade.
 */
@Composable
fun Modifier.lyricsEntrance(index: Int, active: Boolean): Modifier {
    val plus = LocalSettings.current.plus
    val style = plus.lyricsEnter
    if (style == LyricsEnter.NONE) return this
    val progress = remember(style) { Animatable(0f) }
    val appeared = remember(style) { booleanArrayOf(false) }
    LaunchedEffect(style, active) {
        if (!appeared[0]) {
            appeared[0] = true
            delay((index % 8) * plus.lyricsStaggerMs.toLong())
        } else if (active) {
            // The line being sung arrives once more.
            progress.snapTo(0.35f)
        }
        progress.animateTo(1f, tween(plus.lyricsEnterMs, easing = FastOutSlowInEasing))
    }
    val amount = plus.lyricsEnterAmount
    return this
        .graphicsLayer {
            val p = progress.value
            val left = (1f - p) * amount
            alpha = (1f - left).coerceIn(0f, 1f)
            var blur = 0f
            when (style) {
                LyricsEnter.RISE -> translationY = 30.dp.toPx() * left
                LyricsEnter.DROP -> translationY = -30.dp.toPx() * left
                LyricsEnter.SLIDE -> translationX = -60.dp.toPx() * left
                LyricsEnter.BLUR -> blur = 18.dp.toPx() * left
                LyricsEnter.FROST -> {
                    blur = 10.dp.toPx() * left
                    alpha = (1f - left * 0.45f).coerceIn(0f, 1f)
                }
                LyricsEnter.ZOOM -> {
                    scaleX = 1f - 0.28f * left
                    scaleY = 1f - 0.28f * left
                }
                LyricsEnter.FLIP -> {
                    rotationX = 75f * left
                    cameraDistance = 14f * density
                }
                LyricsEnter.UNFOLD -> {
                    scaleY = (1f - 0.85f * left).coerceAtLeast(0.05f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                LyricsEnter.DRIFT -> {
                    translationX = 34.dp.toPx() * left
                    translationY = 14.dp.toPx() * left
                    rotationZ = 3f * left
                    blur = 6.dp.toPx() * left
                }
                else -> Unit
            }
            renderEffect = if (Build.VERSION.SDK_INT >= 31 && blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
        }
        .drawWithContent {
            val p = progress.value
            if (style == LyricsEnter.FROST && p < 1f) {
                drawRoundRect(Color.White.copy(alpha = (0.2f * (1f - p) * amount).coerceIn(0f, 0.35f)), cornerRadius = CornerRadius(24.dp.toPx()))
            }
            drawContent()
            if (style == LyricsEnter.CLEAR && p < 1f) {
                // A band of light crosses the line like a reflection on glass.
                val x = size.width * (p * 1.6f - 0.3f)
                drawRoundRect(
                    Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = (0.35f * amount).coerceAtMost(0.6f)), Color.Transparent), Offset(x - 90f, 0f), Offset(x + 90f, size.height)),
                    cornerRadius = CornerRadius(24.dp.toPx()),
                )
            }
        }
}
