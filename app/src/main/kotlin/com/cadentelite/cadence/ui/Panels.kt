package com.cadentelite.cadence.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.data.LyricsEntity
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.playback.PlayerState
import com.cadentelite.cadence.lyrics.FoundLyrics
import com.cadentelite.cadence.settings.LyricsSource
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.abs

/** Stops list scrolling from also dragging the player sheet. */
val keepScrollInside = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

private suspend fun findLyrics(app: AppActions, track: Track): LyricsEntity? {
    val dao = app.library.dao
    dao.lyrics(track.id)?.let { return it }
    val found = app.graph.lyrics.find(track, app.graph.settings.value) ?: return null
    return LyricsEntity(track.id, found.synced, found.plain, found.source).also { dao.saveLyrics(it) }
}

@Composable
fun LyricsPanel(track: Track) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var entity by remember(track.id) { mutableStateOf<LyricsEntity?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        entity = findLyrics(app, track)
        loading = false
    }
    val current = entity
    Column(Modifier.fillMaxSize().nestedScroll(keepScrollInside)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> Spinner()
                current?.synced != null -> SyncedLyrics(current)
                current?.plain != null -> LazyColumn(contentPadding = PaddingValues(24.dp)) {
                    item { Text(current.plain, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 30.sp)) }
                }
                else -> EmptyState("No lyrics yet", "Try searching with a different title.", icon = Icons.Rounded.Lyrics)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                current?.source.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (current?.synced != null) {
                fun shift(by: Long) {
                    val next = current.copy(offsetMs = current.offsetMs + by)
                    entity = next
                    scope.launch { app.library.dao.saveLyrics(next) }
                }
                IconButton(onClick = { shift(-500) }) { Icon(Icons.Rounded.Remove, "Lyrics later", Modifier.size(18.dp)) }
                Text("%+.1fs".format(current.offsetMs / 1000f), style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = { shift(500) }) { Icon(Icons.Rounded.Add, "Lyrics earlier", Modifier.size(18.dp)) }
            }
            IconButton(onClick = { picking = true }) { Icon(Icons.Rounded.Search, "Find other lyrics", Modifier.size(20.dp)) }
        }
    }
    if (picking) {
        LyricsPicker(track, { picking = false }) { result ->
            val next = LyricsEntity(track.id, result.synced, result.plain, result.source)
            entity = next
            loading = false
            scope.launch { app.library.dao.saveLyrics(next) }
            picking = false
        }
    }
}

@Composable
private fun LyricsPicker(track: Track, onDismiss: () -> Unit, onPick: (FoundLyrics) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<LyricsSource?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val fromFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText().take(200_000) } }.getOrNull()
        val found = app.graph.lyrics.convert(text, LyricsSource.LRCLIB)
        if (found != null) onPick(found.copy(source = "Your file")) else app.toast("That file has no lyrics in it")
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            item {
                Text(
                    "Load a .lrc or .ttml file",
                    Modifier.fillMaxWidth().clickable { fromFile.launch(arrayOf("*/*")) }.padding(horizontal = 24.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
            }
            items(LyricsSource.entries.size) { i ->
                val source = LyricsSource.entries[i]
                Row(
                    Modifier.fillMaxWidth().clickable {
                        busy = source
                        scope.launch {
                            val found = app.graph.lyrics.fetch(source, track)
                            busy = null
                            if (found != null) onPick(found) else app.toast("${source.label} has nothing for this song")
                        }
                    }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(source.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (busy == source) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

private data class Entry(val key: String, val track: Track)

@Composable
fun QueuePanel(state: PlayerState) {
    val app = LocalApp.current
    val items = remember { mutableStateListOf<Entry>() }
    var dragFrom by remember { mutableStateOf(-1) }
    var dragTo by remember { mutableStateOf(-1) }
    LaunchedEffect(state.queue) {
        val seen = HashMap<String, Int>()
        items.clear()
        items.addAll(state.queue.map { t ->
            val n = seen.merge(t.id, 1, Int::plus)!!
            Entry("${t.id}#$n", t)
        })
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (state.index - 1).coerceAtLeast(0))
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        if (dragFrom < 0) dragFrom = from.index
        dragTo = to.index
        items.add(to.index, items.removeAt(from.index))
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${state.queue.size} songs", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = { app.playlistPicker.value = state.queue }) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save queue as playlist")
            }
            TextButton(onClick = { app.player.clearUpcoming() }) { Text("Clear next") }
        }
        LazyColumn(Modifier.weight(1f).nestedScroll(keepScrollInside), state = list) {
            itemsIndexed(items, key = { _, e -> e.key }) { index, entry ->
                ReorderableItem(reorder, key = entry.key) { dragging ->
                    Box(Modifier.background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent)) {
                        TrackRow(
                            entry.track,
                            onClick = { app.player.skipTo(index) },
                            active = index == state.index,
                            swipe = false,
                            removeLabel = "Remove from queue",
                            onRemove = { app.player.remove(index) },
                            trailing = {
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.draggableHandle(
                                        onDragStopped = {
                                            if (dragFrom >= 0 && dragTo >= 0 && dragFrom != dragTo) app.player.move(dragFrom, dragTo)
                                            dragFrom = -1
                                            dragTo = -1
                                        },
                                    ),
                                ) { Icon(Icons.Rounded.DragHandle, "Reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            },
                        )
                    }
                }
            }
        }
    }
}
