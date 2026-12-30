package com.cadentelite.cadence.widget

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.widget.RemoteViews
import androidx.palette.graphics.Palette
import com.cadentelite.cadence.MainActivity
import com.cadentelite.cadence.R
import com.cadentelite.cadence.graph
import com.cadentelite.cadence.settings.CustomWidget
import com.cadentelite.cadence.settings.WidgetElement
import com.cadentelite.cadence.settings.WidgetFill
import com.cadentelite.cadence.settings.WidgetPart
import com.cadentelite.cadence.ui.resource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Draws a user made design. The studio preview and the home screen use this same function. */
object CustomWidgetPainter {
    fun paint(context: Context, design: CustomWidget, state: WidgetState, art: Bitmap?, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val frame = RectF(0f, 0f, w, h)
        val radius = design.corner.coerceIn(0f, 0.5f) * minOf(w, h)
        canvas.clipPath(Path().apply { addRoundRect(frame, radius, radius, Path.Direction.CW) })
        val alpha = (design.opacity.coerceIn(0f, 1f) * 255).toInt()

        fun cover(source: Bitmap, into: RectF) {
            val scale = maxOf(into.width() / source.width, into.height() / source.height)
            val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            shader.setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(into.centerX() - source.width * scale / 2, into.centerY() - source.height * scale / 2)
            })
            paint.shader = shader
        }

        paint.alpha = alpha
        when (design.fill) {
            WidgetFill.CLEAR -> Unit
            WidgetFill.SOLID -> {
                paint.color = design.color.toInt()
                paint.alpha = alpha
                canvas.drawRect(frame, paint)
            }
            WidgetFill.GRADIENT, WidgetFill.PALETTE -> {
                var from = design.color.toInt()
                var to = design.color2.toInt()
                if (design.fill == WidgetFill.PALETTE && art != null) {
                    val palette = Palette.from(art).generate()
                    from = palette.getDarkVibrantColor(palette.getDarkMutedColor(from))
                    to = palette.getDarkMutedColor(to)
                }
                paint.shader = LinearGradient(0f, 0f, w, h, from, to, Shader.TileMode.CLAMP)
                canvas.drawRect(frame, paint)
                paint.shader = null
            }
            WidgetFill.ARTWORK -> {
                if (art != null) {
                    // Downscaling then stretching gives a cheap, smooth blur.
                    cover(Bitmap.createScaledBitmap(art, 24, 24, true), frame)
                    canvas.drawRect(frame, paint)
                    paint.shader = null
                } else {
                    paint.color = design.color.toInt()
                    canvas.drawRect(frame, paint)
                }
                paint.color = android.graphics.Color.argb((design.dim.coerceIn(0f, 1f) * alpha).toInt(), 0, 0, 0)
                canvas.drawRect(frame, paint)
            }
        }

        val font = context.graph.settings.value.widgetFont.resource()
        val face = font?.let { runCatching { context.resources.getFont(it) }.getOrNull() } ?: Typeface.DEFAULT
        val bold = Typeface.create(face, Typeface.BOLD)

        fun text(value: String, e: WidgetElement, typeface: Typeface, color: Int) {
            paint.reset()
            paint.isAntiAlias = true
            paint.typeface = typeface
            paint.textSize = e.size * h
            paint.color = color
            paint.textAlign = Paint.Align.CENTER
            val room = 2 * minOf(e.x, 1 - e.x) * w - 8
            var shown = value
            if (paint.measureText(shown) > room) {
                val fit = paint.breakText(value, true, (room - paint.measureText("…")).coerceAtLeast(0f), null)
                shown = value.take(fit) + "…"
            }
            canvas.drawText(shown, e.x * w, e.y * h - (paint.ascent() + paint.descent()) / 2, paint)
        }

        fun icon(res: Int, e: WidgetElement, color: Int) {
            val drawable = context.getDrawable(res)?.mutate() ?: return
            val half = (e.size * h / 2).toInt()
            drawable.setBounds((e.x * w).toInt() - half, (e.y * h).toInt() - half, (e.x * w).toInt() + half, (e.y * h).toInt() + half)
            drawable.setTint(color)
            drawable.draw(canvas)
        }

        val ink = design.ink.toInt()
        val accent = design.accent.toInt()
        design.elements.forEach { e ->
            val size = e.size * h
            val cx = e.x * w
            val cy = e.y * h
            when (e.part) {
                WidgetPart.ART -> {
                    val box = RectF(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
                    paint.reset()
                    paint.isAntiAlias = true
                    paint.isFilterBitmap = true
                    if (art != null) cover(art, box) else paint.color = accent
                    canvas.drawRoundRect(box, size * design.corner, size * design.corner, paint)
                    paint.shader = null
                }
                WidgetPart.TITLE -> text(state.track?.title ?: "Nothing playing", e, bold, ink)
                WidgetPart.ARTIST -> text(state.track?.artist ?: "Tap to open Cadence", e, face, (ink and 0x00FFFFFF) or (0xBB shl 24))
                WidgetPart.TEXT -> text(design.text, e, bold, accent)
                WidgetPart.CLOCK -> text(SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Locale.getDefault()).format(Date()), e, bold, ink)
                WidgetPart.DATE -> text(SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date()), e, face, ink)
                WidgetPart.PLAY -> {
                    paint.reset()
                    paint.isAntiAlias = true
                    paint.color = accent
                    canvas.drawCircle(cx, cy, size / 2, paint)
                    val glyph = if (state.playing) R.drawable.ic_pause else R.drawable.ic_play
                    val dark = android.graphics.Color.luminance(accent) > 0.4f
                    icon(glyph, e.copy(size = e.size * 0.62f), if (dark) 0xFF101014.toInt() else -1)
                }
                WidgetPart.PREVIOUS -> icon(R.drawable.ic_previous, e, ink)
                WidgetPart.NEXT -> icon(R.drawable.ic_next, e, ink)
                WidgetPart.LIKE -> icon(if (state.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, e, if (state.liked) accent else ink)
                WidgetPart.SHUFFLE -> icon(R.drawable.ic_shuffle, e, ink)
                WidgetPart.SEARCH -> icon(android.R.drawable.ic_menu_search, e, ink)
                WidgetPart.LOGO -> icon(R.drawable.ic_launcher_monochrome, e.copy(size = e.size * 1.6f), accent)
                WidgetPart.PROGRESS -> {
                    val half = w * minOf(e.x, 1 - e.x) * 0.9f
                    paint.reset()
                    paint.isAntiAlias = true
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeWidth = size.coerceAtMost(h * 0.12f)
                    paint.color = (ink and 0x00FFFFFF) or (0x44 shl 24)
                    canvas.drawLine(cx - half, cy, cx + half, cy, paint)
                    val done = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0.35f
                    paint.color = accent
                    canvas.drawLine(cx - half, cy, cx - half + half * 2 * done, cy, paint)
                }
                WidgetPart.BARS -> {
                    paint.reset()
                    paint.isAntiAlias = true
                    paint.color = accent
                    val seed = (state.track?.id ?: design.id).hashCode()
                    for (i in 0 until 16) {
                        val tall = size * (0.25f + 0.75f * ((seed ushr (i % 24)) and 7) / 7f)
                        val x = cx - size * 1.6f + i * size * 0.2f
                        canvas.drawRoundRect(x, cy - tall / 2, x + size * 0.11f, cy + tall / 2, size, size, paint)
                    }
                }
            }
        }
        return bitmap
    }
}

