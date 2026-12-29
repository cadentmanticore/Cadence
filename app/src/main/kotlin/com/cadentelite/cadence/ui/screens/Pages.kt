package com.cadentelite.cadence.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.model.Page
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.model.formatDuration
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.EmptyState
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.ShelfRow
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.TrackRow
import com.cadentelite.cadence.ui.rememberLoad
import com.cadentelite.cadence.ui.shareText
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun TopBar(title: String, actions: @Composable () -> Unit = {}) {
    val app = LocalApp.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
private fun PlayButtons(tracks: List<Track>, extra: @Composable () -> Unit = {}) {
    val app = LocalApp.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { app.player.play(tracks) }, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Rounded.PlayArrow, null)
            Text("Play", Modifier.padding(start = 6.dp))
        }
        FilledTonalButton(onClick = { app.player.play(tracks, shuffle = true) }, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Rounded.Shuffle, null)
            Text("Shuffle", Modifier.padding(start = 6.dp))
        }
        Box(Modifier.weight(1f))
        extra()
    }
}

@Composable
private fun Header(page: Page, round: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Artwork(page.art, Modifier.widthIn(max = 240.dp).fillMaxWidth(0.65f).aspectRatio(1f), MaterialTheme.shapes.extraLarge)
        Text(page.title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (page.subtitle.isNotBlank()) {
            Text(page.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CollectionPage(id: String, isAlbum: Boolean) {
    val app = LocalApp.current
    val context = LocalContext.current
    val (state, retry) = rememberLoad(id) { if (isAlbum) app.graph.music.album(id) else app.graph.music.playlist(id) }
    val page = (state as? Load.Ready)?.value
    Column(Modifier.fillMaxSize()) {
        TopBar("") {
            if (page != null) {
                IconButton(onClick = {
                    val link = if (isAlbum) "https://music.youtube.com/browse/$id" else "https://music.youtube.com/playlist?list=$id"
                    shareText(context, link)
                }) { Icon(Icons.Rounded.Share, "Share") }
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton() }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    val data = state.value
                    item { Header(data) }
                    item {
                        PlayButtons(data.tracks) {
                            IconButton(onClick = {
                                app.graph.scope.launch {
                                    app.library.createPlaylist(data.title, data.tracks)
                                    app.toast("Saved to your library")
                                }
                            }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save to library") }
                            IconButton(onClick = {
                                data.tracks.forEach { app.library.download(it) }
                                app.toast("Downloading ${data.tracks.size} songs")
                            }) { Icon(Icons.Rounded.Download, "Download all") }
                        }
                    }
                    if (data.tracks.isEmpty()) item { EmptyState("No songs", "This list is empty or private.") }
                    itemsIndexed(data.tracks) { i, t ->
                        TrackRow(t, { app.player.play(data.tracks, i) }, index = if (isAlbum) i + 1 else null)
                    }
                    if (data.description.isNotBlank()) {
                        item { Text(data.description, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumScreen(id: String) = CollectionPage(id, isAlbum = true)

@Composable
fun RemotePlaylistScreen(id: String) = CollectionPage(id, isAlbum = false)

@Composable
fun ArtistScreen(id: String) {
    val app = LocalApp.current
    val context = LocalContext.current
    val (state, retry) = rememberLoad(id) { app.graph.music.artist(id) }
    var expanded by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
        when (state) {
            Load.Loading -> {
                item { TopBar("") }
                item { Skeleton() }
            }
            is Load.Failed -> {
                item { TopBar("") }
                item { ErrorState(state.message, retry) }
            }
            is Load.Ready -> {
                val page = state.value
                item {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.1f)) {
                        AsyncImage(page.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.4f to Color.Transparent, 1f to MaterialTheme.colorScheme.background),
                            ),
                        )
                        TopBar("") {
                            IconButton(onClick = { shareText(context, "https://music.youtube.com/channel/$id") }) { Icon(Icons.Rounded.Share, "Share") }
                        }
                        Text(
                            page.title, Modifier.align(Alignment.BottomStart).padding(16.dp),
                            style = MaterialTheme.typography.displaySmall,
                        )
                    }
                }
                item {
                    PlayButtons(page.tracks) {
                        IconButton(onClick = { page.tracks.firstOrNull()?.let { app.player.playRadio(it) } }) {
                            Icon(Icons.Rounded.Radio, "Artist radio")
                        }
                    }
                }
                items(page.shelves) { ShelfRow(it) }
                if (page.description.isNotBlank()) {
                    item {
                        Text(
                            page.description,
                            Modifier.clickable { expanded = !expanded }.padding(16.dp),
                            maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MoreScreen(id: String, params: String?) {
    val app = LocalApp.current
    val (state, retry) = rememberLoad(id to params) { app.graph.music.browsePage(id, params) }
    Column(Modifier.fillMaxSize()) {
        TopBar((state as? Load.Ready)?.value?.title ?: "")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton() }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> items(state.value.shelves) { shelf ->
                    // A single grid reads better as rows.
                    if (state.value.shelves.size == 1) {
                        Column {
                            shelf.items.forEach { item ->
                                if (item is com.cadentelite.cadence.model.SongItem) {
                                    TrackRow(item.track, { app.player.playRadio(item.track) })
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth().clickable { com.cadentelite.cadence.ui.openItem(app, item) }.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Artwork(item.art, Modifier.size(56.dp))
                                        Column(Modifier.padding(start = 12.dp)) {
                                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.subtitle, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        ShelfRow(shelf)
                    }
                }
            }
        }
    }
}

@Composable
fun LocalPlaylistScreen(id: Long) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val playlist by app.library.dao.playlist(id).collectAsState(initial = null)
    val songs by remember(id) { app.library.dao.playlistSongs(id).map { list -> list.map { it.toTrack() } } }
        .collectAsState(initial = emptyList())
    val items = remember { mutableStateListOf<Track>() }
    LaunchedEffect(songs) {
        items.clear()
        items.addAll(songs)
    }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val name = playlist?.name.orEmpty()
    if (renaming) TextPrompt("Rename playlist", name, onDismiss = { renaming = false }) { scope.launch { app.library.dao.renamePlaylist(id, it) } }
    if (deleting) {
        Confirm("Delete playlist?", "“$name” will be removed. Songs stay in your library.", "Delete", { deleting = false }) {
            app.graph.scope.launch { app.library.deletePlaylist(id) }
            app.back()
        }
    }
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val a = items.indexOfFirst { it.id == from.key }
        val b = items.indexOfFirst { it.id == to.key }
        if (a >= 0 && b >= 0) items.add(b, items.removeAt(a))
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(name) {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, "Rename") }
            IconButton(onClick = {
                songs.forEach { app.library.download(it) }
                app.toast("Downloading playlist")
            }) { Icon(Icons.Rounded.Download, "Download all") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Delete") }
        }
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
            item(key = "play") { PlayButtons(songs) }
            if (songs.isEmpty()) item(key = "empty") { EmptyState("Empty playlist", "Long press any song and choose “Add to playlist”.") }
            items(items, key = { it.id }) { track ->
                ReorderableItem(reorder, key = track.id) {
                    TrackRow(
                        track,
                        onClick = { app.player.play(items.toList(), items.indexOf(track)) },
                        swipe = false,
                        removeLabel = "Remove from playlist",
                        onRemove = { scope.launch { app.library.dao.removeFromPlaylist(id, track.id) } },
                        trailing = {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(onDragStopped = {
                                    app.graph.scope.launch { app.library.dao.reorderPlaylist(id, items.map { it.id }) }
                                }),
                            ) { Icon(Icons.Rounded.DragHandle, "Reorder") }
                        },
                    )
                }
            }
        }
    }
}

private enum class Sort(val label: String) { DEFAULT("Default"), TITLE("Title"), ARTIST("Artist"), DURATION("Duration") }

/** Liked songs, downloads, phone files and history share one list with filter and sorting. */
@Composable
fun SongListScreen(kind: String) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entities: List<SongEntity> by remember(kind) {
        when (kind) {
            "liked" -> app.library.dao.liked()
            "downloads" -> app.library.dao.downloads()
            else -> app.library.dao.recent(200)
        }
    }.collectAsState(initial = emptyList())
    val phone by app.library.local.collectAsState()
    val source = if (kind == "phone") phone else entities.map { it.toTrack() }
    val account by app.graph.session.account.collectAsState()

    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.DEFAULT) }
    var sortMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(granted, kind) { if (kind == "phone" && granted) app.library.scanLocal() }

    val shown = remember(source, query, sort) {
        val filtered = if (query.isBlank()) source else source.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
        when (sort) {
            Sort.DEFAULT -> filtered
            Sort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            Sort.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            Sort.DURATION -> filtered.sortedBy { it.durationSec }
        }
    }
    val title = when (kind) {
        "liked" -> "Liked songs"
        "downloads" -> "Offline"
        "phone" -> "On this phone"
        else -> "History"
    }

    if (confirmClear) {
        Confirm("Clear history?", "This also resets your listening stats.", "Clear", { confirmClear = false }) {
            app.graph.scope.launch { app.library.resetHistory() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title) {
            if (kind == "liked" && account != null) {
                IconButton(onClick = {
                    app.toast("Syncing…")
                    scope.launch {
                        runCatching { app.library.syncLikedFromAccount() }
                            .onSuccess { app.toast("Synced $it liked songs") }
                            .onFailure { app.toast("Sync failed: ${it.message}") }
                    }
                }) { Icon(Icons.Rounded.Sync, "Sync from account") }
            }
            if (kind == "history") IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.Delete, "Clear history") }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    Sort.entries.forEach { s ->
                        DropdownMenuItem({ Text(if (s == sort) "✓ ${s.label}" else s.label) }, { sort = s; sortMenu = false })
                    }
                }
            }
        }
        if (kind == "phone" && !granted) {
            EmptyState("Allow music access", "Cadence only reads audio files to list them here.", action = "Allow") { ask.launch(permission) }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
            if (source.size > 8) {
                item(key = "filter") {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        placeholder = { Text("Filter") }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                    )
                }
            }
            item(key = "buttons") { PlayButtons(shown) }
            item(key = "count") {
                Text(
                    "${shown.size} songs • ${formatDuration(shown.sumOf { it.durationSec.toLong() })}",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (source.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        "Nothing here yet",
                        when (kind) {
                            "liked" -> "Tap the heart on a song to keep it here."
                            "downloads" -> "Download songs to play them without internet."
                            "phone" -> "No music files were found on this phone."
                            else -> "Songs you play appear here."
                        },
                    )
                }
            }
            itemsIndexed(shown) { index, track ->
                val entity = if (kind == "downloads") entities.firstOrNull { it.id == track.id } else null
                TrackRow(
                    track,
                    { app.player.play(shown, index) },
                    removeLabel = if (kind == "downloads") "Delete download" else null,
                    onRemove = if (kind == "downloads") ({ app.library.removeDownload(track.id) }) else null,
                    trailing = if (entity != null && entity.downloadState != SongEntity.DOWNLOAD_DONE) {
                        {
                            Text(
                                if (entity.downloadState == SongEntity.DOWNLOAD_RUNNING) "Waiting…" else "Failed",
                                Modifier.clickable { app.library.download(track) }.padding(8.dp),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
