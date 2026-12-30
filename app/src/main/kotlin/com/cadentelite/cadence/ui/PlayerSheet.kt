package com.cadentelite.cadence.ui

import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.model.formatDuration
import com.cadentelite.cadence.playback.PlayerState
import com.cadentelite.cadence.playback.SleepTimer
import com.cadentelite.cadence.settings.ArtShape
import com.cadentelite.cadence.settings.ButtonStyle
import com.cadentelite.cadence.settings.PlayerBackground
import com.cadentelite.cadence.settings.PlayerStyle
import com.cadentelite.cadence.settings.PlayerBlock
import com.cadentelite.cadence.settings.ProgressStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** Polls the playback position while a composable is on screen. */
@Composable
fun rememberPosition(active: Boolean, interval: Long = 250): Long {
    val app = LocalApp.current
    var position by remember { mutableLongStateOf(app.player.position) }
    LaunchedEffect(active, interval) {
        while (active) {
            position = app.player.position
            delay(interval)
        }
    }
    return position
}

/** Mini player that grows continuously into the full player as it is dragged. */
@Composable
fun PlayerSheet(
    expansion: Animatable<Float, *>,
    fullHeight: Dp,
    miniHeight: Dp,
    bottomOffset: Dp,
) {
    val app = LocalApp.current
    val state by app.player.state.collectAsState()
    val track = state.track ?: return
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val travel = with(density) { (fullHeight - miniHeight - bottomOffset - 8.dp).toPx() }.coerceAtLeast(1f)
    val settings = LocalSettings.current
    val haptic = rememberHaptic()
    // How far the collapsed pill has been pulled down, towards being dismissed.
    // Written directly from the drag callback so a quick flick is never read as zero.
    var dismiss by remember { mutableFloatStateOf(0f) }
    val dismissDistance = with(density) { (miniHeight + bottomOffset + 24.dp).toPx() }
    LaunchedEffect(track.id) { dismiss = 0f }
    val canDismiss by rememberUpdatedState(settings.miniDismiss && settings.swipeDown != com.cadentelite.cadence.settings.SwipeDownAction.OFF)
    val context = androidx.compose.ui.platform.LocalContext.current
    val drag = rememberDraggableState { delta ->
        if (canDismiss && expansion.value <= 0.001f && (delta > 0 || dismiss > 0f)) {
            dismiss = (dismiss + delta).coerceAtLeast(0f)
        } else {
            scope.launch { expansion.snapTo((expansion.value - delta / travel).coerceIn(0f, 1f)) }
        }
    }
    val vertical = Modifier.draggable(
        drag,
        Orientation.Vertical,
        onDragStopped = { velocity ->
            if (dismiss > 0f) {
                if (dismiss > with(density) { 44.dp.toPx() } || velocity > 700f) {
                    haptic()
                    animate(dismiss, dismissDistance, animationSpec = tween(180)) { value, _ -> dismiss = value }
                    app.player.dismiss()
                    if (settings.swipeDown == com.cadentelite.cadence.settings.SwipeDownAction.EXIT) {
                        (context as? android.app.Activity)?.finishAndRemoveTask()
                    }
                } else {
                    animate(dismiss, 0f, animationSpec = spring()) { value, _ -> dismiss = value }
                }
                return@draggable
            }
            val open = if (abs(velocity) > 900) velocity < 0 else expansion.value > 0.5f
            if (open) app.expandPlayer() else app.collapsePlayer()
        },
    )
    val visible by remember { derivedStateOf { expansion.value > 0.001f } }
    val showMini by remember { derivedStateOf { expansion.value < 0.35f } }
    val settled by remember { derivedStateOf { expansion.value > 0.99f } }
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f)
    val corner = settings.miniCorner.dp

    // Everything that changes while dragging is read during layout or drawing, never during
    // composition, so the player is not recomposed on every frame.
    Box(
        Modifier
            .offset { IntOffset(0, (travel * (1 - expansion.value) + dismiss).roundToInt()) }
            .layout { measurable, constraints ->
                val p = expansion.value.coerceIn(0f, 1f)
                val side = (12.dp.toPx() * (1 - p)).roundToInt()
                val height = (miniHeight.toPx() + (fullHeight - miniHeight).toPx() * p).roundToInt()
                val width = constraints.maxWidth - side * 2
                val placed = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, height) { placed.place(side, 0) }
            }
            .graphicsLayer {
                val p = expansion.value.coerceIn(0f, 1f)
                shape = RoundedCornerShape(corner * (1 - p))
                clip = true
                alpha = 1f - (dismiss / dismissDistance).coerceIn(0f, 1f) * 0.7f
            }
            .then(if (visible) Modifier.background(surface) else Modifier.cadenceSurface(RoundedCornerShape(corner), surface))
            .then(vertical),
    ) {
        if (visible) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((expansion.value - 0.15f) / 0.6f).coerceIn(0f, 1f) }) {
                FullPlayer(state, track, settled)
            }
        }
        if (showMini) {
            Box(Modifier.graphicsLayer { alpha = (1 - expansion.value * 3.5f).coerceIn(0f, 1f) }) {
                MiniPlayer(state, track, miniHeight)
            }
        }
    }
}

