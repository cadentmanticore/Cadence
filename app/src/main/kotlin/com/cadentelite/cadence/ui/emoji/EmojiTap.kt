package com.cadentelite.cadence.ui.emoji

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How long a picker that closes on tap waits, so the pop is actually seen. */
const val EMOJI_POP_LEAD_MS = 170L

/**
 * The motion of one emoji: it squashes under the finger, springs up past its size, wobbles, and
 * settles, while a ring and a few sparks fly out. Everything is read in the draw phase, so a tap
 * never recomposes the list around it.
 */
class EmojiPopState {
    val squash = Animatable(0f)
    val pop = Animatable(1f)
    val tilt = Animatable(0f)
    val burst = Animatable(1f)

    suspend fun press() { squash.animateTo(1f, tween(90, easing = FastOutSlowInEasing)) }

    suspend fun cancel() { squash.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }

    suspend fun release() = coroutineScope {
        launch { squash.animateTo(0f, spring(0.35f, Spring.StiffnessMedium)) }
        launch {
            pop.animateTo(1.38f, tween(110, easing = LinearOutSlowInEasing))
            pop.animateTo(1f, spring(0.32f, 380f))
        }
        launch {
            tilt.snapTo(0f)
            tilt.animateTo(0f, spring(0.22f, 320f), initialVelocity = 420f)
        }
        launch {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
        }
        Unit
    }
}

@Composable
fun rememberEmojiPop(): EmojiPopState = remember { EmojiPopState() }

/** The squash, overshoot and wobble. Anchored low so the emoji looks like it has weight. */
fun Modifier.emojiPop(state: EmojiPopState): Modifier = graphicsLayer {
    val squash = state.squash.value
    val pop = state.pop.value
    scaleX = pop * (1f + 0.08f * squash) * (1f - 0.12f * squash)
    scaleY = pop * (1f - 0.24f * squash)
    rotationZ = state.tilt.value
    transformOrigin = TransformOrigin(0.5f, 0.8f)
}

private val sparks = listOf(Color(0xFFFFC928), Color(0xFFFF5C8A), Color(0xFF40C4FF), Color(0xFF7C4DFF), Color(0xFF69F0AE), Color(0xFFFF8A3D))

/** Drawn outside the emoji's bounds without taking any layout room. */
@Composable
fun EmojiBurst(state: EmojiPopState, size: Dp) {
    Canvas(Modifier.size(size)) {
        val t = state.burst.value
        if (t >= 1f) return@Canvas
        val r = this.size.minDimension / 2
        val fade = 1f - t
        drawCircle(Color(0xFFFFC928).copy(alpha = 0.7f * fade), r * (0.5f + 0.75f * t), style = Stroke(r * 0.16f * fade))
        repeat(8) { i ->
            val angle = i * 2 * PI / 8 - PI / 2
            val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            val reach = r * (0.75f + 0.8f * t)
            drawLine(sparks[i % sparks.size].copy(alpha = fade), center + direction * reach, center + direction * (reach + r * 0.3f * fade), r * 0.13f, StrokeCap.Round)
        }
    }
}

/**
 * A tappable emoji. The click fires at once unless [leadMs] is set, which gives the animation a
 * head start before a sheet closes. Works inside scrolling lists: a scroll cancels the squash.
 */
@Composable
fun TapEmoji(code: String, size: Dp, animate: Boolean, modifier: Modifier = Modifier, leadMs: Long = 0L, onClick: () -> Unit) {
    val state = rememberEmojiPop()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var closing by remember { mutableStateOf(false) }
    if (closing) LaunchedEffect(Unit) {
        delay(leadMs)
        closing = false
        onClick()
    }
    Box(
        modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    scope.launch { state.press() }
                    // A null result means the list took the gesture to scroll.
                    if (waitForUpOrCancellation() == null) scope.launch { state.cancel() }
                }
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = !closing) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch { state.release() }
                if (leadMs > 0L) closing = true else onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        EmojiBurst(state, size)
        Emoji(code, size, animate, Modifier.emojiPop(state))
    }
}
