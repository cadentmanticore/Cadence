package com.cadentelite.cadence.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Drag on the square for saturation and brightness, on the strip for hue. Reports ARGB. */
@Composable
fun ColorPicker(color: Color, modifier: Modifier = Modifier, onPick: (Long) -> Unit) {
    val hsv = remember { FloatArray(3) }
    var state by remember { mutableStateOf(Triple(0f, 0f, 0f)) }
    var mine by remember { mutableStateOf(0) }
    val pick by rememberUpdatedState(onPick)
    LaunchedEffect(color) {
        // Keep the hue while dragging through greys; only resync for outside changes.
        if (color.toArgb() != mine) {
            android.graphics.Color.colorToHSV(color.toArgb(), hsv)
            state = Triple(hsv[0], hsv[1], hsv[2])
        }
    }
    fun emit(h: Float, s: Float, v: Float) {
        state = Triple(h, s, v)
        mine = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        pick(mine.toLong() and 0xFFFFFFFFL)
    }
    fun Modifier.touch(onPoint: (Float, Float) -> Unit) = pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            fun report(p: Offset) = onPoint((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
            report(down.position)
            drag(down.id) {
                it.consume()
                report(it.position)
            }
        }
    }
    val (h, s, v) = state
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(14.dp)).touch { x, y -> emit(state.first, x, 1 - y) }) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            drawCircle(Color.White, 9.dp.toPx(), Offset(s * size.width, (1 - v) * size.height), style = Stroke(3.dp.toPx()))
        }
        Canvas(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).touch { x, _ -> emit(x * 359.9f, state.second, state.third) }) {
            drawRect(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }))
            drawCircle(Color.White, 11.dp.toPx(), Offset(h / 360f * size.width, size.height / 2), style = Stroke(3.dp.toPx()))
        }
    }
}
