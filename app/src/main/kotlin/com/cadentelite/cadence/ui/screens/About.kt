package com.cadentelite.cadence.ui.screens

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.BuildConfig
import com.cadentelite.cadence.R
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace

/** Add your links here. An empty link shows "Link coming soon". */
private const val GITHUB_URL = "https://github.com/cadentmanticore/Cadence"
private const val DISCORD_URL = ""

private class Contributor(val name: String, val tags: List<String>, val avatar: String? = null)

private val creator = Contributor("cadentmanticore", listOf("Creator of Cadence", "Owner"), "https://github.com/cadentmanticore.png")

@kotlinx.serialization.Serializable
private data class RepoContributor(val login: String, val avatar_url: String = "", val contributions: Int = 0, val type: String = "User")

/** Everyone who has committed to Cadence or its server, read from GitHub. */
private suspend fun loadContributors(graph: com.cadentelite.cadence.Graph): List<Contributor> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val found = listOf("cadentmanticore/Cadence", "cadentmanticore/cadence-server").flatMap { repo ->
        runCatching {
            graph.http.newCall(okhttp3.Request.Builder().url("https://api.github.com/repos/$repo/contributors?per_page=50").build()).execute().use { r ->
                graph.api.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(RepoContributor.serializer()), r.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }
    listOf(creator) + found.filter { it.type == "User" && !it.login.equals(creator.name, true) }.distinctBy { it.login }
        .map { Contributor(it.login, listOf("Contributor", "${it.contributions} commits"), it.avatar_url) }
}

@Composable
fun AboutScreen() {
    val app = LocalApp.current
    val uri = LocalUriHandler.current
    fun open(link: String) = if (link.isBlank()) app.toast("Link coming soon") else uri.openUri(link)
    var contributors by remember { mutableStateOf(listOf(creator)) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { contributors = loadContributors(app.graph) }
    fun tapLogo() {
        if (app.graph.settings.value.plus.developer) {
            app.navigate("settings/developer")
            return
        }
        taps++
        if (taps >= 7) {
            app.graph.settings.update { it.plus { copy(developer = true) } }
            app.toast("Developer options enabled")
        } else if (taps >= 3) {
            app.toast("${7 - taps} more taps to developer options")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("About")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp), modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(112.dp).clip(RoundedCornerShape(32.dp)).background(Color.Black).clickable { tapLogo() }, contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_brand), null, Modifier.size(120.dp), tint = Color.Unspecified)
                    }
                    Text("Cadence", style = MaterialTheme.typography.headlineLarge)
                    Text("Version ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 8.dp)) {
                        FilledTonalIconButton(onClick = { open(GITHUB_URL) }, Modifier.size(56.dp)) {
                            Icon(painterResource(R.drawable.ic_github), "GitHub", Modifier.size(28.dp))
                        }
                        FilledTonalIconButton(onClick = { open(DISCORD_URL) }, Modifier.size(56.dp)) {
                            Icon(painterResource(R.drawable.ic_discord), "Discord", Modifier.size(28.dp))
                        }
                    }
                }
            }
            item {
                Group("Contributors") {
                    contributors.forEach { person ->
                        Row(Modifier.fillMaxWidth().clickable { open("https://github.com/${person.name}") }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Text(person.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                person.avatar?.let { coil.compose.AsyncImage(it, null, Modifier.size(48.dp)) }
                            }
                            Column(Modifier.padding(start = 14.dp)) {
                                Text(person.name, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    person.tags.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Cadence is licensed under GPL-3.0",
                    Modifier.fillMaxWidth().padding(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
