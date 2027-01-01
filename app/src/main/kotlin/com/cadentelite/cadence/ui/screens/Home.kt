package com.cadentelite.cadence.ui.screens

import com.cadentelite.cadence.algorithm.Candidate
import com.cadentelite.cadence.algorithm.Listen
import com.cadentelite.cadence.algorithm.Ranker
import com.cadentelite.cadence.algorithm.Source
import com.cadentelite.cadence.algorithm.Taste
import com.cadentelite.cadence.algorithm.Tuning
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.ui.resonance.display
import com.cadentelite.cadence.ui.resonance.springClick
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.playback.asListen
import com.cadentelite.cadence.R
import com.cadentelite.cadence.discover.Release
import com.cadentelite.cadence.model.Page
import com.cadentelite.cadence.model.Shelf
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.ChartSource
import com.cadentelite.cadence.settings.HomeLogo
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
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Calendar

/** Keeps everything already fetched so returning to Home is instant. */
private object HomeCache {
    var page: Page? = null
    var key = ""
    var at = 0L
    var charts: List<Track> = emptyList()
    var chartsKey = ""
    var releases: List<Release> = emptyList()
    var picks: List<Track> = emptyList()
    var picksAt = 0L
    var similar: List<Pair<String, Shelf>> = emptyList()
}

private fun SongEntity.listen() = asListen()

private fun tuningOf(s: com.cadentelite.cadence.settings.Settings) =
    Tuning(s.plus.discovery.toDouble(), s.plus.artistVariety, s.plus.matchMyLanguages)

/** Keeps only what the ranker accepts, in its order. */
private fun ranked(tracks: List<Pair<Track, Source>>, taste: Taste, tuning: Tuning, limit: Int): List<Track> {
    val byId = tracks.associate { it.first.id to it.first }
    val candidates = tracks.mapIndexed { i, (t, source) -> Candidate(t.id, t.title, t.artist, source, i % 12) }
    return Ranker.rank(candidates, taste, tuning, limit).mapNotNull { byId[it.id] }
}

/**
 * Quick picks come from songs related to what you finish, plus your own favourites, ranked by the
 * taste engine. Charts are used only when there is nothing at all to go on.
 */
private suspend fun buildPicks(graph: Graph, history: List<SongEntity>): List<Track> {
    val settings = graph.settings.value
    val taste = Taste.from(history.map { it.listen() }, System.currentTimeMillis(), settings.plus.interests)
    val seeds = history.filter { it.id !in taste.skipped && it.localUri == null && ':' !in it.id }
        .sortedByDescending { taste.affinity(it.artist) }.take(12).shuffled().take(4).map { it.toTrack() }
    val related = seeds.flatMap { seed ->
        runCatching { graph.music.radio(seed.id) }.getOrDefault(emptyList()).filter { it.id != seed.id }.take(15)
    }.toMutableList()
    if (seeds.isEmpty()) {
        // A new listener: start from the artists named during setup.
        settings.plus.interests.shuffled().take(4).forEach { artist ->
            related += runCatching { graph.music.search(artist, SearchFilter.SONGS) }.getOrNull()
                ?.shelves?.flatMap { it.items }?.filterIsInstance<SongItem>()?.take(10)?.map { it.track }.orEmpty()
        }
    }
    val own = history.shuffled().take(10).map { it.toTrack() }
    if (settings.plus.tasteHome) {
        val picks = ranked(related.map { it to Source.RELATED } + own.map { it to Source.LIBRARY }, taste, tuningOf(settings), 32)
        if (picks.size >= 4) return picks
    }
    val charts = runCatching { graph.catalog.charts(settings.chartSource, 30) }.getOrDefault(emptyList())
    return (related + own + charts.shuffled()).distinctBy { it.id }.take(32)
}

