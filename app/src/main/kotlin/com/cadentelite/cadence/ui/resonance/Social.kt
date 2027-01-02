package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.DeviceSessions
import com.cadentelite.cadence.resonance.DiscoverPage
import com.cadentelite.cadence.resonance.DmRequests
import com.cadentelite.cadence.resonance.ExportState
import com.cadentelite.cadence.resonance.FriendRequests
import com.cadentelite.cadence.resonance.Friends
import com.cadentelite.cadence.resonance.Redeemed
import com.cadentelite.cadence.resonance.SearchAll
import com.cadentelite.cadence.ui.screens.TopBar
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.emoji.EmojiText
import com.cadentelite.cadence.ui.rememberLoad
import kotlinx.coroutines.delay
import kotlinx.serialization.json.put
import java.net.URLEncoder

private val tabs = listOf("Requests", "Discover", "Search", "Blocked", "Security")

@Composable
fun SocialScreen(start: String) {
    val app = LocalApp.current
    var tab by rememberSaveable { mutableStateOf(start.takeIf { it in tabs } ?: "Requests") }
    Column(Modifier.fillMaxSize()) {
        TopBar("Community")
        Pills(tabs, tab, { it }) { tab = it }
        if (!app.graph.api.signedIn) {
            Card {
                Text("These need a Cadence account.")
                Pill("Sign in", filled = true) { app.navigate("together") }
            }
            return@Column
        }
        when (tab) {
            "Requests" -> RequestsTab()
            "Discover" -> DiscoverTab()
            "Search" -> SearchTab()
            "Blocked" -> BlockedTab()
            else -> SecurityTab()
        }
    }
}

@Composable
private fun Feed(content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp), content = content)

private fun <T> LazyListScope.loaded(state: Load<T>, retry: () -> Unit, show: LazyListScope.(T) -> Unit) {
    when (state) {
        Load.Loading -> item { Skeleton(4) }
        is Load.Failed -> item { ErrorState(state.message, retry) }
        is Load.Ready -> show(state.value)
    }
}

