package com.cadentelite.cadence.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import coil.imageLoader
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.settings.AccentSource
import com.cadentelite.cadence.settings.ArtShape
import com.cadentelite.cadence.settings.ButtonStyle
import com.cadentelite.cadence.settings.HomeSection
import com.cadentelite.cadence.settings.LyricsAlign
import com.cadentelite.cadence.settings.NavStyle
import com.cadentelite.cadence.settings.PlayerBackground
import com.cadentelite.cadence.settings.PlayerStyle
import com.cadentelite.cadence.settings.ProgressStyle
import com.cadentelite.cadence.settings.Quality
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.SwipeAction
import com.cadentelite.cadence.settings.Tab
import com.cadentelite.cadence.settings.ThemeMode
import com.cadentelite.cadence.ui.Confirm
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.ui.hsl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import com.cadentelite.cadence.ui.EmptyState
import androidx.compose.runtime.saveable.rememberSaveable

private val pageIcons: Map<String, ImageVector> = mapOf(
    "appearance" to Icons.Rounded.Palette, "background" to Icons.Rounded.Wallpaper,
    "motion" to Icons.Rounded.Animation, "icons" to Icons.Rounded.Apps, "layout" to Icons.Rounded.Dashboard,
    "player" to Icons.Rounded.PlayCircle, "gestures" to Icons.Rounded.Swipe, "lyrics" to Icons.Rounded.Lyrics,
    "playback" to Icons.Rounded.Tune, "audio" to Icons.Rounded.GraphicEq,
    "auto" to Icons.Rounded.DirectionsCar, "widgets" to Icons.Rounded.Widgets, "aod" to Icons.Rounded.Bedtime, "sources" to Icons.Rounded.Public,
    "together" to Icons.Rounded.Groups, "integrations" to Icons.Rounded.Sync, "storage" to Icons.Rounded.Storage,
    "privacy" to Icons.Rounded.Lock, "backup" to Icons.Rounded.Backup, "account" to Icons.Rounded.Person,
    "updates" to Icons.Rounded.SystemUpdate,
    "home" to Icons.Rounded.Public, "github" to Icons.Rounded.Sync, "developer" to Icons.Rounded.Tune,
)

private val rootGroups = listOf(
    "Make it yours" to listOf("appearance", "background", "motion", "icons", "home", "layout", "widgets", "aod"),
    "Player" to listOf("player", "gestures", "lyrics", "playback", "auto"),
    "Sound and music" to listOf("audio", "sources", "together", "integrations"),
    "Your data" to listOf("account", "storage", "privacy", "backup", "github", "updates", "developer"),
)

