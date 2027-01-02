package com.cadentelite.cadence.ui.resonance

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.Dms
import com.cadentelite.cadence.resonance.Friends
import com.cadentelite.cadence.resonance.HomeFeed
import com.cadentelite.cadence.resonance.SpaceDetail
import com.cadentelite.cadence.resonance.Spaces
import com.cadentelite.cadence.resonance.User
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.emoji.EmojiText
import com.cadentelite.cadence.ui.rememberLoad
import com.cadentelite.cadence.ui.screens.TopBar
import kotlinx.serialization.json.put
import java.net.URLEncoder

fun chatRoute(id: Int, kind: String, name: String) = "community/chat/$id/$kind/${android.net.Uri.encode(name.ifBlank { "chat" })}"

/** Keeps screenshots out of community screens when the person asks for that. */
@Composable
private fun Shield() {
    val activity = LocalContext.current as? ComponentActivity ?: return
    val s = LocalSettings.current
    DisposableEffect(s.plus.blockResonanceScreenshots) {
        if (s.plus.blockResonanceScreenshots) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!s.secureScreen) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
fun ResonanceHome() {
    val app = LocalApp.current
    val api = app.graph.api
    var generation by remember { mutableIntStateOf(0) }
    val settings = LocalSettings.current
    val signedIn = remember(generation, settings.plus.role, settings.resonanceUrl) { api.signedIn }
    Shield()
    Column(Modifier.fillMaxSize()) {
        TopBar("") {
            if (signedIn) {
                InboxBell()
                Pill("Leaderboard") { app.navigate("community/board") }
                Pill("You", modifier = Modifier.padding(horizontal = 8.dp)) { app.navigate("community/account") }
            }
        }
        if (!signedIn) AuthScreen { generation++ } else {
            PasskeyPrompt()
            Hub()
        }
    }
}

@Composable
private fun Hub() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val me by api.me.collectAsState()
    val active by app.graph.rooms.current.collectAsState()
    var tab by rememberSaveable { mutableStateOf("Home") }
    var prompt by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val bottom = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)

    LaunchedEffect(Unit) { runCatching { api.loadMe() } }

    when (prompt) {
        "space" -> TextPrompt("New space", placeholder = "Name", confirm = "Create", onDismiss = { prompt = null }) { name ->
            act { api.send("POST", "spaces") { put("name", name) }; reload++ }
        }
        "invite" -> TextPrompt("Join with an invite", placeholder = "Invite code", confirm = "Join", onDismiss = { prompt = null }) { code ->
            act { api.send("POST", "spaces/join-by-code") { put("code", code.substringAfterLast('/')) }; reload++ }
        }
        "friend" -> TextPrompt("Add a friend", placeholder = "Their handle", confirm = "Send", onDismiss = { prompt = null }) { handle ->
            act { api.send("POST", "friends") { put("handle", handle) }; app.toast("Request sent"); reload++ }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Eyebrow(if (me?.role == "owner") "Signed in as Owner" else if (me?.role == "contributor") "Signed in as Contributor" else "Resonance")
            Text(me?.name ?: "Community", style = display(40), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Pills(listOf("Home", "Spaces", "Messages", "Friends", "Requests", "Discover", "Search", "Security"), tab, { it }) {
            if (it in listOf("Requests", "Discover", "Search", "Security")) app.navigate("community/social/$it") else tab = it
        }
        active?.let { room ->
            Card(strong = true, onClick = { app.navigate(chatRoute(room.id, "listening", room.name)) }) {
                Text("LIVE IN ${room.name.uppercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.surface)
                Text(room.state.track?.title ?: "Waiting for a song", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.surface, maxLines = 1)
            }
        }
        when (tab) {
            "Home" -> {
                val (state, retry) = rememberLoad("home$reload") { api.get<HomeFeed>("home") to api.get<Spaces>("spaces") }
                LazyColumn(contentPadding = bottom) {
                    when (state) {
                        Load.Loading -> item { Skeleton(5) }
                        is Load.Failed -> item { ErrorState(state.message, retry) }
                        is Load.Ready -> {
                            val (feed, spaces) = state.value
                            spaces.mine.firstOrNull { it.builtin }?.let { home ->
                                item {
                                    Card(onClick = { app.navigate("community/space/${home.id}") }) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                            Emoji(":cd_logo:", 58.dp)
                                            Column {
                                                Text("Cadence", style = display(38))
                                                Text(feed.motd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                            item { Eyebrow("Listening now", Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp)) }
                            if (feed.rooms.isEmpty()) item { Card { Text("No rooms are live. Open a listening room and start one.") } }
                            items(feed.rooms) { r ->
                                Card(onClick = { app.navigate(chatRoute(r.id, "listening", r.name)) }) {
                                    Text(r.name, style = display(30))
                                    Text("${r.listeners} listening  ·  ${r.track?.title ?: "silence"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            "Spaces" -> {
                val (state, retry) = rememberLoad("spaces$reload") { api.get<Spaces>("spaces") }
                LazyColumn(contentPadding = bottom) {
                    item {
                        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("New space", filled = true) { prompt = "space" }
                            Pill("Use an invite") { prompt = "invite" }
                        }
                    }
                    when (state) {
                        Load.Loading -> item { Skeleton(4) }
                        is Load.Failed -> item { ErrorState(state.message, retry) }
                        is Load.Ready -> {
                            items(state.value.mine) { s ->
                                Card(onClick = { app.navigate("community/space/${s.id}") }) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Emoji(s.emoji, 44.dp)
                                        Column { Text(s.name, style = MaterialTheme.typography.headlineSmall); Text(s.role, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                }
                            }
                            if (state.value.discover.isNotEmpty()) item { Eyebrow("Discover", Modifier.padding(start = 28.dp, top = 16.dp)) }
                            items(state.value.discover) { s ->
                                Card(onClick = { act { api.send("POST", "spaces/join") { put("id", s.id) }; reload++ } }) {
                                    Text("${s.name}  ·  ${s.members} members", style = MaterialTheme.typography.titleMedium)
                                    Text("Tap to join. ${s.about}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            "Messages" -> {
                val (state, retry) = rememberLoad("dms$reload") { api.get<Dms>("dms") }
                LazyColumn(contentPadding = bottom) {
                    when (state) {
                        Load.Loading -> item { Skeleton(4) }
                        is Load.Failed -> item { ErrorState(state.message, retry) }
                        is Load.Ready -> {
                            if (state.value.dms.isEmpty()) item { Card { Text("No conversations yet. Message someone from Friends or Search.") } }
                            items(state.value.dms) { dm -> Person(dm.with, "@${dm.with.handle}") { app.navigate(chatRoute(dm.id, "dm", dm.with.name)) } }
                        }
                    }
                }
            }
            "Friends" -> FriendList(reload, { reload++ }, { prompt = "friend" })
            else -> SearchPeople()
        }
    }
}

@Composable
fun Person(user: User, subtitle: String, trailing: @Composable () -> Unit = {}, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().springClick(onClick).padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Avatar(user, 48.dp)
        Column(Modifier.weight(1f)) {
            NameLine(user)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        trailing()
    }
}

fun openDm(app: com.cadentelite.cadence.ui.AppActions, act: (suspend () -> Unit) -> Unit, handle: String) = act {
    val dm = app.graph.api.post<com.cadentelite.cadence.resonance.ChannelInfo>("dms") { put("handle", handle) }
    app.navigate(chatRoute(dm.id, "dm", dm.name))
}

@Composable
private fun FriendList(reload: Int, changed: () -> Unit, add: () -> Unit) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var removing by remember { mutableStateOf<User?>(null) }
    val (state, retry) = rememberLoad("friends$reload") { api.get<Friends>("friends") }
    removing?.let { user ->
        Confirm("Remove ${user.name}?", "You will no longer be friends.", "Remove", { removing = null }) {
            act { api.send("DELETE", "friends") { put("handle", user.handle) }; changed() }
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
        item { Pill("Add a friend", filled = true, modifier = Modifier.padding(horizontal = 16.dp)) { add() } }
        when (state) {
            Load.Loading -> item { Skeleton(4) }
            is Load.Failed -> item { ErrorState(state.message, retry) }
            is Load.Ready -> {
                items(state.value.requests) { u ->
                    Person(u, "Wants to be friends", { Pill("Accept", filled = true) { act { api.send("POST", "friends") { put("handle", u.handle) }; changed() } } }) {}
                }
                items(state.value.friends) { u ->
                    val playing = u.playing
                    Person(u, if (playing != null) "Listening to ${playing.title}" else u.status.ifBlank { "@${u.handle}" }, {
                        val room = u.room
                        if (room != null) Pill("Join", filled = true) { app.navigate(chatRoute(room, "listening", "${u.name}'s room")) }
                        else if (playing != null) Pill("Play") { app.player.play(listOf(playing)) }
                        Pill("×", modifier = Modifier.padding(start = 6.dp)) { removing = u }
                    }) { openDm(app, act, u.handle) }
                }
                items(state.value.sent) { u -> Person(u, "Request sent") {} }
                if (state.value.friends.isEmpty() && state.value.requests.isEmpty()) item { Card { Text("Add friends to see what they play and join their rooms.") } }
            }
        }
    }
}

@Composable
private fun SearchPeople() {
    val app = LocalApp.current
    val act = rememberAct()
    var query by rememberSaveable { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    if (asking) TextPrompt("Search the community", query, "Name, handle or words", confirm = "Search", onDismiss = { asking = false }) { query = it.trim() }
    val (state, retry) = rememberLoad("search$query") {
        if (query.length < 2) null else app.graph.api.get<SearchReply>("search?q=${URLEncoder.encode(query, "UTF-8")}")
    }
    LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
        item { Card(onClick = { asking = true }) { Text(query.ifBlank { "Search people and messages" }, style = MaterialTheme.typography.titleLarge) } }
        when (state) {
            Load.Loading -> item { Skeleton(3) }
            is Load.Failed -> item { ErrorState(state.message, retry) }
            is Load.Ready -> state.value?.let { found ->
                items(found.people) { u -> Person(u, "@${u.handle}", { Pill("Add") { act { app.graph.api.send("POST", "friends") { put("handle", u.handle) }; app.toast("Request sent") } } }) { openDm(app, act, u.handle) } }
                items(found.messages) { m ->
                    Card(onClick = { app.navigate(chatRoute(m.channelId, "text", m.channel)) }) {
                        Eyebrow("#${m.channel} · @${m.handle}")
                        EmojiText(m.body, animate = false, maxLines = 3)
                    }
                }
            }
        }
    }
}

@kotlinx.serialization.Serializable data class FoundMessage(val id: Int, val body: String = "", val handle: String? = null, val channel: String = "", val channelId: Int = 0)
@kotlinx.serialization.Serializable data class SearchReply(val people: List<User> = emptyList(), val messages: List<FoundMessage> = emptyList())

@Composable
fun SpaceScreen(id: Int) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<User?>(null) }
    val (state, retry) = rememberLoad("space$id:$reload") { api.get<SpaceDetail>("spaces/$id") }
    adding?.let { kind ->
        TextPrompt("New $kind channel", placeholder = "name", confirm = "Create", onDismiss = { adding = null }) { name ->
            act { api.send("POST", "spaces/$id/channels") { put("name", name); put("kind", kind) }; reload++ }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton() }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    val space = state.value
                    val manages = space.role == "owner" || space.role == "moderator"
                    item {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            Emoji(space.emoji, 72.dp)
                            Text(space.name, style = display(52))
                            Text(space.about, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(space.channels) { c ->
                        val icon = when (c.kind) {
                            "listening" -> ":cd_headphones:"
                            "stage" -> ":cd_star:"
                            "announce" -> ":cd_bolt:"
                            "forum" -> ":cd_gem:"
                            else -> ":cd_note:"
                        }
                        Card(onClick = { app.navigate(chatRoute(c.id, c.kind, c.name)) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Emoji(icon, 34.dp, animate = false)
                                Column(Modifier.weight(1f)) { Text(c.name, style = MaterialTheme.typography.titleLarge); if (c.topic.isNotBlank()) Text(c.topic, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                if (c.unread > 0) Pill(if (c.unread > 99) "99+" else "${c.unread}", true) { app.navigate(chatRoute(c.id, c.kind, c.name)) }
                            }
                        }
                    }
                    item { Events(id, manages) }
                    if (manages) item { Pills(listOf("text", "forum", "listening", "stage", "announce"), "", { "+ $it" }) { adding = it } }
                    item { Eyebrow("${space.members.size} members", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp)) }
                    items(space.members) { m ->
                        Person(m, m.spaceRole + if (m.online) " · online" else "") {
                            if (manages && m.role != "owner") picked = if (picked?.id == m.id) null else m else openDm(app, act, m.handle)
                        }
                        if (picked?.id == m.id) {
                            Pills(listOf("message", "moderator", "member", "muted", "banned"), "", { it }) { choice ->
                                picked = null
                                if (choice == "message") openDm(app, act, m.handle)
                                else act { api.send("POST", "spaces/$id/members") { put("handle", m.handle); put("role", choice) }; reload++ }
                            }
                        }
                    }
                }
            }
        }
    }
}
