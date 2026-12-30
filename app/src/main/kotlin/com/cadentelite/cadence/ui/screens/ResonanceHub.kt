package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.together.CloudRoom
import com.cadentelite.cadence.together.CloudSocial
import com.cadentelite.cadence.together.CloudPublicRoom
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.shareText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun Field(value: String, label: String, secret: Boolean = false, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, modifier, label = { Text(label) }, singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

/** Runs a server call and shows whatever goes wrong as a toast. */
@Composable
private fun rememberRun(): (suspend () -> Unit) -> Unit {
    val app = LocalApp.current
    return { block -> app.graph.scope.launch { runCatching { block() }.onFailure { app.toast(it.message ?: "Couldn't reach the server") } } }
}

/** Resonance: an account is required; the earlier room types live under Classic. */
@Composable
fun ResonanceHub() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    if (settings.resonanceToken.isEmpty()) {
        AccountGate()
        return
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Resonance", style = MaterialTheme.typography.titleLarge)
                Text("@${settings.resonanceUser}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabRow(tab) {
            listOf("Rooms", "Friends", "Account", "Classic").forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(label) }) }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> RoomsTab()
                1 -> FriendsTab()
                2 -> AccountTab()
                else -> ResonanceScreen()
            }
        }
    }
}

@Composable
private fun AccountGate() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    var server by remember { mutableStateOf(settings.resonanceUrl) }
    var user by remember { mutableStateOf(settings.resonanceUser) }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    val run = rememberRun()
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(24.dp, 16.dp, 24.dp, LocalBottomSpace.current + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
        item { Text("Resonance", style = MaterialTheme.typography.displaySmall) }
        item { Text("Sign in to listen together, follow friends and join rooms. Use the address of your own cadence-server.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Field(server, "Server address") { server = it } }
        item { Field(user, "Username") { user = it } }
        if (register) item { Field(name, "Display name") { name = it } }
        item { Field(password, "Password (8 or more)", secret = true) { password = it } }
        item {
            Button(onClick = { run { app.graph.resonance.authenticate(server, user.trim(), password, name.trim(), register) } }, Modifier.fillMaxWidth()) {
                Text(if (register) "Create account" else "Sign in")
            }
        }
        item { TextButton(onClick = { register = !register }) { Text(if (register) "I already have an account" else "Create a new account") } }
    }
}

@Composable
private fun RoomsTab() {
    val app = LocalApp.current
    val room by app.graph.resonance.current.collectAsState()
    val joined = room
    if (joined != null) {
        LiveRoom(joined)
        return
    }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var listed by remember { mutableStateOf(false) }
    var rooms by remember { mutableStateOf<List<CloudPublicRoom>>(emptyList()) }
    val settings = LocalSettings.current
    val run = rememberRun()
    LaunchedEffect(Unit) { rooms = runCatching { app.graph.resonance.publicRooms() }.getOrDefault(emptyList()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, LocalBottomSpace.current + 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Join a room", style = MaterialTheme.typography.titleMedium) }
        item { Field(code, "Room code") { code = it } }
        item { Field(password, "Password (if the room has one)", secret = true) { password = it } }
        item { Button(onClick = { run { app.graph.resonance.join(code, password) } }) { Text("Join") } }
        item { Text("Start your own", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
        item { Field(name, "Room name") { name = it } }
        item { SwitchRow("List publicly", "Anyone on your server can find it", listed) { listed = it } }
        item { SwitchRow("Guests control playback", "Off: only the host can", settings.resonanceGuestsControl) { v -> app.graph.settings.update { it.copy(extra = it.extra.copy(resonanceGuestsControl = v)) } } }
        item { Button(onClick = { run { app.graph.resonance.create(name, password, listed) } }) { Text("Create room") } }
        if (rooms.isNotEmpty()) item { Text("Public rooms", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
        items(rooms) { r ->
            ClickRow("${r.name}  •  ${r.listeners} listening${if (r.locked) "  •  locked" else ""}", r.playing ?: "Nothing playing") {
                run { app.graph.resonance.join(r.code, password) }
            }
        }
    }
}

@Composable
private fun LiveRoom(room: CloudRoom) {
    val app = LocalApp.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val player by app.graph.player.state.collectAsState()
    var message by remember { mutableStateOf("") }
    val run = rememberRun()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, LocalBottomSpace.current + 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(room.name, style = MaterialTheme.typography.headlineSmall) }
        item {
            Text("Code ${room.code}  •  ${if (room.isHost) "You're the host" else if (room.canControl) "Shared control" else "Listening along"}")
            room.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { shareText(context, "Join my Cadence room with code ${room.code}") }) { Text("Share code") }
                TextButton(onClick = { run { app.graph.resonance.leave() } }) { Text("Leave") }
                player.track?.let { t -> TextButton(onClick = { run { app.graph.resonance.enqueue(t) } }) { Text("Request this song") } }
            }
        }
        item { Text("Listening now", style = MaterialTheme.typography.titleMedium) }
        items(room.members) { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name + if (m.host) "  (host)" else "", Modifier.weight(1f))
                if (room.isHost && !m.host) {
                    TextButton(onClick = { run { app.graph.resonance.makeHost(m.username) } }) { Text("Make host") }
                    TextButton(onClick = { run { app.graph.resonance.kick(m.username) } }) { Text("Remove") }
                }
            }
        }
        if (room.queue.isNotEmpty()) item { Text("Requests", style = MaterialTheme.typography.titleMedium) }
        items(room.queue) { q ->
            ClickRow(q.track.title, "${q.track.artist}  •  from ${q.by}" + if (room.canControl) "  •  tap to remove" else "") {
                if (room.canControl) run { app.graph.resonance.dequeue(q.id) }
            }
        }
        item { Text("Chat", style = MaterialTheme.typography.titleMedium) }
        items(room.messages.takeLast(30)) { Text("${it.from}: ${it.body}") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(message, "Message", modifier = Modifier.weight(1f)) { message = it }
                TextButton(onClick = {
                    val text = message.trim()
                    if (text.isNotEmpty()) run { app.graph.resonance.chat(text) }
                    message = ""
                }) { Text("Send") }
            }
        }
    }
}

