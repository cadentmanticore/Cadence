package com.cadentelite.cadence.ui.emoji

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cadence's own emoji. Every one is drawn in code with a glossy, lit-from-above finish and its
 * own loop, so they stay razor sharp at any size and add nothing to the download.
 * All drawing happens on a 100 x 100 grid.
 */
private val classic: List<String> = listOf(
    "smile", "joy", "wink", "love", "cool", "wow", "cry", "angry", "think", "sleep", "party",
    "heart", "fire", "star", "bolt", "clap", "note", "headphones", "vinyl", "wave", "moon", "crown", "gem", "logo",
)

/** Everything Cadence can draw: the originals plus the packs in EmojiPacks.kt. */
val cadenceEmoji: List<String> by lazy { (classic + extraEmoji.keys).distinct().map { ":cd_$it:" } }

internal val CODE = Regex(":cd_[a-z]+:")
internal val INK = Color(0xFF3A1D00)

internal fun DrawScope.ball(light: Color, mid: Color, dark: Color, center: Offset = Offset(50f, 50f), radius: Float = 44f) {
    drawOval(Color.Black.copy(alpha = 0.22f), Offset(center.x - radius * 0.72f, center.y + radius * 0.86f), Size(radius * 1.44f, radius * 0.24f))
    drawCircle(Brush.radialGradient(0f to light, 0.55f to mid, 1f to dark, center = center + Offset(-radius * 0.3f, -radius * 0.4f), radius = radius * 1.75f), radius, center)
    drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0f)), center.y - radius * 0.9f, center.y - radius * 0.35f), Offset(center.x - radius * 0.55f, center.y - radius * 0.9f), Size(radius * 1.1f, radius * 0.55f))
}

internal fun DrawScope.face(angry: Boolean = false) =
    if (angry) ball(Color(0xFFFFB199), Color(0xFFFF5A36), Color(0xFFB3160C)) else ball(Color(0xFFFFF3A8), Color(0xFFFFC928), Color(0xFFE5780A))

internal fun DrawScope.line(from: Offset, to: Offset, color: Color = INK, width: Float = 6f) = drawLine(color, from, to, width, StrokeCap.Round)

internal fun DrawScope.arc(left: Float, top: Float, width: Float, height: Float, start: Float, sweep: Float, color: Color = INK, stroke: Float = 6f) =
    drawArc(color, start, sweep, false, Offset(left, top), Size(width, height), style = Stroke(stroke, cap = StrokeCap.Round))

internal fun DrawScope.eyes(y: Float = 40f, blink: Float = 1f) {
    listOf(35f, 65f).forEach { x ->
        drawOval(INK, Offset(x - 6f, y - 8f * blink), Size(12f, 16f * blink))
        if (blink > 0.6f) drawCircle(Color.White, 2.4f, Offset(x - 2f, y - 4f))
    }
}

/** A cartoon hand part: warm skin with a darker rim, so it never melts into a yellow face. */
internal fun DrawScope.skin(x: Float, y: Float, w: Float, h: Float, r: Float = 8f) {
    drawRoundRect(vertical(0xFFFFD9A0, 0xFFF29A3D), Offset(x, y), Size(w, h), CornerRadius(r))
    drawRoundRect(Color(0xFF9A4A08), Offset(x, y), Size(w, h), CornerRadius(r), style = Stroke(3f))
}

internal fun DrawScope.shape(vararg points: Float, brush: Brush) {
    val path = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }
    drawPath(path, brush)
}

internal fun heartPath(cx: Float, cy: Float, s: Float) = Path().apply {
    moveTo(cx, cy + 0.42f * s)
    cubicTo(cx - 0.72f * s, cy - 0.02f * s, cx - 0.46f * s, cy - 0.58f * s, cx, cy - 0.2f * s)
    cubicTo(cx + 0.46f * s, cy - 0.58f * s, cx + 0.72f * s, cy - 0.02f * s, cx, cy + 0.42f * s)
    close()
}

internal fun vertical(vararg colors: Long) = Brush.verticalGradient(colors.map { Color(it) }, 8f, 92f)

