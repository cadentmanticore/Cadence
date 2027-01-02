package com.cadentelite.cadence.ui.resonance

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.resonance.ActiveRoom
import com.cadentelite.cadence.resonance.Message
import com.cadentelite.cadence.resonance.MessagePage
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.emoji.EmojiText
import com.cadentelite.cadence.ui.emoji.rememberEmojiPop
import com.cadentelite.cadence.ui.emoji.emojiPop
import com.cadentelite.cadence.ui.emoji.TapEmoji
import com.cadentelite.cadence.ui.emoji.EmojiBurst
import com.cadentelite.cadence.ui.emoji.EMOJI_POP_LEAD_MS
import com.cadentelite.cadence.ui.screens.SliderRow
import com.cadentelite.cadence.ui.screens.SwitchRow
import com.cadentelite.cadence.ui.screens.TopBar
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun ChatScreen(channelId: Int, kind: String, name: String) {
    val app = LocalApp.current
    val api = app.graph.api
    val act = rememberAct()
    val settings = LocalSettings.current
    val plus = settings.plus
    val room by app.graph.rooms.current.collectAsState()
    val isRoom = kind == "listening" || kind == "stage"
    var page by remember { mutableStateOf(MessagePage()) }
    var draft by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var selected by remember { mutableStateOf<Message?>(null) }
    var editing by remember { mutableStateOf<Message?>(null) }
    var deleting by remember { mutableStateOf<Message?>(null) }
    var reporting by remember { mutableStateOf<Message?>(null) }
    var picker by remember { mutableStateOf(false) }
    var polling by remember { mutableStateOf(false) }
    var typedAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val list = rememberLazyListState()

    // The room revision check keeps an open chat cheap; a full page is fetched when something changed.
    val roomVersion = room?.takeIf { it.id == channelId }?.state?.chatVersion
    val owner = LocalLifecycleOwner.current
    val live = remember(channelId) { com.cadentelite.cadence.resonance.Live(api, channelId, "channels/$channelId/messages") }
    val socketTyping by live.typing.collectAsState()
    LaunchedEffect(live) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { live.run() } }
    LaunchedEffect(channelId, refresh, roomVersion) {
        // Polling stops while the app is in the background.
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { api.get<MessagePage>("channels/$channelId/messages") }
                    .onSuccess { page = it; problem = null }
                    .onFailure { problem = it.message }
                live.await(if (isRoom && roomVersion != null) 6_000 else 3_000)
            }
        }
    }
    LaunchedEffect(page.messages.lastOrNull()?.id) {
        // Only follow new messages when already reading the newest ones.
        if (list.firstVisibleItemIndex <= 2) list.animateScrollToItem(0)
    }

    fun send(withSong: Boolean = false) {
        val text = draft.trim()
        val track = if (withSong) app.player.state.value.track?.takeIf { !it.isLocal } else null
        if (text.isEmpty() && track == null) {
            if (withSong) app.toast("Play an online song first")
            return
        }
        val reply = replyTo
        val position = app.player.position
        draft = ""
        replyTo = null
        act {
            try {
                api.send("POST", "channels/$channelId/messages") {
                    put("body", text)
                    put("commandId", UUID.randomUUID().toString())
                    reply?.let { put("replyTo", it.id) }
                    if (track != null) putJsonObject("anchor") {
                        put("positionMs", position)
                        putJsonObject("track") { put("id", track.id); put("title", track.title); put("artist", track.artist); put("art", track.art); put("durationSec", track.durationSec) }
                    }
                }
                refresh++
            } catch (e: Exception) {
                draft = text
                throw e
            }
        }
    }

    editing?.let { m ->
        TextPrompt("Edit message", m.body, "Message", confirm = "Save", onDismiss = { editing = null }) { text ->
            act { api.send("PATCH", "messages/${m.id}") { put("body", text) }; refresh++ }
        }
    }
    reporting?.let { m ->
        TextPrompt("Report message", placeholder = "What is wrong with it?", confirm = "Report", onDismiss = { reporting = null }) { reason ->
            act { api.send("POST", "reports") { put("type", "message"); put("id", m.id); put("reason", reason) }; app.toast("Sent to the moderators") }
        }
    }
    deleting?.let { m ->
        Confirm("Delete message?", "This cannot be undone.", "Delete", { deleting = null }) {
            act { api.send("DELETE", "messages/${m.id}"); refresh++ }
        }
    }

    if (polling) NewPoll({ polling = false }) { question, options, multi ->
        act {
            api.send("POST", "channels/$channelId/polls") { put("question", question); put("options", jsonStrings(options)); put("multi", multi); put("commandId", UUID.randomUUID().toString()) }
            refresh++
        }
    }
    selected?.let { m ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            // The picker plus actions can be taller than a small phone.
            androidx.compose.foundation.layout.Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            FlowRow(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plus.quickReactions.forEach { code ->
                    TapEmoji(code, 40.dp, plus.animatedEmoji, leadMs = EMOJI_POP_LEAD_MS) { selected = null; act { api.send("POST", "messages/${m.id}/reactions") { put("emoji", code) }; refresh++ } }
                }
            }
            com.cadentelite.cadence.ui.emoji.EmojiPicker(plus.animatedEmoji, leadMs = EMOJI_POP_LEAD_MS) { code -> selected = null; act { api.send("POST", "messages/${m.id}/reactions") { put("emoji", code) }; refresh++ } }
            val clipboard = LocalClipboardManager.current
            FlowRow(Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Reply") { replyTo = m; selected = null }
                Pill("Copy") { clipboard.setText(AnnotatedString(m.body)); selected = null }
                if (m.mine) Pill("Edit") { editing = m; selected = null }
                if (page.moderator || kind == "dm") Pill(if (m.pinned) "Unpin" else "Pin") { selected = null; act { api.send("POST", "messages/${m.id}/pin"); refresh++ } }
                if (m.mine || page.moderator) Pill("Delete") {
                    selected = null
                    if (plus.confirmDeletes) deleting = m else act { api.send("DELETE", "messages/${m.id}"); refresh++ }
                }
                if (!m.mine) Pill("Report") { reporting = m; selected = null }
            }
        }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (kind == "dm") name else "#$name")
        if (isRoom) RoomPanel(channelId, name, kind == "stage", room?.takeIf { it.id == channelId })
        problem?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
        val pinned = page.messages.lastOrNull { it.pinned }
        if (pinned != null) EmojiText("Pinned: ${pinned.body}", MaterialTheme.typography.labelMedium, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), animate = false, maxLines = 1)
        LazyColumn(Modifier.weight(1f), state = list, reverseLayout = true, contentPadding = PaddingValues(vertical = 10.dp)) {
            items(page.messages.asReversed(), key = { it.id }) { m ->
                Bubble(m, open = { selected = m }, vote = { option -> act { api.send("POST", "messages/${m.id}/vote") { put("option", option) }; refresh++ } }) { emoji -> act { api.send("POST", "messages/${m.id}/reactions") { put("emoji", emoji) }; refresh++ } }
            }
            if (page.messages.isEmpty()) item { Card { Text("No messages yet. Say something.") } }
        }
        replyTo?.let { m ->
            Row(Modifier.fillMaxWidth().clickable { replyTo = null }.padding(horizontal = 20.dp, vertical = 4.dp)) {
                EmojiText("×  Replying to ${m.author?.name}: ${m.body}", maxLines = 1, animate = false, style = MaterialTheme.typography.labelMedium)
            }
        }
        val writing = (page.typing + socketTyping.filterValues { it > System.currentTimeMillis() }.keys).distinct()
        if (writing.isNotEmpty()) Text(
            "${writing.joinToString()} ${if (writing.size == 1) "is" else "are"} typing…",
            Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        )
        AnimatedVisibility(picker) {
            com.cadentelite.cadence.ui.emoji.EmojiPicker(plus.animatedEmoji) { code -> draft += code }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp).padding(bottom = LocalBottomSpace.current), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { picker = !picker }) { Icon(Icons.Rounded.EmojiEmotions, "Emoji") }
            IconButton(onClick = { polling = true }) { Icon(Icons.Rounded.BarChart, "New poll") }
            IconButton(onClick = { send(withSong = true) }) { Icon(Icons.Rounded.MusicNote, "Attach the current song at this moment") }
            OutlinedTextField(
                draft, {
                    draft = it.take(2000)
                    val now = System.currentTimeMillis()
                    if (plus.shareTyping && it.isNotBlank() && now - typedAt > 3_000) {
                        typedAt = now
                        if (!live.sendTyping()) act { runCatching { api.send("POST", "channels/$channelId/typing") } }
                    }
                }, Modifier.weight(1f), placeholder = { Text("Message") }, maxLines = 5, shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = if (plus.enterSends) ImeAction.Send else ImeAction.Default),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            IconButton(onClick = { send() }) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: Message, open: () -> Unit, vote: (Int) -> Unit, react: (String) -> Unit) {
    val app = LocalApp.current
    val plus = LocalSettings.current.plus
    val colors = MaterialTheme.colorScheme
    val own = m.mine && plus.chatBubbles
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
        if (!own && plus.chatAvatars) Box(Modifier.padding(end = 8.dp)) { Avatar(m.author, 36.dp) }
        Column(horizontalAlignment = if (own) Alignment.End else Alignment.Start) {
            if (!own) m.author?.let { NameLine(it, Modifier.padding(start = 6.dp)) }
            Column(
                Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (!plus.chatBubbles) colors.background else if (own) colors.primaryContainer else colors.surfaceContainer)
                    .combinedClickable(onClick = open, onLongClick = open)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                m.reply?.let { EmojiText("↪ @${it.handle}: ${it.body}", MaterialTheme.typography.bodySmall, animate = false, color = colors.onSurfaceVariant, maxLines = 2) }
                m.poll?.let { poll -> Text(m.body, style = MaterialTheme.typography.titleMedium); PollView(poll, vote) }
                m.anchor?.let { anchor ->
                    Row(
                        Modifier.clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHighest).clickable {
                            app.player.play(listOf(anchor.track))
                            app.player.seekTo(anchor.positionMs)
                        }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(anchor.track.art, Modifier.size(46.dp))
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(anchor.track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            val at = anchor.positionMs / 1000
                            Text("${anchor.track.artist}  ·  at %d:%02d".format(at / 60, at % 60), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
                if (m.body.isNotEmpty() && m.poll == null) EmojiText(m.body, MaterialTheme.typography.bodyLarge.copy(fontSize = plus.chatTextSize.sp, lineHeight = (plus.chatTextSize * 1.4f).sp), animate = plus.animatedEmoji)
                if (plus.chatTimes) Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(m.at)) + if (m.edited) " · edited" else "", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            if (m.reactions.isNotEmpty()) FlowRow(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                m.reactions.forEach { r ->
                    val pop = rememberEmojiPop()
                    val scope = rememberCoroutineScope()
                    Row(
                        Modifier.springClick { scope.launch { pop.release() }; react(r.emoji) }.clip(CircleShape).background(if (r.mine) colors.primary else colors.surfaceContainerHigh).padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            EmojiBurst(pop, 22.dp)
                            Emoji(r.emoji, 22.dp, plus.animatedEmoji, Modifier.emojiPop(pop))
                        }
                        Text(" ${r.count}", style = MaterialTheme.typography.labelMedium, color = if (r.mine) colors.onPrimary else colors.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomPanel(id: Int, name: String, stage: Boolean, room: ActiveRoom?) {
    val app = LocalApp.current
    val rooms = app.graph.rooms
    val settings = LocalSettings.current
    val plus = settings.plus
    val act = rememberAct()
    var sound by remember { mutableStateOf(false) }

    if (room == null) {
        Card(strong = true, onClick = { rooms.join(id, name) }) {
            Text("Join the room", style = display(32), color = MaterialTheme.colorScheme.surface)
            Text("Your player follows the host, in step.", color = MaterialTheme.colorScheme.surface)
        }
        return
    }
    val state = room.state
    val leads = state.isHost || state.everyoneControls

    fun change(update: com.cadentelite.cadence.settings.Plus.() -> com.cadentelite.cadence.settings.Plus) {
        // Restore the everyday sound, change the room sound, then apply it again.
        rooms.useRoomSound(false)
        app.graph.settings.update { it.plus(update) }
        rooms.useRoomSound(true)
    }
    if (sound) ModalBottomSheet(onDismissRequest = { sound = false }) {
        Column(Modifier.padding(bottom = 32.dp)) {
            SwitchRow("My own sound in rooms", "Only you hear this. Your usual sound returns when you leave.", plus.roomSound) { v -> change { copy(roomSound = v) } }
            SliderRow("Bass", plus.roomBass, 0f..1f, { "${(it * 100).toInt()}%" }, live = false) { v -> change { copy(roomBass = v, roomSound = true) } }
            SliderRow("Vocal reduction", plus.roomVocal, 0f..1f, { "${(it * 100).toInt()}%" }, live = false) { v -> change { copy(roomVocal = v, roomSound = true) } }
            SliderRow("Warmth", plus.roomWarmth, 0f..1f, { "${(it * 100).toInt()}%" }, live = false) { v -> change { copy(roomWarmth = v, roomSound = true) } }
            SliderRow("Stereo width", plus.roomWidth, 0f..2f, { "${(it * 100).toInt()}%" }, live = false) { v -> change { copy(roomWidth = v, roomSound = true) } }
            SliderRow("Sync tolerance", plus.syncToleranceMs.toFloat(), 20f..300f, { "${it.toInt()} ms" }, live = false) { v -> app.graph.settings.update { it.plus { copy(syncToleranceMs = v.toInt()) } } }
            if (state.isHost) SliderRow("Room tempo (everyone)", state.audio["speed"] ?: 1f, 0.75f..1.25f, { "%.2f×".format(it) }, live = false) { v -> act { rooms.command("audio", audio = mapOf("speed" to v)) } }
            if (state.isHost) SwitchRow("Everyone can control playback", null, state.everyoneControls) { act { rooms.command("everyone") } }
            if (state.isHost) SwitchRow("Lock the room", "Nobody new can join", state.locked) { act { rooms.command("lock") } }
        }
    }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(state.track?.art, Modifier.size(72.dp), RoundedCornerShape(22.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(state.track?.title ?: "Play a song to start", style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Text(state.track?.artist.orEmpty(), maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Eyebrow(if (state.isHost) "You are host · ${state.listeners.size} here" else "${state.listeners.size} here · ${room.driftMs} ms")
            }
            IconButton(onClick = { sound = true }) { Icon(Icons.Rounded.Tune, "Room sound and settings") }
        }
        room.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        VoiceControls(id, stage, room)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { state.listeners.take(8).forEach { Avatar(it, 30.dp) } }
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leads) Pill(if (state.playing) "Pause" else "Play", filled = true) { if (state.playing) app.player.pause() else app.player.resume() }
            if (leads) Pill("Next") { act { rooms.command("next") } } else Pill("Vote skip ${state.votes}") { act { rooms.command("voteskip") } }
            Pill("Queue current") {
                val track = app.player.state.value.track
                if (track == null || track.isLocal) app.toast("Play or find an online song first") else act { rooms.command("enqueue", track) }
            }
            Pill("Add a song") { app.navigate("search") }
            Pill("Leave") { rooms.leave() }
        }
        state.queue.take(4).forEachIndexed { i, item ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = MaterialTheme.typography.titleLarge)
                Text("  ${item.track.title} · @${item.by}", Modifier.weight(1f), maxLines = 1)
                Text("Remove", Modifier.clickable { act { rooms.command("dequeue", itemId = item.id) } }.padding(6.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (state.queue.size > 4) Text("+ ${state.queue.size - 4} more", style = MaterialTheme.typography.bodySmall)
    }
}
