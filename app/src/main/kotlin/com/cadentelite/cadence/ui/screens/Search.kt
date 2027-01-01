package com.cadentelite.cadence.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.data.SearchEntry
import com.cadentelite.cadence.model.Item
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.EmptyState
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.SectionTitle
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.TrackRow
import com.cadentelite.cadence.ui.openItem
import com.cadentelite.cadence.ui.rememberLoad
import com.cadentelite.cadence.settings.MusicSource
import com.cadentelite.cadence.yt.SearchFilter
import com.cadentelite.cadence.algorithm.Relevance
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun ResultRow(item: Item) {
    val app = LocalApp.current
    if (item is SongItem) {
        TrackRow(item.track, { app.player.playRadio(item.track) })
    } else {
        ListItem(
            headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = {
                Artwork(item.art, Modifier.size(54.dp), if (item is com.cadentelite.cadence.model.ArtistItem) CircleShape else MaterialTheme.shapes.small)
            },
            modifier = Modifier.clickable { openItem(app, item) },
        )
    }
}

@Composable
fun SearchScreen() {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    val history by app.library.dao.searches().collectAsState(initial = emptyList())
    val local by app.library.local.collectAsState()

    fun submit(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        text = q
        submitted = q
        focus.clearFocus()
        if (!app.graph.settings.value.pauseSearchHistory) {
            scope.launch { app.library.dao.addSearch(SearchEntry(q, System.currentTimeMillis())) }
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::submit)
        }
    }

    LaunchedEffect(text) {
        if (text.isBlank() || text == submitted) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220)
        suggestions = runCatching { app.graph.music.suggestions(text) }.getOrDefault(emptyList())
    }
    BackHandler(enabled = submitted.isNotEmpty()) {
        submitted = ""
        text = ""
    }

    val bottom = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            placeholder = { Text("Songs, artists, albums") },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { text = ""; submitted = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                } else {
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        runCatching { voice.launch(intent) }.onFailure { app.toast("Voice search isn't available on this phone") }
                    }) { Icon(Icons.Rounded.Mic, "Voice search") }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(text) }),
        )

        when {
            text != submitted && text.isNotBlank() -> LazyColumn(contentPadding = bottom) {
                items(suggestions) { s ->
                    ListItem(
                        headlineContent = { Text(s) },
                        leadingContent = { Icon(Icons.Rounded.Search, null) },
                        trailingContent = { IconButton(onClick = { text = s }) { Icon(Icons.Rounded.NorthWest, "Fill in") } },
                        modifier = Modifier.clickable { submit(s) },
                    )
                }
            }
            submitted.isBlank() -> if (history.isEmpty()) {
                EmptyState(
                    "Find your next song", "Search millions of tracks, or your phone's own music.", icon = Icons.Rounded.Search,
                    action = "Identify what's playing", onAction = { app.navigate("recognize") },
                )
            } else {
                LazyColumn(contentPadding = bottom) {
                    item {
                        ListItem(
                            headlineContent = { Text("Identify what's playing") },
                            leadingContent = { Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.clickable { app.navigate("recognize") },
                        )
                    }
                    item { SectionTitle("Recent searches", "Clear") { scope.launch { app.library.dao.clearSearches() } } }
                    items(history, key = { it.query }) { h ->
                        ListItem(
                            headlineContent = { Text(h.query) },
                            leadingContent = { Icon(Icons.Rounded.History, null) },
                            trailingContent = {
                                IconButton(onClick = { scope.launch { app.library.dao.deleteSearch(h.query) } }) { Icon(Icons.Rounded.Close, "Remove") }
                            },
                            modifier = Modifier.clickable { submit(h.query) },
                        )
                    }
                }
            }
            else -> {
                val prefs = com.cadentelite.cadence.ui.LocalSettings.current
                val source = prefs.musicSource
                val noisy = setOf(MusicSource.QQ, MusicSource.KUGOU, MusicSource.BANDCAMP, MusicSource.ARCHIVE)
                val shownSources = MusicSource.entries.filter { m ->
                    m == source || (prefs.plus.moreSources || m !in noisy) && (m != MusicSource.SUBSONIC || prefs.subsonicUrl.isNotBlank())
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shownSources) { m ->
                        FilterChip(selected = source == m, onClick = { app.graph.settings.update { it.copy(musicSource = m) } }, label = { Text(m.label) }, shape = CircleShape)
                    }
                }
                if (source != com.cadentelite.cadence.settings.MusicSource.YOUTUBE) {
                    val (found, again) = rememberLoad(submitted to source) { app.graph.providers.search(source, submitted) }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                        when (found) {
                            Load.Loading -> item { Skeleton() }
                            is Load.Failed -> item { ErrorState(found.message, again) }
                            is Load.Ready -> {
                                if (found.value.isEmpty()) item { EmptyState("No results", "Nothing on ${source.label} for that.") }
                                items(found.value) { t -> TrackRow(t, { app.player.play(found.value, found.value.indexOf(t)) }) }
                            }
                        }
                    }
                } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SearchFilter.entries) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }, shape = CircleShape)
                    }
                }
                val (state, retry) = rememberLoad(submitted to filter) { app.graph.music.search(submitted, filter) }
                val matches = remember(submitted, local, filter) {
                    if (filter == SearchFilter.ALL || filter == SearchFilter.SONGS) {
                        local.filter { it.title.contains(submitted, true) || it.artist.contains(submitted, true) }.take(20)
                    } else {
                        emptyList()
                    }
                }
                var extra by remember(submitted, filter) { mutableStateOf(emptyList<Item>()) }
                var token by remember(submitted, filter, state) { mutableStateOf((state as? Load.Ready)?.value?.continuation) }
                var sections by remember(submitted) { mutableStateOf(emptyList<Pair<SearchFilter, List<Item>>>()) }
                LaunchedEffect(submitted) {
                    // YouTube Music's "All" answers with little more than its top hits, so each kind is asked for too.
                    sections = coroutineScope {
                        SearchFilter.entries.filter { it != SearchFilter.ALL }.map { kind ->
                            async {
                                val found = runCatching { app.graph.music.search(submitted, kind) }.getOrNull()?.shelves?.flatMap { it.items }.orEmpty()
                                val useful = found.distinctBy { it.key }.filter { it !is SongItem || !Relevance.isJunk(it.title, submitted) }
                                kind to useful.take(if (kind == SearchFilter.SONGS) 8 else 6)
                            }
                        }.awaitAll().filter { it.second.isNotEmpty() }
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                    if (matches.isNotEmpty()) {
                        item { SectionTitle("On this phone") }
                        items(matches) { t -> TrackRow(t, { app.player.play(matches, matches.indexOf(t)) }) }
                    }
                    when (state) {
                        Load.Loading -> item { Skeleton() }
                        is Load.Failed -> item { ErrorState(state.message, retry) }
                        is Load.Ready -> {
                            val shelves = state.value.shelves
                            if (shelves.isEmpty() && sections.isEmpty()) item { EmptyState("No results", "Try another spelling.") }
                            shelves.forEach { shelf ->
                                if (shelf.title.isNotBlank() && filter == SearchFilter.ALL) item { SectionTitle(shelf.title) }
                                items(shelf.items) { ResultRow(it) }
                            }
                            if (filter == SearchFilter.ALL) sections.forEach { (kind, found) ->
                                item { SectionTitle(kind.label, "See all") { filter = kind } }
                                items(found) { ResultRow(it) }
                            }
                            items(extra) { ResultRow(it) }
                            val next = token
                            if (next != null && filter != SearchFilter.ALL) {
                                item {
                                    TextButton(
                                        onClick = {
                                            token = null
                                            scope.launch {
                                                runCatching { app.graph.music.searchMore(next) }.onSuccess { page ->
                                                    extra = extra + page.shelves.flatMap { it.items }
                                                    token = page.continuation
                                                }.onFailure { token = next }
                                            }
                                        },
                                        Modifier.fillMaxWidth(),
                                    ) { Text("Load more") }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
