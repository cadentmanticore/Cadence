package com.cadentelite.cadence.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cadentelite.cadence.graph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class WidgetActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        val graph = context.graph
        graph.scope.launch {
            when (intent.action) {
                "prev" -> graph.player.previous()
                "next" -> graph.player.next()
                "toggle" -> graph.player.toggle()
                "shuffle" -> graph.player.toggleShuffle()
                "like" -> graph.player.state.value.track?.let { graph.library.toggleLike(it) }
            }
            graph.player.connect()
            delay(2500)
            result.finish()
        }
    }
}
