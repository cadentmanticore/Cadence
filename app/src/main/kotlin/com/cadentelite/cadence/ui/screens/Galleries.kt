package com.cadentelite.cadence.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.AppBackground
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.data.PlaylistImport
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.yt.SearchFilter
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.Palette
import com.cadentelite.cadence.ui.appIcons
import com.cadentelite.cadence.ui.palettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A theme shown as a small picture of the app wearing it. */
@Composable
private fun ThemeCard(p: Palette, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val ink = p.text ?: if (p.light) Color(0xFF15131A) else Color(0xFFF4F2F8)
    Column(
        Modifier.width(104.dp).clip(shape).background(p.bg)
            .border(if (selected) 3.dp else 1.dp, if (selected) p.primary else Color.Gray.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(p.name, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp)).background(p.surface)) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 7.dp).size(30.dp).clip(RoundedCornerShape(7.dp)).background(p.tertiary))
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(22.dp).clip(CircleShape).background(p.primary))
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(ink.copy(alpha = 0.5f)))
        Box(Modifier.fillMaxWidth(0.6f).height(5.dp).clip(CircleShape).background(ink.copy(alpha = 0.25f)))
        Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(p.pill ?: p.surface))
    }
}

@Composable
internal fun ThemeGallery(s: Settings, update: Update) {
    val app = LocalApp.current
    val scheme = MaterialTheme.colorScheme
    var filter by remember { mutableStateOf("All") }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.Button(onClick = { app.navigate("studio") }, Modifier.fillMaxWidth()) { Text("Create your own theme (drag and drop)") }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Mine", "Dark", "Light").forEach { FilterChip(filter == it, { filter = it }, { Text(it) }) }
        }
        val mine = s.customThemes.mapNotNull { com.cadentelite.cadence.ui.paletteFor(s.copy(paletteId = "custom:${it.id}")) }
        val adaptive = Palette("dynamic", "Adaptive", false, scheme.background, scheme.surfaceContainerHigh, scheme.primary, scheme.tertiary)
        val shown = when (filter) {
            "Mine" -> mine
            "Dark" -> palettes.filter { !it.light }
            "Light" -> palettes.filter { it.light }
            else -> listOf(adaptive) + mine + palettes
        }
        if (shown.isEmpty()) Text("Themes you save in the studio appear here.", color = scheme.onSurfaceVariant)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            shown.forEach { p -> ThemeCard(p, s.paletteId == p.id) { update { it.copy(paletteId = p.id) } } }
        }
    }
}

private val solidColors = listOf(
    0xFF000000, 0xFF10131C, 0xFF14213D, 0xFF0F2A27, 0xFF231A2E, 0xFF2B1215, 0xFF1F1A14, 0xFF263238, 0xFFF5F1E8, 0xFFFFFFFF,
)

@Composable
internal fun BackgroundPicker(s: Settings, update: Update) {
    val app = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            // Keep a private copy so the background survives the original being moved or deleted.
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val video = context.contentResolver.getType(uri)?.startsWith("video") == true
                    val folder = File(context.filesDir, "background").apply { mkdirs() }
                    val target = File(folder, "custom_${System.currentTimeMillis()}")
                    context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
                    folder.listFiles()?.filter { it != target }?.forEach { it.delete() }
                    Uri.fromFile(target).toString() to video
                }
            }
            result.onSuccess { (path, video) ->
                update { it.copy(background = AppBackground.CUSTOM, backgroundUri = path, backgroundIsVideo = video) }
            }.onFailure { app.toast("Couldn't import that file") }
        }
    }
    FlowRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppBackground.entries.forEach { option ->
            FilterChip(
                selected = s.background == option,
                onClick = {
                    if (option == AppBackground.CUSTOM) importer.launch(arrayOf("image/*", "video/*"))
                    else update { it.copy(background = option) }
                },
                label = { Text(option.label) },
                shape = CircleShape,
            )
        }
    }
    if (s.background == AppBackground.CUSTOM) ClickRow("Choose another file", "Image, GIF or video") { importer.launch(arrayOf("image/*", "video/*")) }
    if (s.background == AppBackground.SOLID) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            solidColors.forEach { color ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color(color))
                        .border(if (s.solidColor == color) 3.dp else 1.dp, if (s.solidColor == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                        .clickable { update { it.copy(solidColor = color) } },
                )
            }
        }
        com.cadentelite.cadence.ui.ColorPicker(Color(s.solidColor), Modifier.padding(16.dp)) { c -> update { it.copy(solidColor = c) } }
    }
    if (s.background == AppBackground.SKY) {
        val weather by app.graph.weather.state.collectAsState()
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scope.launch { app.graph.weather.refresh(s.weatherCity) } else app.toast("Type a city below instead")
        }
        ClickRow(if (app.graph.weather.hasPermission()) "Refresh from my location" else "Allow location for live weather", weather.summary) {
            if (app.graph.weather.hasPermission()) scope.launch { app.graph.weather.refresh(s.weatherCity) }
            else ask.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
}

