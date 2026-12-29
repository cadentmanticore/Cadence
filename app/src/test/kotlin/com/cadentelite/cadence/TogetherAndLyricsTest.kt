package com.cadentelite.cadence

import com.cadentelite.cadence.lyrics.LyricsFormat
import com.cadentelite.cadence.together.In
import com.cadentelite.cadence.together.Out
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class TogetherAndLyricsTest {
    @Test fun wordTimedLyricsSurviveStorage() {
        val ttml = """<tt xmlns:ttm="x"><body><div><p begin="1.000" end="3.000" ttm:agent="v1"><span begin="1.000" end="1.500">al</span><span begin="1.500" end="2.000">pha</span> <span begin="2.000" end="3.000">beta</span></p></div></body></tt>"""
        val lines = LyricsFormat.ttml(ttml)
        assertEquals("alpha beta", lines.single().text)
        val again = LyricsFormat.parse(LyricsFormat.write(lines)).single()
        assertEquals(3, again.words.size)
        assertEquals(1500L, again.words[1].startMs)
        assertEquals(3000L, again.words.last().endMs)
    }

    @Test fun plainLrcStillParses() {
        val lines = LyricsFormat.parse("[00:02.50]second\n[00:01.00]first")
        assertEquals(listOf("first", "second"), lines.map { it.text })
        assertEquals(2500L, lines[0].endMs)
    }

    @Test fun protocolMessagesRoundTrip() {
        val sent = Out().text(1, "hi").int(2, 123456789012L).bool(3, true).message(4, Out().text(1, "in")).done()
        val read = In(sent)
        assertEquals("hi", read.text(1))
        assertEquals(123456789012L, read.int(2))
        assertEquals(true, read.bool(3))
        assertEquals("in", read.message(4)!!.text(1))
    }

    private class Peer(http: OkHttpClient) {
        val inbox = LinkedBlockingQueue<Pair<String, In>>()
        val socket: WebSocket = http.newWebSocket(
            Request.Builder().url("wss://metroserverx.meowery.eu/ws").header("User-Agent", "Cadence/5.00 (test)").build(),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val e = In(bytes.toByteArray())
                    inbox.add(e.text(1) to In(e.data(2)))
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    inbox.add("failed" to In(ByteArray(0)))
                }
            },
        )

        fun send(type: String, payload: Out) {
            socket.send(Out().text(1, type).data(2, payload.done()).done().toByteString())
        }

        fun await(type: String): In? {
            repeat(20) {
                val next = inbox.poll(8, TimeUnit.SECONDS) ?: return null
                if (next.first == type) return next.second
                if (next.first == "failed" || next.first == "error") return null
            }
            return null
        }
    }

    /** Uses the public relay for real; skipped when it can't be reached. */
    @Test fun aGuestFollowsTheHost() {
        assumeTrue(System.getenv("CADENCE_LIVE_TESTS") == "1")
        val http = OkHttpClient()
        val host = Peer(http)
        host.send("client_capabilities", Out().bool(1, true).text(3, "Cadence test"))
        host.send("create_room", Out().text(1, "Host"))
        val created = host.await("room_created")
        assumeTrue("relay unreachable", created != null)
        val guest = Peer(http)
        guest.send("client_capabilities", Out().bool(1, true).text(3, "Cadence test"))
        guest.send("join_room", Out().text(1, created!!.text(1)).text(2, "Guest"))
        val ask = host.await("join_request")!!
        host.send("approve_join", Out().text(1, ask.text(1)))
        assertEquals(created.text(1), guest.await("join_approved")!!.text(1))
        val track = Out().text(1, "dQw4w9WgXcQ").text(2, "Song").text(3, "Artist").int(5, 213_000)
        host.send("playback_action", Out().text(1, "change_track").text(2, "dQw4w9WgXcQ").message(4, track).bool(12, true))
        val sync = guest.await("sync_playback")!!
        assertEquals("change_track", sync.text(1))
        assertEquals("Song", sync.message(4)!!.text(2))
        host.socket.close(1000, null)
        guest.socket.close(1000, null)
    }
}