@Composable
fun HomeScreen() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val account by app.graph.session.account.collectAsState()
    val recent by app.library.dao.recent(40).collectAsState(initial = emptyList())
    val heavy by app.library.dao.mostPlayed(40).collectAsState(initial = emptyList())
    val liked by app.library.dao.liked().collectAsState(initial = emptyList())
    val playlists by app.library.dao.playlists().collectAsState(initial = emptyList())
    val monthStart = remember { System.currentTimeMillis() - 30L * 86_400_000 }
    val weekStart = remember { System.currentTimeMillis() - 7L * 86_400_000 }
    val artists by app.library.dao.topArtists(monthStart).collectAsState(initial = emptyList())
    val weekMs by app.library.dao.listenedMs(weekStart).collectAsState(initial = 0L)
    val weekPlays by app.library.dao.playsSince(weekStart).collectAsState(initial = 0)
    var chip by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val cacheKey = "$chip|${account?.email}|${settings.region}|${settings.language}"
    var page by remember { mutableStateOf(HomeCache.page.takeIf { HomeCache.key == cacheKey }) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var chips by remember { mutableStateOf(HomeCache.page?.chips.orEmpty()) }
    var charts by remember { mutableStateOf(HomeCache.charts) }
    var releases by remember { mutableStateOf(HomeCache.releases) }
    var picks by remember { mutableStateOf(HomeCache.picks) }
    var similar by remember { mutableStateOf(HomeCache.similar) }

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
    LaunchedEffect(settings.chartSource, settings.region, settings.chartCount, refresh) {
        val key = "${settings.chartSource}|${settings.region}|${settings.chartCount}"
        if (HomeCache.chartsKey != key || refresh > 0) {
            runCatching { app.graph.catalog.charts(settings.chartSource, settings.chartCount) }.onSuccess {
                charts = it
                HomeCache.charts = it
                HomeCache.chartsKey = key
            }
        }
        if (releases.isEmpty()) runCatching { app.graph.catalog.releases() }.onSuccess {
            releases = it
            HomeCache.releases = it
        }
    }
    val hasHistory = heavy.isNotEmpty() || recent.isNotEmpty()
    LaunchedEffect(hasHistory, refresh) {
        if (refresh == 0 && picks.isNotEmpty() && System.currentTimeMillis() - HomeCache.picksAt < 30 * 60_000) return@LaunchedEffect
        // Wait a moment so the database has delivered the history before deciding what to suggest.
        kotlinx.coroutines.delay(400)
        picks = buildPicks(app.graph, (heavy + recent + liked).distinctBy { it.id })
        HomeCache.picks = picks
        HomeCache.picksAt = System.currentTimeMillis()
        val shelves = recent.map { it.toTrack() }.filter { !it.isLocal && ':' !in it.id }.distinctBy { it.artist }
            .take(settings.similarShelves).mapNotNull { seed ->
                val songs = runCatching { app.graph.music.radio(seed.id) }.getOrDefault(emptyList()).filter { it.id != seed.id }.distinctBy { it.id }.take(20)
                if (songs.isEmpty()) null else seed.title to Shelf("Similar to ${seed.title}", songs.map { SongItem(it) })
            }
        similar = shelves
        HomeCache.similar = shelves
    }

    var mine by remember { mutableStateOf(emptyList<Release>()) }
    val favourites = remember(artists, settings.plus.interests) { (artists.map { it.artist.substringBefore(",").trim() } + settings.plus.interests).distinctBy { it.lowercase() } }
    LaunchedEffect(favourites.take(8), settings.region, refresh) {
        if (favourites.isNotEmpty()) runCatching { app.graph.catalog.releasesBy(favourites) }.onSuccess { mine = it }
    }

    fun mix(artist: String) {
        app.toast("Building your $artist mix…")
        app.graph.scope.launch {
            val first = runCatching { app.graph.music.search(artist, SearchFilter.SONGS) }.getOrNull()
                ?.shelves?.flatMap { it.items }?.filterIsInstance<SongItem>()?.firstOrNull()?.track
            if (first != null) app.player.playRadio(first) else app.toast("Couldn't build that mix")
        }
    }

    val taste = remember(heavy, recent, liked, settings.plus.interests) {
        Taste.from((heavy + recent + liked).map { it.listen() }, System.currentTimeMillis(), settings.plus.interests)
    }
    // Once there is taste to go on, rows that ignore it stay out of the way.
    val focused = settings.plus.tasteHome && !settings.plus.showGenericShelves && !taste.isEmpty

    PullToRefreshBox(isRefreshing = loading && page != null, onRefresh = { refresh++ }, Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp),
            verticalArrangement = Arrangement.spacedBy(settings.sectionSpacing.dp),
        ) {
            item(key = "header") { HomeHeader() }
            if (chip == null && settings.plus.tasteHome) picks.firstOrNull()?.let { top ->
                item(key = "foryou") {
                    ForYou(top, taste.topArtists(3)) { app.player.play(picks, 0) }
                }
            }

            settings.homeSections.forEach { section ->
                if (chip != null && section != HomeSection.MOODS && section != HomeSection.DISCOVER) return@forEach
                if (focused && section == HomeSection.CHARTS) return@forEach
                if (focused && chip == null && section == HomeSection.DISCOVER && account == null) return@forEach
                when (section) {
                    HomeSection.MOODS -> if (chips.isNotEmpty()) item(key = "chips") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    HomeSection.HERO -> recent.firstOrNull()?.let { last -> item(key = "hero") { Hero(last.toTrack()) } }
                    HomeSection.PICKS -> titled("picks", "Quick picks", "Play all", { if (picks.isNotEmpty()) app.player.play(picks, 0) }) {
                        if (picks.isEmpty()) Skeleton(4) else SongPager(picks, settings.quickPickRows.coerceIn(2, 6))
                    }
                    HomeSection.KEEP -> if (recent.size >= 2) titled("keep", "Keep listening", "History", { app.navigate("history") }) {
                        LazyHorizontalGrid(
                            GridCells.Fixed(2), Modifier.fillMaxWidth().height((settings.gridCards * 2 + 100).dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                            items(recent.take(20), key = { it.id }) { ItemCard(SongItem(it.toTrack()), (settings.gridCards * 0.82f).dp) }
                        }
                    }
                    HomeSection.QUICK -> if (recent.isNotEmpty()) titled("jump", "Jump back in") { QuickGrid(recent.take(6).map { it.toTrack() }) }
                    HomeSection.MADE -> if (artists.isNotEmpty() || picks.isNotEmpty()) titled("made", "Made for you") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (picks.isNotEmpty()) item {
                                MixCard("Daily discover", "Fresh songs picked from your taste", picks.first().art, 0) {
                                    val heard = heavy.map { it.id }.toSet()
                                    app.player.play(picks.filter { it.id !in heard }.ifEmpty { picks }, shuffle = true)
                                }
                            }
                            if (liked.size >= 3) item {
                                MixCard("Liked mix", "${liked.size} songs you love", liked.first().art, 1) {
                                    app.player.play(liked.map { it.toTrack() }, shuffle = true)
                                }
                            }
                            itemsIndexed(artists.take(8)) { i, a ->
                                MixCard("${a.artist} mix", "${a.plays} plays this month", a.art, i + 2) { mix(a.artist) }
                            }
                        }
                    }
                    HomeSection.CHARTS -> titled("charts", "Trending now", "Play all", { if (charts.isNotEmpty()) app.player.play(charts, 0) }) {
                        Column {
                            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChartSource.entries.forEach { source ->
                                    FilterChip(
                                        selected = settings.chartSource == source,
                                        onClick = {
                                            charts = emptyList()
                                            app.graph.settings.update { it.copy(extra = it.extra.copy(chartSource = source)) }
                                        },
                                        label = { Text(source.label) },
                                        shape = CircleShape,
                                    )
                                }
                            }
                            if (charts.isEmpty()) Skeleton(3) else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                itemsIndexed(charts) { i, t -> ChartCard(i + 1, t) { app.player.play(charts, i) } }
                            }
                        }
                    }
                    HomeSection.SIMILAR -> similar.forEachIndexed { i, (_, shelf) -> item(key = "similar$i") { ShelfRow(shelf) } }
                    HomeSection.FORGOTTEN -> {
                        val cutoff = System.currentTimeMillis() - 14L * 86_400_000
                        val old = (liked + heavy).distinctBy { it.id }.filter { it.lastPlayed < cutoff }.take(24).map { it.toTrack() }
                        if (old.size >= 4) titled("forgotten", "Forgotten favourites", "Shuffle", { app.player.play(old, shuffle = true) }) {
                            SongPager(old, 3)
                        }
                    }
                    HomeSection.MIX -> if (heavy.size >= 4) titled("heavy", "Your heavy rotation", "Shuffle", { app.player.play(heavy.map { it.toTrack() }, shuffle = true) }) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(heavy.take(20)) { ItemCard(SongItem(it.toTrack())) }
                        }
                    }
                    HomeSection.ARTISTS -> if (artists.size >= 3) titled("artists", "Your artists", "Stats", { app.navigate("stats") }) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(artists) { a ->
                                Column(
                                    Modifier.width(92.dp).clip(MaterialTheme.shapes.medium).clickable {
                                        val id = a.artistId
                                        if (id != null) app.navigate("artist/$id") else mix(a.artist)
                                    },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Artwork(a.art, Modifier.size(92.dp), CircleShape)
                                    Text(a.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    HomeSection.RELEASES -> (if (focused) mine else releases).let { shown -> if (shown.isNotEmpty()) titled("releases", if (focused) "New from your artists" else "Popular albums") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shown) { r ->
                                Column(
                                    Modifier.width(settings.gridCards.dp).clip(MaterialTheme.shapes.medium).clickable {
                                        app.graph.scope.launch {
                                            val album = runCatching { app.graph.music.search("${r.title} ${r.artist}", SearchFilter.ALBUMS) }.getOrNull()
                                                ?.shelves?.flatMap { it.items }?.filterIsInstance<com.cadentelite.cadence.model.AlbumItem>()?.firstOrNull()
                                            if (album != null) app.navigate("album/${album.id}") else app.toast("Album not found")
                                        }
                                    },
                                ) {
                                    Artwork(r.art, Modifier.fillMaxWidth().aspectRatio(1f), MaterialTheme.shapes.medium)
                                    Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    Text(r.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } }
                    HomeSection.PLAYLISTS -> if (playlists.isNotEmpty()) titled("playlists", "Your playlists", "Library", { app.navigate("library") }) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(playlists) { p ->
                                Column(Modifier.width(124.dp).clip(MaterialTheme.shapes.medium).clickable { app.navigate("local/${p.id}") }) {
                                    Artwork(p.art, Modifier.size(124.dp), MaterialTheme.shapes.medium)
                                    Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    Text("${p.count} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    HomeSection.STATS -> if (weekPlays > 0) item(key = "stats") {
                        Surface(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large).clickable { app.navigate("stats") },
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Figure("${weekMs / 60_000}", "minutes this week", Modifier.weight(1f))
                                Figure("$weekPlays", "plays", Modifier.weight(1f))
                                Figure("${artists.size}", "artists this month", Modifier.weight(1f))
                            }
                        }
                    }
                    HomeSection.DISCOVER -> {
                        val current = page
                        when {
                            current != null -> items(
                                if (!focused || chip != null) current.shelves else current.shelves.mapNotNull { shelf ->
                                    // A country's generic rows ("Indian music", "Positive vibes") are not your taste.
                                    // A row stays only when a good part of it is by people you actually play.
                                    val mine = shelf.items.filter { item ->
                                        val line = if (item is SongItem) item.track.artist else "${item.title} ${item.subtitle}"
                                        taste.affinity(line) > 0.0 || taste.topArtists(25).any { line.contains(it, ignoreCase = true) }
                                    }
                                    val rest = shelf.items.filter { item ->
                                        item !in mine && (item !is SongItem || Ranker.score(Candidate(item.track.id, item.track.title, item.track.artist, Source.ACCOUNT), taste, tuningOf(settings)) != null)
                                    }
                                    if (mine.size * 4 >= shelf.items.size && mine.isNotEmpty()) shelf.copy(items = mine + rest) else null
                                },
                            ) { ShelfRow(it) }
                            error != null -> item(key = "error") {
                                EmptyState("Can't reach YouTube Music", error.orEmpty(), action = "Try again") { refresh++ }
                            }
                            else -> item(key = "loading") { Skeleton(6) }
                        }
                    }
                }
            }
            item(key = "customise") {
                Text(
                    "Customise this page",
                    Modifier.fillMaxWidth().clickable { app.navigate("settings/layout") }.padding(20.dp),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private fun LazyListScope.titled(key: String, title: String, action: String? = null, onAction: () -> Unit = {}, content: @Composable () -> Unit) {
    item(key = key) {
        Column {
            SectionTitle(title, action, onAction)
            content()
        }
    }
}

/** The first thing on Home: one song, set large. */
@Composable
private fun ForYou(track: Track, artists: List<String>, play: () -> Unit) {
    val scale = LocalSettings.current.plus.heroScale
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).springClick(play).clip(RoundedCornerShape(40.dp)).background(colors.surfaceContainer)
            .height((340 * scale.coerceAtLeast(0.8f)).dp),
    ) {
        Artwork(track.art, Modifier.fillMaxSize(), RoundedCornerShape(40.dp))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.92f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) {
            Text("FOR YOU", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 4.sp), color = Color.White.copy(alpha = 0.75f))
            Text(track.title, style = display((44 * scale).toInt()), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
            if (artists.isNotEmpty()) Text(
                "Because you play " + artists.joinToString(", ") { a -> a.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } },
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f), maxLines = 1,
            )
        }
    }
}

