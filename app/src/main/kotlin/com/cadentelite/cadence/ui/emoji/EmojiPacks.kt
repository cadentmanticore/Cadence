package com.cadentelite.cadence.ui.emoji

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

typealias EmojiArt = DrawScope.(t: Float) -> Unit

private fun wave(t: Float) = sin(t * 2 * PI).toFloat()
private fun beat(t: Float) = 1f + 0.09f * abs(wave(t))
private val MOUTH = Color(0xFF6B1B00)

private fun DrawScope.disc(color: Color, x: Float, y: Float, r: Float) = drawCircle(color, r, Offset(x, y))
private fun DrawScope.oval(color: Color, x: Float, y: Float, w: Float, h: Float) = drawOval(color, Offset(x, y), Size(w, h))
private fun DrawScope.box(brush: Brush, x: Float, y: Float, w: Float, h: Float, r: Float = 8f) = drawRoundRect(brush, Offset(x, y), Size(w, h), CornerRadius(r))
private fun DrawScope.smileMouth() = arc(30f, 40f, 40f, 34f, 25f, 130f)
private fun DrawScope.open(top: Float = 40f, w: Float = 46f) = drawArc(MOUTH, 0f, 180f, true, Offset(50f - w / 2, top - 20f), Size(w, 40f))
private fun DrawScope.happyEyes(y: Float = 34f) { arc(25f, y, 20f, 14f, 200f, 140f); arc(55f, y, 20f, 14f, 200f, 140f) }
private fun DrawScope.drop(x: Float, y: Float, alpha: Float = 1f) =
    drawOval(vertical(0xFFBDEBFF, 0xFF1E88E5), Offset(x - 6f, y), Size(12f, 17f), alpha = alpha.coerceIn(0f, 1f))

private fun DrawScope.spark(x: Float, y: Float, r: Float, color: Color) {
    shape(x, y - r, x + r * 0.28f, y - r * 0.28f, x + r, y, x + r * 0.28f, y + r * 0.28f, x, y + r, x - r * 0.28f, y + r * 0.28f, x - r, y, x - r * 0.28f, y - r * 0.28f, brush = Brush.verticalGradient(listOf(Color.White, color), y - r, y + r))
}

private fun DrawScope.heart(top: Long, bottom: Long, t: Float) = scale(beat(t), Offset(50f, 52f)) {
    drawPath(heartPath(50f, 52f, 86f), vertical(top, bottom))
    oval(Color.White.copy(alpha = 0.5f), 22f, 24f, 20f, 13f)
}

private fun DrawScope.animal(fur: Color, inner: Color, pointed: Boolean, t: Float) {
    if (pointed) {
        shape(10f, 46f, 18f, 8f + wave(t), 44f, 24f, brush = Brush.linearGradient(listOf(fur, fur)))
        shape(90f, 46f, 82f, 8f - wave(t), 56f, 24f, brush = Brush.linearGradient(listOf(fur, fur)))
    } else {
        disc(fur, 20f, 26f, 16f); disc(fur, 80f, 26f, 16f); disc(inner, 20f, 26f, 8f); disc(inner, 80f, 26f, 8f)
    }
    ball(fur, fur, fur.copy(red = fur.red * 0.7f, green = fur.green * 0.7f, blue = fur.blue * 0.7f), Offset(50f, 56f), 38f)
    disc(INK, 36f, 50f, 5.5f); disc(INK, 64f, 50f, 5.5f)
}

private fun DrawScope.thumb(down: Boolean, t: Float) {
    translate(0f, (if (down) 4f else -4f) * abs(wave(t))) {
        scale(1f, if (down) -1f else 1f, Offset(50f, 50f)) {
            box(vertical(0xFF7986CB, 0xFF303F9F), 8f, 46f, 20f, 44f)
            val palm = Path().apply {
                moveTo(32f, 48f); cubicTo(44f, 42f, 48f, 28f, 48f, 16f); cubicTo(48f, 4f, 66f, 6f, 66f, 20f)
                cubicTo(66f, 30f, 63f, 38f, 61f, 44f); lineTo(82f, 44f); cubicTo(96f, 44f, 96f, 58f, 86f, 59f)
                cubicTo(95f, 63f, 93f, 74f, 83f, 74f); cubicTo(89f, 80f, 85f, 89f, 74f, 89f); lineTo(48f, 89f); lineTo(32f, 84f); close()
            }
            drawPath(palm, vertical(0xFFFFE082, 0xFFF59E0B))
            drawPath(palm, Color(0xFF9A4A08), style = Stroke(3f))
            listOf(59f, 74f).forEach { line(Offset(66f, it), Offset(86f, it), Color(0x999A4A08), 3f) }
        }
    }
}

