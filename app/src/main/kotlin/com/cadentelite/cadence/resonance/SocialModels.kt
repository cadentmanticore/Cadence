package com.cadentelite.cadence.resonance

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable data class Note(val id: Int, val kind: String = "", val title: String = "", val body: String = "", val link: String = "", val read: Boolean = false, val at: Long = 0)
@Serializable data class NoteList(val unread: Int = 0, val notifications: List<Note> = emptyList())
@Serializable data class Sent(val sent: Int = 0)
@Serializable data class DmRequest(val id: Int, val from: User, val channelId: Int, val preview: String = "")
@Serializable data class DmRequests(val requests: List<DmRequest> = emptyList())
@Serializable data class FriendRequest(val id: Int, val from: User)
@Serializable data class FriendRequests(val requests: List<FriendRequest> = emptyList())
@Serializable data class Discovered(val id: Int, val name: String, val about: String = "", val emoji: String = ":cd_note:", val tags: List<String> = emptyList(), val members: Int = 0, val joined: Boolean = false)
@Serializable data class DiscoverPage(val spaces: List<Discovered> = emptyList(), val more: Boolean = false)
@Serializable data class FoundMessage(val id: Int, val body: String = "", val handle: String? = null, val channel: String = "", val channelId: Int = 0)
@Serializable data class FoundRoom(val id: Int, val name: String)
@Serializable data class SearchAll(val messages: List<FoundMessage> = emptyList(), val users: List<User> = emptyList(), val spaces: List<Discovered> = emptyList(), val rooms: List<FoundRoom> = emptyList())
@Serializable data class ExportState(val state: String = "none", val url: String? = null)
@Serializable data class InviteLink(val code: String = "", val url: String = "", @SerialName("expires_at") val expiresAt: String = "")
@Serializable data class Redeemed(val id: Int = 0, val roomId: Int? = null)
