package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.shareText

@Composable
fun TogetherScreen() {
    val app = LocalApp.current
    val context = LocalContext.current
    val settings = LocalSettings.current
    val together = app.graph.together
    val room by together.room.collectAsState()
    var code by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = LocalBottomSpace.current + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("Listen together", style = MaterialTheme.typography.headlineSmall)
        }
        val r = room
        if (r == null) {
            Text("Play the same song at the same moment with friends. Start a room, or join with a code.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                settings.togetherName, { v -> app.graph.settings.update { it.copy(togetherName = v.take(30)) } },
                Modifier.fillMaxWidth(), label = { Text("Your name") }, singleLine = true,
            )
            val name = settings.togetherName.ifBlank { "Cadence listener" }
            Button(onClick = { together.create(name) }, Modifier.fillMaxWidth()) { Text("Start a room") }
            OutlinedTextField(code, { code = it.uppercase().take(12) }, Modifier.fillMaxWidth(), label = { Text("Room code") }, singleLine = true)
            OutlinedButton(onClick = { together.join(code, name) }, Modifier.fillMaxWidth(), enabled = code.length >= 4) { Text("Join room") }
            Text("Server: ${settings.togetherServer}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.joined) Text(r.code, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Text(r.status)
                r.current?.let { Text("${it.title} • ${it.artist}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.joined) Button(onClick = { shareText(context, "Listen with me on Cadence. Room code: ${r.code}") }) { Text("Invite") }
                    if (r.joined && !r.host) OutlinedButton(onClick = { together.resync() }) { Text("Sync") }
                    TextButton(onClick = { together.leave() }) { Text("Leave") }
                }
            }
        }
        r.asks.forEach { ask ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${ask.name} wants to join", Modifier.weight(1f))
                TextButton(onClick = { together.approve(ask, false) }) { Text("Decline") }
                Button(onClick = { together.approve(ask, true) }) { Text("Accept") }
            }
        }
        r.suggestions.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${s.from}: ${s.track.title}", Modifier.weight(1f))
                TextButton(onClick = { together.answer(s, false) }) { Text("Skip") }
                Button(onClick = { together.answer(s, true) }) { Text("Play next") }
            }
        }
        if (r.members.isNotEmpty()) Text("In this room", style = MaterialTheme.typography.titleMedium)
        r.members.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name + (if (m.host) " (host)" else "") + (if (!m.connected) " • away" else ""), Modifier.weight(1f))
                if (r.host && m.id != r.selfId) {
                    TextButton(onClick = { together.makeHost(m) }) { Text("Make host") }
                    TextButton(onClick = { together.kick(m) }) { Text("Remove") }
                }
            }
        }
        if (r.queue.isNotEmpty()) {
            Text("Up next in the room", style = MaterialTheme.typography.titleMedium)
            r.queue.take(15).forEach { Text("${it.title} • ${it.artist}", style = MaterialTheme.typography.bodyMedium) }
        }
        if (r.joined && !r.host) Text("Tip: use a song's menu to suggest it to the host.", style = MaterialTheme.typography.bodySmall)
    }
}
