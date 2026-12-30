package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.resonance.Card
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.ui.resonance.display
import com.cadentelite.cadence.ui.resonance.rememberAct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val SERVER_REPO = "cadentmanticore/cadence-server"

@Serializable private data class GitHubUser(val login: String = "")
@Serializable private data class Codespace(val name: String, val state: String = "", val display_name: String? = null)
@Serializable private data class Codespaces(val codespaces: List<Codespace> = emptyList())

/** Calls GitHub with the personal token stored in the encrypted vault. The token goes to GitHub only. */
private suspend fun github(graph: Graph, method: String, path: String, body: String? = null): String = withContext(Dispatchers.IO) {
    val token = graph.vault.get("github.pat")
    val request = Request.Builder().url("https://api.github.com/$path")
        .header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json")
        .method(method, body?.toRequestBody("application/json".toMediaType()) ?: if (method == "POST") "".toRequestBody() else null)
        .build()
    graph.http.newCall(request).execute().use { r ->
        val text = r.body?.string().orEmpty()
        if (!r.isSuccessful) error(
            when (r.code) {
                401 -> "GitHub rejected the token"
                403, 404 -> "The token lacks the codespace permission, or the repository is empty"
                else -> "GitHub answered ${r.code}"
            },
        )
        text
    }
}

@Composable
fun GitHubScreen() {
    val app = LocalApp.current
    val graph = app.graph
    val act = rememberAct()
    val uri = LocalUriHandler.current
    var token by remember { mutableStateOf(graph.vault.get("github.pat")) }
    var asking by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf("") }
    var spaces by remember { mutableStateOf<List<Codespace>>(emptyList()) }
    var deleting by remember { mutableStateOf<Codespace?>(null) }
    var removing by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(token, reload) {
        if (token.isEmpty()) return@LaunchedEffect
        runCatching {
            login = graph.api.json.decodeFromString(GitHubUser.serializer(), github(graph, "GET", "user")).login
            spaces = graph.api.json.decodeFromString(Codespaces.serializer(), github(graph, "GET", "repos/$SERVER_REPO/codespaces")).codespaces
        }.onFailure { app.toast(it.message ?: "GitHub failed") }
    }
    if (asking) TextPrompt("Personal access token", placeholder = "github_pat_…", confirm = "Save", onDismiss = { asking = false }) { value ->
        graph.vault.put("github.pat", value.trim())
        token = value.trim()
    }
    if (removing) Confirm("Forget the token?", "It is erased from this phone.", "Forget", { removing = false }) {
        graph.vault.put("github.pat", "")
        token = ""
        login = ""
        spaces = emptyList()
    }
    deleting?.let { c ->
        Confirm("Delete codespace?", "${c.name} and anything not pushed will be lost.", "Delete", { deleting = null }) {
            act { github(graph, "DELETE", "user/codespaces/${c.name}"); reload++ }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            item { Text("GitHub.", Modifier.padding(horizontal = 24.dp), style = display(60)) }
            item {
                Card {
                    Text(if (login.isNotEmpty()) "Connected as $login" else "Token and Codespaces", style = MaterialTheme.typography.headlineSmall)
                    Text("A token with the Codespaces permission lets Cadence start your own server. It is encrypted on this phone and never sent to Resonance.")
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(if (token.isEmpty()) "Add token" else "Replace token", filled = true) { asking = true }
                        Pill("Create on GitHub") { uri.openUri("https://github.com/settings/tokens/new?scopes=codespace,read:user&description=Cadence") }
                        if (token.isNotEmpty()) Pill("Forget") { removing = true }
                    }
                }
            }
            if (token.isNotEmpty()) item {
                Card(onClick = { act { github(graph, "POST", "repos/$SERVER_REPO/codespaces", "{}"); app.toast("Creating. This takes a few minutes."); reload++ } }) {
                    Text("+ New server codespace", style = MaterialTheme.typography.titleLarge)
                    Text("Runs $SERVER_REPO with its database, set up automatically.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(spaces) { c ->
                Card {
                    Text(c.display_name ?: c.name, style = MaterialTheme.typography.titleLarge)
                    Text(c.state)
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Start") { act { github(graph, "POST", "user/codespaces/${c.name}/start"); reload++ } }
                        Pill("Stop") { act { github(graph, "POST", "user/codespaces/${c.name}/stop"); reload++ } }
                        Pill("Use as my server", filled = true) {
                            act { graph.api.setServer("https://${c.name}-3000.app.github.dev"); app.toast("Set. Make port 3000 public in the codespace.") }
                        }
                        Pill("Refresh") { reload++ }
                        Pill("Delete") { deleting = c }
                    }
                }
            }
        }
    }
}
