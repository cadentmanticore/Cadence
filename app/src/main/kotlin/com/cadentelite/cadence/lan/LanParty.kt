package com.cadentelite.cadence.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.developer.DebugLog
import com.cadentelite.cadence.resonance.Correction
import com.cadentelite.cadence.resonance.ServerClock
import com.cadentelite.cadence.resonance.correct
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.NetworkInterface

private const val SERVICE = "_cadence._tcp."

data class LanHost(val name: String, val address: String, val port: Int)
data class LanUi(
    val hosting: Boolean = false, val code: String = "", val address: String = "",
    val joined: LanHost? = null, val found: List<LanHost> = emptyList(), val state: LanState = LanState(), val problem: String? = null,
)

/** Listening together on the same Wi-Fi or hotspot: no server, no account, no quota. */
class LanParty(private val graph: Graph) {
    private val mutable = MutableStateFlow(LanUi())
    val ui: StateFlow<LanUi> = mutable

    private val nsd by lazy { graph.context.getSystemService(Context.NSD_SERVICE) as NsdManager }
    private var server: LanServer? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var hostJob: Job? = null
    private var guestJob: Job? = null

    @Volatile private var snapshot = LanState()

    fun host() {
        stop()
        val code = LanCrypto.newCode()
        graph.scope.launch {
            val started = runCatching {
                withContext(Dispatchers.IO) {
                    LanServer(code) {
                        val s = snapshot
                        // Move the position forward to the moment of the reply.
                        val now = System.currentTimeMillis()
                        s.copy(positionMs = s.positionMs + if (s.playing) now - s.serverMs else 0, serverMs = now)
                    }
                }
            }.getOrElse { mutable.value = LanUi(problem = it.message); return@launch }
            server = started
            mutable.value = LanUi(hosting = true, code = code, address = "${localAddress()}:${started.port}")
            advertise(started.port)
            // The player may only be read on the main thread, so keep a fresh copy for the sockets.
            hostJob = graph.scope.launch {
                while (true) {
                    val local = graph.player.state.value
                    val track = local.track?.takeIf { !it.isLocal }
                    snapshot = LanState(track, graph.player.position, local.isPlaying, System.currentTimeMillis(), started.listeners)
                    mutable.value = mutable.value.copy(state = snapshot, problem = if (local.track?.isLocal == true) "Files on this phone can't be shared. Play an online song." else null)
                    delay(400)
                }
            }
        }
    }

    fun search() {
        stopSearch()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) { mutable.value = mutable.value.copy(problem = "Search failed. Type the host's address instead.") }
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
            override fun onServiceLost(info: NsdServiceInfo) { mutable.value = mutable.value.copy(found = mutable.value.found.filter { it.name != info.serviceName }) }
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(failed: NsdServiceInfo, code: Int) = Unit
                    override fun onServiceResolved(found: NsdServiceInfo) {
                        val address = found.host?.hostAddress ?: return
                        val host = LanHost(found.serviceName, address, found.port)
                        mutable.value = mutable.value.copy(found = mutable.value.found.filter { it.name != host.name } + host)
                    }
                })
            }
        }
        discovery = listener
        runCatching { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun join(host: LanHost, code: String) {
        stop()
        graph.rooms.leave()
        mutable.value = LanUi(joined = host)
        guestJob = graph.scope.launch {
            val clock = ServerClock()
            var client: LanClient? = null
            var settleUntil = 0L
            try {
                client = withContext(Dispatchers.IO) { LanClient(host.address, host.port, code) }
                val tolerance = graph.settings.value.plus.syncToleranceMs
                val jump = graph.settings.value.plus.syncJumpMs
                while (true) {
                    val sent = System.currentTimeMillis()
                    val state = withContext(Dispatchers.IO) { client.ask() }
                    val received = System.currentTimeMillis()
                    clock.sample(sent, state.serverMs, received)
                    mutable.value = mutable.value.copy(state = state, problem = null)
                    val track = state.track
                    val player = graph.player
                    val expected = state.positionMs + if (state.playing) received + clock.offset - state.serverMs else 0
                    if (track == null) {
                        player.pause()
                    } else if (player.state.value.track?.id != track.id) {
                        player.play(listOf(track))
                        player.seekTo(expected)
                        settleUntil = received + 3_000
                    } else if (received > settleUntil && !player.state.value.buffering) {
                        if (player.state.value.isPlaying != state.playing) {
                            if (state.playing) player.resume() else player.pause()
                        }
                        when (val fix = correct(expected, player.position, tolerance, jump, 1f)) {
                            Correction.Keep -> player.setSpeed(1f)
                            is Correction.Nudge -> player.setSpeed(fix.speed)
                            is Correction.Jump -> { player.seekTo(fix.toMs); settleUntil = received + 2_000 }
                        }
                    }
                    delay(700)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.warn("E_LAN", e.message.orEmpty())
                mutable.value = LanUi(problem = e.message ?: "Lost the host")
                graph.player.setSpeed(graph.settings.value.speed)
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    fun stop() {
        val wasGuest = mutable.value.joined != null
        hostJob?.cancel(); hostJob = null
        guestJob?.cancel(); guestJob = null
        registration?.let { runCatching { nsd.unregisterService(it) } }
        registration = null
        stopSearch()
        server?.close(); server = null
        mutable.value = LanUi()
        if (wasGuest) graph.player.setSpeed(graph.settings.value.speed)
    }

    private fun stopSearch() {
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discovery = null
    }

    private fun advertise(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "Cadence ${Build.MODEL}".take(60)
            serviceType = SERVICE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) { DebugLog.warn("E_LAN", "Could not advertise ($code)") }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        registration = listener
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun localAddress(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it.isSiteLocalAddress && it.address.size == 4 }?.hostAddress
    }.getOrNull() ?: "this phone"
}
