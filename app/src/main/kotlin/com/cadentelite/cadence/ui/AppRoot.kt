package com.cadentelite.cadence.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Block
import com.cadentelite.cadence.data.UpdateState
import com.cadentelite.cadence.settings.Transition
import com.cadentelite.cadence.yt.OtherSources
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.hazeSource
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.NavStyle
import com.cadentelite.cadence.settings.SwipeAction
import com.cadentelite.cadence.settings.Tab
import com.cadentelite.cadence.ui.screens.AboutScreen
import com.cadentelite.cadence.ui.screens.AlbumScreen
import com.cadentelite.cadence.ui.screens.AmbientScreen
import com.cadentelite.cadence.ui.screens.ArtistScreen
import com.cadentelite.cadence.ui.screens.EqualizerScreen
import com.cadentelite.cadence.ui.screens.HomeScreen
import com.cadentelite.cadence.ui.screens.LibraryScreen
import com.cadentelite.cadence.ui.screens.LocalPlaylistScreen
import com.cadentelite.cadence.ui.screens.LoginScreen
import com.cadentelite.cadence.ui.screens.MoreScreen
import com.cadentelite.cadence.ui.screens.RecognizeScreen
import com.cadentelite.cadence.ui.screens.RemotePlaylistScreen
import com.cadentelite.cadence.ui.screens.SearchScreen
import com.cadentelite.cadence.ui.screens.SettingsScreen
import com.cadentelite.cadence.ui.screens.SongListScreen
import com.cadentelite.cadence.ui.screens.StatsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class MenuRequest(val track: Track, val removeLabel: String?, val onRemove: (() -> Unit)?)

/** Actions any screen can trigger. */
class AppActions(val graph: Graph, private val nav: () -> NavHostController) {
    val player get() = graph.player
    val library get() = graph.library
    val menuRequest = mutableStateOf<MenuRequest?>(null)
    val playlistPicker = mutableStateOf<List<Track>?>(null)
    var expandPlayer: () -> Unit = {}
    var collapsePlayer: () -> Unit = {}

    fun navigate(route: String) {
        collapsePlayer()
        nav().navigate(route) { launchSingleTop = true }
    }

    fun back() {
        nav().popBackStack()
    }

    fun menu(track: Track, removeLabel: String?, onRemove: (() -> Unit)?) {
        menuRequest.value = MenuRequest(track, removeLabel, onRemove)
    }

    fun toast(message: String) = Toast.makeText(graph.context, message, Toast.LENGTH_SHORT).show()

    fun perform(action: SwipeAction, track: Track) {
        when (action) {
            SwipeAction.QUEUE -> {
                player.addToQueue(listOf(track))
                toast("Added to queue")
            }
            SwipeAction.PLAY_NEXT -> {
                player.playNext(track)
                toast("Playing next")
            }
            SwipeAction.LIKE -> {
                toast(if (track.id in library.likedIds.value) "Removed from liked" else "Liked")
                library.toggleLike(track)
            }
            SwipeAction.DOWNLOAD -> {
                library.download(track)
                toast("Download queued")
            }
            SwipeAction.NONE -> Unit
        }
    }
}

val LocalApp = staticCompositionLocalOf<AppActions> { error("No app") }

/** Space screens leave at the bottom for the mini player and navigation bar. */
val LocalBottomSpace = staticCompositionLocalOf { 0.dp }

/** A link or shortcut waiting to be opened. */
val pendingRoute = MutableStateFlow<String?>(null)

private fun tabIcon(tab: Tab): ImageVector = when (tab) {
    Tab.HOME -> Icons.Rounded.Home
    Tab.SEARCH -> Icons.Rounded.Search
    Tab.LIBRARY -> Icons.Rounded.LibraryMusic
    Tab.STATS -> Icons.Rounded.BarChart
}

private fun route(tab: Tab) = tab.name.lowercase()

