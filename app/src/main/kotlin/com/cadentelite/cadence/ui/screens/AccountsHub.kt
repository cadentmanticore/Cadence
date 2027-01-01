package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.R
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.resonance.Card
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.ui.resonance.rememberAct

@Composable
private fun Service(logo: Int, name: String, status: String, connected: Boolean, plate: Color = Color.Transparent, actions: @Composable () -> Unit) = Card {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(46.dp).background(plate, CircleShape), contentAlignment = Alignment.Center) {
                Image(painterResource(logo), name, Modifier.size(if (plate == Color.Transparent) 44.dp else 28.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2)
            }
            if (connected) Box(Modifier.size(10.dp).background(Color(0xFF3DDC84), CircleShape))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

/** Every account Cadence can talk to, in one place. */
@Composable
fun AccountsHub() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val api = app.graph.api
    val act = rememberAct()
    val google by app.graph.session.account.collectAsState()
    val cadence by api.me.collectAsState()
    LaunchedEffect(Unit) { if (api.signedIn) runCatching { api.loadMe() } }
    val github = app.graph.vault.get("github.pat").isNotEmpty() || cadence?.github != null

    Column(Modifier.fillMaxSize()) {
        TopBar("Accounts")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            item {
                val me = cadence
                Service(R.drawable.ic_brand, "Cadence", if (me != null) "@${me.handle} · ${me.role}" else if (api.signedIn) "Signed in" else "Rooms, friends and spaces", api.signedIn) {
                    if (api.signedIn) {
                        Pill("Profile", filled = true) { app.navigate("community/account") }
                        Pill("Security & data") { app.navigate("community/social/Security") }
                        Pill("Requests") { app.navigate("community/social/Requests") }
                        api.keychain.list().filter { it != me?.handle }.forEach { other -> Pill("Switch to @$other") { act { api.switchAccount(other) } } }
                        Pill("Add account") { act { api.addAccount(); app.navigate("together") } }
                    } else {
                        Pill("Sign in or create", filled = true) { app.navigate("together") }
                    }
                }
            }
            item {
                Service(R.drawable.ic_youtube_music, "YouTube Music", google?.let { "${it.name} · ${it.email}" } ?: "Optional. Brings your library and likes.", google != null) {
                    if (google == null) Pill("Sign in", filled = true) { app.navigate("login") } else Pill("Manage", filled = true) { app.navigate("settings/account") }
                }
            }
            item {
                Service(R.drawable.ic_github, "GitHub", cadence?.github?.let { "Linked to @$it" } ?: if (github) "Token saved on this phone" else "Server owner sign-in and cloud tools", github, plate = Color(0xFF181717)) {
                    Pill("Open GitHub tools", filled = true) { app.navigate("github") }
                    if (cadence?.github == null) Pill("Sign in with GitHub") { app.navigate("together") }
                }
            }
            item {
                Service(R.drawable.ic_spotify, "Spotify", if (settings.spotifyClientId.isNotBlank()) "Catalogue search is set up" else "Catalogue search and playlist import", settings.spotifyClientId.isNotBlank()) {
                    Pill("Set up") { app.navigate("settings/sources") }
                }
            }
            item {
                Service(R.drawable.ic_lastfm, "Last.fm", if (settings.lastFmSession.isNotBlank()) "Scrobbling as ${settings.lastFmUser}" else "Keep a history of what you play", settings.lastFmSession.isNotBlank()) {
                    Pill("Set up") { app.navigate("settings") }
                }
            }
            item {
                Service(R.drawable.ic_discord, "Discord", if (settings.discordWebhookOn) "Posting what you play" else "Share what you play to a channel", settings.discordWebhookOn, plate = Color(0xFF5865F2)) {
                    Pill("Set up") { app.navigate("settings") }
                }
            }
            item {
                val mine = api.server
                Card {
                    Text("Your server", style = MaterialTheme.typography.titleMedium)
                    Text(mine.ifBlank { "None yet. Run the cadence-server installer, then publish its address." }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
                    Pill("Change in the console") { app.navigate("console") }
                }
            }
        }
    }
}