@Composable
private fun MiniPlayer(state: PlayerState, track: Track, height: Dp) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val offset = remember { Animatable(0f) }
    val swipe by rememberUpdatedState(settings.miniSwipe)
    val liked by app.library.likedIds.collectAsState()
    val position = rememberPosition(settings.miniProgress && state.isPlaying, 500)

    Box(
        Modifier.fillMaxWidth().height(height)
            .clickable { app.expandPlayer() }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val x = offset.value
                        if (abs(x) > 90.dp.toPx()) {
                            haptic()
                            if (x < 0) app.player.next() else app.player.previous()
                        }
                        scope.launch { offset.animateTo(0f, spring()) }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, amount ->
                    if (swipe) {
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + amount * 0.7f) }
                    }
                }
            },
    ) {
        Row(
            Modifier.fillMaxSize().offset { IntOffset(offset.value.roundToInt(), 0) }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track.art, Modifier.size(height - 18.dp).then(if (settings.miniRoundArt) Modifier.clip(CircleShape) else Modifier))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    state.error.takeIf { !state.isPlaying } ?: track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settings.miniLike) IconButton(onClick = { app.library.toggleLike(track) }, Modifier.size(40.dp)) {
                val on = track.id in liked
                Icon(
                    if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like",
                    tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settings.miniPrevious) IconButton(onClick = { app.player.previous() }, Modifier.size(40.dp).pressBounce()) {
                Icon(Icons.Rounded.SkipPrevious, "Previous")
            }
            IconButton(onClick = { app.player.toggle() }, Modifier.size(44.dp).pressBounce()) {
                if (state.buffering) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                } else {
                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(30.dp))
                }
            }
            if (settings.miniNext) IconButton(onClick = { app.player.next() }, Modifier.size(40.dp).pressBounce()) { Icon(Icons.Rounded.SkipNext, "Next") }
        }
        if (settings.miniProgress && app.player.duration > 0) {
            Box(
                Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp)
                    .fillMaxWidth((position.toFloat() / app.player.duration).coerceIn(0f, 1f))
                    .height(2.5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun PlayerBackdrop(track: Track, style: PlayerBackground, immersive: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(scheme.background)) {
        if (immersive) {
            if (track.art != null) AsyncImage(track.art, null, Modifier.fillMaxWidth().fillMaxHeight(0.72f), contentScale = ContentScale.Crop)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to scheme.background.copy(alpha = 0.45f), 0.25f to Color.Transparent,
                        0.45f to scheme.background.copy(alpha = 0.35f), 0.68f to scheme.background,
                    ),
                ),
            )
            return@Box
        }
        when (style) {
            PlayerBackground.GRADIENT -> Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.background, scheme.background)),
                ),
            )
            PlayerBackground.BLUR -> {
                if (track.art != null) SmoothBlurImage(track.art, 40f, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(scheme.background.copy(alpha = 0.62f)))
            }
            PlayerBackground.AURORA -> {
                val transition = rememberInfiniteTransition(label = "aurora")
                val t by transition.animateFloat(
                    0f, (2 * PI).toFloat(), infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "t",
                )
                Canvas(Modifier.fillMaxSize()) {
                    listOf(scheme.primary, scheme.tertiary, scheme.primaryContainer).forEachIndexed { i, color ->
                        val phase = t + i * 2.1f
                        val center = Offset(size.width * (0.5f + 0.4f * cos(phase)), size.height * (0.3f + 0.2f * sin(phase * 1f + i)))
                        drawCircle(
                            Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), center, size.width * 0.9f),
                            size.width * 0.9f, center,
                        )
                    }
                }
            }
            PlayerBackground.SOLID -> Unit
        }
    }
}