@Composable
private fun HomeHeader() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val account by app.graph.session.account.collectAsState()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (settings.homeLogo == HomeLogo.BOTH || settings.homeLogo == HomeLogo.MARK) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(colors.primary, colors.tertiary))),
                    contentAlignment = Alignment.Center,
                ) {
                    // The launcher foreground has safe-zone padding, so it is drawn larger than the tile.
                    Image(painterResource(R.drawable.ic_launcher_monochrome), "Cadence", Modifier.size(58.dp), colorFilter = ColorFilter.tint(colors.onPrimary))
                }
                Spacer(Modifier.width(10.dp))
            }
            if (settings.homeLogo == HomeLogo.BOTH || settings.homeLogo == HomeLogo.WORDMARK) {
                Text("Cadence", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { app.navigate("recognize") }) { Icon(Icons.Rounded.Mic, "Recognise music") }
            IconButton(onClick = { app.navigate("history") }) { Icon(Icons.Rounded.History, "History") }
            com.cadentelite.cadence.ui.resonance.InboxBell()
            IconButton(onClick = { app.navigate("settings") }) { Icon(Icons.Rounded.Settings, "Settings") }
            IconButton(onClick = { app.navigate("accounts") }) {
                val avatar = account?.avatar
                if (avatar != null) AsyncImage(avatar, "Accounts", Modifier.size(30.dp).clip(CircleShape))
                else Icon(Icons.Rounded.AccountCircle, "Accounts")
            }
        }
        if (settings.homeGreeting) {
            val hello = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> "Good morning"
                in 12..16 -> "Good afternoon"
                in 17..21 -> "Good evening"
                else -> "Late night"
            }
            val name = settings.greetingName.ifBlank { account?.name?.takeIf { it != "Google account" }?.substringBefore(' ').orEmpty() }
            val size = (46 * settings.plus.heroScale).toInt()
            Text(
                if (name.isBlank()) hello.replace(' ', '\n') + "." else "$hello,\n$name.",
                Modifier.padding(top = 18.dp, bottom = 4.dp), style = display(size),
            )
        }
    }
}

