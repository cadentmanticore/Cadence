package com.cadentelite.cadence.ui.screens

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
private const val GITHUB_URL = ""
private const val DISCORD_URL = ""

private class Contributor(val name: String, val tags: List<String>)

private val contributors = listOf(Contributor("cadentmanticore", listOf("Creator of Cadence")))

@Composable
fun AboutScreen() {
    val app = LocalApp.current
    val uri = LocalUriHandler.current
    fun open(link: String) = if (link.isBlank()) app.toast("Link coming soon") else uri.openUri(link)
    Column(Modifier.fillMaxSize()) {
        TopBar("About")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp), modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(112.dp).clip(RoundedCornerShape(32.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(156.dp), tint = Color.Unspecified)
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
                        Row(Modifier.fillMaxWidth().clickable { open(GITHUB_URL) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Text(person.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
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
