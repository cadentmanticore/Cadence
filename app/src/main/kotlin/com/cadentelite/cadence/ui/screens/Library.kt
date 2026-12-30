package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.EmptyState
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.ShelfRow
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.rememberLoad
import kotlinx.coroutines.launch

@Composable
private fun Entry(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(subtitle) },
        leadingContent = {
            Box(
                Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
fun LibraryScreen() {
    val app = LocalApp.current
    val account by app.graph.session.account.collectAsState()
    var tab by rememberSaveable { mutableStateOf("Yours") }
    val playlists by app.library.dao.playlists().collectAsState(initial = emptyList())
    val liked by app.library.dao.liked().collectAsState(initial = emptyList())
    val downloads by app.library.dao.downloads().collectAsState(initial = emptyList())
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    if (creating) {
        TextPrompt("New playlist", placeholder = "Name", confirm = "Create", onDismiss = { creating = false }) { name ->
            app.graph.scope.launch { app.navigate("local/${app.library.createPlaylist(name)}") }
        }
    }
    if (importing) {
        TextPrompt("Import playlist", placeholder = "YouTube playlist link", confirm = "Import", onDismiss = { importing = false }) { link ->
            app.toast("Importing…")
            app.graph.scope.launch {
                runCatching { app.library.importPlaylist(link) }
                    .onSuccess { app.toast("Imported $it songs") }
                    .onFailure { app.toast(it.message ?: "Import failed") }
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Library", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.headlineMedium)
        val tabs = listOfNotNull("Yours", if (account != null) "Account playlists" else null, if (account != null) "Albums" else null, if (account != null) "Artists" else null)
        if (tabs.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs) { t -> FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) }, shape = CircleShape) }
            }
        }
        val bottom = PaddingValues(top = 8.dp, bottom = LocalBottomSpace.current + 16.dp)
        if (tab == "Yours" || account == null) {
            LazyColumn(contentPadding = bottom) {
                item { Entry("Liked songs", "${liked.size} songs", Icons.Rounded.Favorite) { app.navigate("liked") } }
                item {
                    Entry("Offline", "${downloads.count { it.downloadState == 2 }} downloaded", Icons.Rounded.DownloadForOffline) {
                        app.navigate("downloads")
                    }
                }
                item { Entry("Cached songs", "Everything that plays without internet", Icons.Rounded.DownloadForOffline) { app.navigate("cached") } }
                item { Entry("On this phone", "Music files stored on your device", Icons.Rounded.PhoneAndroid) { app.navigate("phone") } }
                item { Entry("History", "Recently played", Icons.Rounded.History) { app.navigate("history") } }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Playlists", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    }
                }
                item { Entry("New playlist", "Start from scratch", Icons.Rounded.Add) { creating = true } }
                item { Entry("Import from a link", "Copy any public YouTube playlist", Icons.Rounded.Link) { importing = true } }
                items(playlists, key = { it.id }) { p ->
                    ListItem(
                        headlineContent = { Text(p.name, style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("${p.count} songs") },
                        leadingContent = { Artwork(p.art, Modifier.size(56.dp), MaterialTheme.shapes.medium) },
                        modifier = Modifier.clickable { app.navigate("local/${p.id}") },
                    )
                }
            }
        } else {
            val (state, retry) = rememberLoad(tab) {
                when (tab) {
                    "Albums" -> app.graph.music.libraryAlbums()
                    "Artists" -> app.graph.music.libraryArtists()
                    else -> app.graph.music.libraryPlaylists()
                }
            }
            LazyColumn(contentPadding = bottom) {
                when (state) {
                    Load.Loading -> item { Skeleton() }
                    is Load.Failed -> item { ErrorState(state.message, retry) }
                    is Load.Ready -> {
                        val items = state.value.shelves.flatMap { it.items }
                        if (items.isEmpty()) item { EmptyState("Nothing here yet", "Save music in your YouTube Music account and it shows up here.") }
                        items(items) { item ->
                            ListItem(
                                headlineContent = { Text(item.title) },
                                supportingContent = { Text(item.subtitle) },
                                leadingContent = { Artwork(item.art, Modifier.size(56.dp)) },
                                modifier = Modifier.clickable { com.cadentelite.cadence.ui.openItem(app, item) },
                            )
                        }
                    }
                }
            }
        }
    }
}