/** Shirt cuff under a hand. */
private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(vertical(0xFF7986CB, 0xFF303F9F), Offset(x, y), Size(w, h), CornerRadius(5f))

private fun DrawScope.paint(name: String, t: Float) {
    val wave = sin(t * 2 * PI).toFloat()
    val pulse = 1f + 0.07f * abs(wave)
    val blink = if (t in 0.46f..0.54f) (abs(t - 0.5f) * 25f).coerceAtLeast(0.12f) else 1f
    extraEmoji[name]?.let { it(t); return }
    when (name) {
        "smile" -> { face(); eyes(blink = blink); arc(28f, 38f, 44f, 38f, 20f, 140f) }
        "joy" -> translate(0f, 2.5f * wave) {
            face(); arc(25f, 34f, 20f, 16f, 200f, 140f); arc(55f, 34f, 20f, 16f, 200f, 140f)
            drawArc(Color(0xFF6B1B00), 0f, 180f, true, Offset(26f, 38f), Size(48f, 42f))
            drawArc(Color(0xFFFF6B7A), 10f, 160f, true, Offset(36f, 62f), Size(28f, 18f))
            listOf(13f, 87f).forEach { drawOval(vertical(0xFFBDEBFF, 0xFF2196F3), Offset(it - 7f, 46f + 6f * t), Size(14f, 20f)) }
        }
        "wink" -> { face(); drawOval(INK, Offset(29f, 32f), Size(12f, 16f)); arc(55f, 36f, 20f, 12f, 200f, 140f); arc(30f, 42f, 40f, 32f, 25f, 130f) }
        "love" -> {
            face()
            listOf(34f, 66f).forEach { x -> scale(pulse, Offset(x, 40f)) { drawPath(heartPath(x, 40f, 28f), vertical(0xFFFF5C8A, 0xFFD50032)) } }
            drawArc(Color(0xFF6B1B00), 0f, 180f, true, Offset(30f, 44f), Size(40f, 34f))
        }
        "cool" -> {
            face()
            val glass = Brush.linearGradient(listOf(Color(0xFF444A55), Color.Black), Offset(20f, 30f), Offset(80f, 55f))
            drawRoundRect(glass, Offset(16f, 31f), Size(31f, 21f), CornerRadius(9f))
            drawRoundRect(glass, Offset(53f, 31f), Size(31f, 21f), CornerRadius(9f))
            line(Offset(45f, 37f), Offset(55f, 37f), Color.Black)
            val shine = 20f + 60f * t
            line(Offset(shine, 34f), Offset(shine - 6f, 48f), Color.White.copy(alpha = 0.55f), 3f)
            arc(33f, 48f, 40f, 28f, 30f, 110f)
        }
        "wow" -> { face(); eyes(36f, blink); drawOval(Color(0xFF6B1B00), Offset(39f, 55f - 2f * abs(wave)), Size(22f, 22f + 5f * abs(wave))) }
        "cry" -> {
            face(); line(Offset(27f, 41f), Offset(42f, 34f)); line(Offset(73f, 41f), Offset(58f, 34f)); arc(32f, 62f, 36f, 26f, 205f, 130f)
            listOf(33f, 67f).forEach { drawOval(vertical(0xFFBDEBFF, 0xFF1E88E5), Offset(it - 6f, 44f + 24f * t), Size(12f, 18f), alpha = 1f - t * 0.6f) }
        }
        "angry" -> translate(1.6f * sin(t * 12 * PI).toFloat(), 0f) {
            face(angry = true); line(Offset(24f, 30f), Offset(44f, 40f)); line(Offset(76f, 30f), Offset(56f, 40f)); eyes(47f); arc(32f, 62f, 36f, 22f, 200f, 140f)
        }
        "think" -> {
            face(); eyes(38f, blink); line(Offset(26f, 25f), Offset(43f, 22f)); line(Offset(38f, 66f), Offset(62f, 62f))
            translate(0f, 1.5f * wave) {
                skin(42f, 70f, 34f, 10f, 5f)
                skin(20f, 74f, 32f, 23f, 10f)
                skin(22f, 64f, 11f, 18f, 6f)
            }
        }
        "sleep" -> {
            face(); arc(25f, 36f, 20f, 12f, 20f, 140f); arc(55f, 36f, 20f, 12f, 20f, 140f); drawCircle(Color(0xFF6B1B00), 7f + 2f * wave, Offset(50f, 68f))
            fun z(x: Float, y: Float, s: Float, a: Float) {
                listOf(Color(0xFF0D47A1).copy(alpha = a) to 8f, Color(0xFFB3E5FC).copy(alpha = a) to 4f).forEach { (c, w) ->
                    line(Offset(x, y), Offset(x + s, y), c, w); line(Offset(x + s, y), Offset(x, y + s), c, w); line(Offset(x, y + s), Offset(x + s, y + s), c, w)
                }
            }
            z(70f + 8f * t, 22f - 16f * t, 18f, 1f - t * t)
        }
        "party" -> {
            face(); arc(24f, 36f, 20f, 14f, 200f, 140f); arc(56f, 36f, 20f, 14f, 200f, 140f); drawArc(Color(0xFF6B1B00), 0f, 180f, true, Offset(32f, 46f), Size(36f, 30f))
            shape(54f, 0f, 40f, 24f, 78f, 26f, brush = vertical(0xFF7C4DFF, 0xFF00E5FF))
            val confetti = listOf(0xFFFF4081, 0xFF69F0AE, 0xFF40C4FF, 0xFFFFD740, 0xFFE040FB)
            confetti.forEachIndexed { i, c ->
                val p = (t + i * 0.2f) % 1f
                drawCircle(Color(c).copy(alpha = 1f - p), 3.5f, Offset(12f + i * 19f, 4f + 40f * p))
            }
        }
        "heart" -> scale(if (t < 0.3f) 1f + sin(t / 0.3f * PI).toFloat() * 0.13f else 1f, Offset(50f, 52f)) {
            drawPath(heartPath(50f, 52f, 96f), Brush.radialGradient(listOf(Color(0xFFFF8FAB), Color(0xFFFF1744), Color(0xFF9B0026)), Offset(34f, 30f), 75f))
            drawOval(Color.White.copy(alpha = 0.55f), Offset(23f, 30f), Size(20f, 12f))
        }
        "fire" -> {
            fun flame(s: Float, sway: Float, brush: Brush) = drawPath(Path().apply {
                moveTo(50f + sway, 94f - 90f * s)
                cubicTo(50f + 14f * s + sway, 94f - 60f * s, 50f + 44f * s, 94f - 52f * s, 50f + 36f * s, 94f - 26f * s)
                cubicTo(50f + 28f * s, 96f, 50f - 28f * s, 96f, 50f - 36f * s, 94f - 26f * s)
                cubicTo(50f - 42f * s, 94f - 50f * s, 50f - 20f * s, 94f - 46f * s, 50f - 18f * s, 94f - 66f * s)
                cubicTo(50f - 6f * s, 94f - 52f * s, 50f - 8f * s + sway, 94f - 70f * s, 50f + sway, 94f - 90f * s)
                close()
            }, brush)
            flame(1f, 5f * wave, vertical(0xFFFF3D00, 0xFFFF9100))
            flame(0.64f, -4f * wave, vertical(0xFFFF9100, 0xFFFFEA00))
            flame(0.34f, 2f * wave, vertical(0xFFFFF59D, 0xFFFFFFFF))
        }
        "star" -> rotate(8f * wave, Offset(50f, 52f)) {
            val points = FloatArray(20)
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) 46f else 21f
                val a = -PI / 2 + i * PI / 5
                points[i * 2] = 50f + r * cos(a).toFloat()
                points[i * 2 + 1] = 52f + r * sin(a).toFloat()
            }
            shape(*points, brush = vertical(0xFFFFF59D, 0xFFFFC107, 0xFFFF8F00))
            drawCircle(Color.White.copy(alpha = 0.6f), 5f, Offset(42f, 36f))
        }
        "bolt" -> scale(pulse, Offset(50f, 50f)) { shape(60f, 4f, 20f, 56f, 46f, 56f, 36f, 96f, 82f, 40f, 54f, 40f, 68f, 4f, brush = vertical(0xFFFFFF8D, 0xFFFFC400, 0xFFFF6D00)) }
        "clap" -> {
            val gap = 8f * abs(wave)
            listOf(-1f, 1f).forEach { side ->
                translate(side * gap, 0f) {
                    rotate(side * 20f, Offset(50f + side * 16f, 62f)) {
                        val left = 50f + side * 16f - 15f
                        listOf(0f, 10f, 20f).forEachIndexed { i, dx -> skin(left + dx, if (i == 1) 22f else 27f, 10f, 30f, 5f) }
                        skin(left, 42f, 30f, 40f, 13f)
                        skin(left + (if (side < 0f) 20f else -2f), 46f, 12f, 26f, 6f)
                        box(left + 2f, 80f, 26f, 14f)
                    }
                }
            }
            if (abs(wave) < 0.4f) listOf(-24f, 0f, 24f).forEach { line(Offset(50f + it * 0.6f, 18f), Offset(50f + it, 6f), Color(0xFFFFC400), 5f) }
        }
        "note" -> translate(0f, -5f * abs(wave)) {
            val brush = vertical(0xFF80D8FF, 0xFF7C4DFF, 0xFFD500F9)
            shape(36f, 24f, 82f, 12f, 82f, 28f, 36f, 40f, brush = brush)
            drawRect(brush, Offset(36f, 30f), Size(8f, 46f)); drawRect(brush, Offset(74f, 20f), Size(8f, 46f))
            drawOval(brush, Offset(16f, 66f), Size(30f, 24f)); drawOval(brush, Offset(54f, 56f), Size(30f, 24f))
        }
        "headphones" -> {
            arc(16f, 14f, 68f, 76f, 180f, 180f, Color(0xFFB0BEC5), 10f)
            listOf(8f, 66f).forEach { drawRoundRect(vertical(0xFF90A4AE, 0xFF263238), Offset(it, 48f - abs(wave) * 2f), Size(26f, 40f), CornerRadius(13f)) }
        }
        "vinyl" -> rotate(t * 360f, Offset(50f, 50f)) {
            ball(Color(0xFF5B5B66), Color(0xFF17171B), Color.Black)
            listOf(36f, 29f, 22f).forEach { drawCircle(Color.White.copy(alpha = 0.14f), it, Offset(50f, 50f), style = Stroke(1.5f)) }
            drawCircle(vertical(0xFFFF8A65, 0xFFE91E63), 15f, Offset(50f, 50f)); drawCircle(Color.White, 3.5f, Offset(50f, 50f))
            drawCircle(Color.White, 2.5f, Offset(50f, 40f))
        }
        "wave" -> listOf(0.0f, 0.22f, 0.44f, 0.66f, 0.88f).forEachIndexed { i, phase ->
            val h = 24f + 56f * abs(sin((t + phase) * 2 * PI).toFloat())
            drawRoundRect(vertical(0xFF64FFDA, 0xFF2979FF), Offset(9f + i * 18f, 50f - h / 2), Size(11f, h), CornerRadius(6f))
        }
        "moon" -> rotate(7f * wave, Offset(50f, 50f)) {
            val moon = Path().apply { moveTo(62f, 8f); cubicTo(2f, 8f, 2f, 92f, 62f, 92f); cubicTo(74f, 92f, 86f, 86f, 92f, 76f); cubicTo(40f, 82f, 28f, 26f, 62f, 8f); close() }
            drawPath(moon, vertical(0xFFFFFDE7, 0xFFFFD54F))
            drawCircle(Color.White, 3f + 2f * abs(wave), Offset(78f, 30f))
        }
        "crown" -> translate(0f, -3f * abs(wave)) {
            shape(10f, 30f, 32f, 52f, 50f, 14f, 68f, 52f, 90f, 30f, 82f, 80f, 18f, 80f, brush = vertical(0xFFFFF59D, 0xFFFFB300, 0xFFE65100))
            listOf(Offset(10f, 28f), Offset(50f, 12f), Offset(90f, 28f)).forEach { ball(Color.White, Color(0xFFFFD54F), Color(0xFFFF8F00), it, 7f) }
            drawCircle(Color(0xFFE91E63), 6f, Offset(50f, 66f))
        }
        "gem" -> scale(pulse, Offset(50f, 50f)) {
            shape(26f, 16f, 74f, 16f, 94f, 40f, 50f, 92f, 6f, 40f, brush = vertical(0xFFB2FFFF, 0xFF00B8D4, 0xFF304FFE))
            line(Offset(6f, 40f), Offset(94f, 40f), Color.White.copy(alpha = 0.6f), 2.5f)
            line(Offset(34f, 40f), Offset(50f, 92f), Color.White.copy(alpha = 0.4f), 2.5f)
            line(Offset(66f, 40f), Offset(50f, 92f), Color.White.copy(alpha = 0.4f), 2.5f)
        }
        else -> {
            // The Cadence mark: five bars of a rhythm inside a black pearl.
            ball(Color(0xFF6E6E76), Color(0xFF141416), Color.Black)
            listOf(20f, 38f, 52f, 34f, 18f).forEachIndexed { i, base ->
                val h = base * (0.8f + 0.2f * sin((t + i * 0.17f) * 2 * PI).toFloat())
                drawRoundRect(Color.White, Offset(23f + i * 12f, 50f - h / 2), Size(7f, h), CornerRadius(4f))
            }
        }
    }
}

