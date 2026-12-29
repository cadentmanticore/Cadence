package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.playback.AudioFx
import com.cadentelite.cadence.playback.EqPresets
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.TextPrompt

@Composable
fun EqualizerScreen() {
    val app = LocalApp.current
    val s = LocalSettings.current
    val info by AudioFx.info.collectAsState()
    var saving by remember { mutableStateOf(false) }
    val levels = s.eqBands.takeIf { it.size == info.frequencies.size }
        ?: s.eqCustom[s.eqPreset]?.takeIf { it.size == info.frequencies.size }
        ?: EqPresets.levels(EqPresets.presets[s.eqPreset] ?: EqPresets.presets.getValue("Flat"), info)

    if (saving) {
        TextPrompt("Save preset", placeholder = "Preset name", onDismiss = { saving = false }) { name ->
            app.graph.settings.update { it.copy(eqCustom = it.eqCustom + (name to levels), eqPreset = name, eqBands = levels) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Equalizer") {
            IconButton(onClick = { saving = true }) { Icon(Icons.Rounded.Save, "Save preset") }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            item {
                Group {
                    SwitchRow("Equalizer", "Applies to everything Cadence plays", s.eqEnabled) { v ->
                        app.graph.settings.update { it.copy(eqEnabled = v) }
                    }
                }
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((EqPresets.presets.keys + s.eqCustom.keys).toList()) { name ->
                        FilterChip(
                            selected = s.eqPreset == name,
                            onClick = {
                                app.graph.settings.update {
                                    val bands = it.eqCustom[name] ?: EqPresets.levels(EqPresets.presets.getValue(name), info)
                                    it.copy(eqPreset = name, eqBands = bands, eqEnabled = true)
                                }
                            },
                            label = { Text(name) },
                            shape = CircleShape,
                        )
                    }
                }
            }
            item {
                Group("Bands") {
                    info.frequencies.forEachIndexed { i, hz ->
                        SliderRow(
                            if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz",
                            levels[i].toFloat(), info.minLevel.toFloat()..info.maxLevel.toFloat(),
                            { "%+.1f dB".format(it / 100f) },
                        ) { v ->
                            app.graph.settings.update {
                                it.copy(eqBands = levels.toMutableList().apply { set(i, v.toInt()) }, eqEnabled = true, eqPreset = "Custom")
                            }
                        }
                    }
                }
            }
            item {
                Group("Effects") {
                    SliderRow("Bass boost", s.bassBoost.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v ->
                        app.graph.settings.update { it.copy(bassBoost = v.toInt(), eqEnabled = true) }
                    }
                    SliderRow("Spatial width", s.virtualizer.toFloat(), 0f..100f, { "${it.toInt()}%" }) { v ->
                        app.graph.settings.update { it.copy(virtualizer = v.toInt(), eqEnabled = true) }
                    }
                    SliderRow("Volume boost", s.loudness.toFloat(), 0f..100f, { "+%.1f dB".format(it / 10f) }) { v ->
                        app.graph.settings.update { it.copy(loudness = v.toInt(), eqEnabled = true) }
                    }
                }
            }
            if (s.eqCustom.containsKey(s.eqPreset)) {
                item {
                    Group {
                        ClickRow("Delete preset “${s.eqPreset}”", chevron = false) {
                            app.graph.settings.update { it.copy(eqCustom = it.eqCustom - it.eqPreset, eqPreset = "Flat", eqBands = emptyList()) }
                        }
                    }
                }
            }
        }
    }
}