@Composable
fun AppRoot(graph: Graph) {
    val nav = rememberNavController()
    val app = remember { AppActions(graph) { nav } }
    val settings = LocalSettings.current
    val state by graph.player.state.collectAsState()
    val scope = rememberCoroutineScope()
    val expansion = remember { Animatable(0f) }
    val focus = LocalFocusManager.current
    val speed = settings.animationSpeed.coerceAtLeast(0.25f)

    app.expandPlayer = {
        focus.clearFocus()
        scope.launch { expansion.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 320f * speed)) }
    }
    app.collapsePlayer = {
        scope.launch { expansion.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 380f * speed)) }
    }

    val pending by pendingRoute.collectAsState()
    LaunchedEffect(pending) {
        val target = pending ?: return@LaunchedEffect
        if (target == "player") app.expandPlayer() else app.navigate(target)
        pendingRoute.value = null
    }
    LaunchedEffect(Unit) {
        graph.player.connect()
        val startup = graph.settings.value.plus.consoleStartup
        if (graph.settings.value.plus.developer && startup.isNotBlank()) {
            com.cadentelite.cadence.developer.DebugLog.info("startup script: " + com.cadentelite.cadence.developer.CadenceScript(com.cadentelite.cadence.developer.AppConsoleHost(app)).run(startup))
        }
    }

    val haze = remember { dev.chrisbanes.haze.HazeState() }
    CompositionLocalProvider(LocalApp provides app, LocalHaze provides haze) {
        val tabs = settings.tabs.ifEmpty { listOf(Tab.HOME) }
        val start = remember { route(if (settings.startTab in tabs) settings.startTab else tabs.first()) }
        val entry by nav.currentBackStackEntryAsState()
        val current = entry?.destination?.route
        val fullscreen = current == "ambient" || current == "login"
        var lastTab by rememberSaveable { mutableStateOf(start) }
        LaunchedEffect(current) { if (tabs.any { route(it) == current }) lastTab = current!! }
        val floating = settings.navStyle == NavStyle.FLOATING
        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val barHeight = (if (settings.navLabels) settings.navHeight.dp else (settings.navHeight - 10f).dp)
        val barSpace = barHeight + navInset + if (floating) 12.dp else 0.dp
        val miniHeight = settings.miniHeight.dp
        val hasTrack = state.track != null
        val bottomSpace = barSpace + if (hasTrack) miniHeight + 8.dp else 0.dp

        val updateState by graph.updater.state.collectAsState()
        LaunchedEffect(updateState is UpdateState.Available) {
            if (updateState is UpdateState.Available) app.toast("A Cadence update is ready in Settings › Updates")
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val fullHeight = maxHeight
            val solid = MaterialTheme.colorScheme.background
            CompositionLocalProvider(LocalBottomSpace provides bottomSpace) {
              Box(Modifier.fillMaxSize().hazeSource(haze).background(solid)) {
                AppBackdrop()
                val duration = motionMillis(280)
                NavHost(
                    navController = nav,
                    startDestination = start,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        when (settings.transition) {
                            Transition.SLIDE -> fadeIn(tween(duration)) + slideInHorizontally(tween(duration)) { it / 10 }
                            Transition.FADE -> fadeIn(tween(duration))
                            Transition.ZOOM -> fadeIn(tween(duration)) + scaleIn(tween(duration), initialScale = 0.9f)
                            Transition.RISE -> fadeIn(tween(duration)) + slideInVertically(tween(duration)) { it / 8 }
                            Transition.NONE -> EnterTransition.None
                        }
                    },
                    exitTransition = { if (settings.transition == Transition.NONE) ExitTransition.None else fadeOut(tween(duration / 2)) },
                    popEnterTransition = {
                        when (settings.transition) {
                            Transition.SLIDE -> fadeIn(tween(duration)) + slideInHorizontally(tween(duration)) { -it / 10 }
                            Transition.ZOOM -> fadeIn(tween(duration)) + scaleIn(tween(duration), initialScale = 1.08f)
                            Transition.NONE -> EnterTransition.None
                            else -> fadeIn(tween(duration))
                        }
                    },
                    popExitTransition = {
                        when (settings.transition) {
                            Transition.SLIDE -> fadeOut(tween(duration)) + slideOutHorizontally(tween(duration)) { it / 5 }
                            Transition.ZOOM -> fadeOut(tween(duration)) + scaleOut(tween(duration), targetScale = 0.9f)
                            Transition.RISE -> fadeOut(tween(duration)) + slideOutVertically(tween(duration)) { it / 8 }
                            Transition.FADE -> fadeOut(tween(duration))
                            Transition.NONE -> ExitTransition.None
                        }
                    },
                ) {
                    composable("home") { HomeScreen() }
                    composable("search") { SearchScreen() }
                    composable("library") { LibraryScreen() }
                    composable("stats") { StatsScreen() }
                    composable("artist/{id}") { ArtistScreen(it.arguments?.getString("id").orEmpty()) }
                    composable("album/{id}") { AlbumScreen(it.arguments?.getString("id").orEmpty()) }
                    composable("playlist/{id}") { RemotePlaylistScreen(it.arguments?.getString("id").orEmpty()) }
                    composable("more/{id}?params={params}") {
                        MoreScreen(it.arguments?.getString("id").orEmpty(), it.arguments?.getString("params")?.takeIf(String::isNotBlank))
                    }
                    composable("local/{id}") { LocalPlaylistScreen(it.arguments?.getString("id")?.toLongOrNull() ?: 0) }
                    composable("liked") { SongListScreen("liked") }
                    composable("downloads") { SongListScreen("downloads") }
                    composable("phone") { SongListScreen("phone") }
                    composable("history") { SongListScreen("history") }
                    composable("settings") { SettingsScreen(null) }
                    composable("settings/{page}") { SettingsScreen(it.arguments?.getString("page")) }
                    composable("equalizer") { EqualizerScreen() }
                    composable("about") { AboutScreen() }
                    composable("login") { LoginScreen() }
                    composable("ambient") { AmbientScreen() }
                    composable("taste") { com.cadentelite.cadence.ui.screens.TasteScreen() }
                    composable("accounts") { com.cadentelite.cadence.ui.screens.AccountsHub() }
                    composable("inbox") { com.cadentelite.cadence.ui.resonance.InboxScreen() }
                    composable("community/social/{tab}") { com.cadentelite.cadence.ui.resonance.SocialScreen(it.arguments?.getString("tab").orEmpty()) }
                    composable("aodedit") { com.cadentelite.cadence.ui.screens.AodEditScreen() }
                    composable("playerlayout") { com.cadentelite.cadence.ui.screens.PlayerLayoutScreen() }
                    composable("recognize") { RecognizeScreen() }
                    composable("together") { com.cadentelite.cadence.ui.resonance.ResonanceHome() }
                    composable("community/board") { com.cadentelite.cadence.ui.resonance.LeaderboardScreen() }
                    composable("community/account") { com.cadentelite.cadence.ui.resonance.AccountScreen() }
                    composable("community/storage") { com.cadentelite.cadence.ui.resonance.StorageScreen() }
                    composable("community/status") { com.cadentelite.cadence.ui.resonance.StatusScreen() }
                    composable("community/mod") { com.cadentelite.cadence.ui.resonance.ModerationScreen() }
                    composable("community/space/{id}") { com.cadentelite.cadence.ui.resonance.SpaceScreen(it.arguments?.getString("id")?.toIntOrNull() ?: 0) }
                    composable("community/chat/{id}/{kind}/{name}") {
                        com.cadentelite.cadence.ui.resonance.ChatScreen(
                            it.arguments?.getString("id")?.toIntOrNull() ?: 0, it.arguments?.getString("kind").orEmpty(), it.arguments?.getString("name").orEmpty(),
                        )
                    }
                    composable("cached") { com.cadentelite.cadence.ui.screens.CachedScreen() }
                    composable("github") { com.cadentelite.cadence.ui.screens.GitHubScreen() }
                    composable("console") { com.cadentelite.cadence.ui.screens.ConsoleScreen() }
                    composable("debuglog") { com.cadentelite.cadence.ui.screens.DebugLogScreen() }
                    composable("widgetstudio") { com.cadentelite.cadence.ui.screens.WidgetStudio() }
                    composable("studio") { com.cadentelite.cadence.ui.screens.ThemeStudio() }
                }
              }
            }

            if (!fullscreen) {
                if (hasTrack) {
                    PlayerSheet(
                        expansion = expansion,
                        fullHeight = fullHeight,
                        miniHeight = miniHeight,
                        bottomOffset = barSpace,
                    )
                }
                NavBar(
                    tabs = tabs,
                    current = lastTab,
                    height = barHeight,
                    navInset = navInset,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { translationY = if (hasTrack) expansion.value * (barSpace.toPx() + 24f) else 0f },
                ) { tab ->
                    val target = route(tab)
                    // Tapping the tab you are already inside returns to its first page.
                    val popped = lastTab == target && current != target && nav.popBackStack(target, false)
                    if (!popped && current != target) {
                        nav.navigate(target) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        }
        if (settings.nerdStats && hasTrack && !fullscreen) {
            val open by remember { androidx.compose.runtime.derivedStateOf { expansion.value > 0.9f } }
            if (open) Box(Modifier.fillMaxSize(), contentAlignment = if (settings.nerdTop) Alignment.TopStart else Alignment.BottomStart) {
                NerdOverlay(Modifier.padding(start = 8.dp, top = 96.dp, bottom = 96.dp))
            }
        }
        com.cadentelite.cadence.ui.screens.ChargingWatcher()
        BackHandler(enabled = expansion.targetValue > 0.5f && hasTrack) { app.collapsePlayer() }
        SongMenu()
        PlaylistPicker()
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SongMenu() {
    val app = LocalApp.current
    val context = LocalContext.current
    val request = app.menuRequest.value ?: return
    val track = request.track
    val liked by app.library.likedIds.collectAsState()
    val stored by app.library.dao.songFlow(track.id).collectAsState(initial = null)
    val close = { app.menuRequest.value = null }
    fun act(block: () -> Unit) {
        block()
        close()
    }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(track.art, Modifier.size(56.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            MenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next") { act { app.player.playNext(track) } }
            MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") { act { app.player.addToQueue(listOf(track)) } }
            if (!track.isLocal) MenuRow(Icons.Rounded.Radio, "Start radio") { act { app.player.playRadio(track) } }
            val isLiked = track.id in liked
            MenuRow(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (isLiked) "Remove from liked" else "Like") {
                act { app.library.toggleLike(track) }
            }
            MenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") { act { app.playlistPicker.value = listOf(track) } }
            if (!track.isLocal) {
                when (stored?.downloadState) {
                    SongEntity.DOWNLOAD_DONE -> MenuRow(Icons.Rounded.DownloadDone, "Remove download") { act { app.library.removeDownload(track.id) } }
                    SongEntity.DOWNLOAD_RUNNING -> MenuRow(Icons.Rounded.Delete, "Cancel download") { act { app.library.removeDownload(track.id) } }
                    else -> MenuRow(Icons.Rounded.Download, if (stored?.downloadState == SongEntity.DOWNLOAD_FAILED) "Retry download" else "Download") {
                        act {
                            app.library.download(track)
                            app.toast("Download queued")
                        }
                    }
                }
            }
            track.artistId?.let { id -> MenuRow(Icons.Rounded.Person, "Go to artist") { act { app.navigate("artist/$id") } } }
            if (track.artist.isNotBlank()) {
                val settings = LocalSettings.current
                val blocked = track.artist in settings.blockedArtists
                MenuRow(Icons.Rounded.Block, if (blocked) "Allow this artist again" else "Don't play this artist") {
                    act {
                        app.graph.settings.update {
                            it.copy(blockedArtists = if (blocked) it.blockedArtists - track.artist else it.blockedArtists + track.artist)
                        }
                        app.toast(if (blocked) "Artist allowed" else "Cadence will skip ${track.artist}")
                    }
                }
            }
            track.albumId?.let { id -> MenuRow(Icons.Rounded.Album, "Go to album") { act { app.navigate("album/$id") } } }
            if (!track.isLocal) {
                MenuRow(Icons.Rounded.Share, "Share") { act { shareText(context, OtherSources.url(track.id)) } }
            }
            if (!track.isLocal && app.graph.rooms.active) {
                MenuRow(Icons.Rounded.Groups, "Add to the room queue") {
                    act { app.graph.scope.launch { runCatching { app.graph.rooms.command("enqueue", track) }.onFailure { app.toast(it.message ?: "Could not add") } } }
                }
            }
            if (request.removeLabel != null && request.onRemove != null) {
                MenuRow(Icons.Rounded.Delete, request.removeLabel) { act { request.onRemove.invoke() } }
            }
        }
    }
}

@Composable
private fun PlaylistPicker() {
    val app = LocalApp.current
    val tracks = app.playlistPicker.value ?: return
    val playlists by app.library.dao.playlists().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    val close = { app.playlistPicker.value = null }
    if (creating) {
        TextPrompt("New playlist", placeholder = "Name", confirm = "Create", onDismiss = { creating = false }) { name ->
            app.graph.scope.launch { app.library.createPlaylist(name, tracks) }
            app.toast("Added to $name")
            close()
        }
        return
    }
    ModalBottomSheet(onDismissRequest = close) {
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            item { MenuRow(Icons.Rounded.Add, "New playlist") { creating = true } }
            items(playlists, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.name) },
                    supportingContent = { Text("${p.count} songs") },
                    leadingContent = { Artwork(p.art, Modifier.size(48.dp)) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable {
                        scope.launch {
                            app.library.addToPlaylist(p.id, tracks)
                            app.toast("Added to ${p.name}")
                            close()
                        }
                    },
                )
            }
        }
    }
}