@Composable
private fun Hero(track: Track) {
    val app = LocalApp.current
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(180.dp).clip(MaterialTheme.shapes.extraLarge)
            .clickable { app.player.playRadio(track) },
    ) {
        Artwork(track.art, Modifier.fillMaxSize(), MaterialTheme.shapes.extraLarge)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.1f), Color.Black.copy(alpha = 0.85f)))))
        Row(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PICK UP WHERE YOU LEFT OFF", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                Text(track.artist, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledIconButton(onClick = { app.player.playRadio(track) }, Modifier.size(56.dp)) { Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(32.dp)) }
        }
    }
}

/** Rows of songs that page sideways, a column at a time. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongPager(tracks: List<Track>, rows: Int) {
    val app = LocalApp.current
    LazyHorizontalGrid(GridCells.Fixed(rows), Modifier.fillMaxWidth().height((rows * 64).dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(tracks, key = { it.id }) { t ->
            Row(
                Modifier.width(320.dp).clip(MaterialTheme.shapes.small)
                    .combinedClickable(onClick = { app.player.playRadio(t) }, onLongClick = { app.menu(t, null, null) })
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(t.art, Modifier.size(52.dp), MaterialTheme.shapes.small)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { app.menu(t, null, null) }) { Icon(Icons.Rounded.MoreVert, "More") }
            }
        }
    }
}

@Composable
private fun MixCard(title: String, subtitle: String, art: String?, index: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = listOf(colors.primary, colors.tertiary, colors.secondary)[index % 3]
    Box(Modifier.size(172.dp, 210.dp).clip(MaterialTheme.shapes.large).clickable(onClick = onClick)) {
        Artwork(art, Modifier.fillMaxSize(), MaterialTheme.shapes.large)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.7f to tint.copy(alpha = 0.85f), 1f to tint)))
        val ink = if (index % 3 == 0) colors.onPrimary else if (index % 3 == 1) colors.onTertiary else colors.onSecondary
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(title, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = ink.copy(alpha = 0.8f), maxLines = 2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ChartCard(rank: Int, track: Track, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        Box {
            Artwork(track.art, Modifier.size(140.dp), MaterialTheme.shapes.medium)
            Surface(
                Modifier.align(Alignment.BottomStart).padding(8.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            ) { Text("#$rank", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge) }
        }
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
                            Text(t.title, Modifier.padding(horizontal = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
