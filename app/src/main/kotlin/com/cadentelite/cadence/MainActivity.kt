package com.cadentelite.cadence

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.ui.AppRoot
import com.cadentelite.cadence.ui.CadenceTheme
import com.cadentelite.cadence.ui.pendingRoute
import com.cadentelite.cadence.ui.screens.Onboarding
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.cadentelite.cadence.security.Integrity.problem(this)?.let { why ->
            setContent {
                androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Black) {
                    Column(Modifier.padding(32.dp), verticalArrangement = Arrangement.Center) {
                        Text("$why\nInstall Cadence from the official release page.", color = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
            return
        }
        val graph = graph
        locked = graph.settings.value.appLock
        if (savedInstanceState == null) handle(intent)

        setContent {
            val settings by graph.settings.flow.collectAsState()
            val player by graph.player.state.collectAsState()
            SideEffect {
                if (settings.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            CadenceTheme(settings, player.track?.art) {
                val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    when {
                        locked -> {
                            LaunchedEffect(Unit) { unlock() }
                            Column(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Rounded.Lock, null)
                                Text("Cadence is locked", Modifier.padding(16.dp))
                                Button(onClick = ::unlock) { Text("Unlock") }
                            }
                        }
                        !settings.onboarded -> Onboarding(graph)
                        else -> AppRoot(graph)
                    }
                }
            }
        }
    }

    private fun unlock() {
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // No screen lock on the phone any more: don't trap the user.
                    if (errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL) locked = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Cadence")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (graph.settings.value.appLock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 30_000) locked = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Opens links, shared text, launcher shortcuts and voice requests. */
    private fun handle(intent: Intent?) {
        intent ?: return
        if (intent.action == "android.service.quicksettings.action.QS_TILE_PREFERENCES") return
        if (intent.getBooleanExtra("openPlayer", false)) {
            pendingRoute.value = "player"
            return
        }
        intent.getStringExtra("route")?.let {
            if (it in setOf("search", "liked", "recognize", "together")) pendingRoute.value = it
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let(::openLink)
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.let { Regex("https://\\S+").find(it)?.value }?.let { openLink(Uri.parse(it)) }
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY).orEmpty()
                graph.scope.launch {
                    if (query.isBlank()) {
                        graph.player.toggle()
                    } else {
                        runCatching { graph.music.search(query, SearchFilter.SONGS) }.getOrNull()
                            ?.shelves?.flatMap { it.items }?.filterIsInstance<com.cadentelite.cadence.model.SongItem>()
                            ?.firstOrNull()?.let { graph.player.playRadio(it.track) }
                    }
                }
            }
        }
    }

    private fun openLink(uri: Uri) {
        if (uri.scheme == "cadence") {
            val target = uri.lastPathSegment
            if (target == "search" || target == "liked" || target == "recognize") pendingRoute.value = target
            return
        }
        val host = uri.host.orEmpty()
        if (host != "youtu.be" && !host.endsWith("youtube.com")) return
        val safe = Regex("[A-Za-z0-9_-]+")
        val video = (if (host == "youtu.be") uri.lastPathSegment else uri.getQueryParameter("v"))?.takeIf { safe.matches(it) }
        val list = uri.getQueryParameter("list")?.takeIf { safe.matches(it) }
        val segments = uri.pathSegments
        when {
            video != null -> graph.scope.launch {
                val first = runCatching { graph.music.radio(video) }.getOrNull()?.firstOrNull { it.id == video }
                graph.player.playRadio(first ?: Track(video, "Shared song", art = "https://i.ytimg.com/vi/$video/mqdefault.jpg"))
                pendingRoute.value = "player"
            }
            list != null -> pendingRoute.value = "playlist/$list"
            segments.firstOrNull() == "channel" -> segments.getOrNull(1)?.takeIf { safe.matches(it) }?.let { pendingRoute.value = "artist/$it" }
            segments.firstOrNull() == "browse" -> segments.getOrNull(1)?.takeIf { safe.matches(it) }?.let {
                pendingRoute.value = if (it.startsWith("MPRE")) "album/$it" else "artist/$it"
            }
        }
    }
}
