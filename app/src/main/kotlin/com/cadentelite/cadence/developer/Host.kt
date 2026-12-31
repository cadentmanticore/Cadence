package com.cadentelite.cadence.developer

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.ui.AppActions
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.text.DateFormat
import java.util.Date

fun isOnline(context: android.content.Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

/** Connects Cadence Script to the running app. */
class AppConsoleHost(private val app: AppActions, private val emit: (String) -> Unit = {}) : ConsoleHost {
    private val graph = app.graph
    private fun tree(s: Settings): JsonObject = graph.settings.json.encodeToJsonElement(Settings.serializer(), s).jsonObject

    private val servers by lazy { ServerCommands(app.graph, emit) }
    override fun server(args: String) = servers.run(args)
    override fun node(args: String) = servers.node(args)

    override fun settings() = tree(graph.settings.value)
    override fun defaults() = tree(Settings())

    override fun apply(settings: JsonObject): Boolean {
        val next = runCatching { graph.settings.json.decodeFromJsonElement(Settings.serializer(), settings) }.getOrNull() ?: return false
        // Unknown enum values silently become defaults when decoded; treat that as a rejection.
        if (tree(next) != settings) return false
        graph.settings.update { next }
        DebugLog.level = next.plus.logLevel
        return true
    }

    override fun player(action: String, argument: String): String {
        val player = graph.player
        when (action) {
            "play" -> if (argument.isEmpty()) player.resume() else {
                graph.scope.launch {
                    val track = runCatching { graph.music.search(argument, SearchFilter.SONGS) }.getOrNull()
                        ?.shelves?.flatMap { it.items }?.filterIsInstance<com.cadentelite.cadence.model.SongItem>()?.firstOrNull()?.track
                    if (track != null) player.playRadio(track) else app.toast("Nothing found for $argument")
                }
                return "searching for $argument"
            }
            "pause" -> player.pause()
            "resume" -> player.resume()
            "next" -> player.next()
            "prev" -> player.previous()
            "retry" -> player.retry()
            "seek" -> {
                val parts = argument.split(':').map { it.toLongOrNull() ?: return "usage: seek 1:30" }
                player.seekTo(parts.fold(0L) { total, p -> total * 60 + p } * 1000)
            }
        }
        return "ok: $action"
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun fix(target: String): String {
        val done = mutableListOf<String>()
        val id = graph.player.state.value.track?.id
        fun wants(name: String) = target == name || target == "all"
        if (wants("links") && id != null) {
            graph.streams.invalidate(id)
            done += "fresh link for this song"
        }
        if (wants("cache")) {
            graph.scope.launch(Dispatchers.IO) { runCatching { graph.mediaCache.keys.toList().filter { id == null || it.startsWith("$id|") || target == "cache" }.forEach(graph.mediaCache::removeResource) } }
            done += "song cache cleared"
        }
        if (wants("images")) {
            graph.context.imageLoader.memoryCache?.clear()
            graph.context.imageLoader.diskCache?.clear()
            done += "artwork cache cleared"
        }
        if (wants("queue")) {
            graph.rooms.leave()
            graph.player.setSpeed(graph.settings.value.speed)
            done += "left rooms and reset tempo"
        }
        if (target == "download" && id != null) {
            graph.library.removeDownload(id)
            done += "removed this song's download"
        }
        DebugLog.info("fix $target: ${done.joinToString()}")
        return if (done.isEmpty()) "nothing to fix for '$target'" else "fixed: ${done.joinToString()}"
    }

    override fun open(route: String): String {
        val destination = mapOf("home" to "home", "cached" to "cached", "library" to "library", "settings" to "settings", "leaderboard" to "community/board", "resonance" to "together")[route]
            ?: return "error: open home|cached|library|settings|leaderboard|resonance"
        app.navigate(destination)
        return "opening $route"
    }

    override fun logLines(count: Int) = DebugLog.entries.value.takeLast(count).map {
        "${DateFormat.getTimeInstance().format(Date(it.at))} ${it.level.name.first()} ${it.code} ${it.message}"
    }

    override fun clearLog() = DebugLog.clear()
    override fun isPlaying() = graph.player.state.value.isPlaying
    override fun isOnline() = isOnline(graph.context)
}
