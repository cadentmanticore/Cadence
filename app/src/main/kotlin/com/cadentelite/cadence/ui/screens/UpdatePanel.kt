package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.BuildConfig
import com.cadentelite.cadence.data.UpdateState
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.TextPrompt
import kotlinx.coroutines.launch

@Composable
internal fun UpdatePanel() {
    val app = LocalApp.current
    val state by app.graph.updater.state.collectAsState()
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Installed: Cadence ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
        fun check() {
            app.graph.scope.launch {
                val s = app.graph.settings.value
                app.graph.updater.check(com.cadentelite.cadence.data.RELEASE_REPO, s.updatePrerelease)
            }
        }
        when (val now = state) {
            UpdateState.Idle -> Button(onClick = ::check) { Text("Check for updates") }
            UpdateState.Checking -> {
                Text("Checking…")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            UpdateState.UpToDate -> {
                Text("You're on the latest version.")
                OutlinedButton(onClick = ::check) { Text("Check again") }
            }
            is UpdateState.Available -> {
                Text("${now.release.name ?: now.release.tag} is available", style = MaterialTheme.typography.titleSmall)
                now.release.body?.takeIf(String::isNotBlank)?.let { Text(it.take(1500), style = MaterialTheme.typography.bodySmall) }
                Button(onClick = { app.graph.scope.launch { app.graph.updater.download(now.release) } }) { Text("Download") }
            }
            is UpdateState.Downloading -> {
                Text("Downloading ${(now.progress * 100).toInt()}%")
                LinearProgressIndicator(progress = { now.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.Ready -> {
                Text("Ready to install")
                Button(onClick = { app.graph.updater.install(now.file) }) { Text("Install") }
            }
            is UpdateState.Failed -> {
                Text(now.message, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = ::check) { Text("Try again") }
            }
        }
    }
}

@Composable
internal fun LastFmLogin(s: Settings, update: Update) {
    val app = LocalApp.current
    var user by remember { mutableStateOf<String?>(null) }
    var askUser by remember { mutableStateOf(false) }
    if (askUser) TextPrompt("Last.fm username", confirm = "Next", onDismiss = { askUser = false }) { user = it.trim() }
    user?.takeIf { !askUser }?.let { name ->
        TextPrompt("Last.fm password", confirm = "Sign in", onDismiss = { user = null }) { password ->
            app.graph.scope.launch {
                val session = app.graph.scrobbler.lastFmLogin(name, password, app.graph.settings.value)
                if (session == null) app.toast("Sign in failed. Check the key, secret and password.")
                else update { it.copy(lastFmSession = session, lastFmUser = name) }
            }
        }
    }
    if (s.lastFmSession.isNotBlank()) {
        ClickRow("Signed in as ${s.lastFmUser}", "Tap to sign out", chevron = false) { update { it.copy(lastFmSession = "", lastFmUser = "") } }
    } else {
        ClickRow("Sign in to Last.fm", "Needs the API key and secret above") {
            if (s.lastFmKey.isBlank() || s.lastFmSecret.isBlank()) app.toast("Add your API key and secret first") else askUser = true
        }
    }
}
