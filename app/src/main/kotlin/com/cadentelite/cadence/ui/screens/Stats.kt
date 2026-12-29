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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.EmptyState
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.SectionTitle
import kotlinx.coroutines.launch

private val periods = listOf("Week" to 7, "Month" to 30, "Year" to 365, "All time" to 0)

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
fun StatsScreen() {
    val app = LocalApp.current
    val dao = app.library.dao
    var period by rememberSaveable { mutableStateOf("Month") }
    val since = remember(period) {
        val days = periods.first { it.first == period }.second
        if (days == 0) 0L else System.currentTimeMillis() - days * 86_400_000L
    }
    val songs by remember(since) { dao.topSongs(since) }.collectAsState(initial = emptyList())
    val artists by remember(since) { dao.topArtists(since) }.collectAsState(initial = emptyList())
    val ms by remember(since) { dao.listenedMs(since) }.collectAsState(initial = 0L)
    val plays by remember(since) { dao.playsSince(since) }.collectAsState(initial = 0)

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
        item { Text("Your stats", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.headlineMedium) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(periods) { (name, _) -> FilterChip(selected = period == name, onClick = { period = name }, label = { Text(name) }, shape = CircleShape) }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val minutes = ms / 60_000
                Tile(if (minutes >= 120) "${minutes / 60}h" else "${minutes}m", "listened", Modifier.weight(1f))
                Tile("$plays", "plays", Modifier.weight(1f))
                Tile("${artists.size}${if (artists.size == 15) "+" else ""}", "artists", Modifier.weight(1f))
            }
        }
        if (songs.isEmpty()) {
            item { EmptyState("No plays yet", "Listen to a few songs and your charts appear here. Everything stays on your phone.", icon = Icons.Rounded.BarChart) }
        }
        if (artists.isNotEmpty()) {
            item { SectionTitle("Top artists") }
            val top = artists.first().ms.coerceAtLeast(1)
            items(artists.take(8)) { a ->
                Column(
                    Modifier.fillMaxWidth().clickable(enabled = a.artistId != null) { app.navigate("artist/${a.artistId}") }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row {
                        Text(a.artist, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.ms / 60_000} min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier.padding(top = 4.dp).fillMaxWidth((a.ms.toFloat() / top).coerceIn(0.04f, 1f)).height(8.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        if (songs.isNotEmpty()) {
            item {
                SectionTitle("Top songs", "Play all") {
                    app.graph.scope.launch {
                        app.player.play(songs.mapNotNull { dao.song(it.id)?.toTrack() })
                    }
                }
            }
            itemsIndexed(songs) { index, s ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        app.graph.scope.launch { dao.song(s.id)?.toTrack()?.let { app.player.playRadio(it) } }
                    }.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${index + 1}", Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Artwork(s.art, Modifier.size(50.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${s.plays}×", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
