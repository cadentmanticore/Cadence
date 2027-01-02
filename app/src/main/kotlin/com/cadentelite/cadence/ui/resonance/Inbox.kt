package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.NoteList
import com.cadentelite.cadence.resonance.Sent
import com.cadentelite.cadence.ui.screens.TopBar
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.emoji.EmojiText
import com.cadentelite.cadence.ui.rememberLoad
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import java.text.DateFormat
import java.util.Date

private var unreadCache = 0

/** The bell at the top of Home. Checks once a minute while it is on screen. */
@Composable
fun InboxBell() {
    val app = LocalApp.current
    var unread by remember { mutableIntStateOf(unreadCache) }
    LaunchedEffect(Unit) {
        while (true) {
            if (app.graph.api.signedIn) {
                runCatching { app.graph.api.get<NoteList>("notifications") }.onSuccess {
                    unread = it.unread
                    unreadCache = it.unread
                }
            }
            delay(60_000)
        }
    }
    IconButton(onClick = { app.navigate("inbox") }) {
        BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
            Icon(Icons.Rounded.Notifications, "Notifications")
        }
    }
}

private fun kindEmoji(kind: String) = when (kind) {
    "announcement" -> ":cd_logo:"
    "ping" -> ":cd_wow:"
    "friend", "dm" -> ":cd_heart:"
    "invite" -> ":cd_headphones:"
    "event" -> ":cd_fire:"
    else -> ":cd_note:"
}

@Composable
fun InboxScreen() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val uri = LocalUriHandler.current
    val me by api.me.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var composing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (api.signedIn) runCatching { api.loadMe() } }

    Column(Modifier.fillMaxSize()) {
        TopBar("Notifications") {
            if (me?.role == "owner" || me?.role == "admin") Pill(if (composing) "Close" else "Send", filled = !composing) { composing = !composing }
        }
        if (!api.signedIn) {
            Card {
                Text("Sign in to Cadence to receive notifications.")
                Pill("Sign in", filled = true) { app.navigate("together") }
            }
            return@Column
        }
        val (state, retry) = rememberLoad("inbox$reload") { api.get<NoteList>("notifications") }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            if (composing) item { Composer { composing = false; reload++ } }
            item {
                Pills(listOf("Mark all read", "Requests"), "", { it }) { choice ->
                    if (choice == "Requests") app.navigate("community/social/Requests")
                    else act { api.send("POST", "notifications/read"); unreadCache = 0; reload++ }
                }
            }
            when (state) {
                Load.Loading -> item { Skeleton(5) }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    if (state.value.notifications.isEmpty()) item { Card { Text("Nothing yet. Pings, mentions and announcements land here.") } }
                    items(state.value.notifications, key = { it.id }) { n ->
                        Card(strong = false, onClick = {
                            act { api.send("POST", "notifications/read") { put("id", n.id) }; reload++ }
                            when {
                                n.link.startsWith("https://") -> uri.openUri(n.link)
                                n.link == "cadence://requests" || n.kind == "friend" -> app.navigate("community/social/Requests")
                                n.link.startsWith("cadence://space/") -> app.navigate("community/space/${n.link.substringAfterLast('/')}")
                                n.link == "cadence://export" -> app.navigate("community/social/Security")
                            }
                        }) {
                            Emoji(kindEmoji(n.kind), 28.dp)
                            Text((if (n.read) "" else "● ") + n.title, style = MaterialTheme.typography.titleMedium)
                            if (n.body.isNotBlank()) EmojiText(n.body, color = MaterialTheme.colorScheme.onSurfaceVariant, animate = false, maxLines = 4)
                            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(n.at)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Owner and admins only; the server enforces it too. */
@Composable
private fun Composer(done: () -> Unit) {
    val app = LocalApp.current
    val act = rememberAct()
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var handles by rememberSaveable { mutableStateOf("") }
    var audience by rememberSaveable { mutableStateOf("all") }
    var ping by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Send a notification", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "Everyone", "handles" to "Chosen people", "contributor" to "Contributors", "moderator" to "Moderators", "admin" to "Admins")
                    .forEach { (value, label) -> Pill(label, audience == value) { audience = value } }
            }
            if (audience == "handles") OutlinedTextField(handles, { handles = it }, Modifier.fillMaxWidth(), label = { Text("Handles, separated by spaces") })
            OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
            OutlinedTextField(body, { body = it.take(600) }, Modifier.fillMaxWidth(), label = { Text("Message") }, minLines = 3)
            Pill(if (ping) "Ping: buzzes phones" else "Announcement", ping) { ping = !ping }
            Pill(if (busy) "Sending…" else "Send now", filled = true) {
                if (!busy && title.isNotBlank()) act {
                    busy = true
                    try {
                        val reply = app.graph.api.post<Sent>("notifications/send") {
                            put("title", title); put("body", body); put("audience", audience); put("ping", ping)
                            if (audience == "handles") put("handles", JsonArray(handles.split(' ', ',').filter { it.isNotBlank() }.map { JsonPrimitive(it) }))
                        }
                        app.toast("Sent to ${reply.sent}")
                        done()
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }
}
