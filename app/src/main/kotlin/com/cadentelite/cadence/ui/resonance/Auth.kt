package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.R
import com.cadentelite.cadence.resonance.DeviceCode
import com.cadentelite.cadence.resonance.passkeySignIn
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.emoji.Emoji
import kotlinx.coroutines.delay

@Composable
private fun Field(value: String, label: String, icon: ImageVector, secret: Boolean = false, number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        leadingIcon = { Icon(icon, null) }, shape = CircleShape,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else if (secret) KeyboardType.Password else KeyboardType.Ascii, autoCorrectEnabled = false),
    )
}

/** The door to Resonance. Only people with a Cadence account get past it. */
@Composable
fun AuthScreen(onDone: () -> Unit) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val uri = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf("Create account") }
    var server by remember { mutableStateOf(api.server) }
    var editServer by remember { mutableStateOf(false) }
    var handle by remember { mutableStateOf("") }
    var display by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var needsCode by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf<List<String>>(emptyList()) }
    var device by remember { mutableStateOf<DeviceCode?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(device) {
        val d = device ?: return@LaunchedEffect
        while (true) {
            delay((d.interval + 1) * 1000L)
            val reply = runCatching { api.githubPoll(d.flow) }.getOrElse {
                app.toast(it.message ?: "GitHub sign-in failed")
                device = null
                return@LaunchedEffect
            }
            if (!reply.pending) {
                val role = reply.user?.role
                app.toast(if (role == "owner") "Welcome back, Owner" else if (role == "contributor") "Signed in as Contributor" else "Signed in with GitHub")
                device = null
                onDone()
                return@LaunchedEffect
            }
        }
    }

    fun submit(job: suspend () -> Unit) {
        if (busy) return
        busy = true
        act {
            try {
                if (server != api.server) api.setServer(server)
                job()
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp).padding(bottom = LocalBottomSpace.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Emoji(":cd_logo:", 52.dp)
        Text("Resonance", style = display(52), maxLines = 1, softWrap = false)
        Text("Rooms, spaces, friends and leaderboards. One Cadence account.", color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (recovery.isNotEmpty()) {
            Card(Modifier.padding(horizontal = 0.dp)) {
                Text("Save your recovery codes", style = MaterialTheme.typography.titleLarge)
                Text("They are shown only once and are the way back in if you lose your password.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer()
                recovery.chunked(2).forEach { pair -> Row { pair.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium) } } }
                Spacer()
                Pill("Copy codes") { clipboard.setText(AnnotatedString(recovery.joinToString("\n"))); app.toast("Copied. Store them somewhere safe.") }
                Spacer()
                Pill("I saved them", filled = true) { onDone() }
            }
            return@Column
        }
        device?.let { d ->
            Card(Modifier.padding(horizontal = 0.dp)) {
                Eyebrow("Your GitHub code")
                Text(d.userCode, style = display(46), modifier = Modifier.padding(vertical = 10.dp))
                Text("Enter it at ${d.verificationUri}. This screen continues on its own.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer()
                Pill("Copy code and open GitHub", filled = true) {
                    clipboard.setText(AnnotatedString(d.userCode))
                    uri.openUri(d.verificationUri)
                }
                Spacer()
                Pill("Cancel") { device = null }
            }
            return@Column
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Create account", "Sign in", "Recover", "Email code").forEach { m -> Pill(m, m == mode) { mode = m } }
        }
        // The published server is used without asking. It can still be changed.
        if (editServer || api.server.isBlank()) Field(server, "Cadence server address", Icons.Rounded.Dns) { server = it.trim() }
        else Text(
            "Server: ${api.server.substringAfter("://")}  ·  Change",
            Modifier.springClick { editServer = true }.padding(vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (mode == "Email code") {
            EmailSignIn(server, onDone)
            return@Column
        }
        Field(handle, "Handle", Icons.Rounded.AlternateEmail) { handle = it.trim() }
        if (mode == "Create account") Field(display, "Display name", Icons.Rounded.Badge) { display = it }
        if (mode == "Recover") Field(code, "Recovery code", Icons.Rounded.Key) { code = it }
        Field(password, if (mode == "Recover") "New password" else "Password (10+ characters)", Icons.Rounded.Lock, secret = true) { password = it }
        if (mode == "Sign in" && needsCode) Field(code, "Two-step code", Icons.Rounded.Pin, number = true) { code = it }
        Pill(if (busy) "One moment…" else mode, filled = true, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            submit {
                when (mode) {
                    "Create account" -> recovery = api.register(handle, password, display.ifBlank { handle }).recoveryCodes
                    "Sign in" -> {
                        val reply = api.login(handle, password, code)
                        if (reply.needsTotp) needsCode = true else onDone()
                    }
                    else -> {
                        api.recover(handle, code, password)
                        onDone()
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().springClick { submit { device = api.githubStart() } }.clip(CircleShape).background(Color.White).padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_github), null, Modifier.size(24.dp), tint = Color.Black)
            Text("  Continue with GitHub", style = MaterialTheme.typography.titleMedium, color = Color.Black)
        }
        val activity = androidx.compose.ui.platform.LocalContext.current
        var info by remember { mutableStateOf<com.cadentelite.cadence.resonance.ServerInfo?>(null) }
        LaunchedEffect(api.server) { info = runCatching { api.info() }.getOrNull() }
        info?.takeIf { !it.claimed }?.let { Text("This server is new: its owner (${it.owner}) must continue with GitHub before anyone else can join.", color = MaterialTheme.colorScheme.error) }
        if (info?.passkeys == true) Pill("Sign in with a passkey", modifier = Modifier.fillMaxWidth()) {
            submit {
                api.passkeySignIn(activity)
                onDone()
            }
        }
        Text("Your password travels only over HTTPS and is stored hashed.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Spacer() = androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))

/** Passwordless sign-in: a one time code sent to a verified address. */
@Composable
private fun EmailSignIn(server: String, onDone: () -> Unit) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var totp by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    Field(email, "Email address", Icons.Rounded.AlternateEmail) { email = it.trim() }
    if (sent) {
        Field(code, "8 digit code from the email", Icons.Rounded.Key, number = true) { code = it.trim() }
        Field(totp, "Two-step code, if you use it", Icons.Rounded.Lock, number = true) { totp = it.trim() }
    }
    Pill(if (sent) "Sign in" else "Email me a code", filled = true) {
        act {
            if (server != api.server) api.setServer(server)
            if (!sent) {
                api.emailCodeRequest(email)
                sent = true
                app.toast("If that address is verified, a code is on its way")
            } else {
                api.emailSignIn(email, code, totp)
                onDone()
            }
        }
    }
    if (sent) Pill("Send a new code") { sent = false; code = "" }
}
