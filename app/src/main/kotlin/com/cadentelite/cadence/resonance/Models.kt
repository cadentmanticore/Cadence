package com.cadentelite.cadence.resonance

import com.cadentelite.cadence.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable data class Privacy(val presence: String = "friends", val dms: String = "all", val leaderboard: Boolean = true)

@Serializable
data class User(
    val id: Int = 0, val handle: String = "", val name: String = "", val bio: String = "", val avatar: String = "",
    val role: String = "account", val github: String? = null, val status: String = "", val trust: Int = 0,
    val privacy: Privacy = Privacy(), val totp: Boolean = false, val hasPassword: Boolean = false,
    val spaceRole: String = "", val online: Boolean = false, val playing: Track? = null, val room: Int? = null,
)

@Serializable
data class AuthReply(
    val access: String = "", val refresh: String = "", val user: User? = null,
    val needsTotp: Boolean = false, val pending: Boolean = false, val recoveryCodes: List<String> = emptyList(),
)
@Serializable data class DeviceCode(val flow: String, val userCode: String, val verificationUri: String, val interval: Int = 5)
@Serializable data class ServerInfo(val name: String = "", val version: String = "", val github: Boolean = false, val motd: String = "", val claimed: Boolean = true, val owner: String = "", val passkeys: Boolean = false)

@Serializable data class SpaceInfo(val id: Int, val name: String, val about: String = "", val emoji: String = ":cd_note:", val builtin: Boolean = false, val visibility: String = "public", val role: String = "", val invite: String = "", val members: Int = 0)
@Serializable data class Spaces(val mine: List<SpaceInfo> = emptyList(), val discover: List<SpaceInfo> = emptyList())
@Serializable data class ChannelInfo(val id: Int, val name: String, val kind: String = "text", val topic: String = "", val slow: Int = 0, val lastSeq: Int = 0, val unread: Int = 0)
@Serializable data class SpaceDetail(val id: Int, val name: String, val about: String = "", val emoji: String = "", val role: String = "member", val builtin: Boolean = false, val channels: List<ChannelInfo> = emptyList(), val members: List<User> = emptyList())

@Serializable data class Anchor(val track: Track, val positionMs: Long = 0)
@Serializable data class Quote(val handle: String? = null, val body: String = "")
@Serializable data class Reaction(val emoji: String, val count: Int, val mine: Boolean = false)
@Serializable
data class Message(
    val id: Int, val seq: Int, val body: String = "", val kind: String = "text", val anchor: Anchor? = null,
    val pinned: Boolean = false, val edited: Boolean = false, val at: Long = 0, val author: User? = null,
    val mine: Boolean = false, val reply: Quote? = null, val reactions: List<Reaction> = emptyList(), val poll: Poll? = null,
)
@Serializable data class MessagePage(val version: Int = 0, val moderator: Boolean = false, val messages: List<Message> = emptyList(), val typing: List<String> = emptyList())
@Serializable data class PollOption(val text: String, val votes: Int = 0, val mine: Boolean = false)
@Serializable data class Poll(val multi: Boolean = false, val options: List<PollOption> = emptyList())
@Serializable data class SpaceEvent(val id: Int, val title: String, val about: String = "", val startsAt: Long = 0, val going: Int = 0, val joined: Boolean = false, val mine: Boolean = false)
@Serializable data class SpaceEvents(val events: List<SpaceEvent> = emptyList())
@Serializable data class VoiceTicket(val url: String = "", val token: String = "", val canPublish: Boolean = false)
@Serializable data class MyEmail(val email: String = "")
@Serializable data class ConsoleReply(val output: String = "")

@Serializable data class Friends(val friends: List<User> = emptyList(), val requests: List<User> = emptyList(), val sent: List<User> = emptyList(), val blocked: List<User> = emptyList())
@Serializable data class Dm(val id: Int, val lastSeq: Int = 0, val with: User)
@Serializable data class Dms(val dms: List<Dm> = emptyList())

@Serializable data class QueueItem(val id: Int, val track: Track, val by: String = "")
@Serializable
data class RoomState(
    val rev: Int = 0, val hostId: Int? = null, val isHost: Boolean = false, val track: Track? = null,
    val positionMs: Long = 0, val playing: Boolean = false, val updatedMs: Long = 0, val serverMs: Long = 0,
    val queue: List<QueueItem> = emptyList(), val votes: Int = 0, val locked: Boolean = false,
    val everyoneControls: Boolean = false, val audio: Map<String, Float> = emptyMap(), val chatVersion: Int = 0,
    val listeners: List<User> = emptyList(), val hands: List<Int> = emptyList(), val speakers: List<Int> = emptyList(), val moderator: Boolean = false,
)
@Serializable data class LiveRoom(val id: Int, val name: String, val listeners: Int = 0, val track: Track? = null)
@Serializable data class HomeFeed(val rooms: List<LiveRoom> = emptyList(), val motd: String = "")

@Serializable data class BoardRow(val rank: Int, val value: Long, val user: User)
@Serializable data class Board(val metric: String = "", val period: String = "", val top: List<BoardRow> = emptyList(), val me: BoardRow? = null)

@Serializable data class FieldDef(val key: String, val label: String, val secret: Boolean = true)
@Serializable data class ProviderDef(val id: String, val name: String, val capability: String, val fields: List<FieldDef> = emptyList(), val limit: Int = 0, val limitNote: String = "", val live: Boolean = false, val help: String = "")
@Serializable data class LiveUsage(val used: Long = 0, val limit: Long = 0, val label: String = "")
@Serializable
data class ProviderKey(
    val id: Int, val provider: String, val label: String, val enabled: Boolean = true, val priority: Int = 50,
    val limit: Long = 0, val used: Long = 0, val health: Int = 100, val failCount: Int = 0, val error: String = "",
    val fields: Map<String, String> = emptyMap(), val live: LiveUsage? = null,
)
@Serializable data class ServerStats(val version: String = "", val uptimeSeconds: Long = 0, val requests: Long = 0, val errors: Long = 0, val databaseBytes: Long = 0, val databaseLimit: Long = 1)
@Serializable data class Totals(val accounts: Int = 0, val messages: Int = 0, val sessions: Int = 0, val spaces: Int = 0)
@Serializable data class Status(val server: ServerStats = ServerStats(), val totals: Totals = Totals(), val warnings: List<String> = emptyList(), val config: JsonObject = JsonObject(emptyMap()), val catalog: List<ProviderDef> = emptyList(), val keys: List<ProviderKey> = emptyList())
@Serializable data class TestResult(val ok: Boolean = false, val message: String = "")

@Serializable data class DeviceSession(val id: Int, val device: String = "", val current: Boolean = false, val used: String = "")
@Serializable data class DeviceSessions(val sessions: List<DeviceSession> = emptyList())
@Serializable data class CloudCopy(val id: Int, val device: String = "", val created: String = "", val size: Int = 0)
@Serializable data class CloudCopies(val backups: List<CloudCopy> = emptyList())
@Serializable data class Blob(val blob: String = "")
@Serializable data class Codes(val recoveryCodes: List<String> = emptyList())
@Serializable data class TotpSetup(val secret: String = "", val uri: String = "")