object CustomWidgets {
    private const val PREFS = "custom_widgets"
    private val CELLS = intArrayOf(
        R.id.cell_0, R.id.cell_1, R.id.cell_2, R.id.cell_3, R.id.cell_4, R.id.cell_5,
        R.id.cell_6, R.id.cell_7, R.id.cell_8, R.id.cell_9, R.id.cell_10, R.id.cell_11,
        R.id.cell_12, R.id.cell_13, R.id.cell_14, R.id.cell_15, R.id.cell_16, R.id.cell_17,
    )

    fun designFor(context: Context, widgetId: Int): CustomWidget {
        val saved = context.graph.settings.value.customWidgets
        val chosen = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("$widgetId", null)
        return saved.firstOrNull { it.id == chosen } ?: saved.firstOrNull() ?: CustomWidget("default", "Cadence")
    }

    fun assign(context: Context, widgetId: Int, designId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("$widgetId", designId).apply()
        Widgets.refresh(context)
    }

    fun refresh(context: Context, state: WidgetState, art: Bitmap?) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        manager.getAppWidgetIds(ComponentName(context, CustomWidgetProvider::class.java)).forEach { id ->
            runCatching {
                val options = manager.getAppWidgetOptions(id)
                val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 310
                val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
                val density = minOf(context.resources.displayMetrics.density, 2.25f, 900f / maxOf(w, h))
                val design = designFor(context, id)
                val views = RemoteViews(context.packageName, R.layout.widget_custom)
                views.setImageViewBitmap(R.id.widget_canvas, CustomWidgetPainter.paint(context, design, state, art, (w * density).toInt(), (h * density).toInt()))
                // Each of the 6 x 3 touch cells belongs to the nearest button, if one is close.
                val buttons = design.elements.filter { action(it.part) != null }
                for (cell in 0 until 18) {
                    val x = (cell % 6 + 0.5f) / 6f
                    val y = (cell / 6 + 0.5f) / 3f
                    val near = buttons.minByOrNull { sq((it.x - x) * 2f) + sq(it.y - y) }
                        ?.takeIf { kotlin.math.abs(it.x - x) <= 0.13f && kotlin.math.abs(it.y - y) <= 0.25f }
                    val view = CELLS[cell]
                    views.setOnClickPendingIntent(view, intent(context, near?.let { action(it.part) } ?: "open"))
                }
                manager.updateAppWidget(id, views)
            }
        }
    }

    private fun sq(v: Float) = v * v

    private fun action(part: WidgetPart) = when (part) {
        WidgetPart.PLAY -> "toggle"
        WidgetPart.PREVIOUS -> "prev"
        WidgetPart.NEXT -> "next"
        WidgetPart.LIKE -> "like"
        WidgetPart.SHUFFLE -> "shuffle"
        WidgetPart.SEARCH -> "search"
        else -> null
    }

    private fun intent(context: Context, action: String): PendingIntent {
        val code = 300 + action.hashCode() % 100
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        if (action == "open" || action == "search") {
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (action == "search") open.putExtra("route", "search") else open.putExtra("openPlayer", true)
            return PendingIntent.getActivity(context, code, open, flags)
        }
        return PendingIntent.getBroadcast(context, code, Intent(context, WidgetActions::class.java).setAction(action), flags)
    }
}

class CustomWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.refresh(context)
}

/** Receives the new widget's id after "Add to home screen" in the studio. */
class WidgetPinned : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val design = intent.getStringExtra("design") ?: return
        if (id != 0) CustomWidgets.assign(context, id, design)
    }
}

/** Asks which design a newly placed (or reconfigured) widget should show. */
class WidgetPickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        setResult(RESULT_CANCELED)
        if (id == 0) return finish()
        fun done(design: String) {
            CustomWidgets.assign(this, id, design)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }
        val designs = graph.settings.value.customWidgets
        if (designs.size < 2) return done(designs.firstOrNull()?.id ?: "default")
        android.app.AlertDialog.Builder(this).setTitle("Choose a design")
            .setItems(designs.map { it.name }.toTypedArray()) { _, i -> done(designs[i].id) }
            .setOnCancelListener { finish() }
            .show()
    }
}
