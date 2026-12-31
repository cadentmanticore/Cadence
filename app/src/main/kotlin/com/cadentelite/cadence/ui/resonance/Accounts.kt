package com.cadentelite.cadence.ui.resonance

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.PasskeyList
import com.cadentelite.cadence.resonance.addPasskey
import com.cadentelite.cadence.ui.LocalApp

/** Switch between Cadence accounts on this phone, and manage passkeys. */
@Composable
fun AccountsAndPasskeys(handle: String) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val activity = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    var keys by remember { mutableStateOf<PasskeyList?>(null) }
    // Older servers have no passkey routes; the row then stays hidden.
    LaunchedEffect(handle, reload) { keys = runCatching { api.get<PasskeyList>("me/passkeys") }.getOrNull() }
    Card {
        Text("Accounts on this phone", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            api.keychain.list().forEach { name ->
                Pill("@$name", filled = name == handle) {
                    if (name != handle) act {
                        if (api.switchAccount(name)) app.toast("Now @$name") else app.toast("Sign in to @$name again")
                        app.back()
                    }
                }
            }
            Pill("Add account") { act { api.addAccount(); app.back() } }
        }
        keys?.takeIf { it.available }?.let { list ->
            Text("Passkeys", style = MaterialTheme.typography.titleMedium)
            list.passkeys.forEach { Text("${it.device.ifEmpty { "Passkey" }} · saved", style = MaterialTheme.typography.bodySmall) }
            Pill("Add a passkey") { act { api.addPasskey(activity); app.toast("Passkey added"); reload++ } }
        }
    }
}

private var askedThisRun = false

/** From the second launch on, offers a passkey once per run until the account has one. */
@Composable
fun PasskeyPrompt() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val activity = LocalContext.current
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = app.graph.context.getSharedPreferences("cadence_directory", Context.MODE_PRIVATE)
        if (askedThisRun) return@LaunchedEffect
        askedThisRun = true
        val launches = prefs.getInt("launches", 0) + 1
        prefs.edit().putInt("launches", launches).apply()
        if (launches >= 2) runCatching { api.get<PasskeyList>("me/passkeys") }.onSuccess { show = it.available && it.passkeys.isEmpty() }
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("Add a passkey") },
        text = { Text("Sign in with your fingerprint or screen lock next time, without a password.") },
        confirmButton = { TextButton({ show = false; act { api.addPasskey(activity); app.toast("Passkey added") } }) { Text("Add") } },
        dismissButton = { TextButton({ show = false }) { Text("Not now") } },
    )
}
