package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cadentelite.cadence.model.Page
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.HomeSection
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.EmptyState
import com.cadentelite.cadence.ui.ItemCard
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.SectionTitle
import com.cadentelite.cadence.ui.ShelfRow
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.model.SongItem
import kotlinx.coroutines.CancellationException
import java.util.Calendar

/** Keeps the last feed so returning to Home is instant. */
private object HomeCache {
    var page: Page? = null
    var key: String = ""
    var at = 0L
}

@Composable
fun HomeScreen() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val account by app.graph.session.account.collectAsState()
    val recent by app.library.dao.recent(12).collectAsState(initial = emptyList())
    val heavy by app.library.dao.mostPlayed(16).collectAsState(initial = emptyList())
    var chip by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val cacheKey = "${chip}|${account?.email}|${settings.region}|${settings.language}"
    var page by remember { mutableStateOf(HomeCache.page.takeIf { HomeCache.key == cacheKey }) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var chips by remember { mutableStateOf(HomeCache.page?.chips.orEmpty()) }

    LaunchedEffect(cacheKey, refresh) {
        val fresh = HomeCache.key == cacheKey && System.currentTimeMillis() - HomeCache.at < 20 * 60_000
        if (fresh && refresh == 0 && HomeCache.page != null) {
            page = HomeCache.page
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            val result = app.graph.music.home(chip)
            page = result
            if (result.chips.isNotEmpty()) chips = result.chips
            HomeCache.page = result.copy(chips = chips)
            HomeCache.key = cacheKey
            HomeCache.at = System.currentTimeMillis()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = if (e is java.net.UnknownHostException) "You're offline. Your downloads and phone music still play." else e.message
        }
        loading = false
    }

    PullToRefreshBox(isRefreshing = loading && page != null, onRefresh = { refresh++ }, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp),
        ) {
            item(key = "header") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    val hello = when (hour) {
                        in 5..11 -> "Good morning"
                        in 12..16 -> "Good afternoon"
                        in 17..21 -> "Good evening"
                        else -> "Late night"
                    }
                    val name = settings.greetingName.ifBlank { account?.name?.takeIf { it != "Google account" }?.substringBefore(' ').orEmpty() }
                    Column(Modifier.weight(1f)) {
                        Text(hello, style = MaterialTheme.typography.headlineSmall, maxLines = 2)
                        if (name.isNotBlank()) Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { app.navigate("history") }) { Icon(Icons.Rounded.History, "History") }
                    IconButton(onClick = { app.navigate("settings") }) { Icon(Icons.Rounded.Settings, "Settings") }
                    IconButton(onClick = { app.navigate(if (account == null) "login" else "settings/account") }) {
                        val avatar = account?.avatar
                        if (avatar != null) {
                            AsyncImage(avatar, "Account", Modifier.size(30.dp).clip(CircleShape))
                        } else {
                            Icon(Icons.Rounded.AccountCircle, "Sign in")
                        }
                    }
                }
            }

            settings.homeSections.forEach { section ->
                when (section) {
                    HomeSection.MOODS -> if (chips.isNotEmpty()) item(key = "chips") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(chips) { c ->
                                FilterChip(
                                    selected = chip == c.params,
                                    onClick = {
                                        page = null
                                        chip = if (chip == c.params) null else c.params
                                    },
                                    label = { Text(c.title) },
                                    shape = CircleShape,
                                )
                            }
                        }
                    }
                    HomeSection.QUICK -> if (recent.isNotEmpty() && chip == null) {
                        item(key = "quickTitle") { SectionTitle("Jump back in") }
                        item(key = "quick") { QuickGrid(recent.take(6).map { it.toTrack() }) }
                    }
                    HomeSection.MIX -> if (heavy.size >= 4 && chip == null) {
                        item(key = "heavyTitle") {
                            SectionTitle("Your heavy rotation", "Shuffle") { app.player.play(heavy.map { it.toTrack() }, shuffle = true) }
                        }
                        item(key = "heavy") {
                            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                                items(heavy) { ItemCard(SongItem(it.toTrack())) }
                            }
                        }
                    }
                    HomeSection.DISCOVER -> {
                        val current = page
                        when {
                            current != null -> items(current.shelves) { ShelfRow(it) }
                            error != null -> item(key = "error") {
                                EmptyState("Can't reach YouTube Music", error.orEmpty(), action = "Try again") { refresh++ }
                            }
                            else -> item(key = "loading") { Skeleton(6) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickGrid(tracks: List<Track>) {
    val app = LocalApp.current
    Column(Modifier.padding(horizontal = 12.dp)) {
        tracks.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { t ->
                    Surface(
                        Modifier.weight(1f).padding(4.dp).clip(MaterialTheme.shapes.medium).combinedClickable(
                            onClick = { app.player.playRadio(t) },
                            onLongClick = { app.menu(t, null, null) },
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Artwork(t.art, Modifier.size(56.dp), MaterialTheme.shapes.medium)
                            Text(
                                t.title, Modifier.padding(horizontal = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                if (pair.size == 1) Column(Modifier.weight(1f)) {}
            }
        }
    }
}
