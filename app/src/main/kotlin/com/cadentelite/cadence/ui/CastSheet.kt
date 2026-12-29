package com.cadentelite.cadence.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CastSheet(onClose: () -> Unit) {
    val app = LocalApp.current
    val caster = app.graph.caster
    val state by caster.state.collectAsState()
    LaunchedEffect(Unit) { caster.search() }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Cast to a device", style = MaterialTheme.typography.titleLarge)
            Text("DLNA, UPnP speakers and FCast receivers on this Wi-Fi", style = MaterialTheme.typography.bodySmall)
            state.active?.let { device ->
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Playing on ${device.name}", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = { caster.toggle() }) { Text(if (state.playing) "Pause" else "Play") }
                    Button(onClick = { caster.stop() }) { Text("Stop") }
                }
            }
            if (state.searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
            state.devices.forEach { device ->
                Row(Modifier.fillMaxWidth().clickable { caster.connect(device) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Cast, null)
                    Text(device.name, Modifier.padding(start = 16.dp))
                }
            }
            if (!state.searching) {
                if (state.devices.isEmpty()) Text("No devices found.", Modifier.padding(vertical = 12.dp))
                TextButton(onClick = { caster.search() }) { Text("Search again") }
            }
        }
    }
}
