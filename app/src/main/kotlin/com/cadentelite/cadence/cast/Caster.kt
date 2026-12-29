package com.cadentelite.cadence.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.widget.Toast
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

sealed class Device(val name: String) {
    class Upnp(name: String, val control: String) : Device(name)
    class Fcast(name: String, val host: String, val port: Int) : Device(name)
}

data class CastState(val devices: List<Device> = emptyList(), val active: Device? = null, val playing: Boolean = false, val searching: Boolean = false)

/** Sends the current song to a speaker or TV on the same Wi-Fi: DLNA / UPnP (incl. Sonos) and FCast. */
class Caster(private val graph: Graph) {
    private val mutable = MutableStateFlow(CastState())
    val state: StateFlow<CastState> = mutable
    private var follow: kotlinx.coroutines.Job? = null

    private fun add(device: Device) {
        val s = mutable.value
        if (s.devices.none { it.name == device.name }) mutable.value = s.copy(devices = s.devices + device)
    }

    fun search() {
        if (mutable.value.searching) return
        mutable.value = mutable.value.copy(devices = emptyList(), searching = true)
        graph.scope.launch {
            val nsd = graph.context.getSystemService(Context.NSD_SERVICE) as NsdManager
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(type: String?, code: Int) = Unit
                override fun onStopDiscoveryFailed(type: String?, code: Int) = Unit
                override fun onDiscoveryStarted(type: String?) = Unit
                override fun onDiscoveryStopped(type: String?) = Unit
                override fun onServiceLost(info: NsdServiceInfo?) = Unit

                @Suppress("DEPRECATION")
                override fun onServiceFound(info: NsdServiceInfo) {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo?, code: Int) = Unit
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            val host = i.host?.hostAddress ?: return
                            graph.scope.launch { add(Device.Fcast(i.serviceName, host, i.port)) }
                        }
                    })
                }
            }
            val started = runCatching { nsd.discoverServices("_fcast._tcp", NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess
            runCatching { upnp() }
            delay(1_000)
            if (started) runCatching { nsd.stopServiceDiscovery(listener) }
            mutable.value = mutable.value.copy(searching = false)
        }
    }

    private suspend fun upnp() {
        val wifi = graph.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("cadence-cast").apply { acquire() }
        try {
            val locations = withContext(Dispatchers.IO) {
                val found = LinkedHashSet<String>()
                DatagramSocket().use { socket ->
                    socket.soTimeout = 700
                    val query = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                        "ST: urn:schemas-upnp-org:service:AVTransport:1\r\n\r\n").toByteArray()
                    repeat(2) { socket.send(DatagramPacket(query, query.size, InetAddress.getByName("239.255.255.250"), 1900)) }
                    val until = System.currentTimeMillis() + 3_500
                    val buffer = ByteArray(2048)
                    while (System.currentTimeMillis() < until) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(packet)
                        } catch (_: SocketTimeoutException) {
                            continue
                        }
                        Regex("(?im)^location:\\s*(\\S+)").find(String(packet.data, 0, packet.length))?.let { found.add(it.groupValues[1]) }
                    }
                }
                found
            }
            locations.forEach { location ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        val xml = graph.http.newCall(Request.Builder().url(location).build()).execute().use { it.body!!.string() }
                        val name = Regex("<friendlyName>(.*?)</friendlyName>").find(xml)?.groupValues?.get(1) ?: return@runCatching null
                        val service = Regex("<service>(.*?)</service>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
                            .firstOrNull { "AVTransport" in it.value } ?: return@runCatching null
                        val path = Regex("<controlURL>(.*?)</controlURL>").find(service.value)?.groupValues?.get(1) ?: return@runCatching null
                        Device.Upnp(name, URL(URL(location), path).toString())
                    }.getOrNull()
                }?.let(::add)
            }
        } finally {
            lock.release()
        }
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun soap(device: Device.Upnp, action: String, args: String) {
        val body = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:$action xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
            "<InstanceID>0</InstanceID>$args</u:$action></s:Body></s:Envelope>"
        val request = Request.Builder().url(device.control)
            .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            .post(body.toByteArray().toRequestBody("text/xml; charset=utf-8".toMediaType())).build()
        graph.http.newCall(request).execute().use { if (!it.isSuccessful) throw IOException("${device.name} refused ($action ${it.code})") }
    }

    private fun fcast(device: Device.Fcast, opcode: Int, json: String? = null) {
        Socket(device.host, device.port).use { socket ->
            val body = json?.toByteArray() ?: ByteArray(0)
            val header = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN).putInt(body.size + 1).put(opcode.toByte()).array()
            socket.getOutputStream().write(header + body)
            socket.getOutputStream().flush()
        }
    }

    private suspend fun load(device: Device, track: Track) = withContext(Dispatchers.IO) {
        if (track.isLocal) throw IOException("Songs stored on this phone can't be cast yet")
        val stream = graph.streams.castable(track.id)
        val type = stream.mimeType.substringBefore(';').ifBlank { "audio/mp4" }
        when (device) {
            is Device.Upnp -> {
                soap(device, "SetAVTransportURI", "<CurrentURI>${escape(stream.url)}</CurrentURI><CurrentURIMetaData></CurrentURIMetaData>")
                soap(device, "Play", "<Speed>1</Speed>")
            }
            is Device.Fcast -> fcast(device, 1, buildJsonObject {
                put("container", type)
                put("url", stream.url)
                put("time", 0)
            }.toString())
        }
    }

    private fun report(e: Throwable) = Toast.makeText(graph.context, "Cast: ${e.message}", Toast.LENGTH_LONG).show()

    /** Plays on the device and keeps sending each new song while the phone stays paused. */
    fun connect(device: Device) {
        follow?.cancel()
        mutable.value = mutable.value.copy(active = device, playing = true)
        follow = graph.scope.launch {
            graph.player.state.distinctUntilChangedBy { it.track?.id }.collect { s ->
                val track = s.track ?: return@collect
                graph.player.setPlaying(false)
                runCatching { load(device, track) }.onFailure(::report)
                mutable.value = mutable.value.copy(playing = true)
            }
        }
    }

    fun toggle() = command(!mutable.value.playing)

    private fun command(play: Boolean) {
        val device = mutable.value.active ?: return
        graph.scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    when (device) {
                        is Device.Upnp -> if (play) soap(device, "Play", "<Speed>1</Speed>") else soap(device, "Pause", "")
                        is Device.Fcast -> fcast(device, if (play) 3 else 2)
                    }
                }
                mutable.value = mutable.value.copy(playing = play)
            }.onFailure(::report)
        }
    }

    fun stop() {
        val device = mutable.value.active ?: return
        follow?.cancel()
        mutable.value = mutable.value.copy(active = null, playing = false)
        graph.scope.launch(Dispatchers.IO) {
            runCatching {
                when (device) {
                    is Device.Upnp -> soap(device, "Stop", "")
                    is Device.Fcast -> fcast(device, 4)
                }
            }
        }
    }
}