@Composable
private fun RequestsTab() {
    val api = LocalApp.current.graph.api
    val act = rememberAct()
    var reload by remember { mutableIntStateOf(0) }
    val (state, retry) = rememberLoad("requests$reload") { api.get<FriendRequests>("friends/requests") to api.get<DmRequests>("dm-requests") }
    fun answer(path: String) = act { api.send("POST", path); reload++ }
    Feed {
        loaded(state, retry) { (friends, dms) ->
            if (friends.requests.isEmpty() && dms.requests.isEmpty()) item { Card { Text("No requests waiting.") } }
            items(friends.requests, key = { "f${it.id}" }) { r ->
                Card {
                    NameLine(r.from)
                    Text("@${r.from.handle} wants to be friends", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Accept", filled = true) { answer("friends/requests/${r.id}/accept") }
                        Pill("Decline") { answer("friends/requests/${r.id}/decline") }
                    }
                }
            }
            items(dms.requests, key = { "d${it.id}" }) { r ->
                Card {
                    NameLine(r.from)
                    EmojiText(r.preview, color = MaterialTheme.colorScheme.onSurfaceVariant, animate = false, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Accept", filled = true) { answer("dm-requests/${r.id}/accept") }
                        Pill("Reject") { answer("dm-requests/${r.id}/reject") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverTab() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var query by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableIntStateOf(1) }
    var reload by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(300)
        asked = query
        page = 1
    }
    val (state, retry) = rememberLoad(Triple(asked, page, reload)) { api.get<DiscoverPage>("spaces/discover?q=${URLEncoder.encode(asked, "UTF-8")}&page=$page") }
    Feed {
        item {
            Card {
                OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Find public spaces") }, singleLine = true)
                OutlinedTextField(code, { code = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Invite code or link") }, singleLine = true)
                Pill("Join by invite", filled = true) {
                    if (code.isNotBlank()) act {
                        val reply = api.post<Redeemed>("spaces/join-by-code") { put("code", code.substringAfterLast('/')) }
                        code = ""
                        app.navigate("community/space/${reply.id}")
                    }
                }
            }
        }
        loaded(state, retry) { found ->
            if (found.spaces.isEmpty()) item { Card { Text("No public spaces match.") } }
            items(found.spaces, key = { it.id }) { s ->
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Emoji(s.emoji, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            Text("${s.members} members" + s.tags.joinToString("") { "  #$it" }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (s.about.isNotBlank()) Text(s.about, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Pill(if (s.joined) "Open" else "Join", filled = !s.joined) {
                        act {
                            if (!s.joined) api.send("POST", "spaces/${s.id}/join")
                            reload++
                            app.navigate("community/space/${s.id}")
                        }
                    }
                }
            }
            if (found.more || page > 1) item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (page > 1) Pill("Previous") { page-- }
                    if (found.more) Pill("Next") { page++ }
                }
            }
        }
    }
}

@Composable
private fun SearchTab() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf(SearchAll()) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        error = ""
        if (query.isBlank()) {
            result = SearchAll()
            return@LaunchedEffect
        }
        delay(350)
        try {
            result = api.get("search?q=${URLEncoder.encode(query.trim(), "UTF-8")}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message.orEmpty()
        }
    }
    Feed {
        item { Card { OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Messages, people, spaces, rooms") }, singleLine = true) } }
        if (error.isNotBlank()) item { Card { Text(error, color = MaterialTheme.colorScheme.error) } }
        if (result.users.isNotEmpty()) item { Eyebrow("People") }
        items(result.users, key = { "u${it.id}" }) { u ->
            Card {
                NameLine(u)
                Text("@${u.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Add friend", filled = true) { act { api.send("POST", "friends/request/${u.handle}"); app.toast("Request sent") } }
                    Pill("Ping") { act { api.send("POST", "users/${u.handle}/ping"); app.toast("Pinged @${u.handle}") } }
                    Pill("Block") { act { api.send("POST", "blocks") { put("handle", u.handle) }; app.toast("Blocked @${u.handle}") } }
                }
            }
        }
        if (result.spaces.isNotEmpty()) item { Eyebrow("Spaces") }
        items(result.spaces, key = { "s${it.id}" }) { s -> Card(onClick = { act { api.send("POST", "spaces/${s.id}/join"); app.navigate("community/space/${s.id}") } }) { Text(s.name, style = MaterialTheme.typography.titleMedium) } }
        if (result.rooms.isNotEmpty()) item { Eyebrow("Rooms") }
        items(result.rooms, key = { "r${it.id}" }) { r -> Card(onClick = { app.navigate(chatRoute(r.id, "listening", r.name)) }) { Text(r.name, style = MaterialTheme.typography.titleMedium) } }
        if (result.messages.isNotEmpty()) item { Eyebrow("Messages") }
        items(result.messages, key = { "m${it.id}" }) { m ->
            Card(onClick = { app.navigate(chatRoute(m.channelId, "text", m.channel)) }) {
                Text("@${m.handle.orEmpty()} in ${m.channel}", style = MaterialTheme.typography.labelMedium)
                EmojiText(m.body, animate = false, maxLines = 3)
            }
        }
    }
}

@Composable
private fun BlockedTab() {
    val api = LocalApp.current.graph.api
    val act = rememberAct()
    var reload by remember { mutableIntStateOf(0) }
    val (state, retry) = rememberLoad("blocked$reload") { api.get<Friends>("friends") }
    Feed {
        loaded(state, retry) { list ->
            if (list.blocked.isEmpty()) item { Card { Text("You have not blocked anyone.") } }
            items(list.blocked, key = { it.id }) { u ->
                Card {
                    NameLine(u)
                    Pill("Unblock") { act { api.send("DELETE", "blocks/${u.handle}"); reload++ } }
                }
            }
        }
    }
}

@Composable
private fun SecurityTab() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val uri = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    var reload by remember { mutableIntStateOf(0) }
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    val me = api.me.value
    val (sessions, retry) = rememberLoad("sessions$reload") { api.get<DeviceSessions>("sessions") }
    var export by remember { mutableStateOf(ExportState()) }
    LaunchedEffect(reload) {
        runCatching { api.loadMe() }
        do {
            export = runCatching { api.get<ExportState>("me/export") }.getOrDefault(ExportState())
            delay(3_000)
        } while (export.state == "queued" || export.state == "running")
    }
    if (deleting) Confirm("Delete your account?", "You are signed out everywhere now. Everything is erased after 30 days.", "Delete", { deleting = false }) {
        act {
            api.send("POST", "me/delete") { put("confirm", handle) }
            api.forget()
            app.back()
        }
    }
    Feed {
        item { Eyebrow("Signed-in devices") }
        loaded(sessions, retry) { list ->
            items(list.sessions, key = { it.id }) { s ->
                Card {
                    Text(s.device + if (s.current) "  ·  this phone" else "", style = MaterialTheme.typography.titleMedium)
                    Text("Last used ${s.used.take(10)}", style = MaterialTheme.typography.bodySmall)
                    if (!s.current) Pill("Sign out") { act { api.send("DELETE", "sessions/${s.id}"); reload++ } }
                }
            }
            if (list.sessions.size > 1) item { Card { Pill("Sign out every other device", filled = true) { act { api.send("DELETE", "sessions"); reload++ } } } }
        }
        item {
            Card {
                Text("Change password", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(current, { current = it }, Modifier.fillMaxWidth(), label = { Text("Current password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(next, { next = it }, Modifier.fillMaxWidth(), label = { Text("New password (10+ characters)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Pill("Change and sign out others", filled = true) {
                    act {
                        api.send("POST", "account/change-password") { put("current", current); put("password", next) }
                        current = ""; next = ""; reload++
                        app.toast("Password changed")
                    }
                }
            }
        }
        item {
            Card {
                Text("Email", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email address") }, singleLine = true)
                OutlinedTextField(code, { code = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Code from the email") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Send code") { act { api.send("POST", "auth/verify-email/request") { put("email", email) }; app.toast("Code sent") } }
                    Pill("Verify", filled = true) { act { api.send("POST", "auth/verify-email/confirm") { put("email", email); put("code", code) }; app.toast("Email verified") } }
                }
            }
        }
        item {
            Card {
                Text("Your data", style = MaterialTheme.typography.titleLarge)
                Text("A zip with your profile, settings, spaces, direct messages and file list.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val link = export.url
                when {
                    link != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Download", filled = true) { uri.openUri(link) }
                        Pill("Copy link") { clipboard.setText(AnnotatedString(link)) }
                    }
                    export.state == "queued" || export.state == "running" -> Text("Preparing…")
                    else -> Pill("Export my data") { act { api.send("POST", "me/export"); reload++ } }
                }
            }
        }
        item {
            Card {
                Text("Delete account", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(handle, { handle = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Type your handle (${me?.handle.orEmpty()})") }, singleLine = true)
                Pill("Delete my account") { if (handle.isNotBlank() && handle == api.me.value?.handle) deleting = true else app.toast("Type your handle exactly") }
            }
        }
    }
}
