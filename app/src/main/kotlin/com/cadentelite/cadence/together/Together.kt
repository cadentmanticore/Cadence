package com.cadentelite.cadence.together

import android.os.SystemClock
import android.widget.Toast
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.math.abs

data class Member(val id: String, val name: String, val host: Boolean, val connected: Boolean = true)
data class Ask(val id: String, val name: String)
data class Suggestion(val id: String, val from: String, val track: Track)

data class Room(
    val code: String = "",
    val selfId: String = "",
    val host: Boolean = false,
    val status: String = "Connecting…",
    val members: List<Member> = emptyList(),
    val asks: List<Ask> = emptyList(),
    val suggestions: List<Suggestion> = emptyList(),
    val current: Track? = null,
    val queue: List<Track> = emptyList(),
    val rules: RoomRules = RoomRules(),
    val chat: List<ChatMessage> = emptyList(),
    val chatError: String? = null,
) {
    val joined get() = code.isNotEmpty()
}

/**
 * Listen together over the open "metroserver" protocol, so rooms work between Cadence and
 * other apps that speak it. The host's player is the truth; guests follow it.
 */
class Together(private val graph: Graph) {
    private val mutable = MutableStateFlow<Room?>(null)
    val room: StateFlow<Room?> = mutable

    val hub = Hub(graph)
    private var rules = RoomRules()
    private var password = ""
    private val strikes = HashMap<String, Int>()
    /** Why the last join failed, so the screen can ask for a password. */
    val rejection = MutableStateFlow<String?>(null)

    private var socket: WebSocket? = null
    private var token: String? = null
    private var hello: Pair<String, Out>? = null
    private var jobs = mutableListOf<Job>()
    private var offset = 0L
    private var attempts = 0

    // What the host last announced, or what a guest was last told.
    private var sentTrack: String? = null
    private var sentPlaying = false
    private var basePosition = 0L
    private var baseServerTime = 0L
    private var playing = false

