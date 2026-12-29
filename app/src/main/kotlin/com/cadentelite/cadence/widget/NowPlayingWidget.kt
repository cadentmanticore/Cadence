package com.cadentelite.cadence.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.transform.RoundedCornersTransformation
import com.cadentelite.cadence.MainActivity
import com.cadentelite.cadence.R
import com.cadentelite.cadence.graph
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Home screen widget with artwork and transport controls. */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        publish(context, lastTrack, lastPlaying)
    }

    companion object {
        private var lastTrack: Track? = null
        private var lastPlaying = false
        private var artFor: String? = null
        private var art: Bitmap? = null

        fun publish(context: Context, track: Track?, playing: Boolean) {
            lastTrack = track
            lastPlaying = playing
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            render(context, manager, ids)
            val url = track?.art
            if (url != null && artFor != url) {
                artFor = url
                art = null
                context.imageLoader.enqueue(
                    ImageRequest.Builder(context).data(url).size(256).allowHardware(false)
                        .transformations(RoundedCornersTransformation(36f))
                        .target { drawable ->
                            art = drawable.toBitmap()
                            render(context, manager, ids)
                        }.build(),
                )
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val views = RemoteViews(context.packageName, R.layout.widget_now_playing)
            val track = lastTrack
            views.setTextViewText(R.id.widget_title, track?.title ?: "Cadence")
            views.setTextViewText(R.id.widget_artist, track?.artist ?: "Tap to start listening")
            views.setImageViewResource(R.id.widget_play, if (lastPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            val bitmap = art
            if (bitmap != null && artFor == track?.art) {
                views.setImageViewBitmap(R.id.widget_art, bitmap)
            } else {
                views.setImageViewResource(R.id.widget_art, R.drawable.ic_launcher_foreground)
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, 10, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            listOf(R.id.widget_prev to "prev", R.id.widget_play to "toggle", R.id.widget_next to "next")
                .forEachIndexed { i, (view, action) ->
                    val intent = Intent(context, WidgetActions::class.java).setAction(action)
                    views.setOnClickPendingIntent(
                        view, PendingIntent.getBroadcast(context, 20 + i, intent, PendingIntent.FLAG_IMMUTABLE),
                    )
                }
            manager.updateAppWidget(ids, views)
        }
    }
}

class WidgetActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        val graph = context.graph
        graph.scope.launch {
            when (intent.action) {
                "prev" -> graph.player.previous()
                "next" -> graph.player.next()
                "toggle" -> graph.player.toggle()
            }
            graph.player.connect()
            delay(2500)
            result.finish()
        }
    }
}