private fun DrawScope.note(x: Float, y: Float, color: Color) {
    drawRect(color, Offset(x + 9f, y - 28f), Size(5f, 30f))
    oval(color, x - 4f, y - 6f, 18f, 14f)
    line(Offset(x + 12f, y - 27f), Offset(x + 24f, y - 18f), color, 6f)
}

/** Name to drawing. Grouped below in [emojiPacks]. */
val extraEmoji: Map<String, EmojiArt> = linkedMapOf<String, EmojiArt>(
    "grin" to { t -> face(); eyes(36f); translate(0f, wave(t)) { open(56f, 52f); box(vertical(0xFFFFFFFF, 0xFFE0E0E0), 30f, 56f, 40f, 9f, 3f) } },
    "rofl" to { t -> rotate(14f * wave(t), Offset(50f, 50f)) { face(); happyEyes(); open(55f, 54f); drop(12f, 40f + 8f * t); drop(88f, 40f + 8f * t) } },
    "kiss" to { t -> face(); happyEyes(); oval(Color(0xFFC2185B), 43f, 58f, 14f, 16f); translate(8f * t, -14f * t) { drawPath(heartPath(70f, 62f, 20f), Color(0xFFFF2D6A), alpha = 1f - t) } },
    "tongue" to { t -> face(); drawOval(INK, Offset(29f, 30f), Size(12f, 16f)); happyEyesRight(); open(57f, 40f); box(vertical(0xFFFF8A95, 0xFFE53950), 40f, 66f, 20f, 16f + 5f * abs(wave(t)), 10f) },
    "nerd" to { t -> face(); listOf(34f, 66f).forEach { drawCircle(Color.White.copy(alpha = 0.6f), 14f, Offset(it, 42f)); drawCircle(INK, 14f, Offset(it, 42f), style = Stroke(4f)); disc(INK, it + 2f * wave(t), 43f, 5f) }; line(Offset(47f, 40f), Offset(53f, 40f), width = 4f); smileMouth(); box(vertical(0xFFFFFFFF, 0xFFDDDDDD), 43f, 72f, 14f, 9f, 2f) },
    "angel" to { t -> face(); happyEyes(40f); smileMouth(); drawOval(Color(0xFFFFE57F), Offset(26f, 1f + 2f * wave(t)), Size(48f, 13f), style = Stroke(5f)) },
    "devil" to { t -> shape(10f, 34f, 12f, 4f, 34f, 16f, brush = vertical(0xFFCE93D8, 0xFF6A1B9A)); shape(90f, 34f, 88f, 4f, 66f, 16f, brush = vertical(0xFFCE93D8, 0xFF6A1B9A)); ball(Color(0xFFE1A6F0), Color(0xFF9C27B0), Color(0xFF4A0E63)); line(Offset(26f, 34f), Offset(43f, 42f)); line(Offset(74f, 34f), Offset(57f, 42f)); eyes(47f); arc(30f, 44f + wave(t), 40f, 30f, 25f, 130f) },
    "money" to { t -> face(); listOf(34f, 66f).forEach { disc(Color(0xFF2E7D32), it, 40f, 12f * beat(t)); line(Offset(it, 33f), Offset(it, 47f), Color.White, 3f); arc(it - 5f, 34f, 10f, 6f, 30f, 270f, Color.White, 3f); arc(it - 5f, 40f, 10f, 6f, 210f, 270f, Color.White, 3f) }; open(59f, 38f) },
    "shush" to { t -> face(); eyes(38f); arc(36f, 60f, 28f, 10f, 20f, 140f); translate(0f, wave(t)) { skin(43f, 52f, 14f, 36f, 7f); skin(34f, 74f, 32f, 22f, 10f); line(Offset(46f, 60f), Offset(54f, 60f), Color(0x669A4A08), 2f) } },
    "shock" to { t -> translate(2f * sin(t * 14 * PI).toFloat(), 0f) { face(); listOf(34f, 66f).forEach { disc(Color.White, it, 40f, 12f); disc(INK, it, 40f, 4f) }; oval(MOUTH, 36f, 56f, 28f, 30f) } },
    "mindblown" to { t -> val boom = abs(sin(t * PI).toFloat()); ball(Color(0xFFFFF3A8), Color(0xFFFFC928), Color(0xFFE5780A), Offset(50f, 60f), 36f); disc(Color.White, 38f, 56f, 8f); disc(Color.White, 62f, 56f, 8f); disc(INK, 38f, 56f, 3.5f); disc(INK, 62f, 56f, 3.5f); oval(MOUTH, 41f, 69f, 18f, 20f); scale(0.85f + 0.25f * boom, Offset(50f, 26f)) { listOf(Offset(28f, 24f), Offset(50f, 13f), Offset(72f, 24f), Offset(41f, 24f), Offset(60f, 24f)).forEach { drawCircle(Color(0xFFFF7043), 13f, it) }; disc(Color(0xFFFFB300), 50f, 22f, 12f); spark(50f, 20f, 13f, Color(0xFFFFEB3B)) } },
    "melt" to { t -> val drip = 6f * abs(sin(t * PI).toFloat()); oval(Color(0xFFF59E0B), 4f - drip, 80f, 92f + 2f * drip, 18f); drawPath(Path().apply { moveTo(16f, 46f); cubicTo(16f, -2f, 84f, -2f, 84f, 46f); cubicTo(84f, 66f, 78f, 70f + drip, 80f, 82f); cubicTo(80f, 94f, 66f, 94f, 66f, 82f); cubicTo(66f, 76f, 56f, 76f, 54f, 86f + drip); cubicTo(52f, 96f, 38f, 96f, 36f, 86f); cubicTo(34f, 72f, 16f, 80f, 16f, 46f); close() }, vertical(0xFFFFF3A8, 0xFFF59E0B)); disc(INK, 36f, 38f, 6f); disc(INK, 65f, 46f, 6f); arc(30f, 42f, 42f, 24f, 35f, 110f) },
    "pleading" to { t -> face(); listOf(33f, 67f).forEach { disc(INK, it, 46f, 13f); disc(Color.White, it - 4f, 41f, 4.5f + wave(t)); disc(Color.White, it + 4f, 50f, 2.5f) }; line(Offset(20f, 28f), Offset(38f, 22f)); line(Offset(80f, 28f), Offset(62f, 22f)); arc(40f, 70f, 20f, 10f, 200f, 140f) },
    "sob" to { t -> face(); happyEyes(36f); oval(MOUTH, 36f, 58f, 28f, 22f); listOf(30f, 70f).forEach { box(vertical(0xFFBDEBFF, 0xFF1E88E5), it - 7f, 44f, 14f, 46f, 7f); drop(it, 70f + 18f * t, 1f - t) } },
    "hot" to { t -> ball(Color(0xFFFFCCBC), Color(0xFFFF7043), Color(0xFFBF360C)); happyEyes(); open(60f, 36f); box(vertical(0xFFFF8A95, 0xFFE53950), 42f, 68f, 16f, 18f, 8f); drop(14f, 18f + 30f * t, 1f - t); drop(86f, 18f + 30f * t, 1f - t) },
    "cold" to { t -> translate(1.8f * sin(t * 16 * PI).toFloat(), 0f) { ball(Color(0xFFE1F5FE), Color(0xFF64B5F6), Color(0xFF1565C0)); eyes(40f); box(vertical(0xFFFFFFFF, 0xFFE0E0E0), 30f, 60f, 40f, 16f, 6f); (38..62 step 8).forEach { line(Offset(it.toFloat(), 61f), Offset(it.toFloat(), 75f), Color(0xFF90A4AE), 2f) } } },
    "sick" to { t -> ball(Color(0xFFDCEDC8), Color(0xFF9CCC65), Color(0xFF558B2F)); line(Offset(26f, 36f), Offset(44f, 42f)); line(Offset(26f, 48f), Offset(44f, 42f)); line(Offset(74f, 36f), Offset(56f, 42f)); line(Offset(74f, 48f), Offset(56f, 42f)); arc(34f + 3f * wave(t), 62f, 32f, 18f, 200f, 140f) },
    "sleepy" to { t -> face(); arc(25f, 36f, 20f, 10f, 20f, 140f); arc(55f, 36f, 20f, 10f, 20f, 140f); val breath = abs(sin(t * PI).toFloat()); oval(MOUTH, 43f, 60f, 14f, 10f + 8f * breath); disc(Color(0xAA81D4FA), 66f, 62f, 6f + 9f * breath) },
    "meh" to { t -> face(); eyes(40f); line(Offset(34f, 66f), Offset(66f, 66f + 3f * wave(t))) },
    "smirk" to { t -> face(); line(Offset(27f, 32f), Offset(44f, 34f)); line(Offset(73f, 27f - 3f * abs(wave(t))), Offset(56f, 33f)); disc(INK, 38f, 42f, 6f); disc(INK, 67f, 42f, 6f); arc(34f, 46f, 40f, 24f, 20f, 100f) },
    "yum" to { t -> face(); happyEyes(); smileMouth(); oval(Color(0xFFE53950), 54f + 4f * wave(t), 66f, 16f, 14f) },
    "dizzy" to { t -> face(); listOf(34f, 66f).forEach { x -> rotate(360f * t, Offset(x, 41f)) { arc(x - 11f, 30f, 22f, 22f, 0f, 280f, stroke = 4f); arc(x - 5f, 36f, 10f, 10f, 180f, 260f, stroke = 4f) } }; arc(36f, 62f, 28f, 14f, 190f, 160f) },
    "salute" to { t -> face(); eyes(47f); smileMouth(); rotate(-26f + 4f * wave(t), Offset(24f, 30f)) { skin(0f, 23f, 52f, 14f, 7f); listOf(27.5f, 32f).forEach { line(Offset(34f, it), Offset(49f, it), Color(0x999A4A08), 2f) } } },
    "hug" to { t -> face(); happyEyes(); smileMouth(); val squeeze = 5f * abs(wave(t)); listOf(-1f, 1f).forEach { side -> val x = 50f + side * (31f - squeeze); rotate(side * 24f, Offset(x, 76f)) { listOf(-9f, 0f, 9f).forEach { skin(x + it - 5f, 60f, 10f, 20f, 5f) }; skin(x - 15f, 70f, 30f, 22f, 10f) } } },

    "purpleheart" to { t -> heart(0xFFD1A3FF, 0xFF6200EA, t) },
    "blueheart" to { t -> heart(0xFF90CAF9, 0xFF1565C0, t) },
    "greenheart" to { t -> heart(0xFFB9F6CA, 0xFF00A152, t) },
    "blackheart" to { t -> heart(0xFF777781, 0xFF0B0B0D, t) },
    "brokenheart" to { t -> val gap = 3f + 3f * abs(wave(t)); translate(-gap, 0f) { rotate(-7f) { drawPath(heartPath(50f, 52f, 80f), vertical(0xFFFF6B7A, 0xFFB00020)) } }; line(Offset(52f, 26f), Offset(42f, 48f), Color.Black.copy(alpha = 0.8f), 5f); line(Offset(42f, 48f), Offset(58f, 62f), Color.Black.copy(alpha = 0.8f), 5f); line(Offset(58f, 62f), Offset(48f + gap, 86f), Color.Black.copy(alpha = 0.8f), 5f) },
    "sparkles" to { t -> spark(40f, 52f, 34f * beat(t), Color(0xFFFFC107)); spark(76f, 24f, 16f * (1.1f - 0.3f * abs(wave(t))), Color(0xFFFF8A65)); spark(74f, 76f, 13f * beat((t + 0.5f) % 1f), Color(0xFF40C4FF)) },
    "hundred" to { t -> rotate(-12f + 3f * wave(t), Offset(50f, 50f)) { val red = Color(0xFFFF1744); line(Offset(12f, 30f), Offset(12f, 66f), red, 9f); drawOval(red, Offset(24f, 30f), Size(24f, 36f), style = Stroke(8f)); drawOval(red, Offset(60f, 30f), Size(24f, 36f), style = Stroke(8f)); line(Offset(10f, 77f), Offset(88f, 74f), red, 6f); line(Offset(18f, 88f), Offset(80f, 85f), red, 6f) } },

    "thumbsup" to { t -> thumb(false, t) },
    "thumbsdown" to { t -> thumb(true, t) },
    "eyes" to { t -> val look = 8f * wave(t); listOf(27f, 73f).forEach { oval(Color.White, it - 21f, 22f, 42f, 56f); disc(INK, it + look, 54f, 12f); disc(Color.White, it + look - 4f, 49f, 4f) } },
    "ghost" to { t -> translate(0f, 5f * wave(t)) { drawPath(Path().apply { moveTo(18f, 90f); lineTo(18f, 46f); cubicTo(18f, -2f, 82f, -2f, 82f, 46f); lineTo(82f, 90f); lineTo(70f, 80f); lineTo(60f, 90f); lineTo(50f, 80f); lineTo(40f, 90f); lineTo(30f, 80f); close() }, vertical(0xFFFFFFFF, 0xFFB3C5D1)); oval(INK, 34f, 36f, 11f, 16f); oval(INK, 55f, 36f, 11f, 16f); oval(MOUTH, 42f, 58f, 16f, 12f) } },
    "skull" to { t -> val bone = vertical(0xFFFFFFFF, 0xFFBDBDBD); box(bone, 32f, 60f + 3f * abs(wave(t)), 36f, 26f, 8f); ball(Color.White, Color(0xFFE0E0E0), Color(0xFF9E9E9E), Offset(50f, 40f), 34f); disc(INK, 37f, 44f, 10f); disc(INK, 63f, 44f, 10f); shape(50f, 54f, 44f, 66f, 56f, 66f, brush = Brush.linearGradient(listOf(INK, INK))) },
    "alien" to { t -> scale(1f, beat(t), Offset(50f, 90f)) { drawPath(Path().apply { moveTo(50f, 94f); cubicTo(16f, 70f, 2f, 8f, 50f, 8f); cubicTo(98f, 8f, 84f, 70f, 50f, 94f); close() }, vertical(0xFFCCFF90, 0xFF33691E)) }; rotate(28f, Offset(33f, 46f)) { oval(INK, 24f, 34f, 18f, 27f) }; rotate(-28f, Offset(67f, 46f)) { oval(INK, 58f, 34f, 18f, 27f) } },
    "robot" to { t -> line(Offset(50f, 6f), Offset(50f, 22f), Color(0xFF90A4AE), 5f); disc(if (t < 0.5f) Color(0xFFFF5252) else Color(0xFF7F1D1D), 50f, 8f, 7f); box(vertical(0xFFECEFF1, 0xFF607D8B), 14f, 22f, 72f, 66f, 18f); listOf(34f, 66f).forEach { disc(Color(0xFF00E5FF), it, 48f, 9f * beat(t)) }; box(vertical(0xFF263238, 0xFF000000), 30f, 66f, 40f, 12f, 4f) },
    "cat" to { t -> animal(Color(0xFFFFB74D), Color(0xFFFF8A80), true, t); shape(45f, 62f, 55f, 62f, 50f, 68f, brush = vertical(0xFFFF8A95, 0xFFE91E63)); listOf(-1f, 1f).forEach { d -> line(Offset(50f + d * 14f, 66f), Offset(50f + d * 44f, 60f + 2f * wave(t)), Color(0x88000000), 2f); line(Offset(50f + d * 14f, 71f), Offset(50f + d * 44f, 74f), Color(0x88000000), 2f) } },
    "bear" to { t -> animal(Color(0xFFA1887F), Color(0xFFD7CCC8), false, t); oval(Color(0xFFEFEBE9), 36f, 58f, 28f, 22f); oval(INK, 44f, 60f, 12f, 8f); arc(42f, 64f, 16f, 10f, 20f, 140f, stroke = 3f) },
    "panda" to { t -> disc(INK, 20f, 26f, 16f); disc(INK, 80f, 26f, 16f); ball(Color.White, Color(0xFFF5F5F5), Color(0xFFBDBDBD), Offset(50f, 56f), 38f); oval(INK, 24f, 38f, 20f, 24f); oval(INK, 56f, 38f, 20f, 24f); disc(Color.White, 36f, 49f + wave(t), 4f); disc(Color.White, 64f, 49f + wave(t), 4f); oval(INK, 44f, 64f, 12f, 8f) },

    "rocket" to { t -> translate(3f * wave(t), -3f * abs(wave(t))) { rotate(45f, Offset(50f, 50f)) { drawPath(Path().apply { moveTo(50f, 66f); lineTo(42f, 92f + 6f * abs(sin(t * 8 * PI).toFloat())); lineTo(58f, 72f); close() }, vertical(0xFFFFEB3B, 0xFFFF3D00)); shape(32f, 54f, 18f, 76f, 38f, 68f, brush = vertical(0xFFFF8A80, 0xFFD50000)); shape(68f, 54f, 82f, 76f, 62f, 68f, brush = vertical(0xFFFF8A80, 0xFFD50000)); drawPath(Path().apply { moveTo(50f, 4f); cubicTo(80f, 24f, 70f, 58f, 64f, 70f); lineTo(36f, 70f); cubicTo(30f, 58f, 20f, 24f, 50f, 4f); close() }, vertical(0xFFFFFFFF, 0xFFB0BEC5)); disc(Color(0xFF29B6F6), 50f, 38f, 9f) } } },
    "trophy" to { t -> val gold = vertical(0xFFFFF59D, 0xFFFFB300, 0xFFE65100); arc(10f, 16f, 30f, 32f, 90f, 180f, Color(0xFFFFB300), 7f); arc(60f, 16f, 30f, 32f, 270f, 180f, Color(0xFFFFB300), 7f); drawPath(Path().apply { moveTo(24f, 10f); lineTo(76f, 10f); cubicTo(76f, 72f, 24f, 72f, 24f, 10f); close() }, gold); box(gold, 44f, 54f, 12f, 24f, 2f); box(vertical(0xFF8D6E63, 0xFF3E2723), 28f, 76f, 44f, 16f, 4f); spark(34f + 30f * t, 26f, 8f, Color.White) },
    "mic" to { t -> line(Offset(50f, 66f), Offset(50f, 88f), Color(0xFF90A4AE), 6f); line(Offset(34f, 90f), Offset(66f, 90f), Color(0xFF90A4AE), 7f); arc(24f, 28f, 52f, 40f, 0f, 180f, Color(0xFF90A4AE), 6f); box(vertical(0xFFFF8A80, 0xFFC51162), 34f, 6f, 32f, 52f, 16f); listOf(20f, 30f, 40f).forEach { line(Offset(40f, it), Offset(60f, it), Color.White.copy(alpha = 0.3f + 0.6f * abs(wave(t))), 3f) } },
    "guitar" to { t -> rotate(40f + 4f * wave(t), Offset(50f, 50f)) { box(vertical(0xFF6D4C41, 0xFF3E2723), 45f, 0f, 10f, 46f, 3f); disc(Color(0xFFEF6C00), 50f, 50f, 17f); disc(Color(0xFFEF6C00), 50f, 72f, 24f); disc(Color(0xFF3E2723), 50f, 62f, 8f); box(vertical(0xFF3E2723, 0xFF1B0F0A), 39f, 80f, 22f, 6f, 2f) } },
    "drum" to { t -> oval(Color(0xFF880E4F), 14f, 64f, 72f, 26f); box(vertical(0xFFFF4081, 0xFFAD1457), 14f, 44f, 72f, 34f, 2f); oval(Color(0xFFFAFAFA), 14f, 32f, 72f, 26f); (22..78 step 14).forEach { line(Offset(it.toFloat(), 58f), Offset(it + 7f, 76f), Color(0xFFFFD54F), 3f) }; rotate(-20f * abs(wave(t)), Offset(8f, 20f)) { line(Offset(8f, 20f), Offset(44f, 42f), Color(0xFFD7A86E), 6f) }; rotate(20f * abs(wave((t + 0.5f) % 1f)), Offset(92f, 20f)) { line(Offset(92f, 20f), Offset(56f, 42f), Color(0xFFD7A86E), 6f) } },
    "speaker" to { t -> box(vertical(0xFF546E7A, 0xFF102027), 20f, 6f, 60f, 88f, 14f); disc(Color(0xFF263238), 50f, 28f, 10f); scale(beat(t), Offset(50f, 64f)) { disc(Color(0xFF000000), 50f, 64f, 21f); drawCircle(Color(0xFF00E5FF), 21f, Offset(50f, 64f), style = Stroke(3f)); disc(Color(0xFF455A64), 50f, 64f, 8f) } },
    "notes" to { t -> translate(0f, -6f * abs(wave(t))) { note(18f, 74f, Color(0xFFFF4081)) }; translate(0f, -6f * abs(wave((t + 0.3f) % 1f))) { note(44f, 52f, Color(0xFF7C4DFF)) }; translate(0f, -6f * abs(wave((t + 0.6f) % 1f))) { note(66f, 82f, Color(0xFF00B0FF)) } },
    "equalizer" to { t -> (0 until 6).forEach { i -> val h = 18f + 68f * abs(sin((t * (1 + i % 3) + i * 0.19f) * PI)).toFloat(); box(vertical(0xFFFF4081, 0xFF7C4DFF, 0xFF00B0FF), 8f + i * 14.5f, 92f - h, 10f, h, 4f) } },
    "radio" to { t -> line(Offset(24f, 34f), Offset(76f, 8f), Color(0xFF90A4AE), 4f); box(vertical(0xFFFFAB91, 0xFFBF360C), 8f, 34f, 84f, 56f, 12f); disc(Color(0xFF3E2723), 32f, 62f, 18f); disc(Color(0xFF8D6E63), 32f, 62f, 6f * beat(t)); box(vertical(0xFFFFF8E1, 0xFFFFE082), 56f, 46f, 28f, 14f, 3f); line(Offset(60f + 20f * t, 47f), Offset(60f + 20f * t, 59f), Color(0xFFD50000), 2.5f); disc(Color(0xFF3E2723), 62f, 76f, 6f); disc(Color(0xFF3E2723), 78f, 76f, 6f) },

    "sun" to { t -> rotate(45f * t, Offset(50f, 50f)) { repeat(8) { i -> val a = i * PI / 4; line(Offset(50f + 32f * cos(a).toFloat(), 50f + 32f * sin(a).toFloat()), Offset(50f + 45f * cos(a).toFloat(), 50f + 45f * sin(a).toFloat()), Color(0xFFFFB300), 8f) } }; ball(Color(0xFFFFFDE7), Color(0xFFFFD54F), Color(0xFFFF8F00), radius = 25f) },
    "rain" to { t -> val cloud = vertical(0xFFECEFF1, 0xFF78909C); disc(Color(0xFFB0BEC5), 32f, 40f, 19f); disc(Color(0xFFCFD8DC), 56f, 30f, 24f); box(cloud, 14f, 34f, 72f, 26f, 13f); listOf(28f, 50f, 72f).forEachIndexed { i, x -> drop(x, 62f + 18f * ((t + i * 0.33f) % 1f), 1f - ((t + i * 0.33f) % 1f) * 0.8f) } },
    "rainbow" to { t -> listOf(0xFFFF1744, 0xFFFF9100, 0xFFFFEA00, 0xFF00E676, 0xFF00B0FF, 0xFF651FFF).forEachIndexed { i, c -> arc(6f + i * 6f, 24f + i * 6f, 88f - i * 12f, 100f - i * 12f, 180f, 180f, Color(c), 6.5f) }; spark(78f, 20f, 9f * abs(wave(t)) + 3f, Color(0xFFFFC107)) },
    "gift" to { t -> val red = vertical(0xFFFF5252, 0xFFB71C1C); val gold = vertical(0xFFFFF59D, 0xFFFFB300); box(red, 16f, 46f, 68f, 46f, 6f); translate(0f, -5f * abs(wave(t))) { box(red, 10f, 30f, 80f, 18f, 5f); drawOval(Color(0xFFFFC107), Offset(28f, 12f), Size(22f, 18f), style = Stroke(6f)); drawOval(Color(0xFFFFC107), Offset(50f, 12f), Size(22f, 18f), style = Stroke(6f)) }; box(gold, 44f, 46f, 12f, 46f, 0f) },
    "cake" to { t -> box(vertical(0xFFF8BBD0, 0xFFC2185B), 14f, 54f, 72f, 38f, 10f); box(vertical(0xFFFFFFFF, 0xFFF5F5F5), 14f, 50f, 72f, 14f, 7f); listOf(32f, 50f, 68f).forEachIndexed { i, x -> box(vertical(0xFF81D4FA, 0xFF0288D1), x - 3f, 30f, 6f, 22f, 2f); val f = abs(wave((t + i * 0.27f) % 1f)); oval(Color(0xFFFFB300), x - 5f, 14f - 3f * f, 10f, 15f + 3f * f) } },
    "coffee" to { t -> arc(62f, 50f, 28f, 26f, 270f, 180f, Color(0xFFECEFF1), 8f); box(vertical(0xFFFFFFFF, 0xFFB0BEC5), 16f, 44f, 58f, 46f, 14f); oval(Color(0xFF4E342E), 22f, 40f, 46f, 12f); listOf(32f, 46f, 60f).forEach { x -> arc(x - 6f + 3f * wave(t), 12f, 12f, 26f - 8f * t, 90f, 180f, Color.White.copy(alpha = (1f - t) * 0.8f), 4f) } },
    "pizza" to { t -> rotate(8f * wave(t), Offset(50f, 50f)) { shape(8f, 24f, 92f, 24f, 50f, 94f, brush = vertical(0xFFFFE082, 0xFFFFB300)); box(vertical(0xFFD7A86E, 0xFF8D5524), 6f, 12f, 88f, 18f, 9f); disc(Color(0xFFD32F2F), 36f, 42f, 8f); disc(Color(0xFFD32F2F), 64f, 44f, 8f); disc(Color(0xFFD32F2F), 50f, 66f, 8f) } },
    "check" to { t -> scale(beat(t), Offset(50f, 50f)) { ball(Color(0xFFB9F6CA), Color(0xFF00C853), Color(0xFF00701A)); line(Offset(28f, 52f), Offset(44f, 68f), Color.White, 11f); line(Offset(44f, 68f), Offset(74f, 34f), Color.White, 11f) } },
    "cross" to { t -> rotate(5f * wave(t), Offset(50f, 50f)) { ball(Color(0xFFFF8A80), Color(0xFFE53935), Color(0xFF8E0000)); line(Offset(33f, 33f), Offset(67f, 67f), Color.White, 11f); line(Offset(67f, 33f), Offset(33f, 67f), Color.White, 11f) } },
)

private fun DrawScope.happyEyesRight() = arc(55f, 34f, 20f, 14f, 200f, 140f)

/** Picker tabs, in the order shown. */
val emojiPacks: List<Pair<String, List<String>>> by lazy {
    fun codes(vararg names: String) = names.map { ":cd_$it:" }
    val extra = extraEmoji.keys.toList()
    fun range(from: String, to: String) = extra.subList(extra.indexOf(from), extra.indexOf(to) + 1).map { ":cd_$it:" }
    listOf(
        "Faces" to codes("smile", "joy", "wink", "love", "cool", "wow", "cry", "angry", "think", "sleep", "party") + range("grin", "hug"),
        "Hearts" to codes("heart") + range("purpleheart", "hundred") + codes("fire", "star", "bolt"),
        "Characters" to range("thumbsup", "panda") + codes("clap"),
        "Music" to codes("note", "headphones", "vinyl", "wave", "logo") + range("mic", "radio") + range("guitar", "drum"),
        "Things" to codes("moon", "crown", "gem") + range("rocket", "trophy") + range("sun", "cross"),
    ).map { it.first to it.second.distinct() }
}
