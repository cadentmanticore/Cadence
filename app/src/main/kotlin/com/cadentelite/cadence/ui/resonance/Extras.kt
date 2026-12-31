package com.cadentelite.cadence.ui.resonance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cadentelite.cadence.resonance.ActiveRoom
import com.cadentelite.cadence.resonance.ConsoleReply
import com.cadentelite.cadence.resonance.MyEmail
import com.cadentelite.cadence.resonance.Poll
import com.cadentelite.cadence.resonance.SpaceEvents
import com.cadentelite.cadence.resonance.User
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.TextPrompt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

@Composable
fun PollView(poll: Poll, vote: (Int) -> Unit) {
    val total = poll.options.sumOf { it.votes }.coerceAtLeast(1)
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        poll.options.forEachIndexed { i, option ->
            Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { vote(i) }) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(option.votes / total.toFloat()).background(MaterialTheme.colorScheme.primary.copy(alpha = if (option.mine) 0.55f else 0.22f)))
                Text("${if (option.mine) "✓ " else ""}${option.text}  ·  ${option.votes}", Modifier.padding(horizontal = 12.dp, vertical = 9.dp), maxLines = 1)
            }
        }
        if (poll.multi) Text("You can pick more than one", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun NewPoll(onDismiss: () -> Unit, create: (question: String, options: List<String>, multi: Boolean) -> Unit) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    var multi by remember { mutableStateOf(false) }
    val filled = options.map { it.trim() }.filter { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New poll") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(question, { question = it.take(300) }, placeholder = { Text("Question") })
                options.forEachIndexed { i, value ->
                    OutlinedTextField(value, { text -> options = options.mapIndexed { j, old -> if (i == j) text.take(80) else old } }, placeholder = { Text("Option ${i + 1}") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (options.size < 8) Pill("+ Option") { options = options + "" }
                    Pill("Multiple choice", multi) { multi = !multi }
                }
            }
        },
        confirmButton = { TextButton(enabled = question.trim().length >= 3 && filled.size >= 2, onClick = { create(question.trim(), filled, multi); onDismiss() }) { Text("Post") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Voice for a listening room, plus the speaker queue when the channel is a stage. */
@Composable
fun VoiceControls(id: Int, stage: Boolean, room: ActiveRoom) {
    val app = LocalApp.current
    val context = LocalContext.current
    val voice = app.graph.voice
    val state by voice.state.collectAsState()
    val act = rememberAct()
    val here = state.roomId == id
    val me = app.graph.api.me.collectAsState().value?.id
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voice.setMuted(false) else app.toast("Allow the microphone to talk")
    }
    fun stageAction(type: String, person: Int? = null) = act {
        app.graph.api.send("POST", "rooms/$id/stage") { put("type", type); person?.let { put("accountId", it) } }
        // A new seat needs a new ticket with (or without) the microphone.
        if (type == "lower" && here) voice.join(id)
    }
    val amSpeaker = me != null && me in room.state.speakers
    // When the host invites you up, reconnect with a microphone.
    LaunchedEffect(amSpeaker) { if (stage && here && state.connected && amSpeaker != state.canSpeak && !room.state.isHost && !room.state.moderator) voice.join(id) }

    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            !here -> Pill(if (stage) "Join the stage audio" else "Join voice") { voice.join(id) }
            state.connecting -> Pill("Connecting…") { voice.leave() }
            else -> {
                if (state.canSpeak) Pill(if (state.muted) "Unmute" else "Mute", !state.muted) {
                    if (!state.muted) voice.setMuted(true)
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) voice.setMuted(false)
                    else ask.launch(Manifest.permission.RECORD_AUDIO)
                }
                Pill("Leave voice") { voice.leave() }
            }
        }
        if (stage && me != null) {
            if (me in room.state.hands) Pill("Lower hand", true) { stageAction("lower") }
            else if (amSpeaker) Pill("Step down") { stageAction("lower") }
            else if (!room.state.isHost) Pill("✋ Raise hand") { stageAction("hand") }
        }
    }
    if (here && state.speaking.isNotEmpty()) Text("Speaking: ${state.speaking.joinToString()}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium)
    if (stage && (room.state.isHost || room.state.moderator)) {
        fun named(ids: List<Int>): List<User> = room.state.listeners.filter { it.id in ids }
        named(room.state.hands).forEach { person -> Person(person, "wants to speak · tap to invite") { stageAction("promote", person.id) } }
        named(room.state.speakers).forEach { person -> Person(person, "speaker · tap to remove") { stageAction("demote", person.id) } }
    }
}

private fun at(daysAhead: Int, hour: Int): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, daysAhead); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
}.timeInMillis

