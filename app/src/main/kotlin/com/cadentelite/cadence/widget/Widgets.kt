package com.cadentelite.cadence.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.cadentelite.cadence.MainActivity
import com.cadentelite.cadence.R
import com.cadentelite.cadence.graph
import com.cadentelite.cadence.model.Track

data class WidgetState(
    val track: Track? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val next: Track? = null,
    val liked: Boolean = false,
)

/** What a tap zone does. */
internal enum class Tap { OPEN, PREV, TOGGLE, NEXT, LIKE, SEARCH, LIKED, RECOGNIZE, TOGETHER }

/**
 * Every widget is a picture drawn by Cadence (so it can use its own fonts) with invisible
 * touch zones laid over it. The zone layouts match the geometry the painter uses.
 */
enum class WidgetKind(
    val provider: Class<out AppWidgetProvider>,
    internal val layout: Int,
    internal val zones: List<Pair<Int, Tap>>,
    val needsProgress: Boolean = false,
) {
    NOW(NowPlayingWidget::class.java, R.layout.widget_controls, controls(), true),
    POSTER(PosterWidget::class.java, R.layout.widget_controls, controls()),
    ARTCARD(ArtCardWidget::class.java, R.layout.widget_single, listOf(R.id.zone_a to Tap.OPEN)),
    ORB(OrbWidget::class.java, R.layout.widget_single, listOf(R.id.zone_a to Tap.TOGGLE)),
    BAR(BarWidget::class.java, R.layout.widget_bar, listOf(R.id.zone_a to Tap.OPEN, R.id.zone_b to Tap.PREV, R.id.zone_c to Tap.TOGGLE, R.id.zone_d to Tap.NEXT)),
    UPNEXT(UpNextWidget::class.java, R.layout.widget_rows, listOf(R.id.zone_a to Tap.OPEN, R.id.zone_b to Tap.NEXT)),
    RING(RingWidget::class.java, R.layout.widget_single, listOf(R.id.zone_a to Tap.TOGGLE), true),
    CLOCK(ClockWidget::class.java, R.layout.widget_clock, controls()),
    SHORTCUTS(ShortcutsWidget::class.java, R.layout.widget_bar4, listOf(R.id.zone_a to Tap.SEARCH, R.id.zone_b to Tap.LIKED, R.id.zone_c to Tap.RECOGNIZE, R.id.zone_d to Tap.TOGETHER)),
    VINYL(VinylWidget::class.java, R.layout.widget_halves, listOf(R.id.zone_a to Tap.LIKE, R.id.zone_b to Tap.TOGGLE)),
}

private fun controls() = listOf(R.id.zone_a to Tap.OPEN, R.id.zone_b to Tap.PREV, R.id.zone_c to Tap.TOGGLE, R.id.zone_d to Tap.NEXT)

object Widgets {
    @Volatile private var state = WidgetState()
    private var artFor: String? = null
    private var art: Bitmap? = null

    fun publish(context: Context, next: WidgetState) {
        state = next
        refresh(context)
        val url = next.track?.art
        if (url != artFor) {
            artFor = url
            art = null
            if (url != null && hasAny(context)) {
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context).data(url).size(384).allowHardware(false)
                        .target { drawable ->
                            if (artFor == url) {
                                art = drawable.toBitmap()
                                refresh(context)
                            }
                        }.build(),
                )
            }
        }
    }

    /** Progress changes constantly, so only widgets that draw it are repainted. */
    fun tick(context: Context, positionMs: Long, durationMs: Long) {
        state = state.copy(positionMs = positionMs, durationMs = durationMs)
        refresh(context) { it.needsProgress }
    }

    private fun hasAny(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (manager.getAppWidgetIds(ComponentName(context, CustomWidgetProvider::class.java)).isNotEmpty()) return true
        return WidgetKind.entries.any { manager.getAppWidgetIds(ComponentName(context, it.provider)).isNotEmpty() }
    }

    fun refresh(context: Context, only: (WidgetKind) -> Boolean = { true }) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        CustomWidgets.refresh(context, state, art)
        WidgetKind.entries.filter(only).forEach { kind ->
            manager.getAppWidgetIds(ComponentName(context, kind.provider)).forEach { id ->
                runCatching { render(context, manager, kind, id) }
            }
        }
    }

    private fun render(context: Context, manager: AppWidgetManager, kind: WidgetKind, id: Int) {
        val options = manager.getAppWidgetOptions(id)
        val landscape = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val wDp = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val hDp = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val small = kind in listOf(WidgetKind.ARTCARD, WidgetKind.ORB, WidgetKind.RING, WidgetKind.VINYL)
        val flat = kind == WidgetKind.BAR || kind == WidgetKind.SHORTCUTS
        val w = (wDp.takeIf { it > 0 } ?: if (small) 150 else 310).coerceIn(100, 500)
        val h = (hDp.takeIf { it > 0 } ?: if (flat) 72 else 150).coerceIn(48, 400)
        // Cap the pixel size: RemoteViews has a strict memory budget.
        val density = minOf(context.resources.displayMetrics.density, 2.25f, 900f / maxOf(w, h))
        val views = RemoteViews(context.packageName, kind.layout)
        views.setImageViewBitmap(R.id.widget_canvas, WidgetPainter(context, context.graph.settings.value, state, art, w, h, density).paint(kind))
        kind.zones.forEach { (view, tap) ->
            views.setOnClickPendingIntent(view, intent(context, tap))
            views.setContentDescription(view, tap.name.lowercase())
        }
        if (kind == WidgetKind.CLOCK) {
            val color = WidgetPainter.textColor(context.graph.settings.value)
            views.setTextColor(R.id.widget_time, color)
            views.setTextColor(R.id.widget_date, Color.argb(190, Color.red(color), Color.green(color), Color.blue(color)))
            views.setViewVisibility(R.id.widget_time, View.VISIBLE)
        }
        manager.updateAppWidget(id, views)
    }

    private fun intent(context: Context, tap: Tap): PendingIntent {
        val code = 100 + tap.ordinal
        val action = when (tap) {
            Tap.PREV -> "prev"
            Tap.NEXT -> "next"
            Tap.TOGGLE -> "toggle"
            Tap.LIKE -> "like"
            else -> null
        }
        if (action != null) {
            val intent = Intent(context, WidgetActions::class.java).setAction(action)
            return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (tap != Tap.OPEN) intent.putExtra("route", tap.name.lowercase()) else intent.putExtra("openPlayer", state.track != null)
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

abstract class CadenceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        Widgets.refresh(context)
}

class NowPlayingWidget : CadenceWidget()
class PosterWidget : CadenceWidget()
class ArtCardWidget : CadenceWidget()
class OrbWidget : CadenceWidget()
class BarWidget : CadenceWidget()
class UpNextWidget : CadenceWidget()
class RingWidget : CadenceWidget()
class ClockWidget : CadenceWidget()
class ShortcutsWidget : CadenceWidget()
class VinylWidget : CadenceWidget()