    private val http by lazy { graph.http.newBuilder().pingInterval(20, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build() }
    private fun serverNow() = System.currentTimeMillis() + offset

    /** The account's YouTube handle, or a random guest id that stays the same on this phone. */
    fun identity(): String {
        graph.session.account.value?.let { account ->
            val handle = account.handle.ifBlank { account.name }
            if (handle.isNotBlank()) return handle.take(24)
        }
        val existing = graph.settings.value.guestId
        if (existing.isNotBlank()) return existing
        return Safety.guestId().also { id -> graph.settings.update { it.copy(guestId = id) } }
    }

    private val signedIn get() = graph.session.account.value != null

    fun create(wanted: RoomRules) {
        val name = identity()
        // Guests are marked so a host can keep the room to signed in people.
        open("create_room", Out().text(1, name))
        rules = wanted.copy(password = if (wanted.access == Access.PASSWORD) wanted.password else wanted.password)
        password = rules.password
        update { it.copy(rules = rules) }
    }

    fun join(code: String, secret: String) {
        val clean = code.trim().uppercase()
        rejection.value = null
        open("join_room", Out().text(1, clean).text(2, Safety.doorName(identity(), clean, secret)))
        password = secret
    }

    /** The key that opens this room's chat on the hub. */
    fun chatKey() = room.value?.let { Safety.accessKey(it.code, password) }.orEmpty()

    fun say(text: String, share: Share? = null) {
        val r = room.value ?: return
        val clean = text.trim().take(400)
        if (clean.isEmpty() && share == null) return
        val visible = listOfNotNull(clean, share?.title) + share?.songs.orEmpty().map { "${it.title} ${it.artist}" }
        if (visible.any { !Safety.isAllowed(it, rules.blockedWords) }) {
            toast("That breaks the no sexual content rule")
            return
        }
        graph.scope.launch {
            runCatching { hub.post(r.code, identity(), clean, share, chatKey()) }.onFailure { toast(it.message ?: "Not sent") }
        }
    }

    /** Keeps the hub listing alive and collects new messages. Quietly does nothing without a hub. */
    private fun hubLoop() {
        jobs += graph.scope.launch {
            var last = 0L
            var beat = 0
            while (isActive) {
                val r = room.value
                if (r != null && r.joined && hub.configured) {
                    runCatching {
                        if (r.host && beat % 10 == 0) hub.announce(r.code, identity(), r.members.size.coerceAtLeast(1), rules)
                        val fresh = hub.messages(r.code, last, chatKey()).filter {
                            Safety.isAllowed(it.text) && Safety.isAllowed(it.share?.title.orEmpty())
                        }
                        if (fresh.isNotEmpty()) last = fresh.maxOf { it.id }
                        update { it.copy(chat = (it.chat + fresh).distinctBy { m -> m.id }.takeLast(200), chatError = null) }
                        beat++
                    }.onFailure { e -> update { it.copy(chatError = e.message) } }
                }
                delay(3_000)
            }
        }
    }

    /** The host's door policy. Returns why someone may not come in, or null if they may. */
    private fun refusal(wire: String): String? {
        val name = Safety.displayName(wire)
        val r = room.value ?: return "Room closed"
        return when {
            (strikes[name] ?: 0) >= 5 -> "Too many attempts"
            !Safety.isAllowed(name, rules.blockedWords) -> "That name is not allowed"
            !rules.allowGuests && name.startsWith("Guest-") -> "This room is for signed in listeners"
            r.members.size >= rules.maxPeople -> "The room is full"
            !Safety.proofMatches(wire, r.code, rules.password) -> {
                strikes[name] = (strikes[name] ?: 0) + 1
                "PASSWORD"
            }
            else -> null
        }
    }

    private fun open(type: String, payload: Out) {
        leave()
        hello = type to payload
        mutable.value = Room(status = "Connecting…")
        connect()
    }

    private fun connect() {
        val url = graph.settings.value.togetherServer.trim()
        val request = runCatching { Request.Builder().url(url).header("User-Agent", "Cadence/5.00 (Android)").build() }.getOrNull()
        if (request == null) {
            fail("The server address is not valid")
            return
        }
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = main(webSocket) {
                send("client_capabilities", Out().bool(1, true).text(3, "Cadence 5.00"))
                val resume = token
                if (resume != null) send("reconnect", Out().text(1, resume)) else hello?.let { send(it.first, it.second) }
                pingLoop()
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = main(webSocket) {
                runCatching {
                    val envelope = In(bytes.toByteArray())
                    var payload = envelope.data(2)
                    if (envelope.bool(3)) payload = GZIPInputStream(payload.inputStream()).readBytes()
                    handle(envelope.text(1), In(payload))
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = main(webSocket) { dropped(t.message) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = main(webSocket) { dropped(reason) }
        })
    }

    /** Socket events arrive on network threads; old sockets are ignored. */
    private fun main(from: WebSocket, block: () -> Unit) {
        graph.scope.launch { if (from === socket) block() }
    }

    private fun dropped(why: String?) {
        stopJobs()
        if (token != null && attempts++ < 5) {
            update { it.copy(status = "Reconnecting…") }
            jobs += graph.scope.launch {
                delay(1500L * attempts)
                connect()
            }
        } else {
            fail(why?.takeIf { it.isNotBlank() } ?: "Connection lost")
        }
    }

    private fun fail(message: String) {
        Toast.makeText(graph.context, "Listen together: $message", Toast.LENGTH_LONG).show()
        leave()
    }

    fun leave() {
        if (room.value?.joined == true) send("leave_room", Out())
        stopJobs()
        val old = socket
        socket = null
        old?.close(1000, null)
        token = null
        sentTrack = null
        attempts = 0
        val closing = room.value
        if (closing?.host == true && hub.configured) graph.scope.launch { runCatching { hub.close(closing.code) } }
        rules = RoomRules()
        password = ""
        strikes.clear()
        mutable.value = null
    }

    private fun stopJobs() {
        graph.player.nudge(1f)
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    private fun send(type: String, payload: Out) {
        socket?.send(Out().text(1, type).data(2, payload.done()).done().toByteString())
    }

    private fun update(change: (Room) -> Room) {
        mutable.value = mutable.value?.let(change)
    }

    private fun pingLoop() {
        jobs += graph.scope.launch {
            var n = 1L
            while (isActive) {
                send("ping", Out().int(1, System.currentTimeMillis()).int(2, n++))
                delay(if (n < 5) 1_000 else 10_000)
            }
        }
    }

    // ---- Messages from the server ----

    private fun handle(type: String, p: In) {
        when (type) {
            "room_created" -> {
                token = p.text(3)
                attempts = 0
                update { it.copy(code = p.text(1), selfId = p.text(2), host = true, status = "You are hosting", members = listOf(Member(p.text(2), identity(), true))) }
                startHosting()
                hubLoop()
            }
            "join_approved" -> {
                token = p.text(3)
                attempts = 0
                update { it.copy(code = p.text(1), selfId = p.text(2), host = false, status = "Listening with the host") }
                p.message(4)?.let { applyState(it) }
                startFollowing()
                hubLoop()
            }
            "reconnected" -> {
                attempts = 0
                val host = p.bool(4)
                update { it.copy(host = host, status = "Reconnected") }
                p.message(3)?.let { if (!host) applyState(it) else readMembers(it) }
                if (host) startHosting() else startFollowing()
                hubLoop()
            }
            "join_request" -> {
                val id = p.text(1)
                val wire = p.text(2)
                val why = refusal(wire)
                if (why != null) {
                    send("reject_join", Out().text(1, id).text(2, why))
                } else if (!rules.askBeforeJoin) {
                    send("approve_join", Out().text(1, id))
                } else {
                    val ask = Ask(id, Safety.displayName(wire))
                    update { it.copy(asks = it.asks.filterNot { a -> a.id == ask.id } + ask) }
                    if (graph.settings.value.togetherNotify) toast("${ask.name} wants to join")
                }
            }
            "join_rejected" -> {
                val why = p.text(1).ifBlank { "The host declined" }
                rejection.value = why
                fail(if (why == "PASSWORD") "Enter the room password" else why)
            }
            "user_joined" -> {
                update { r -> r.copy(members = r.members.filterNot { it.id == p.text(1) } + Member(p.text(1), Safety.displayName(p.text(2)), false), asks = r.asks.filterNot { it.id == p.text(1) }) }
                toast("${Safety.displayName(p.text(2))} joined")
                if (room.value?.host == true) sentTrack = null
            }
            "user_left" -> update { r -> r.copy(members = r.members.filterNot { it.id == p.text(1) }) }
            "user_disconnected", "user_reconnected" -> update { r ->
                r.copy(members = r.members.map { if (it.id == p.text(1)) it.copy(connected = type == "user_reconnected") else it })
            }
            "host_changed" -> {
                val mine = room.value?.selfId == p.text(1)
                update { r -> r.copy(host = mine, members = r.members.map { it.copy(host = it.id == p.text(1)) }, status = if (mine) "You are the host now" else "${p.text(2)} is the host now") }
                stopJobs()
                pingLoop()
                sentTrack = null
                if (mine) startHosting() else startFollowing()
                hubLoop()
            }
            "kicked" -> fail(p.text(1).ifBlank { "You were removed from the room" })
            "sync_playback" -> if (room.value?.host == false) applyAction(p)
            "sync_state" -> if (room.value?.host == false) applyTrack(p.message(1), p.queueOf(5), p.bool(2), p.int(3), p.int(4))
            "suggestion_received" -> p.message(4)?.let { t ->
                val s = Suggestion(p.text(1), Safety.displayName(p.text(3)), t.track())
                if (!rules.allowSuggestions || !Safety.isAllowed("${s.track.title} ${s.track.artist}", rules.blockedWords)) {
                    send("reject_suggestion", Out().text(1, s.id))
                    return@let
                }
                update { it.copy(suggestions = it.suggestions + s) }
                toast("${s.from} suggests ${s.track.title}")
            }
            "suggestion_approved" -> toast("The host added your song")
            "suggestion_rejected" -> toast("The host skipped your suggestion")
            "pong" -> {
                val sent = p.int(1)
                val now = System.currentTimeMillis()
                offset = ((p.int(2) - sent) + (p.int(3) - now)) / 2
            }
            "error" -> {
                val code = p.text(1)
                if (code != "stale_action" && code != "stale_track") toast(p.text(2))
                if (room.value?.joined != true) leave()
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(graph.context, message, Toast.LENGTH_SHORT).show()

    private fun readMembers(state: In) {
        val members = state.messages(3).map { Member(it.text(1), Safety.displayName(it.text(2)), it.bool(3), it.bool(4)) }
        if (members.isNotEmpty()) update { it.copy(members = members) }
    }

    private fun In.track(): Track {
        val id = text(1)
        return Track(id = id, title = text(2), artist = text(3), album = text(4).ifBlank { null }, art = text(6).ifBlank { null }, durationSec = (int(5) / 1000).toInt())
    }

    private fun In.queueOf(field: Int) = messages(field).map { it.track() }

    private fun Track.message() = Out().text(1, id).text(2, title).text(3, artist.ifBlank { "Unknown" }).text(4, album.orEmpty())
        .int(5, durationSec * 1000L).text(6, art.orEmpty())

    // ---- Guest: follow the host ----

    private fun applyState(state: In) {
        readMembers(state)
        applyTrack(state.message(4), state.queueOf(9), state.bool(5), state.int(6), state.int(7))
    }

    private fun applyTrack(track: In?, queue: List<Track>, isPlaying: Boolean, position: Long, at: Long) {
        playing = isPlaying
        basePosition = position
        baseServerTime = if (at > 0) at else serverNow()
        val next = track?.track() ?: return
        update { it.copy(current = next, queue = queue) }
        if (graph.player.state.value.track?.id != next.id) {
            graph.player.play(listOf(next) + queue.filter { it.id != next.id })
            send("buffer_ready", Out().text(1, next.id))
        }
        align(true)
    }

    private fun applyAction(p: In) {
        val action = p.text(1)
        val at = p.int(9)
        when (action) {
            "change_track" -> applyTrack(p.message(4), p.queueOf(6), false, 0, at)
            "play", "pause", "seek" -> {
                if (action != "seek") playing = action == "play"
                basePosition = p.int(3)
                baseServerTime = if (at > 0) at else serverNow()
                align(true)
            }
            "queue_add", "queue_remove", "queue_clear", "sync_queue" -> {
                val queue = p.queueOf(6)
                update { it.copy(queue = queue) }
                if (action == "queue_add") p.message(4)?.let { graph.player.addToQueue(listOf(it.track())) }
            }
        }
    }

    private fun expected() = basePosition + if (playing) (serverNow() - baseServerTime).coerceAtLeast(0) else 0

    private fun align(force: Boolean) {
        val current = room.value?.current ?: return
        if (graph.player.state.value.track?.id != current.id) return
        if (force || graph.player.state.value.isPlaying != playing) graph.player.setPlaying(playing)
        val drift = expected() - graph.player.position
        if (abs(drift) > if (force) 700 else 1500) {
            graph.player.seekTo(expected())
            graph.player.nudge(1f)
        } else {
            // Catch up or ease back by three percent, which cannot be heard.
            graph.player.nudge(if (!playing || abs(drift) < 120) 1f else if (drift > 0) 1.03f else 0.97f)
        }
    }

    private fun startFollowing() {
        jobs += graph.scope.launch {
            while (isActive) {
                delay(1_000)
                if (!graph.player.state.value.buffering) align(false)
            }
        }
    }

    /** Guest button: jump back to where the host is. */
    fun resync() {
        send("request_sync", Out())
    }

    // ---- Host: announce what the player does ----

    private fun startHosting() {
        sentTrack = null
        jobs += graph.scope.launch {
            var lastPosition = 0L
            var lastTick = SystemClock.elapsedRealtime()
            var lastQueue = emptyList<String>()
            while (isActive) {
                delay(600)
                val state = graph.player.state.value
                val track = state.track ?: continue
                if (track.isLocal) continue
                // Family rule: songs the room does not allow are never announced to listeners.
                if (!rules.allowExplicit && (track.explicit || !Safety.isAllowed(track.title, rules.blockedWords))) continue
                val position = graph.player.position
                val now = SystemClock.elapsedRealtime()
                val upcoming = state.queue.drop(state.index + 1).filterNot { it.isLocal }.take(30)
                val ids = upcoming.map { it.id }
                if (track.id != sentTrack) {
                    val change = Out().text(1, "change_track").text(2, track.id).message(4, track.message()).bool(12, true)
                    upcoming.forEach { change.message(6, it.message()) }
                    send("playback_action", change)
                    sentTrack = track.id
                    sentPlaying = false
                    update { it.copy(current = track, queue = upcoming) }
                } else if (ids != lastQueue) {
                    val sync = Out().text(1, "sync_queue")
                    upcoming.forEach { sync.message(6, it.message()) }
                    send("playback_action", sync)
                    update { it.copy(queue = upcoming) }
                }
                lastQueue = ids
                val moved = lastPosition + if (sentPlaying) now - lastTick else 0
                if (state.isPlaying != sentPlaying && !state.buffering) {
                    action(if (state.isPlaying) "play" else "pause", track.id, position)
                    sentPlaying = state.isPlaying
                } else if (abs(position - moved) > 2_000 && !state.buffering) {
                    action("seek", track.id, position)
                }
                lastPosition = position
                lastTick = now
            }
        }
    }

    private fun action(name: String, id: String, position: Long) =
        send("playback_action", Out().text(1, name).text(2, id).int(3, position).int(11, serverNow()))

    // ---- Room management ----

    fun approve(ask: Ask, yes: Boolean) {
        send(if (yes) "approve_join" else "reject_join", Out().text(1, ask.id))
        update { it.copy(asks = it.asks - ask) }
    }

    fun kick(member: Member) = send("kick_user", Out().text(1, member.id))
    fun makeHost(member: Member) = send("transfer_host", Out().text(1, member.id))

    fun answer(s: Suggestion, yes: Boolean) {
        send(if (yes) "approve_suggestion" else "reject_suggestion", Out().text(1, s.id))
        if (yes) graph.player.playNext(s.track)
        update { it.copy(suggestions = it.suggestions - s) }
    }

    /** A host queues the song; a guest suggests it to the host. */
    fun send(track: Track) {
        val r = room.value ?: return
        if (r.host) {
            graph.player.addToQueue(listOf(track))
            toast("Added to the room queue")
        } else {
            send("suggest_track", Out().message(1, track.message()))
            toast("Suggested to the host")
        }
    }
}