@Composable
private fun FriendsTab() {
    val app = LocalApp.current
    var social by remember { mutableStateOf(CloudSocial()) }
    var name by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    val room by app.graph.resonance.current.collectAsState()
    val run = rememberRun()
    LaunchedEffect(tick) {
        while (true) {
            runCatching { app.graph.resonance.social() }.onSuccess { social = it }
            delay(15_000)
        }
    }
    fun act(block: suspend () -> Unit) = run { block(); tick++ }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, LocalBottomSpace.current + 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(name, "Friend's username", modifier = Modifier.weight(1f)) { name = it }
                TextButton(onClick = { act { app.graph.resonance.addFriend(name.trim()); name = "" } }) { Text("Add") }
            }
        }
        items(social.invites) { (from, code) -> ClickRow("$from invited you", "Tap to join room $code") { run { app.graph.resonance.join(code) } } }
        items(social.requests) { username -> ClickRow("@$username wants to be friends", "Tap to accept") { act { app.graph.resonance.addFriend(username) } } }
        items(social.friends) { f ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${f.name}  @${f.username}", style = MaterialTheme.typography.titleSmall)
                Text(f.listening?.let { "Listening to ${it.title} • ${it.artist}" } ?: "Quiet right now", style = MaterialTheme.typography.bodySmall)
                Row {
                    f.listening?.let { t -> TextButton(onClick = { app.player.playRadio(t) }) { Text("Play it too") } }
                    if (room != null) TextButton(onClick = { act { app.graph.resonance.invite(f.username); app.toast("Invite sent") } }) { Text("Invite") }
                    TextButton(onClick = { act { app.graph.resonance.removeFriend(f.username) } }) { Text("Remove") }
                }
            }
        }
        if (social.friends.isEmpty()) item { Text("Add friends to see what they're playing and invite them to rooms.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun AccountTab() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val run = rememberRun()
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, LocalBottomSpace.current + 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(settings.resonanceName, style = MaterialTheme.typography.headlineSmall) }
        item { Text("@${settings.resonanceUser}  •  ${settings.resonanceUrl}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { SwitchRow("Share what I'm listening to", "Visible to friends only", settings.resonanceShareActivity) { v -> run { app.graph.resonance.setShareActivity(v) } } }
        item {
            SliderRow("Sync tolerance", settings.resonanceToleranceMs.toFloat(), 500f..5000f, { "%.1f s".format(it / 1000f) }, 8, false) { v ->
                app.graph.settings.update { it.copy(extra = it.extra.copy(resonanceToleranceMs = v.toInt())) }
            }
        }
        item { Button(onClick = { run { app.graph.resonance.signOut() } }) { Text("Sign out") } }
        item {
            TextButton(onClick = {
                if (confirm) run { app.graph.resonance.deleteAccount() } else confirm = true
            }) { Text(if (confirm) "Tap again to delete your account for good" else "Delete account", color = MaterialTheme.colorScheme.error) }
        }
    }
}
