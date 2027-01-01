package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.algorithm.QueueStyle
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.resonance.Card
import com.cadentelite.cadence.ui.resonance.Pill

@Composable
private fun Section(title: String, hint: String, content: @Composable () -> Unit) = Card {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** Everything that shapes queues and suggestions, in one place. */
@Composable
fun TasteScreen() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val update = app.graph.settings
    Column(Modifier.fillMaxSize()) {
        TopBar("Your taste")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            item {
                Section("Queue", "What plays after the song you picked. Each queue is freshly built.") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QueueStyle.entries.forEach { style -> Pill(style.label, settings.plus.queueStyle == style) { update.update { it.plus { copy(queueStyle = style) } } } }
                    }
                    Text("New music: ${(settings.plus.discovery * 100).toInt()}%")
                    Slider(settings.plus.discovery, { v -> update.update { it.plus { copy(discovery = v) } } })
                    Text("Don't repeat a song for")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 1, 6, 24, 72).forEach { h -> Pill(if (h == 0) "Off" else "${h}h", settings.plus.avoidRepeatHours == h) { update.update { it.plus { copy(avoidRepeatHours = h) } } } }
                    }
                    Text("Songs by one artist in a queue")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 5, 10).forEach { n -> Pill("$n", settings.plus.artistVariety == n) { update.update { it.plus { copy(artistVariety = n) } } } }
                    }
                }
            }
            item {
                Section("Region", "Charts, new releases and the YouTube Music home follow this.") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        regions.forEach { (label, code) -> Pill(label, settings.region == code) { update.update { it.copy(region = code) } } }
                    }
                    Pill(if (settings.plus.showGenericShelves) "Generic shelves: shown" else "Generic shelves: hidden", settings.plus.showGenericShelves) {
                        update.update { it.plus { copy(showGenericShelves = !showGenericShelves) } }
                    }
                }
            }
            item {
                Section("Artists you love", "These steer Home and queues.") {
                    ArtistPicker(app.graph, settings.plus.interests, suggestionsFor(settings.region)) { list -> update.update { it.plus { copy(interests = list) } } }
                }
            }
            item {
                Section("Never play", "Artists you pick here are left out of every queue and suggestion.") {
                    ArtistPicker(app.graph, settings.blockedArtists, emptyList()) { list -> update.update { it.copy(blockedArtists = list) } }
                }
            }
        }
    }
}