@Composable
private fun loop(animate: Boolean): State<Float> =
    if (animate) rememberInfiniteTransition(label = "emoji").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "emoji")
    else remember { mutableFloatStateOf(0.25f) }

@Composable
fun Emoji(code: String, size: Dp = 28.dp, animate: Boolean = true, modifier: Modifier = Modifier) {
    if (!code.startsWith(":cd_")) {
        Text(code, modifier, fontSize = (size.value * 0.8f).sp)
        return
    }
    val name = code.removePrefix(":cd_").removeSuffix(":")
    val time = loop(animate)
    Canvas(modifier.size(size).semantics { contentDescription = name }) {
        val t = time.value
        scale(this.size.minDimension / 100f, Offset.Zero) { paint(name, t) }
    }
}

/**
 * Text with Cadence emoji drawn inline. A message of only emoji is shown large. Pass [maxLines]
 * for one-line previews and quotes: they stay small and are cut off like any other text.
 */
@Composable
fun EmojiText(
    text: String,
    style: TextStyle = LocalTextStyle.current,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    val codes = CODE.findAll(text).filter { it.value in cadenceEmoji }.toList()
    val look = if (color == Color.Unspecified) style else style.copy(color = color)
    if (codes.isEmpty()) {
        Text(text, modifier, style = look, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    if (maxLines == Int.MAX_VALUE && codes.size <= 3 && CODE.replace(text, "").isBlank()) {
        Row(modifier) { codes.forEach { BigEmoji(it.value, 72.dp, animate) } }
        return
    }
    // The room reserved in the line and the drawing inside it must agree at every font scale.
    val fontSize = if (look.fontSize.isSp) look.fontSize.value else 16f
    val side = (fontSize * 1.45f).sp
    val drawn = with(LocalDensity.current) { side.toDp() }
    val content = HashMap<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        var at = 0
        for (match in codes) {
            append(text.substring(at, match.range.first))
            val code = match.value
            appendInlineContent(code, code.removePrefix(":cd_").removeSuffix(":"))
            content[code] = InlineTextContent(Placeholder(side, side, PlaceholderVerticalAlign.TextCenter)) {
                Emoji(code, drawn, animate)
            }
            at = match.range.last + 1
        }
        append(text.substring(at))
    }
    Text(annotated, modifier, style = look, inlineContent = content, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
