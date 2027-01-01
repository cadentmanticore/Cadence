package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.ArtistItem
import com.cadentelite.cadence.settings.MusicSource
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class ArtistHit(val name: String, val art: String?)

/** Real artists with photos. Falls back to a public catalogue when YouTube Music has no answer. */
suspend fun findArtists(graph: Graph, query: String): List<ArtistHit> {
    val direct = try {
        graph.music.search(query, SearchFilter.ARTISTS).shelves.flatMap { it.items }.filterIsInstance<ArtistItem>().map { ArtistHit(it.title, it.art) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }
    val hits = direct.ifEmpty {
        graph.catalog.search(MusicSource.DEEZER, query).map { ArtistHit(it.artist.substringBefore(","), it.art) }
    }
    return hits.filter { it.name.isNotBlank() }.distinctBy { it.name.lowercase() }.take(12)
}

@Composable
private fun Face(hit: ArtistHit, on: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(92.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = toggle).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(hit.art, Modifier.size(80.dp).border(if (on) 3.dp else 0.dp, if (on) colors.primary else colors.surface, CircleShape), CircleShape)
            if (on) Box(Modifier.align(Alignment.BottomEnd).size(26.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, "Chosen", Modifier.size(18.dp), tint = colors.onPrimary)
            }
        }
        Text(hit.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun ArtistPicker(graph: Graph, chosen: List<String>, suggested: List<String>, onChange: (List<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<ArtistHit>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var faces by remember { mutableStateOf(emptyMap<String, String?>()) }

    fun toggle(name: String) = onChange(if (chosen.any { it.equals(name, true) }) chosen.filterNot { it.equals(name, true) } else chosen + name)

    LaunchedEffect(query) {
        failed = false
        if (query.isBlank()) {
            hits = emptyList()
            busy = false
            return@LaunchedEffect
        }
        delay(300)
        busy = true
        try {
            hits = findArtists(graph, query.trim())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
        busy = false
    }
    LaunchedEffect(Unit) {
        suggested.forEach { name ->
            val art = runCatching { findArtists(graph, name).firstOrNull()?.art }.getOrNull()
            faces = faces + (name to art)
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            query, { query = it.take(60) }, Modifier.fillMaxWidth(), placeholder = { Text("Search any artist") }, singleLine = true, shape = CircleShape,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        if (chosen.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chosen.forEach { Pill("$it  ✕", filled = true) { toggle(it) } }
        }
        if (failed) Text("Search needs a connection. You can add artists later in Settings.", color = MaterialTheme.colorScheme.error)
        val shown = if (query.isBlank()) suggested.map { ArtistHit(it, faces[it]) } else hits
        if (query.isNotBlank() && !busy && !failed && hits.isEmpty()) Text("No artist by that name yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { hit -> Face(hit, chosen.any { it.equals(hit.name, true) }) { toggle(hit.name) } }
        }
    }
}
