package com.cadentelite.cadence.ui.resonance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.CloudCopies
import com.cadentelite.cadence.resonance.Codes
import com.cadentelite.cadence.resonance.DeviceSessions
import com.cadentelite.cadence.resonance.Friends
import com.cadentelite.cadence.resonance.TotpSetup
import com.cadentelite.cadence.resonance.User
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.emoji.cadenceEmoji
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.rememberLoad
import com.cadentelite.cadence.ui.screens.ClickRow
import com.cadentelite.cadence.ui.screens.Group
import com.cadentelite.cadence.ui.screens.SliderRow
import com.cadentelite.cadence.ui.screens.SwitchRow
import com.cadentelite.cadence.ui.screens.TopBar
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

private class Ask(val title: String, val hint: String, val initial: String = "", val done: (String) -> Unit)

/** Profile, privacy, security, chat style and cloud backup for your Cadence account. */
@Composable
fun AccountScreen() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val settings = LocalSettings.current
    val plus = settings.plus
    val clipboard = LocalClipboardManager.current
    var reload by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var confirm by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var codes by remember { mutableStateOf<List<String>>(emptyList()) }
    var secret by remember { mutableStateOf<TotpSetup?>(null) }
    var avatars by remember { mutableStateOf(false) }

    val (state, retry) = rememberLoad("account$reload") {
        listOf(api.loadMe(), api.get<DeviceSessions>("me/sessions"), api.get<CloudCopies>("me/backups"), api.get<Friends>("friends"))
    }
    fun update(method: String, path: String, body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) = act {
        api.send(method, path, body)
        reload++
    }
    fun flag(change: com.cadentelite.cadence.settings.Plus.() -> com.cadentelite.cadence.settings.Plus) = app.graph.settings.update { it.plus(change) }

    ask?.let { a -> TextPrompt(a.title, a.initial, a.hint, confirm = "OK", onDismiss = { ask = null }) { a.done(it) } }
    confirm?.let { (title, body, run) -> Confirm(title, body, "Continue", { confirm = null }) { run() } }

    Column(Modifier.fillMaxSize()) {
        TopBar("")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton() }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    val user = state.value[0] as User
                    val sessions = (state.value[1] as DeviceSessions).sessions
                    val copies = (state.value[2] as CloudCopies).backups
                    val blocked = (state.value[3] as Friends).blocked
                    item {
                        Card {
                            Avatar(user, 72.dp)
                            Text(user.name, style = display(40))
                            NameLine(user.copy(name = "@${user.handle}"))
                            if (user.role == "owner") Text("Logged in as the owner of Cadence.")
                            if (user.role == "contributor") Text("Thank you for building Cadence with us.")
                            user.github?.let { Text("GitHub: $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("Trust ${user.trust}/100", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item { Card(onClick = { app.navigate("community/storage") }) { Text("Storage & gifts →", style = MaterialTheme.typography.titleLarge) } }
                    if (user.role == "owner" || user.role == "admin") item { Card(strong = true, onClick = { app.navigate("community/status") }) { Text("Server status →", style = display(30), color = MaterialTheme.colorScheme.surface) } }
                    if (user.role == "owner" || user.role == "admin" || user.role == "moderator") item { Card(onClick = { app.navigate("community/mod") }) { Text("Moderation queue →", style = MaterialTheme.typography.titleLarge) } }
                    item {
                        Group("Profile") {
                            ClickRow("Display name", user.name) { ask = Ask("Display name", "Name", user.name) { update("PATCH", "me") { put("name", it) } } }
                            ClickRow("Bio", user.bio.ifBlank { "Say something about yourself" }) { ask = Ask("Bio", "Bio", user.bio) { update("PATCH", "me") { put("bio", it) } } }
                            ClickRow("Status", user.status.ifBlank { "Not set" }) { ask = Ask("Status", "What are you up to?", user.status) { update("PATCH", "me") { put("status", it) } } }
                            ClickRow("Emoji avatar", "Use a Cadence emoji as your picture") { avatars = !avatars }
                            if (avatars) Pills(cadenceEmoji, user.avatar, { it.removePrefix(":cd_").removeSuffix(":") }) { code -> avatars = false; update("PATCH", "me") { put("avatar", code) } }
                            ClickRow("Link GitHub", user.github ?: "Sign in with a GitHub code") {
                                act {
                                    val d = api.githubStart()
                                    clipboard.setText(AnnotatedString(d.userCode))
                                    app.toast("Code ${d.userCode} copied. Enter it on GitHub.")
                                    ask = Ask("Enter ${d.userCode} at ${d.verificationUri}, then press OK", "", "done") {
                                        act { if (api.githubPoll(d.flow).pending) app.toast("GitHub has not confirmed yet. Try linking again.") else reload++ }
                                    }
                                    app.graph.context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(d.verificationUri)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }
                        }
                    }
                    item { AccountsAndPasskeys(user.handle) }
                    item { EmailSection() }
                    item { ServerTerminal() }
                    item { val plus = com.cadentelite.cadence.ui.LocalSettings.current.plus; Card { com.cadentelite.cadence.ui.screens.SwitchRow("Show when I'm typing", "Others in a chat see that you are writing", plus.shareTyping) { v -> app.graph.settings.update { it.plus { copy(shareTyping = v) } } } } }
                    item {
                        Group("Privacy") {
                            val choice = listOf("all", "friends", "none")
                            fun next(v: String) = choice[(choice.indexOf(v) + 1) % 3]
                            ClickRow("Who sees when I'm online", user.privacy.presence) { update("PATCH", "me") { putJsonObject("privacy") { put("presence", next(user.privacy.presence)) } } }
                            ClickRow("Who can message me", user.privacy.dms) { update("PATCH", "me") { putJsonObject("privacy") { put("dms", next(user.privacy.dms)) } } }
                            SwitchRow("Show me on leaderboards", null, user.privacy.leaderboard) { v -> update("PATCH", "me") { putJsonObject("privacy") { put("leaderboard", v) } } }
                            SwitchRow("Count my listening", "Sends minutes listened for the leaderboard", plus.countMyListening) { v -> flag { copy(countMyListening = v) } }
                            SwitchRow("Share what I'm playing", "Visible to friends", settings.resonanceShareActivity) { v -> app.graph.settings.update { it.copy(extra = it.extra.copy(resonanceShareActivity = v)) } }
                            SwitchRow("Block screenshots here", null, plus.blockResonanceScreenshots) { v -> flag { copy(blockResonanceScreenshots = v) } }
                            blocked.forEach { b -> ClickRow("Blocked: ${b.name}", "Tap to unblock") { update("DELETE", "friends") { put("handle", b.handle) } } }
                            ClickRow("Block someone", "By handle") { ask = Ask("Block", "Handle") { update("POST", "blocks") { put("handle", it) } } }
                        }
                    }
                    item {
                        Group("Chat look") {
                            SliderRow("Text size", plus.chatTextSize, 12f..24f, { "${it.toInt()}" }) { v -> flag { copy(chatTextSize = v) } }
                            SwitchRow("Bubbles", null, plus.chatBubbles) { v -> flag { copy(chatBubbles = v) } }
                            SwitchRow("Avatars", null, plus.chatAvatars) { v -> flag { copy(chatAvatars = v) } }
                            SwitchRow("Times", null, plus.chatTimes) { v -> flag { copy(chatTimes = v) } }
                            SwitchRow("Animated emoji", "Turn off to save battery", plus.animatedEmoji) { v -> flag { copy(animatedEmoji = v) } }
                            SwitchRow("Keyboard enter sends", null, plus.enterSends) { v -> flag { copy(enterSends = v) } }
                            SwitchRow("Confirm before deleting", null, plus.confirmDeletes) { v -> flag { copy(confirmDeletes = v) } }
                            ClickRow("Quick reactions", plus.quickReactions.joinToString(" ") { it.removePrefix(":cd_").removeSuffix(":") }) {
                                ask = Ask("Quick reactions (names, spaced)", "heart fire joy", plus.quickReactions.joinToString(" ") { it.removePrefix(":cd_").removeSuffix(":") }) { raw ->
                                    val picked = raw.split(' ', ',').map { ":cd_${it.trim().lowercase()}:" }.filter { it in cadenceEmoji }
                                    if (picked.isNotEmpty()) flag { copy(quickReactions = picked) }
                                }
                            }
                        }
                    }
                    item {
                        Group("Security") {
                            ClickRow(if (user.hasPassword) "Change password" else "Add a password", "Signs out your other devices") {
                                ask = Ask("Current password (blank if none)", "Current") { current ->
                                    ask = Ask("New password (10+ characters)", "New") { next -> update("POST", "me/password") { put("current", current); put("password", next) } }
                                }
                            }
                            ClickRow("Two-step sign-in", if (user.totp) "On. Tap to turn off" else "Off. Use any authenticator app") {
                                if (user.totp) ask = Ask("Code to turn off", "123456") { update("POST", "me/totp/disable") { put("code", it) } }
                                else act { secret = api.post<TotpSetup>("me/totp/setup") }
                            }
                            secret?.let { t ->
                                ClickRow("Secret: ${t.secret}", "Tap to copy, add it to your authenticator") { clipboard.setText(AnnotatedString(t.uri)) }
                                ClickRow("Confirm the 6 digit code", null) { ask = Ask("Code", "123456") { code -> secret = null; update("POST", "me/totp/enable") { put("code", code) } } }
                            }
                            ClickRow("New recovery codes", "Old codes stop working") { confirm = Triple("New codes?", "The old ones stop working.") { act { codes = api.post<Codes>("me/recovery").recoveryCodes } } }
                            if (codes.isNotEmpty()) ClickRow(codes.joinToString("\n"), "Tap to copy. Shown once.") { clipboard.setText(AnnotatedString(codes.joinToString("\n"))) }
                        }
                    }
                    item {
                        Group("Signed in devices") {
                            sessions.forEach { s ->
                                ClickRow(s.device + if (s.current) " · this phone" else "", "Last active ${s.used.take(10)}" + if (s.current) "" else " · tap to sign out") {
                                    if (!s.current) confirm = Triple("Sign out ${s.device}?", "It will need the password again.") { update("DELETE", "me/sessions/${s.id}") }
                                }
                            }
                        }
                    }
                    item {
                        Group("Cloud backup (encrypted on this phone)") {
                            ClickRow("Back up now", "Library, playlists, history and settings") {
                                ask = Ask("Backup passphrase (8+ characters)", "Only you know this") { pass -> act { api.uploadBackup(pass); app.toast("Backed up"); reload++ } }
                            }
                            copies.forEach { c ->
                                ClickRow("${c.created.take(10)} · ${c.device}", "${c.size / 1024} KB · tap to restore") {
                                    ask = Ask("Passphrase for this backup", "Passphrase") { pass -> act { api.restoreBackup(c.id, pass); app.toast("Restored") } }
                                }
                            }
                        }
                    }
                    item {
                        Group("Leave") {
                            ClickRow("Sign out", null) { confirm = Triple("Sign out?", "Resonance closes until you sign in again.") { act { api.signOut(); app.back() } } }
                            ClickRow("Delete account", "Removes your profile and messages for good") {
                                ask = Ask("Type ${user.handle} to delete your account", user.handle) { typed ->
                                    act { api.send("DELETE", "me") { put("confirm", typed) }; api.forget(); app.back() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@kotlinx.serialization.Serializable private data class ModReport(val id: Int, val targetType: String = "", val reason: String = "", val content: String = "")
@kotlinx.serialization.Serializable private data class ModQueue(val reports: List<ModReport> = emptyList())

@Composable
fun ModerationScreen() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var reload by remember { mutableIntStateOf(0) }
    val (state, retry) = rememberLoad("mod$reload") { api.get<ModQueue>("mod/reports") }
    Column(Modifier.fillMaxSize()) {
        TopBar("Moderation")
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp)) {
            when (state) {
                Load.Loading -> item { Skeleton(4) }
                is Load.Failed -> item { ErrorState(state.message, retry) }
                is Load.Ready -> {
                    if (state.value.reports.isEmpty()) item { Card { Emoji(":cd_party:", 56.dp); Text("The queue is empty.") } }
                    state.value.reports.forEach { r ->
                        item(r.id) {
                            Card {
                                Eyebrow("${r.targetType} · ${r.reason}")
                                if (r.content.isNotEmpty()) Text(r.content, Modifier.padding(vertical = 8.dp))
                                Pills(listOf("dismiss", "allow", "remove", "suspend"), "", { it }) { action ->
                                    act { api.send("POST", "mod/reports/${r.id}") { put("action", action) }; reload++ }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