private enum class Panel { ART, LYRICS, QUEUE }

@Composable
private fun FullPlayer(state: PlayerState, track: Track, settled: Boolean) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    var panel by remember { mutableStateOf(Panel.ART) }
    val liked by app.library.likedIds.collectAsState()
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, settled) {
        view.keepScreenOn = settings.keepScreenOn && settled
        onDispose { view.keepScreenOn = false }
    }
    val immersive = settings.playerStyle == PlayerStyle.IMMERSIVE && panel == Panel.ART
    PlayerBackdrop(track, settings.playerBackground, immersive)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        val compact = settings.playerStyle == PlayerStyle.COMPACT
        val horizontal = if (compact) 32.dp else 24.dp
        // Blocks are drawn in the order the user arranged them.
        val order = remember(settings.playerOrder) {
            settings.playerOrder.distinct().toMutableList().apply {
                if (PlayerBlock.ART !in this) add(minOf(1, size), PlayerBlock.ART)
                if (PlayerBlock.CONTROLS !in this) add(PlayerBlock.CONTROLS)
            }
        }
        order.forEach { block ->
            when (block) {
                PlayerBlock.HEADER -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (panel != Panel.ART) panel = Panel.ART else app.collapsePlayer() }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Close", Modifier.size(32.dp))
                    }
                    if (panel == Panel.ART && canHaveVideo(track)) {
                        // Song or video sits at the top, where the eye already is.
                        Box(Modifier.weight(1f).padding(start = 48.dp), contentAlignment = Alignment.Center) { VideoSwitch(track) }
                    } else {
                    Column(Modifier.weight(1f).padding(start = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when (panel) {
                                Panel.ART -> "Now playing"
                                Panel.LYRICS -> "Lyrics"
                                Panel.QUEUE -> "Queue"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (track.album != null) {
                            Text(
                                track.album, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    }
                    var casting by remember { mutableStateOf(false) }
                    if (casting) CastSheet { casting = false }
                    IconButton(onClick = { casting = true }) { Icon(Icons.Rounded.Cast, "Cast") }
                    IconButton(onClick = { app.navigate("together") }) { Icon(Icons.Rounded.Groups, "Listen together") }
                    IconButton(onClick = { app.menu(track, null, null) }) { Icon(Icons.Rounded.MoreVert, "Options") }
                }
                }
                PlayerBlock.ART -> {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val duration = motionMillis(250)
                    AnimatedContent(
                        panel,
                        transitionSpec = { fadeIn(tween(duration)) togetherWith fadeOut(tween(duration)) },
                        label = "panel",
                    ) { current ->
                        when (current) {
                            Panel.ART -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (settings.videoMode && track.isVideo && canHaveVideo(track)) {
                                    MusicVideo(track, state.isPlaying, Modifier.fillMaxWidth().padding(vertical = 8.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))
                                } else ArtworkStage(state, track, immersive)
                            }
                            Panel.LYRICS -> LyricsPanel(track)
                            Panel.QUEUE -> QueuePanel(state)
                        }
                    }
                }
                }
                PlayerBlock.TITLE -> {
                Row(Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = horizontal), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start) {
                        Text(track.title, Modifier.basicMarquee(), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
                        Text(
                            track.artist, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(enabled = track.artistId != null) { app.navigate("artist/${track.artistId}") },
                        )
                    }
                    IconButton(onClick = { app.library.toggleLike(track) }) {
                        val on = track.id in liked
                        Icon(
                            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like", Modifier.size(28.dp),
                            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                }
                PlayerBlock.PROGRESS -> Column(Modifier.widthIn(max = 560.dp).padding(horizontal = horizontal)) {
                    if (settings.visualizer && settled && panel == Panel.ART) DancingBars(state.isPlaying)
                    SeekBar(state, settled)
                }
                PlayerBlock.CONTROLS -> Column(Modifier.widthIn(max = 560.dp).padding(horizontal = horizontal)) { Transport(state) }
                PlayerBlock.ACTIONS -> Column(Modifier.widthIn(max = 560.dp).padding(horizontal = horizontal)) {
                    ActionRow(track, panel) { panel = if (panel == it) Panel.ART else it }
                }
            }
        }
            if (settings.showUpNext && panel == Panel.ART) {
                val next = state.queue.getOrNull(state.index + 1)
                Text(
                    if (next != null) "Up next: ${next.title}" else " ",
                    Modifier.fillMaxWidth().clickable(enabled = next != null) { panel = Panel.QUEUE }.padding(bottom = 8.dp),
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
    }
}

private val Squircle: Shape = GenericShape { size, _ ->
    val n = 4.0
    val a = size.width / 2
    val b = size.height / 2
    for (i in 0..120) {
        val t = i / 120.0 * 2 * PI
        val c = cos(t)
        val s = sin(t)
        val x = a + a * (abs(c).pow(2 / n) * sign(c)).toFloat()
        val y = b + b * (abs(s).pow(2 / n) * sign(s)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Artwork with swipe to skip, double tap to seek and hold for double speed. */
@Composable
private fun ArtworkStage(state: PlayerState, track: Track, immersive: Boolean) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val offset = remember { Animatable(0f) }
    var hint by remember { mutableStateOf<String?>(null) }
    var boosting by remember { mutableStateOf(false) }
    val swipeEnabled by rememberUpdatedState(settings.swipeArtwork)
    val seek by rememberUpdatedState(settings.doubleTapSeek)
    val hold by rememberUpdatedState(settings.holdForSpeed)

    LaunchedEffect(hint) {
        if (hint != null) {
            delay(700)
            hint = null
        }
    }

    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, settings.artShape) {
        while (state.isPlaying && settings.artShape == ArtShape.VINYL) {
            androidx.compose.runtime.withFrameMillis { }
            angle = (angle + 0.35f) % 360f
        }
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (state.isPlaying || settings.artShape == ArtShape.VINYL) 1f else 0.92f,
        spring(dampingRatio = 0.6f, stiffness = 300f), label = "scale",
    )

    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val x = offset.value
                        scope.launch {
                            if (abs(x) > size.width * 0.22f) {
                                haptic()
                                offset.animateTo(if (x < 0) -size.width.toFloat() else size.width.toFloat(), tween(160))
                                if (x < 0) app.player.next() else app.player.previous()
                                offset.snapTo(if (x < 0) size.width.toFloat() else -size.width.toFloat())
                            }
                            offset.animateTo(0f, spring(stiffness = 400f))
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, amount ->
                    if (swipeEnabled) {
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + amount) }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { point ->
                        if (seek > 0) {
                            val forward = point.x > size.width / 2
                            app.player.seekBy((if (forward) seek else -seek) * 1000L)
                            hint = if (forward) "+${seek}s" else "−${seek}s"
                            haptic()
                        }
                    },
                    onLongPress = {
                        if (hold) {
                            boosting = true
                            app.player.holdSpeed(true)
                            haptic()
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (boosting) {
                            boosting = false
                            app.player.holdSpeed(false)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!immersive) {
            val padding = when (settings.playerStyle) {
                PlayerStyle.COMPACT -> settings.artPadding.dp + 36.dp
                else -> settings.artPadding.dp
            }
            val shape = when (settings.artShape) {
                ArtShape.ROUNDED -> MaterialTheme.shapes.extraLarge
                ArtShape.SQUIRCLE -> Squircle
                ArtShape.CIRCLE, ArtShape.VINYL -> CircleShape
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                Box(
                    Modifier.size(side).graphicsLayer {
                        translationX = offset.value
                        rotationZ = offset.value / 60f
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (abs(offset.value) / size.width / 1.6f).coerceIn(0f, 0.6f)
                    },
                ) {
                    if (settings.artShape == ArtShape.VINYL) {
                        Box(Modifier.fillMaxSize().rotate(angle).clip(CircleShape).background(Color(0xFF0B0B0D))) {
                            Canvas(Modifier.fillMaxSize()) {
                                for (i in 1..9) drawCircle(Color.White.copy(alpha = 0.06f), size.minDimension / 2 * (0.55f + i * 0.047f), style = Stroke(1.5f))
                            }
                            Artwork(track.art, Modifier.fillMaxSize(0.58f).align(Alignment.Center), CircleShape)
                            Box(Modifier.size(14.dp).align(Alignment.Center).clip(CircleShape).background(MaterialTheme.colorScheme.background))
                        }
                    } else {
                        Artwork(track.art, Modifier.fillMaxSize(), shape)
                    }
                }
            }
        }
        val label = if (boosting) "2× speed" else hint
        if (label != null) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f), contentColor = Color.White) {
                Text(label, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SeekBar(state: PlayerState, settled: Boolean) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val position = rememberPosition(true, if (state.isPlaying) 200 else 500)
    val duration = app.player.duration.coerceAtLeast(1)
    var scrub by remember { mutableFloatStateOf(-1f) }
    val fraction = if (scrub >= 0) scrub else (position.toFloat() / duration).coerceIn(0f, 1f)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, settings.progressStyle, settled) {
        while (settled && state.isPlaying && settings.progressStyle == ProgressStyle.WAVY) {
            androidx.compose.runtime.withFrameMillis { phase = (it % 1600) / 1600f * (2 * PI).toFloat() }
        }
    }
    val amplitude by animateDpAsState(if (state.isPlaying && scrub < 0) 4.dp else 0.dp, tween(400), label = "wave")
    val heights = remember(state.track?.id) {
        val random = java.util.Random(state.track?.id.hashCode().toLong())
        List(56) { 0.25f + random.nextFloat() * 0.75f }
    }
    val seed by rememberUpdatedState(duration)

    Canvas(
        Modifier.fillMaxWidth().height(44.dp)
            .pointerInput(Unit) {
                detectTapGestures { app.player.seekTo((it.x / size.width * seed).toLong()) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { scrub = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        app.player.seekTo((scrub * seed).toLong())
                        scrub = -1f
                    },
                    onDragCancel = { scrub = -1f },
                ) { change, _ ->
                    change.consume()
                    scrub = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            },
    ) {
        val y = size.height / 2
        val x = size.width * fraction
        val thumb = if (scrub >= 0) 9.dp.toPx() else 6.5.dp.toPx()
        when (settings.progressStyle) {
            ProgressStyle.WAVY -> {
                drawLine(track, Offset(x, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
                val path = Path().apply {
                    val wavelength = 32.dp.toPx()
                    moveTo(0f, y + amplitude.toPx() * sin(-phase))
                    var px = 0f
                    while (px < x) {
                        px = minOf(px + 4f, x)
                        lineTo(px, y + amplitude.toPx() * sin(px / wavelength * 2 * PI.toFloat() - phase))
                    }
                }
                drawPath(path, primary, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(primary, thumb, Offset(x, y))
            }
            ProgressStyle.LINE -> {
                drawLine(track, Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(primary, Offset(0f, y), Offset(x, y), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(primary, thumb, Offset(x, y))
            }
            ProgressStyle.THICK -> {
                val h = if (scrub >= 0) 20.dp.toPx() else 14.dp.toPx()
                drawRoundRect(track, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                drawRoundRect(primary, Offset(0f, y - h / 2), Size(x.coerceAtLeast(h), h), CornerRadius(h / 2))
            }
            ProgressStyle.BARS -> {
                val step = size.width / heights.size
                heights.forEachIndexed { i, value ->
                    val bx = i * step + step / 2
                    val h = size.height * 0.8f * value
                    drawLine(if (bx <= x) primary else track, Offset(bx, y - h / 2), Offset(bx, y + h / 2), step * 0.55f, StrokeCap.Round)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(formatDuration((fraction * duration).toLong() / 1000), style = style, color = color)
        Text(formatDuration(duration / 1000), style = style, color = color)
    }
}

@Composable
private fun Transport(state: PlayerState) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val haptic = rememberHaptic()
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { app.player.toggleShuffle() }) {
            Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (state.shuffle) scheme.primary else scheme.onSurfaceVariant)
        }
        IconButton(onClick = { haptic(); app.player.previous() }, Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(40.dp))
        }
        val corner by animateDpAsState(if (state.isPlaying) 24.dp else 38.dp, spring(dampingRatio = 0.6f), label = "corner")
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(corner)
        val background = when (settings.buttonStyle) {
            ButtonStyle.FILLED -> scheme.primary
            ButtonStyle.TONAL -> scheme.primaryContainer
            ButtonStyle.OUTLINE -> Color.Transparent
        }
        val tint = when (settings.buttonStyle) {
            ButtonStyle.FILLED -> scheme.onPrimary
            ButtonStyle.TONAL -> scheme.onPrimaryContainer
            ButtonStyle.OUTLINE -> scheme.primary
        }
        Box(
            Modifier.size(76.dp).clip(shape).background(background)
                .then(if (settings.buttonStyle == ButtonStyle.OUTLINE) Modifier.border(2.5.dp, scheme.primary, shape) else Modifier)
                .clickable { haptic(); app.player.toggle() },
            contentAlignment = Alignment.Center,
        ) {
            if (state.buffering) {
                CircularProgressIndicator(Modifier.size(32.dp), color = tint, strokeWidth = 3.dp)
            } else {
                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(42.dp), tint = tint)
            }
        }
        IconButton(onClick = { haptic(); app.player.next() }, Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(40.dp))
        }
        IconButton(onClick = { app.player.cycleRepeat() }) {
            Icon(
                if (state.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat",
                tint = if (state.repeat != 0) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionRow(track: Track, panel: Panel, onPanel: (Panel) -> Unit) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val sleep by SleepTimer.state.collectAsState()
    var sleepMenu by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { onPanel(Panel.LYRICS) }) {
            Icon(Icons.Rounded.Lyrics, "Lyrics", tint = if (panel == Panel.LYRICS) scheme.primary else scheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { sleepMenu = true }) {
                Icon(Icons.Rounded.Bedtime, "Sleep timer", tint = if (sleep.active) scheme.primary else scheme.onSurfaceVariant)
            }
            DropdownMenu(sleepMenu, { sleepMenu = false }) {
                if (sleep.active) {
                    val left = if (sleep.endOfSong) "After this song" else "${sleep.remainingMs / 60000 + 1} min left"
                    DropdownMenuItem({ Text("Turn off ($left)") }, { SleepTimer.cancel(); sleepMenu = false })
                }
                listOf(5, 15, 30, 45, 60, 90).forEach { m ->
                    DropdownMenuItem({ Text("$m minutes") }, { SleepTimer.minutes(m); sleepMenu = false })
                }
                DropdownMenuItem({ Text("End of song") }, { SleepTimer.endOfSong(); sleepMenu = false })
            }
        }
        Box {
            IconButton(onClick = { speedMenu = true }) {
                Icon(Icons.Rounded.Speed, "Speed and pitch", tint = if (settings.speed != 1f || settings.pitch != 1f) scheme.primary else scheme.onSurfaceVariant)
            }
            DropdownMenu(speedMenu, { speedMenu = false }) {
                Column(Modifier.width(260.dp).padding(horizontal = 16.dp)) {
                    Text("Speed ${"%.2f".format(settings.speed)}×")
                    Slider(settings.speed, { v -> app.graph.settings.update { it.copy(speed = (v * 20).roundToInt() / 20f) } }, valueRange = 0.5f..2f)
                    Text("Pitch ${"%.2f".format(settings.pitch)}×")
                    Slider(settings.pitch, { v -> app.graph.settings.update { it.copy(pitch = (v * 20).roundToInt() / 20f) } }, valueRange = 0.5f..1.5f)
                }
                DropdownMenuItem({ Text("Reset") }, { app.graph.settings.update { it.copy(speed = 1f, pitch = 1f) } })
            }
        }
        IconButton(onClick = { app.navigate("equalizer") }) { Icon(Icons.Rounded.Equalizer, "Equalizer", tint = scheme.onSurfaceVariant) }
        IconButton(onClick = { app.navigate("ambient") }) { Icon(Icons.Rounded.Fullscreen, "Ambient mode", tint = scheme.onSurfaceVariant) }
        IconButton(onClick = { onPanel(Panel.QUEUE) }) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", tint = if (panel == Panel.QUEUE) scheme.primary else scheme.onSurfaceVariant)
        }
    }
}

/** A playful level meter. It is decorative and does not read the audio signal. */
@Composable
private fun DancingBars(playing: Boolean) {
    val time = rememberSceneTime(playing)
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val count = 36
        val step = size.width / count
        for (i in 0 until count) {
            val wave = kotlin.math.abs(sin(time.value * (2.2f + i % 5 * 0.7f) + i * 0.9f))
            val h = size.height * (if (playing) 0.15f + 0.85f * wave else 0.12f)
            drawRoundRect(
                color.copy(alpha = 0.7f), Offset(i * step + step * 0.25f, size.height - h),
                androidx.compose.ui.geometry.Size(step * 0.5f, h), androidx.compose.ui.geometry.CornerRadius(step),
            )
        }
    }
}