@Composable
fun SettingsScreen(page: String?) {
    val app = LocalApp.current
    val s = LocalSettings.current
    val update: Update = { change -> app.graph.settings.update(change) }
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.lowercase().split(' ').filter { it.isNotBlank() }

    // Each block is one card: the matching entries of one group.
    val blocks = remember(page, words, s) {
        val found = when {
            words.isNotEmpty() -> settingsEntries.filter { it.matches(words) && (page == null || it.page == page) }
            page != null -> settingsEntries.filter { it.page == page }
            else -> emptyList()
        }.filter { it.show(s) }
        found.groupBy { it.page to it.group }.toList()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(if (page == null) "Settings" else settingsPages[page]?.first ?: "Settings")
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text(if (page == null) "Search every setting" else "Search this page") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
            singleLine = true, shape = CircleShape,
        )
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 24.dp)) {
            if (page == null && words.isEmpty()) {
                items(rootGroups.size) { g ->
                    val (title, ids) = rootGroups[g]
                    Group(title) {
                        ids.forEach { id ->
                            if (id == "developer" && !s.plus.developer) return@forEach
                            val info = settingsPages.getValue(id)
                            ClickRow(info.first, info.second, pageIcons[id]) { app.navigate("settings/$id") }
                        }
                    }
                }
                item {
                    Group {
                        ClickRow("About Cadence", "Version, people and links", Icons.Rounded.Info) { app.navigate("about") }
                    }
                }
            } else {
                items(blocks.size, key = { blocks[it].first.toString() }) { i ->
                    val (where, entries) = blocks[i]
                    val title = if (words.isEmpty()) where.second else "${settingsPages[where.first]?.first} › ${where.second}"
                    val wrapped = entries.filterNot { it.bare }
                    if (wrapped.isNotEmpty()) {
                        Group(title) { wrapped.forEach { entry -> androidx.compose.runtime.key(entry.title) { entry.content(s, update) } } }
                    }
                    entries.filter { it.bare }.forEach { entry ->
                        if (words.isEmpty()) {
                            entry.content(s, update)
                        } else {
                            Group(title) { ClickRow(entry.title, "Open this page") { app.navigate("settings/${entry.page}") } }
                        }
                    }
                }
                if (blocks.isEmpty()) item { EmptyState("No settings found", "Try a different word.") }
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun StoragePage(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val downloaded = remember(tick) { app.library.downloadDir().listFiles()?.sumOf(File::length) ?: 0L }
    val cache = remember(tick) { runCatching { app.graph.mediaCache.cacheSpace }.getOrDefault(0L) }
    fun mb(bytes: Long) = "%.0f MB".format(bytes / 1048576.0)
    if (confirm) {
        Confirm("Delete all downloads?", "Songs stay in your library and can be downloaded again.", "Delete", { confirm = false }) {
            app.graph.scope.launch {
                app.library.dao.downloads().first().forEach { app.library.removeDownload(it.id) }
                tick++
            }
        }
    }
    Group("Offline") {
        ChoiceRow("Download quality", listOf(Quality.HIGH, Quality.LOW), s.downloadQuality, { it.label }) { v -> set { it.copy(downloadQuality = v) } }
        SwitchRow("Download on Wi-Fi only", null, s.downloadWifiOnly) { v -> set { it.copy(downloadWifiOnly = v) } }
        SwitchRow("Download liked songs", "Automatically keep new likes offline", s.autoDownloadLiked) { v -> set { it.copy(autoDownloadLiked = v) } }
        ClickRow("Delete all downloads", mb(downloaded), chevron = false) { confirm = true }
    }
    Group("Cache") {
        SliderRow("Song cache limit", s.cacheMb.toFloat(), 128f..4096f, { "${it.toInt()} MB" }, live = false) { v ->
            set { it.copy(cacheMb = v.toInt()) }
        }
        Text(
            "A new limit applies next time Cadence starts.", Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ClickRow("Clear song cache", mb(cache), chevron = false) {
            scope.launch(Dispatchers.IO) {
                app.graph.mediaCache.keys.toList().forEach { app.graph.mediaCache.removeResource(it) }
                tick++
            }
        }
        ClickRow("Clear image cache", chevron = false) {
            scope.launch(Dispatchers.IO) {
                context.imageLoader.diskCache?.clear()
                context.imageLoader.memoryCache?.clear()
                tick++
            }
        }
    }
    Group("Phone music") {
        SwitchRow("Hide clips under 30 seconds", null, s.hideShortLocal) { v -> set { it.copy(hideShortLocal = v) } }
    }
}

@Composable
internal fun BackupPage(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var restore by remember { mutableStateOf<File?>(null) }
    fun run(success: String, block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }.onSuccess { app.toast(success) }.onFailure { app.toast(it.message ?: "Something went wrong") }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) run("Backup saved") { app.graph.backup.exportTo(uri) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run("Backup restored") { app.graph.backup.importFrom(uri) }
    }
    restore?.let { file ->
        Confirm("Restore snapshot?", "Settings, likes and playlists from ${file.nameWithoutExtension} are merged in.", "Restore", { restore = null }) {
            run("Restored") { app.graph.backup.restoreSnapshot(file) }
        }
    }
    Text(
        "Everything saves automatically as you use Cadence. Backups move it to a new phone. Your Google session is never included.",
        Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Group {
        ClickRow("Export to a file", "Save anywhere, including Drive") { export.launch("cadence-backup.json") }
        ClickRow("Import a file") { import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    }
    Group("Automatic") {
        SwitchRow("Daily snapshot", "Keeps the last 7 on this phone", s.autoBackup) { v -> set { it.copy(autoBackup = v) } }
        app.graph.backup.snapshots().forEach { file ->
            ClickRow(file.nameWithoutExtension.removePrefix("auto-"), "Tap to restore") { restore = file }
        }
    }
}

@Composable
internal fun AccountPage(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val account by app.graph.session.account.collectAsState()
    val current = account
    if (current == null) {
        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Use your Google account", style = MaterialTheme.typography.titleLarge)
            Text(
                "Bring your YouTube Music likes, playlists and recommendations. Signing in is optional.",
                Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { app.navigate("login") }) { Text("Sign in with Google") }
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            current.avatar?.let { AsyncImage(it, null, Modifier.size(88.dp).clip(CircleShape)) }
            Text(current.name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Text(current.email, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Group("Sync") {
            SwitchRow("Send likes to your account", null, s.syncLikes) { v -> set { it.copy(syncLikes = v) } }
            ClickRow("Get liked songs from your account", chevron = false) {
                app.toast("Syncing…")
                scope.launch {
                    runCatching { app.library.syncLikedFromAccount() }
                        .onSuccess { app.toast("Synced $it songs") }
                        .onFailure { app.toast("Sync failed: ${it.message}") }
                }
            }
        }
        OutlinedButton(onClick = { app.graph.signOut(); clearWebCookies() }, Modifier.fillMaxWidth().padding(16.dp)) { Text("Sign out") }
    }
}
