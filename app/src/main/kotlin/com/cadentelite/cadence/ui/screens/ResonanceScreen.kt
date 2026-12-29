package com.cadentelite.cadence.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.together.Access
import com.cadentelite.cadence.together.PublicRoom
import com.cadentelite.cadence.together.Room
import com.cadentelite.cadence.together.RoomRules
import com.cadentelite.cadence.together.Safety
import com.cadentelite.cadence.together.Share
import com.cadentelite.cadence.together.Sharing
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.shareText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } }
}

@Composable
fun ResonanceScreen() {
    val app = LocalApp.current
    val together = app.graph.together
    val room by together.room.collectAsState()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = LocalBottomSpace.current + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Resonance")
        val r = room
        if (r == null) Lobby() else InRoom(r)
    }
}

@Composable
private fun Lobby() {
    val app = LocalApp.current
    val together = app.graph.together
    val account by app.graph.session.account.collectAsState()
    val rejection by together.rejection.collectAsState()
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var hosting by rememberSaveable { mutableStateOf(false) }
    val identity = remember(account) { together.identity() }

    Panel {
        Text("You appear as", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(identity, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        if (account == null) TextButton(onClick = { app.navigate("login") }) { Text("Sign in to use your YouTube handle") }
    }
    if (hosting) {
        HostSetup({ hosting = false }) { together.create(it) }
        return
    }
    Button(onClick = { hosting = true }, Modifier.fillMaxWidth()) { Text("Host a room") }
    Panel {
        Text("Join with a code", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(code, { code = it.uppercase().filter(Char::isLetterOrDigit).take(12) }, Modifier.fillMaxWidth(), label = { Text("Room code") }, singleLine = true)
        if (rejection == "PASSWORD" || password.isNotEmpty()) {
            OutlinedTextField(
                password, { password = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Room password") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
        } else {
            TextButton(onClick = { together.rejection.value = "PASSWORD" }) { Text("This room has a password") }
        }
        FilledTonalButton(onClick = { together.join(code, password) }, Modifier.fillMaxWidth(), enabled = code.length >= 4) { Text("Join") }
    }
    RoomSearch { picked ->
        code = picked.code
        if (picked.locked) together.rejection.value = "PASSWORD" else together.join(picked.code, "")
    }
}

@Composable
private fun RoomSearch(onPick: (PublicRoom) -> Unit) {
    val app = LocalApp.current
    val hub = app.graph.together.hub
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var rooms by remember { mutableStateOf<List<PublicRoom>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun load() {
        scope.launch {
            runCatching { hub.search(query) }.onSuccess { found ->
                rooms = found.filter { Safety.isAllowed("${it.name} ${it.description} ${it.host}") }
                problem = null
            }.onFailure { problem = it.message }
        }
    }
    LaunchedEffect(Unit) { if (hub.configured) load() }
    Panel {
        Text("Public rooms", style = MaterialTheme.typography.titleLarge)
        if (!hub.configured) {
            Text("Room search and chat need a Resonance hub. Add its https address in Settings › Resonance.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { app.navigate("settings/together") }) { Text("Open settings") }
            return@Panel
        }
        OutlinedTextField(
            query, { query = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Search by room name") }, singleLine = true,
            trailingIcon = { IconButton(onClick = { load() }) { Icon(Icons.Rounded.Search, "Search") } },
        )
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (rooms?.isEmpty() == true) Text("No public rooms right now.")
        rooms?.forEach { found ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(found.name, style = MaterialTheme.typography.titleMedium)
                    Text("${found.host} • ${found.people}/${found.max}  ${found.description}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                if (found.locked) Icon(Icons.Rounded.Lock, "Password needed")
                TextButton(onClick = { onPick(found) }) { Text("Join") }
            }
        }
    }
}

/** Hosting asks about access and moderation first; the code appears only afterwards. */
@Composable
private fun HostSetup(onCancel: () -> Unit, onCreate: (RoomRules) -> Unit) {
    var rules by remember { mutableStateOf(RoomRules()) }
    var step by rememberSaveable { mutableStateOf(0) }
    val problem = when {
        !Safety.isAllowed("${rules.name} ${rules.description} ${rules.houseRules.replace("No sexual content.", "")}") -> "Names and rules can't contain sexual content."
        rules.access == Access.PASSWORD && rules.password.length < 4 -> "Use a password of 4 characters or more."
        else -> null
    }
    Panel {
        Text(listOf("1 of 3 · Your room", "2 of 3 · Who can come in", "3 of 3 · Moderation")[step], style = MaterialTheme.typography.titleLarge)
        when (step) {
            0 -> {
                OutlinedTextField(rules.name, { rules = rules.copy(name = it.take(40)) }, Modifier.fillMaxWidth(), label = { Text("Room name") }, singleLine = true)
                OutlinedTextField(rules.description, { rules = rules.copy(description = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text("What are you playing? (optional)") })
                OutlinedTextField(rules.houseRules, { rules = rules.copy(houseRules = it.take(300)) }, Modifier.fillMaxWidth(), label = { Text("House rules") })
            }
            1 -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Access.entries.forEach { FilterChip(rules.access == it, { rules = rules.copy(access = it, password = if (it == Access.PRIVATE) "" else rules.password) }, { Text(it.label) }) }
                }
                Text(rules.access.help, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rules.access != Access.PRIVATE) {
                    OutlinedTextField(
                        rules.password, { rules = rules.copy(password = it.take(40)) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (rules.access == Access.PUBLIC) "Password (optional)" else "Password") }, visualTransformation = PasswordVisualTransformation(),
                    )
                }
                SwitchRow("Ask me before someone joins", null, rules.askBeforeJoin) { rules = rules.copy(askBeforeJoin = it) }
                SwitchRow("Let guests in", "Off keeps it to signed in listeners", rules.allowGuests) { rules = rules.copy(allowGuests = it) }
                SliderRow("Room size", rules.maxPeople.toFloat(), 2f..50f, { "${it.toInt()} people" }) { rules = rules.copy(maxPeople = it.toInt()) }
            }
            else -> {
                SwitchRow("Song suggestions", null, rules.allowSuggestions) { rules = rules.copy(allowSuggestions = it) }
                SwitchRow("Text chat", "Needs a hub", rules.allowChat) { rules = rules.copy(allowChat = it) }
                SwitchRow("Sharing playlists and settings", "Needs a hub", rules.allowSharing) { rules = rules.copy(allowSharing = it) }
                SwitchRow("Block links", "Stops spam and unsafe sites", rules.blockLinks) { rules = rules.copy(blockLinks = it) }
                SwitchRow("Allow explicit songs", null, rules.allowExplicit) { rules = rules.copy(allowExplicit = it) }
                SliderRow("Slow mode", rules.slowModeSeconds.toFloat(), 1f..30f, { "${it.toInt()}s between messages" }) { rules = rules.copy(slowModeSeconds = it.toInt()) }
                OutlinedTextField(rules.blockedWords, { rules = rules.copy(blockedWords = it.take(200)) }, Modifier.fillMaxWidth(), label = { Text("Extra blocked words, comma separated") })
                Text("Sexual content is always blocked.", style = MaterialTheme.typography.bodySmall)
            }
        }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { if (step == 0) onCancel() else step-- }) { Text(if (step == 0) "Cancel" else "Back") }
            Button(onClick = { if (step < 2) step++ else onCreate(rules) }, enabled = problem == null) { Text(if (step < 2) "Next" else "Open room") }
        }
    }
}

@Composable
private fun InRoom(r: Room) {
    val app = LocalApp.current
    val context = LocalContext.current
    val together = app.graph.together
    var message by rememberSaveable { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    Panel {
        if (r.host && r.rules.name.isNotBlank()) Text(r.rules.name, style = MaterialTheme.typography.titleLarge)
        if (r.joined) Text(r.code, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        Text(r.status)
        r.current?.let { Text("${it.title} • ${it.artist}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.joined) Button(onClick = { shareText(context, "Listen with me on Cadence. Room code: ${r.code}") }) { Text("Invite") }
            if (r.joined && !r.host) FilledTonalButton(onClick = { together.resync() }) { Text("Sync now") }
            TextButton(onClick = { together.leave() }) { Text("Leave") }
        }
    }
    r.asks.forEach { ask ->
        Panel {
            Text("${ask.name} wants to join", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { together.approve(ask, false) }) { Text("Decline") }
                Button(onClick = { together.approve(ask, true) }) { Text("Accept") }
            }
        }
    }
    r.suggestions.forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${s.from}: ${s.track.title}", Modifier.weight(1f))
            TextButton(onClick = { together.answer(s, false) }) { Text("Skip") }
            Button(onClick = { together.answer(s, true) }) { Text("Play next") }
        }
    }
    if (r.members.isNotEmpty()) Panel {
        Text("In this room · ${r.members.size}", style = MaterialTheme.typography.titleMedium)
        r.members.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name + (if (m.host) " (host)" else "") + (if (!m.connected) " • away" else ""), Modifier.weight(1f))
                if (r.host && m.id != r.selfId) {
                    TextButton(onClick = { together.makeHost(m) }) { Text("Make host") }
                    TextButton(onClick = { together.kick(m) }) { Text("Remove") }
                }
            }
        }
    }
    if (r.joined && together.hub.configured) Panel {
        Text("Room chat", style = MaterialTheme.typography.titleMedium)
        r.chatError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        r.chat.takeLast(40).forEach { m ->
            Column {
                Text(m.from, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (m.text.isNotBlank()) Text(m.text)
                m.share?.let { share ->
                    FilledTonalButton(onClick = { app.graph.scope.launch { app.toast(Sharing.accept(app.graph, share)) } }) {
                        Text("Import ${share.title}" + if (share.songs.isNotEmpty()) " (${share.songs.size})" else "")
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { importing = true }) { Icon(Icons.Rounded.Add, "Share something") }
            OutlinedTextField(message, { message = it.take(400) }, Modifier.weight(1f), placeholder = { Text("Message") }, maxLines = 3)
            IconButton(onClick = { together.say(message); message = "" }, enabled = message.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
        }
    }
    if (importing) SharePicker({ importing = false }) { together.say("", it) }
    if (r.queue.isNotEmpty()) Panel {
        Text("Up next in the room", style = MaterialTheme.typography.titleMedium)
        r.queue.take(12).forEach { Text("${it.title} • ${it.artist}", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun SharePicker(close: () -> Unit, send: (Share) -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.library.dao
    var cadence by remember { mutableStateOf(false) }
    val playlists by dao.playlists().collectAsState(initial = emptyList())
    fun pick(build: suspend () -> Share) {
        app.graph.scope.launch {
            val share = build()
            if (share.songs.isEmpty() && share.data.isEmpty()) app.toast("Nothing to share there (phone files stay on your phone)") else send(share)
        }
        close()
    }
    val system = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val share = Sharing.fromFile(context, uri)
            if (share == null) app.toast("Only playlist files (CSV, M3U or Cadence JSON) can be shared") else send(share)
            close()
        }
    }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (!cadence) {
                ClickRow("Cadence picker", "Playlists, liked, most played, themes, sound settings") { cadence = true }
                ClickRow("System picker", "A playlist file: CSV, M3U or JSON") { system.launch(arrayOf("text/*", "application/json", "audio/x-mpegurl")) }
            } else {
                ClickRow("Liked songs") { pick { Sharing.songs("Liked songs", app.library.likedTracks()) } }
                ClickRow("Most played (stats)") { pick { Sharing.stats(dao.mostPlayed(50).first().map { it.toTrack() }) } }
                ClickRow("Recently played") { pick { Sharing.songs("Recently played", dao.recent(50).first().map { it.toTrack() }) } }
                ClickRow("Current queue") { pick { Sharing.songs("My queue", app.graph.player.state.value.queue) } }
                playlists.forEach { p -> ClickRow(p.name, "${p.count} songs") { pick { Sharing.songs(p.name, dao.playlistSongs(p.id).first().map { it.toTrack() }) } } }
                val settings = app.graph.settings.value
                ClickRow("My sound settings", "Equalizer and audio (JSON)") { pick { Sharing.sound(settings) } }
                settings.customThemes.forEach { theme -> ClickRow("Theme: ${theme.name}") { pick { Sharing.theme(theme) } } }
            }
        }
    }
}