/** Planned listening sessions of one space. */
@Composable
fun Events(spaceId: Int, manages: Boolean) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var reload by remember { mutableIntStateOf(0) }
    var events by remember { mutableStateOf(SpaceEvents()) }
    var when_ by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(spaceId, reload) { runCatching { api.get<SpaceEvents>("spaces/$spaceId/events") }.onSuccess { events = it } }
    when_?.let { startsAt ->
        TextPrompt("Name the event", placeholder = "Friday listening party", confirm = "Plan it", onDismiss = { when_ = null }) { title ->
            act { api.send("POST", "spaces/$spaceId/events") { put("title", title); put("startsAt", startsAt) }; reload++ }
        }
    }
    events.events.forEach { e ->
        Card(onClick = { act { api.send("POST", "events/${e.id}/going"); reload++ } }) {
            Eyebrow(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(e.startsAt)))
            Text(e.title, style = MaterialTheme.typography.titleLarge)
            Text("${e.going} going${if (e.joined) " · you're in" else " · tap to join"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.mine || manages) Pill("Cancel event") { act { api.send("DELETE", "events/${e.id}"); reload++ } }
        }
    }
    if (manages) {
        val choices = listOf("In 1 hour" to { System.currentTimeMillis() + 3_600_000 }, "Tomorrow 20:00" to { at(1, 20) }, "Next week 20:00" to { at(7, 20) })
        Pills(choices, choices.getOrNull(-1), { "+ Event: ${it?.first}" }) { pick -> when_ = pick?.second?.invoke() }
    }
}

/** Add a verified email so a lost password is never a lost account. */
@Composable
fun EmailSection() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var current by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { api.get<MyEmail>("me/email") }.onSuccess { current = it.email } }
    Card {
        Eyebrow("Recovery email")
        Text(if (current.isEmpty()) "None yet. Add one to sign in with a code." else current)
        OutlinedTextField(email, { email = it.trim(); sent = false }, Modifier.fillMaxWidth(), placeholder = { Text("you@example.com") }, singleLine = true)
        if (sent) OutlinedTextField(code, { code = it.filter(Char::isDigit).take(8) }, Modifier.fillMaxWidth(), placeholder = { Text("8 digit code") }, singleLine = true)
        Pill(if (sent) "Verify" else "Send code", true) {
            act {
                if (!sent) {
                    api.send("POST", "me/email") { put("email", email) }
                    sent = true
                } else {
                    api.send("POST", "me/email/verify") { put("email", email); put("code", code) }
                    current = email; sent = false; email = ""; code = ""
                    app.toast("Email saved")
                }
            }
        }
    }
}

/** The server console: the same commands as the web terminal, limited by your role. */
@Composable
fun ServerTerminal() {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    var line by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    fun run() {
        val command = line.trim().ifEmpty { "help" }
        line = ""
        act { output = "› $command\n" + api.post<ConsoleReply>("console") { put("line", command) }.output }
    }
    Card {
        Eyebrow("Server console")
        if (output.isNotEmpty()) Text(output, Modifier.padding(vertical = 8.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            line, { line = it.take(400) }, Modifier.fillMaxWidth(), placeholder = { Text("help") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onSend = { run() }),
        )
        Pill("Run") { run() }
    }
}

fun jsonStrings(values: List<String>) = JsonArray(values.map(::JsonPrimitive))
