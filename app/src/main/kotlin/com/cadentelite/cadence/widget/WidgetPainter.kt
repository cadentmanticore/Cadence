package com.cadentelite.cadence.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.WidgetTheme
import com.cadentelite.cadence.ui.resource

/** Draws one widget face. All sizes are in dp; the canvas is scaled to pixels once. */
internal class WidgetPainter(
    private val context: Context,
    private val settings: Settings,
    private val state: WidgetState,
    private val art: Bitmap?,
    wDp: Int,
    hDp: Int,
    private val density: Float,
) {
    private val w = wDp.toFloat()
    private val h = hDp.toFloat()
    private val bitmap = Bitmap.createBitmap((wDp * density).toInt(), (hDp * density).toInt(), Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap).also { it.scale(density, density) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val accent: Int
    private val background: Int
    private val text = textColor(settings)
    private val soft = ColorUtils.setAlphaComponent(text, 180)
    private val face: Typeface = settings.widgetFont.resource()?.let { ResourcesCompat.getFont(context, it) } ?: Typeface.DEFAULT
    private val size = settings.widgetTextScale

    init {
        val themeAccent = Color.HSVToColor(floatArrayOf(settings.accentHue, settings.accentSaturation.coerceAtLeast(0.35f), 1f))
        val artColor = art?.let { Palette.from(it).generate().let { p -> p.vibrantSwatch ?: p.dominantSwatch }?.rgb }
        accent = if (settings.widgetTheme == WidgetTheme.ARTWORK) artColor ?: themeAccent else themeAccent
        background = when (settings.widgetTheme) {
            WidgetTheme.ARTWORK -> ColorUtils.blendARGB(artColor ?: themeAccent, Color.BLACK, 0.68f)
            WidgetTheme.DARK -> 0xFF17171C.toInt()
            WidgetTheme.LIGHT -> 0xFFF5F4F8.toInt()
            WidgetTheme.ACCENT -> ColorUtils.blendARGB(themeAccent, Color.BLACK, 0.45f)
            WidgetTheme.GLASS -> 0xFF202028.toInt()
            WidgetTheme.BLACK -> Color.BLACK
        }
    }

    fun paint(kind: WidgetKind): Bitmap {
        card(if (kind == WidgetKind.ORB || kind == WidgetKind.RING) minOf(w, h) / 2 else settings.widgetCorner)
        val track = state.track
        val title = track?.title ?: "Cadence"
        val artist = track?.artist ?: "Tap to start listening"
        val top = h * ZONE_TOP
        val pad = 14f
        when (kind) {
            WidgetKind.NOW -> {
                val side = top - pad * 1.2f
                picture(RectF(pad, pad, pad + side, pad + side), side * 0.22f)
                val x = pad * 2 + side
                label(title, x, pad + side * 0.46f, 18f, 800, text, w - x - pad)
                label(artist, x, pad + side * 0.46f + 19f, 13f, 500, soft, w - x - pad)
                progress(pad, top - 2f, w - pad)
                transport()
            }
            WidgetKind.POSTER -> {
                label(if (state.playing) "NOW PLAYING" else "PAUSED", pad + 4, pad + 12, 10f, 800, accent, w - pad * 2)
                val big = (top * 0.36f).coerceIn(20f, 46f)
                label(title, pad + 3, top - big * 0.55f - 6, big, 900, text, w - pad * 2)
                label(artist, pad + 4, top - 2, 14f, 600, soft, w - pad * 2)
                transport()
            }
            WidgetKind.ARTCARD -> {
                picture(RectF(0f, 0f, w, h), settings.widgetCorner)
                paint.shader = LinearGradient(0f, h * 0.35f, 0f, h, 0, 0xE6000000.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRoundRect(RectF(0f, 0f, w, h), settings.widgetCorner, settings.widgetCorner, paint)
                paint.shader = null
                label(title, pad, h - pad - 17, 17f, 800, Color.WHITE, w - pad * 2)
                label(artist, pad, h - pad, 12f, 500, 0xCCFFFFFF.toInt(), w - pad * 2)
            }
            WidgetKind.ORB -> {
                val r = minOf(w, h) / 2
                picture(RectF(w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r), r)
                dot(w / 2, h / 2, r * 0.42f, ColorUtils.setAlphaComponent(accent, 235))
                playGlyph(w / 2, h / 2, r * 0.19f, on(accent))
            }
            WidgetKind.RING -> {
                val r = minOf(w, h) / 2 - 8
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = ColorUtils.setAlphaComponent(text, 40)
                canvas.drawCircle(w / 2, h / 2, r, paint)
                paint.color = accent
                canvas.drawArc(RectF(w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r), -90f, 360f * fraction(), false, paint)
                paint.style = Paint.Style.FILL
                picture(RectF(w / 2 - r + 11, h / 2 - r + 11, w / 2 + r - 11, h / 2 + r - 11), r)
                dot(w / 2, h / 2, r * 0.34f, 0xB3000000.toInt())
                playGlyph(w / 2, h / 2, r * 0.15f, Color.WHITE)
            }
            WidgetKind.BAR -> {
                val side = h - 18
                picture(RectF(9f, 9f, 9 + side, 9 + side), side * 0.3f)
                // Left 46% opens the app; the other three zones are the buttons.
                val x = side + 18
                label(title, x, h / 2 - 2, 14f, 800, text, w * 0.46f - x)
                label(artist, x, h / 2 + 15, 11f, 500, soft, w * 0.46f - x)
                val step = w * 0.54f / 3
                skipGlyph(w * 0.46f + step * 0.5f, h / 2, 8f, text, false)
                dot(w * 0.46f + step * 1.5f, h / 2, minOf(h * 0.36f, 24f), accent)
                playGlyph(w * 0.46f + step * 1.5f, h / 2, 9f, on(accent))
                skipGlyph(w * 0.46f + step * 2.5f, h / 2, 8f, text, true)
            }
            WidgetKind.UPNEXT -> {
                val half = h / 2
                val side = half - 18
                picture(RectF(pad, 12f, pad + side, 12 + side), 14f)
                label(title, pad * 2 + side, half / 2 + 2, 16f, 800, text, w - side - pad * 3)
                label(artist, pad * 2 + side, half / 2 + 19, 12f, 500, soft, w - side - pad * 3)
                paint.color = ColorUtils.setAlphaComponent(text, 30)
                canvas.drawRoundRect(RectF(8f, half + 4, w - 8, h - 8), 18f, 18f, paint)
                label("UP NEXT", pad + 6, half + half * 0.38f, 10f, 800, accent, w - pad * 2)
                label(state.next?.let { "${it.title}  ·  ${it.artist}" } ?: "End of queue", pad + 6, half + half * 0.38f + 20, 14f, 700, text, w - pad * 2 - 8)
            }
            WidgetKind.CLOCK -> {
                label(if (track == null) "Cadence" else "$title  ·  $artist", pad + 4, top - 6, 14f, 700, accent, w - pad * 2)
                transport()
            }
            WidgetKind.SHORTCUTS -> listOf("Search", "Liked", "Identify", "Together").forEachIndexed { i, name ->
                val cx = w / 8 + i * w / 4
                paint.color = ColorUtils.setAlphaComponent(if (i == 0) accent else text, if (i == 0) 255 else 28)
                canvas.drawRoundRect(RectF(cx - w / 8 + 5, 9f, cx + w / 8 - 5, h - 9), h * 0.3f, h * 0.3f, paint)
                paint.textAlign = Paint.Align.CENTER
                label(name, cx, h / 2 + 5, 13f, 800, if (i == 0) on(accent) else text, w / 4 - 16)
                paint.textAlign = Paint.Align.LEFT
            }
            WidgetKind.VINYL -> {
                val r = minOf(w, h) / 2 - 8
                dot(w / 2, h / 2, r, 0xFF0B0B0D.toInt())
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.7f
                paint.color = 0x33FFFFFF
                for (i in 1..5) canvas.drawCircle(w / 2, h / 2, r * (0.55f + i * 0.08f), paint)
                paint.style = Paint.Style.FILL
                picture(RectF(w / 2 - r * 0.52f, h / 2 - r * 0.52f, w / 2 + r * 0.52f, h / 2 + r * 0.52f), r)
                dot(w / 2, h / 2, 4f, 0xFF0B0B0D.toInt())
                // Left half likes, right half plays.
                dot(24f, h - 24, 17f, accent)
                label(if (state.liked) "♥" else "♡", 17.5f, h - 18, 18f, 800, on(accent), 20f)
                dot(w - 24, h - 24, 17f, accent)
                playGlyph(w - 24, h - 24, 7f, on(accent))
            }
        }
        return bitmap
    }

    private fun on(color: Int) = if (ColorUtils.calculateLuminance(color) > 0.45) Color.BLACK else Color.WHITE

    private fun card(corner: Float) {
        val alpha = (settings.widgetOpacity * (if (settings.widgetTheme == WidgetTheme.GLASS) 0.62f else 1f) * 255).toInt().coerceIn(0, 255)
        val top = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(background, accent, 0.14f), alpha)
        val bottom = ColorUtils.setAlphaComponent(background, alpha)
        paint.shader = LinearGradient(0f, 0f, w, h, top, bottom, Shader.TileMode.CLAMP)
        val circle = corner >= minOf(w, h) / 2
        val rect = if (circle) RectF(w / 2 - corner, h / 2 - corner, w / 2 + corner, h / 2 + corner) else RectF(0f, 0f, w, h)
        canvas.drawRoundRect(rect, corner, corner, paint)
        paint.shader = null
        if (settings.widgetTheme == WidgetTheme.GLASS) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.shader = LinearGradient(0f, 0f, w, h, 0x99FFFFFF.toInt(), 0x11FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(rect).apply { inset(0.6f, 0.6f) }, corner, corner, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
        }
    }

    private fun picture(rect: RectF, corner: Float) {
        val source = art
        if (source == null) {
            paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, accent, ColorUtils.blendARGB(accent, Color.BLACK, 0.6f), Shader.TileMode.CLAMP)
        } else {
            val scale = maxOf(rect.width() / source.width, rect.height() / source.height)
            paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(rect.centerX() - source.width * scale / 2, rect.centerY() - source.height * scale / 2)
                })
            }
        }
        paint.color = Color.BLACK
        canvas.drawRoundRect(rect, corner, corner, paint)
        paint.shader = null
    }

    private fun label(value: String, x: Float, y: Float, sp: Float, weight: Int, color: Int, width: Float) {
        if (width <= 8f) return
        paint.typeface = face
        paint.fontVariationSettings = "'wght' $weight"
        paint.textSize = sp * size
        paint.color = color
        paint.letterSpacing = if (sp >= 18f) -0.02f else 0f
        var shown = value
        if (paint.measureText(shown) > width) {
            val fits = paint.breakText(shown, true, width - paint.measureText("…"), null)
            shown = shown.take(fits).trimEnd() + "…"
        }
        canvas.drawText(shown, x, y, paint)
        paint.letterSpacing = 0f
    }

    private fun dot(x: Float, y: Float, r: Float, color: Int) {
        paint.color = color
        canvas.drawCircle(x, y, r, paint)
    }

    private fun playGlyph(x: Float, y: Float, r: Float, color: Int) {
        paint.color = color
        if (state.playing) {
            canvas.drawRoundRect(RectF(x - r, y - r, x - r * 0.3f, y + r), r * 0.2f, r * 0.2f, paint)
            canvas.drawRoundRect(RectF(x + r * 0.3f, y - r, x + r, y + r), r * 0.2f, r * 0.2f, paint)
        } else {
            canvas.drawPath(Path().apply { moveTo(x - r * 0.7f, y - r); lineTo(x + r, y); lineTo(x - r * 0.7f, y + r); close() }, paint)
        }
    }

    private fun skipGlyph(x: Float, y: Float, r: Float, color: Int, forward: Boolean) {
        paint.color = color
        val d = if (forward) 1f else -1f
        canvas.drawPath(Path().apply { moveTo(x - r * d, y - r); lineTo(x + r * 0.55f * d, y); lineTo(x - r * d, y + r); close() }, paint)
        canvas.drawRoundRect(RectF(x + r * 0.55f * d - 1.5f, y - r, x + r * 0.55f * d + 1.5f, y + r), 1.5f, 1.5f, paint)
    }

    /** Previous, play and next, centred in the three lower zones. */
    private fun transport() {
        val cy = h * ZONE_TOP + h * (1 - ZONE_TOP) / 2
        val r = minOf(h * (1 - ZONE_TOP) * 0.42f, 26f)
        skipGlyph(w / 6, cy, r * 0.36f, text, false)
        paint.color = accent
        canvas.drawRoundRect(RectF(w / 3 + 8, cy - r, w * 2 / 3 - 8, cy + r), r, r, paint)
        playGlyph(w / 2, cy, r * 0.4f, on(accent))
        skipGlyph(w * 5 / 6, cy, r * 0.36f, text, true)
    }

    private fun fraction() = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

    private fun progress(x0: Float, y: Float, x1: Float) {
        paint.color = ColorUtils.setAlphaComponent(text, 40)
        canvas.drawRoundRect(RectF(x0, y - 1.5f, x1, y + 1.5f), 2f, 2f, paint)
        paint.color = accent
        canvas.drawRoundRect(RectF(x0, y - 1.5f, x0 + (x1 - x0) * fraction(), y + 1.5f), 2f, 2f, paint)
    }

    companion object {
        /** Where the button row starts, matching the weights in the widget layouts. */
        const val ZONE_TOP = 0.62f

        fun textColor(s: Settings): Int = if (s.widgetTheme == WidgetTheme.LIGHT) 0xFF16141C.toInt() else Color.WHITE
    }
}