/** Enables one launcher alias and disables the rest. */
fun setAppIcon(context: Context, id: String) {
    val manager = context.packageManager
    fun component(icon: String) = ComponentName(context.packageName, "com.cadentelite.cadence.icon.$icon")
    // Enable the new one first so there is never a moment without a launcher entry.
    manager.setComponentEnabledSetting(component(id), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    appIcons.filter { it.id != id }.forEach {
        manager.setComponentEnabledSetting(component(it.id), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

private fun currentIcon(context: Context): String = appIcons.firstOrNull {
    context.packageManager.getComponentEnabledSetting(ComponentName(context.packageName, "com.cadentelite.cadence.icon.${it.id}")) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
}?.id ?: "v6_classic"

@Composable
internal fun IconGallery() {
    val context = LocalContext.current
    val app = LocalApp.current
    var selected by remember { mutableStateOf(currentIcon(context)) }
    FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        appIcons.forEach { icon ->
            Column(
                Modifier.width(80.dp).clickable {
                    setAppIcon(context, icon.id)
                    selected = icon.id
                    app.toast("Icon changed. Your launcher may take a moment.")
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(68.dp).clip(RoundedCornerShape(18.dp))
                        .border(if (selected == icon.id) 3.dp else 1.dp, if (selected == icon.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(painterResource(icon.background), null, Modifier.size(68.dp))
                    Icon(painterResource(icon.foreground), icon.label, Modifier.size(96.dp), tint = Color.Unspecified)
                }
                Text(icon.label, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun ClearSearchRow() {
    val app = LocalApp.current
    var confirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (confirm) com.cadentelite.cadence.ui.Confirm("Clear search history?", "Your recent searches are removed.", "Clear", { confirm = false }) {
        app.graph.scope.launch { app.library.dao.clearSearches() }
        app.toast("Search history cleared")
    }
    ClickRow("Clear search history", chevron = false) { confirm = true }
}

/** Matches each line of a CSV or M3U file against the catalogue and saves the result as a playlist. */
@Composable
internal fun ImportPlaylistRow() {
    val app = LocalApp.current
    val context = LocalContext.current
    var status by remember { mutableStateOf("CSV or M3U") }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        app.graph.scope.launch {
            val wanted = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { PlaylistImport.parse(it.readText()) } }
                    .getOrDefault(emptyList())
            }.take(500)
            if (wanted.isEmpty()) return@launch app.toast("No songs found in that file")
            val matched = ArrayList<Track>()
            wanted.forEachIndexed { i, song ->
                status = "Matching ${i + 1} of ${wanted.size}…"
                runCatching { app.graph.music.search(song.query, SearchFilter.SONGS) }.getOrNull()
                    ?.shelves?.flatMap { it.items }?.filterIsInstance<SongItem>()?.firstOrNull()?.let { matched.add(it.track) }
            }
            if (matched.isNotEmpty()) app.library.createPlaylist("Imported playlist", matched)
            status = "Imported ${matched.size} of ${wanted.size} songs"
            app.toast(status)
        }
    }
    ClickRow("Import a playlist file", status) { importer.launch(arrayOf("*/*")) }
}

/** Playlist links, other players' backups and a WebDAV copy. */
@Composable
internal fun TransferRows() {
    val app = LocalApp.current
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("Spotify, Apple Music, Deezer, YouTube") }
    var backup by remember { mutableStateOf("ViMusic, Kreate, InnerTune, SimpMusic") }
    var cloud by remember { mutableStateOf("Nextcloud or any WebDAV folder") }
    if (asking) com.cadentelite.cadence.ui.TextPrompt("Playlist link", "", "https://…", onDismiss = { asking = false }) { url ->
        app.graph.scope.launch {
            link = "Reading…"
            runCatching {
                val (name, songs) = com.cadentelite.cadence.data.Imports.fromLink(app.graph, url) { link = it }
                check(songs.isNotEmpty()) { "No songs found" }
                app.library.createPlaylist(name, songs)
                "Imported ${songs.size} songs into $name"
            }.onSuccess { link = it }.onFailure { link = it.message ?: "Import failed" }
            app.toast(link)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        app.graph.scope.launch {
            backup = "Importing…"
            runCatching { com.cadentelite.cadence.data.Imports.fromAppBackup(context, app.graph, uri) }
                .onSuccess { backup = it }.onFailure { backup = it.message ?: "Couldn't read that backup" }
            app.toast(backup)
        }
    }
    fun sync(done: String, block: suspend () -> Unit) {
        app.graph.scope.launch {
            cloud = "Working…"
            runCatching { block() }.onSuccess { cloud = done }.onFailure { cloud = it.message ?: "Failed" }
            app.toast(cloud)
        }
    }
    ClickRow("Import from a playlist link", link) { asking = true }
    ClickRow("Import another player's backup", backup) { picker.launch(arrayOf("*/*")) }
    ClickRow("Upload backup to WebDAV", cloud) { sync("Backup uploaded") { app.graph.backup.upload(app.graph.http) } }
    ClickRow("Restore backup from WebDAV", cloud) { sync("Backup restored") { app.graph.backup.download(app.graph.http) } }
}
