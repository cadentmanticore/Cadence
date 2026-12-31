package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.lan.LanHost
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.resonance.Pill

/** Listen together on one Wi-Fi or hotspot. */
@Composable
fun Nearby() {
    val app = LocalApp.current
    val lan = app.graph.lan
    val ui by lan.ui.collectAsState()
    var code by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    fun join(host: LanHost) {
        if (code.length != 8) app.toast("Enter the 8 character code first") else lan.join(host, code)
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Same Wi-Fi or hotspot. No server and no account needed.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        ui.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when {
            ui.hosting -> {
                Text(ui.code, style = MaterialTheme.typography.displaySmall)
                Text("Friends type this code. Address: ${ui.address}")
                Text("${ui.state.listeners} listening · ${ui.state.track?.title ?: "play a song"}")
                Pill("Stop hosting") { lan.stop() }
            }
            ui.joined != null -> {
                Text("With ${ui.joined?.name}", style = MaterialTheme.typography.titleLarge)
                Text(ui.state.track?.let { "${it.title} · ${it.artist}" } ?: "Waiting for the host's song")
                Pill("Leave") { lan.stop() }
            }
            else -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Host from this phone", true) { lan.host() }
                    Pill("Find hosts") { lan.search() }
                }
                OutlinedTextField(code, { code = it.filter(Char::isLetterOrDigit).uppercase().take(8) }, Modifier.fillMaxWidth(), placeholder = { Text("Host's code") }, singleLine = true)
                ui.found.forEach { host -> Pill("Join ${host.name}") { join(host) } }
                OutlinedTextField(address, { address = it.trim().take(60) }, Modifier.fillMaxWidth(), placeholder = { Text("Or type address, like 192.168.1.5:40123") }, singleLine = true)
                if (address.isNotEmpty()) Pill("Join by address") {
                    val port = address.substringAfterLast(':').toIntOrNull()
                    if (port == null || port !in 1..65535) app.toast("Include the port after the colon")
                    else join(LanHost(address, address.substringBeforeLast(':'), port))
                }
            }
        }
    }
}
