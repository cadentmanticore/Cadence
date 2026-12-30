package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.datasource.cache.ContentMetadata
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.resonance.Eyebrow
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.ui.resonance.display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CachedSong(val track: Track, val keys: List<String>, val bytes: Long)

/** Songs whose every byte is in the stream cache, so they play without a connection. */
suspend fun cachedSongs(graph: Graph): List<CachedSong> = withContext(Dispatchers.IO) {
    val cache = graph.mediaCache
    cache.keys.filter { '|' in it }.groupBy { it.substringBeforeLast('|') }.mapNotNull { (id, keys) ->
        val complete = keys.filter { key ->
            val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            length > 0 && cache.isCached(key, 0, length)
        }
        if (complete.isEmpty()) return@mapNotNull null
        val song = graph.library.dao.song(id) ?: return@mapNotNull null
        CachedSong(song.toTrack(), keys, keys.sumOf { key -> cache.getCachedSpans(key).sumOf { it.length } })
    }.sortedBy { it.track.title.lowercase() }
}

@Composable
fun CachedScreen() {
    val app = LocalApp.current
    var songs by remember { mutableStateOf<List<CachedSong>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<List<CachedSong>>(emptyList()) }
    LaunchedEffect(reload) { songs = runCatching { cachedSongs(app.graph) }.getOrDefault(emptyList()) }
    if (deleting.isNotEmpty()) {
        val what = if (deleting.size == 1) "“${deleting[0].track.title}”" else "${deleting.size} cached songs"
        Confirm("Delete from cache?", "$what will need the internet again. Downloads are not touched.", "Delete", { deleting = emptyList() }) {
            val targets = deleting.flatMap { it.keys }
            app.graph.scope.launch {
                withContext(Dispatchers.IO) { targets.forEach { runCatching { app.graph.mediaCache.removeResource(it) } } }
                reload++
            }
        }
    }
    val list = songs.orEmpty()
    Column(Modifier.fillMaxSize()) {
        TopBar("")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Eyebrow("Plays without internet")
                    Text("Cached.", style = display(60))
                    Text(if (songs == null) "Looking…" else "${list.size} songs · ${list.sumOf { it.bytes } / 1_048_576} MB")
                    if (list.isNotEmpty()) Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Play all", filled = true) { app.player.play(list.map { it.track }) }
                        Pill("Shuffle") { app.player.play(list.map { it.track }, shuffle = true) }
                        Pill("Delete all") { deleting = list }
                    }
                    if (songs != null && list.isEmpty()) Text("Songs you play all the way through appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(list, key = { it.track.id }) { song ->
                ListItem(
                    headlineContent = { Text(song.track.title, maxLines = 1) },
                    supportingContent = { Text("${song.track.artist} · ${song.bytes / 1_048_576} MB", maxLines = 1) },
                    leadingContent = { Artwork(song.track.art, Modifier.size(56.dp), MaterialTheme.shapes.medium) },
                    trailingContent = { IconButton(onClick = { deleting = listOf(song) }) { Icon(Icons.Rounded.Delete, "Delete from cache") } },
                    modifier = Modifier.clickable { app.player.play(list.map { it.track }, list.indexOf(song)) },
                )
            }
        }
    }
}
