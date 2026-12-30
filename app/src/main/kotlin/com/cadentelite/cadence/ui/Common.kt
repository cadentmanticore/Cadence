package com.cadentelite.cadence.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage
import com.cadentelite.cadence.model.AlbumItem
import com.cadentelite.cadence.model.ArtistItem
import com.cadentelite.cadence.model.Item
import com.cadentelite.cadence.model.PlaylistItem
import com.cadentelite.cadence.model.Shelf
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.model.formatDuration
import com.cadentelite.cadence.settings.SwipeAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun rememberHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val enabled = LocalSettings.current.haptics
    return remember(enabled, haptics) { { if (enabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Rounded.MusicNote, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxSize(0.4f),
        )
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Slides a row sideways to run the action chosen in settings. */
@Composable
fun SwipeActions(track: Track, content: @Composable () -> Unit) {
    val settings = LocalSettings.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val offset = remember { Animatable(0f) }
    val right by rememberUpdatedState(settings.rowSwipeRight)
    val left by rememberUpdatedState(settings.rowSwipeLeft)
    val current by rememberUpdatedState(track)

    fun icon(a: SwipeAction) = when (a) {
        SwipeAction.QUEUE -> Icons.AutoMirrored.Rounded.PlaylistAdd
        SwipeAction.PLAY_NEXT -> Icons.AutoMirrored.Rounded.PlaylistPlay
        SwipeAction.LIKE -> Icons.Rounded.Favorite
        SwipeAction.DOWNLOAD -> Icons.Rounded.Download
        SwipeAction.NONE -> Icons.Rounded.MusicNote
    }

    Box(Modifier.fillMaxWidth()) {
        if (offset.value != 0f) {
            val action = if (offset.value > 0) right else left
            Box(
                Modifier.matchParentSize().padding(horizontal = 24.dp),
                contentAlignment = if (offset.value > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(icon(action), action.label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(Unit) {
                    val threshold = 88.dp.toPx()
                    var armed = false
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val value = offset.value
                            if (abs(value) >= threshold) app.perform(if (value > 0) right else left, current)
                            scope.launch { offset.animateTo(0f, spring()) }
                            armed = false
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, amount ->
                        val next = offset.value + amount
                        if ((next > 0 && right == SwipeAction.NONE) || (next < 0 && left == SwipeAction.NONE)) return@detectHorizontalDragGestures
                        change.consume()
                        val over = abs(next) >= threshold
                        if (over && !armed) haptic()
                        armed = over
                        scope.launch { offset.snapTo(next.coerceIn(-threshold * 1.4f, threshold * 1.4f)) }
                    }
                },
        ) { content() }
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    active: Boolean = false,
    swipe: Boolean = true,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val settings = LocalSettings.current
    val app = LocalApp.current
    val haptic = rememberHaptic()
    val size = if (settings.compactRows) 44.dp else 54.dp
    val row: @Composable () -> Unit = {
        Row(
            modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic()
                        app.menu(track, removeLabel, onRemove)
                    },
                )
                .padding(horizontal = 16.dp, vertical = if (settings.compactRows) 4.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (index != null) {
                Text(
                    "$index", Modifier.width(32.dp), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                Artwork(track.art, Modifier.size(size))
                if (active) {
                    Box(
                        Modifier.size(size).clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.GraphicEq, "Playing", tint = MaterialTheme.colorScheme.primary) }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                val details = buildList {
                    if (track.explicit) add("E")
                    if (track.artist.isNotBlank()) add(track.artist)
                    if (settings.showDurations && track.durationSec > 0) add(formatDuration(track.durationSec.toLong()))
                }.joinToString(" • ")
                if (details.isNotBlank()) {
                    Text(
                        details, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                IconButton(onClick = { app.menu(track, removeLabel, onRemove) }) {
                    Icon(Icons.Rounded.MoreVert, "Song options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (swipe) SwipeActions(track) { row() } else row()
}

fun openItem(app: AppActions, item: Item) {
    when (item) {
        is SongItem -> app.player.playRadio(item.track)
        is AlbumItem -> app.navigate("album/${item.id}")
        is ArtistItem -> app.navigate("artist/${item.id}")
        is PlaylistItem -> app.navigate("playlist/${item.id}")
    }
}

@Composable
fun ItemCard(item: Item, width: Dp = LocalSettings.current.gridCards.dp) {
    val app = LocalApp.current
    val haptic = rememberHaptic()
    val circle = item is ArtistItem
    Column(
        Modifier
            .width(width)
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = { openItem(app, item) },
                onLongClick = {
                    if (item is SongItem) {
                        haptic()
                        app.menu(item.track, null, null)
                    }
                },
            )
            .padding(6.dp),
        horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Artwork(item.art, Modifier.fillMaxWidth().aspectRatio(1f), if (circle) CircleShape else MaterialTheme.shapes.medium)
        Spacer(Modifier.height(8.dp))
        Text(item.title, maxLines = if (circle) 1 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        if (item.subtitle.isNotBlank()) {
            Text(
                item.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (LocalSettings.current.uppercaseSections) title.uppercase() else title, Modifier.weight(1f), maxLines = 2,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Black, letterSpacing = (-0.03).em),
        )
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** A horizontal shelf. Lists made only of songs become paged columns for quick picking. */
@Composable
fun ShelfRow(shelf: Shelf) {
    val app = LocalApp.current
    val more = shelf.moreId?.let { id ->
        {
            when {
                id.startsWith("VL") -> app.navigate("playlist/${id.removePrefix("VL")}")
                id.startsWith("MPRE") -> app.navigate("album/$id")
                else -> app.navigate("more/$id?params=${shelf.moreParams.orEmpty()}")
            }
        }
    }
    if (shelf.title.isNotBlank()) SectionTitle(shelf.title, if (more != null) "More" else null) { more?.invoke() }
    val songs = shelf.items.filterIsInstance<SongItem>()
    if (songs.size == shelf.items.size && songs.size > 4) {
        val columns = remember(songs) { songs.chunked(4) }
        LazyRow {
            items(columns) { column ->
                Column(Modifier.width(320.dp)) {
                    column.forEach { s -> TrackRow(s.track, { app.player.playRadio(s.track) }, swipe = false) }
                }
            }
        }
    } else {
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
            items(shelf.items, key = null) { ItemCard(it) }
        }
    }
}

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** Loads [block] whenever [key] changes and offers a retry. */
@Composable
fun <T> rememberLoad(key: Any?, block: suspend () -> T): Pair<Load<T>, () -> Unit> {
    var state by remember(key) { mutableStateOf<Load<T>>(Load.Loading) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, attempt) {
        state = Load.Loading
        state = try {
            Load.Ready(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            Load.Failed("You're offline")
        } catch (e: Exception) {
            Load.Failed(e.message ?: "Something went wrong")
        }
    }
    return state to { attempt++ }
}

@Composable
fun Skeleton(rows: Int = 8) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.fillMaxWidth().alpha(alpha).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(rows) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(54.dp).clip(MaterialTheme.shapes.small).background(color))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width((140 + (it % 3) * 40).dp).height(14.dp).clip(CircleShape).background(color))
                    Box(Modifier.width(90.dp).height(10.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.MusicNote,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun ErrorState(message: String, retry: () -> Unit) =
    EmptyState("Couldn't load this", message, icon = Icons.Rounded.CloudOff, action = "Try again", onAction = retry)

@Composable
fun TextPrompt(
    title: String,
    initial: String = "",
    placeholder: String = "",
    confirm: String = "Save",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value, { value = it }, placeholder = { Text(placeholder) }, singleLine = true, shape = MaterialTheme.shapes.medium)
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = { onConfirm(value.trim()); onDismiss() }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun Confirm(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
