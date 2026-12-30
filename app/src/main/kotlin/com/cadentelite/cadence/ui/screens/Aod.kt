package com.cadentelite.cadence.ui.screens

import com.cadentelite.cadence.settings.AodVariant
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.BatteryManager
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cadentelite.cadence.lyrics.LyricsFormat
import com.cadentelite.cadence.settings.AodBackdrop
import com.cadentelite.cadence.settings.AodClock
import com.cadentelite.cadence.settings.AodColor
import com.cadentelite.cadence.settings.AodItem
import com.cadentelite.cadence.settings.AodKind
import com.cadentelite.cadence.settings.AodTap
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.defaultAodItems
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.TextPrompt
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Full screen, dim, burn-in safe. Everything on it was placed by the user. */
@Composable
fun AmbientScreen() {
    val app = LocalApp.current
    val settings = LocalSettings.current.effectiveAod()
    val state by app.player.state.collectAsState()
    val view = LocalView.current
    val context = LocalContext.current
    var dimmed by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        val previous = activity?.requestedOrientation
        if (settings.aodLandscapeLock) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
            if (previous != null) activity.requestedOrientation = previous
            window?.attributes = window?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
    LaunchedEffect(settings.aodScreenBrightness, dimmed) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        window.attributes = window.attributes.apply { screenBrightness = if (dimmed) 0.01f else settings.aodScreenBrightness.coerceIn(0.01f, 1f) }
    }
    LaunchedEffect(settings.aodDimAfter, touches) {
        if (settings.aodDimAfter > 0) {
            delay(settings.aodDimAfter * 60_000L)
            dimmed = true
        }
    }
    LaunchedEffect(state.isPlaying, settings.aodExitOnPause) {
        if (!state.isPlaying && settings.aodExitOnPause > 0) {
            delay(settings.aodExitOnPause * 60_000L)
            app.back()
        }
    }

    fun act(action: AodTap) {
        touches++
        if (dimmed) {
            dimmed = false
            return
        }
        when (action) {
            AodTap.PLAY -> app.player.toggle()
            AodTap.NEXT -> app.player.next()
            AodTap.LIKE -> state.track?.let { app.library.toggleLike(it); app.toast("Liked list updated") }
            AodTap.DIM -> dimmed = true
            AodTap.EXIT -> app.back()
            AodTap.NONE -> Unit
        }
    }
    val tap by rememberUpdatedState(settings.aodTap)
    val double by rememberUpdatedState(settings.aodDoubleTap)
    val long by rememberUpdatedState(settings.aodLongPress)
    val swipes by rememberUpdatedState(settings.aodSwipe)

    val drift = rememberInfiniteTransition(label = "drift")
    val x = drift.animateFloat(-1f, 1f, infiniteRepeatable(tween(47_000, easing = LinearEasing), RepeatMode.Reverse), label = "x")
    val y = drift.animateFloat(-1f, 1f, infiniteRepeatable(tween(71_000, easing = LinearEasing), RepeatMode.Reverse), label = "y")

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { act(tap) }, onDoubleTap = { act(double) }, onLongPress = { act(long) }) }
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (swipes && abs(total) > 120) if (total < 0) app.player.next() else app.player.previous() },
                ) { _, amount -> total += amount }
            },
    ) {
        AodBackground(settings, state.track?.art)
        AodStage(
            settings,
            Modifier.fillMaxSize().graphicsLayer {
                translationX = x.value * settings.aodShift.dp.toPx()
                translationY = y.value * settings.aodShift.dp.toPx() * 1.5f
                alpha = if (dimmed) 0.25f else settings.aodBrightness
            },
        )
    }
}

@Composable
private fun AodBackground(settings: Settings, art: String?) {
    when (settings.aodBackdrop) {
        AodBackdrop.BLACK -> Unit
        AodBackdrop.ART -> if (art != null) Artwork(art, Modifier.fillMaxSize().alpha(0.18f), RoundedCornerShape(0.dp))
        AodBackdrop.GLOW -> {
            val tint = MaterialTheme.colorScheme.primary
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent))))
        }
    }
}

/** Places each item by the centre fractions saved in settings. */
@Composable
private fun AodStage(settings: Settings, modifier: Modifier, editing: AodKind? = null, onSelect: ((AodKind) -> Unit)? = null, onMove: ((AodKind, Float, Float) -> Unit)? = null, textScale: Float = 1f) {
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        settings.aodItems.filter { it.visible }.forEach { item ->
            androidx.compose.runtime.key(item.kind) {
                val latest by rememberUpdatedState(item)
                var drag = Modifier as Modifier
                if (onMove != null) {
                    drag = Modifier
                        .border(1.dp, if (editing == item.kind) Color.White else Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                        .pointerInput(item.kind) { detectTapGestures { onSelect?.invoke(item.kind) } }
                        .pointerInput(item.kind, width, height) {
                            var px = 0f
                            var py = 0f
                            detectDragGestures(onDragStart = {
                                onSelect?.invoke(latest.kind)
                                px = latest.x
                                py = latest.y
                            }) { change, amount ->
                                change.consume()
                                px = (px + amount.x / width).coerceIn(0.02f, 0.98f)
                                py = (py + amount.y / height).coerceIn(0.02f, 0.98f)
                                // Snap to the centre line so things are easy to align.
                                onMove(latest.kind, if (abs(px - 0.5f) < 0.025f) 0.5f else px, py)
                            }
                        }
                }
                Box(
                    Modifier.layout { measurable, _ ->
                        val placed = measurable.measure(Constraints(maxWidth = width.toInt(), maxHeight = height.toInt()))
                        layout(0, 0) { placed.place((item.x * width - placed.width / 2f).roundToInt(), (item.y * height - placed.height / 2f).roundToInt()) }
                    }.then(drag),
                ) { AodElement(item, settings, item.scale * textScale) }
            }
        }
    }
}

@Composable
private fun aodInk(settings: Settings): Color = when (settings.aodColor) {
    AodColor.WHITE, AodColor.GRADIENT -> Color.White
    AodColor.ACCENT -> MaterialTheme.colorScheme.primary
    AodColor.AMBER -> Color(0xFFFFB347)
    AodColor.RED -> Color(0xFFD9443C)
    AodColor.GREEN -> Color(0xFF5CF29A)
}

@Composable
private fun rememberNow(everyMs: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(everyMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(everyMs - now % everyMs)
        }
    }
    return now
}

private val hourWords = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")
private val ones = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val tens = listOf("", "", "twenty", "thirty", "forty", "fifty")

private fun minuteWords(m: Int) = when {
    m == 0 -> "o’clock"
    m < 10 -> "oh ${ones[m]}"
    m < 20 -> ones[m]
    else -> (tens[m / 10] + " " + ones[m % 10]).trim()
}

@Composable
private fun AodElement(item: AodItem, settings: Settings, scale: Float) {
    val app = LocalApp.current
    val context = LocalContext.current
    val state by app.player.state.collectAsState()
    val track = state.track
    val ink = aodInk(settings)
    val soft = ink.copy(alpha = 0.65f)
    val family = MaterialTheme.typography.displayLarge.fontFamily
    val gradient = if (settings.aodColor == AodColor.GRADIENT) Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)) else null
    fun type(size: Float, weight: Int, color: Color = ink) = TextStyle(
        fontFamily = family, fontSize = (size * scale).sp, lineHeight = (size * scale * 1.08f).sp,
        fontWeight = FontWeight(weight), color = color, textAlign = TextAlign.Center,
    )
    fun TextStyle.tinted() = if (gradient != null) copy(brush = gradient) else this
    val wide = Modifier.width((300 * scale.coerceAtMost(1.2f)).dp)

    when (item.kind) {
        AodKind.CLOCK -> {
            val now = rememberNow(if (settings.aodSeconds) 1000 else 5000)
            val date = Date(now)
            val h24 = settings.aod24h || DateFormat.is24HourFormat(context)
            val time = DateFormat.format((if (h24) "HH:mm" else "h:mm") + if (settings.aodSeconds) ":ss" else "", date).toString()
            when (settings.aodClock) {
                AodClock.BOLD -> Text(time, style = type(76f, 900).tinted())
                AodClock.THIN -> Text(time, style = type(76f, 300).tinted())
                AodClock.OUTLINE -> Text(time, style = type(76f, 900).tinted().copy(drawStyle = Stroke(width = 3f)))
                AodClock.STACKED -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(time.substringBefore(':'), style = type(108f, 900).tinted())
                    Text(time.substringAfter(':'), style = type(108f, 300, soft))
                }
                AodClock.WORDS -> {
                    val cal = Calendar.getInstance().apply { timeInMillis = now }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(hourWords[cal[Calendar.HOUR]], style = type(52f, 900).tinted())
                        Text(minuteWords(cal[Calendar.MINUTE]), style = type(34f, 500, soft))
                    }
                }
                AodClock.ANALOG -> {
                    val cal = Calendar.getInstance().apply { timeInMillis = now }
                    Canvas(Modifier.size((170 * scale).dp)) {
                        val r = size.minDimension / 2
                        fun hand(turn: Float, length: Float, width: Float, color: Color) {
                            val a = turn * 2 * Math.PI.toFloat() - Math.PI.toFloat() / 2
                            drawLine(color, center, center + Offset(cos(a) * r * length, sin(a) * r * length), width, StrokeCap.Round)
                        }
                        repeat(12) {
                            val a = it / 12f * 2 * Math.PI.toFloat()
                            drawCircle(soft, if (it % 3 == 0) r * 0.03f else r * 0.015f, center + Offset(cos(a) * r * 0.9f, sin(a) * r * 0.9f))
                        }
                        hand((cal[Calendar.HOUR] + cal[Calendar.MINUTE] / 60f) / 12f, 0.5f, r * 0.07f, ink)
                        hand(cal[Calendar.MINUTE] / 60f, 0.75f, r * 0.045f, ink)
                        if (settings.aodSeconds) hand(cal[Calendar.SECOND] / 60f, 0.8f, r * 0.015f, soft)
                    }
                }
            }
        }
        AodKind.DATE -> Text(DateFormat.format("EEEE, d MMMM", Date(rememberNow(60_000))).toString(), style = type(16f, 600, soft))
        AodKind.ART -> if (track != null) Artwork(track.art, Modifier.size((180 * scale).dp), MaterialTheme.shapes.extraLarge)
        else Box(Modifier.size((180 * scale).dp).border(1.dp, soft, MaterialTheme.shapes.extraLarge))
        AodKind.TITLE -> Text(track?.title ?: "Nothing playing", wide, style = type(23f, 800).tinted(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        AodKind.ARTIST -> Text(track?.artist ?: "—", wide, style = type(15f, 500, soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
        AodKind.NEXT -> Text(
            "Next: " + (state.queue.getOrNull(state.index + 1)?.title ?: "—"), wide,
            style = type(13f, 600, soft), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        AodKind.TEXT -> Text(settings.aodText, wide, style = type(18f, 700).tinted())
        AodKind.BATTERY -> {
            rememberNow(60_000)
            val battery = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            Text("$level%" + if (battery.isCharging) "  ⚡" else "", style = type(14f, 700, soft))
        }
        AodKind.PROGRESS -> {
            rememberNow(1000)
            val fraction = app.player.duration.takeIf { it > 0 }?.let { (app.player.position.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
            Canvas(Modifier.size((240 * scale).dp, (5 * scale).dp)) {
                drawRoundRect(ink.copy(alpha = 0.18f), cornerRadius = CornerRadius(size.height))
                drawRoundRect(ink, size = Size(size.width * fraction, size.height), cornerRadius = CornerRadius(size.height))
            }
        }
        AodKind.BARS -> {
            val phase = rememberInfiniteTransition(label = "bars").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "p")
            Canvas(Modifier.size((200 * scale).dp, (36 * scale).dp)) {
                val count = 24
                val w = size.width / count
                repeat(count) { i ->
                    val level = if (state.isPlaying) 0.2f + 0.8f * abs(sin(phase.value * (1 + i % 3) + i * 0.7f)) else 0.08f
                    drawRoundRect(ink, Offset(i * w + w * 0.2f, size.height * (1 - level) / 2), Size(w * 0.6f, size.height * level), CornerRadius(w))
                }
            }
        }
        AodKind.LYRIC -> {
            var lines by remember(track?.id) { mutableStateOf<List<com.cadentelite.cadence.lyrics.Line>>(emptyList()) }
            LaunchedEffect(track?.id) {
                if (track != null) lines = runCatching {
                    val text = app.library.dao.lyrics(track.id)?.synced ?: app.graph.lyrics.find(track, settings)?.synced
                    text?.let(LyricsFormat::parse)
                }.getOrNull().orEmpty()
            }
            rememberNow(300)
            val line = lines.lastOrNull { it.startMs <= app.player.position + 150 }?.text
            Text(line?.ifBlank { "• • •" } ?: "", wide, style = type(19f, 800).tinted())
        }
        AodKind.CONTROLS -> Row(horizontalArrangement = Arrangement.spacedBy((20 * scale).dp)) {
            IconButton(onClick = { app.player.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = ink) }
            IconButton(onClick = { app.player.toggle() }) { Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = ink) }
            IconButton(onClick = { app.player.next() }) { Icon(Icons.Rounded.SkipNext, "Next", tint = ink) }
        }
    }
}

/** Drag items on a phone-shaped preview; tap one to resize or hide it. */
@Composable
fun AodEditScreen() {
    val app = LocalApp.current
    val s = LocalSettings.current
    var selected by remember { mutableStateOf(AodKind.CLOCK) }
    var typing by remember { mutableStateOf(false) }
    fun set(change: (Settings) -> Settings) = app.graph.settings.update(change)
    fun item(kind: AodKind, change: (AodItem) -> AodItem) = set { st ->
        val all = st.aodItems + defaultAodItems.filter { d -> st.aodItems.none { it.kind == d.kind } }
        st.copy(aodItems = all.map { if (it.kind == kind) change(it) else it })
    }
    if (typing) TextPrompt("Your text", s.aodText, "Anything you like", onDismiss = { typing = false }) { v -> set { it.copy(aodText = v.take(60)) } }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp).padding(bottom = LocalBottomSpace.current + 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenHeader("Always-on design")
        ChoiceRow("Variant", AodVariant.entries, s.aodVariant, { it.label }) { v -> set { it.copy(extra = it.extra.copy(aodVariant = v)) } }
        if (s.aodVariant != AodVariant.CUSTOM) androidx.compose.material3.TextButton(onClick = {
            set { it.aodPreset().copy(extra = it.aodPreset().extra.copy(aodVariant = AodVariant.CUSTOM)) }
        }) { Text("Edit a copy of this variant") }
        Box(Modifier.fillMaxWidth(0.8f).aspectRatio(0.52f).clip(RoundedCornerShape(36.dp)).background(Color.Black).border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(36.dp))) {
            val shown = s.aodPreset()
            AodBackground(shown, app.player.state.collectAsState().value.track?.art)
            val custom = s.aodVariant == AodVariant.CUSTOM
            AodStage(shown, Modifier.fillMaxSize(), if (custom) selected else null, if (custom) ({ selected = it }) else null, if (custom) ({ kind, x, y -> item(kind) { it.copy(x = x, y = y) } }) else null, textScale = 0.7f)
        }
        val current = s.aodItems.firstOrNull { it.kind == selected } ?: defaultAodItems.first { it.kind == selected }
        Text("${selected.label}: size ${(current.scale * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
        Slider(current.scale, { v -> item(selected) { it.copy(scale = v) } }, valueRange = 0.5f..1.8f)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AodKind.entries.forEach { kind ->
                val on = s.aodItems.any { it.kind == kind && it.visible }
                FilterChip(on, { selected = kind; item(kind) { it.copy(visible = !on) } }, { Text(kind.label) })
            }
        }
        @Composable
        fun <T> pick(title: String, options: List<T>, chosen: T, label: (T) -> String, change: (T) -> Unit) {
            Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { FilterChip(it == chosen, { change(it) }, { Text(label(it)) }) }
            }
        }
        @Composable
        fun range(title: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, change: (Float) -> Unit) {
            Text("$title: $shown", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
            Slider(value, change, valueRange = range)
        }
        pick("Clock face", AodClock.entries, s.aodClock, { it.label }) { v -> set { it.copy(aodClock = v) } }
        pick("Ink colour", AodColor.entries, s.aodColor, { it.label }) { v -> set { it.copy(aodColor = v) } }
        pick("Backdrop", AodBackdrop.entries, s.aodBackdrop, { it.label }) { v -> set { it.copy(aodBackdrop = v) } }
        pick("Tap", AodTap.entries, s.aodTap, { it.label }) { v -> set { it.copy(aodTap = v) } }
        pick("Double tap", AodTap.entries, s.aodDoubleTap, { it.label }) { v -> set { it.copy(aodDoubleTap = v) } }
        pick("Long press", AodTap.entries, s.aodLongPress, { it.label }) { v -> set { it.copy(aodLongPress = v) } }
        range("Content strength", s.aodBrightness, 0.2f..1f, "${(s.aodBrightness * 100).toInt()}%") { v -> set { it.copy(aodBrightness = v) } }
        range("Screen brightness", s.aodScreenBrightness, 0.01f..1f, "${(s.aodScreenBrightness * 100).toInt()}%") { v -> set { it.copy(aodScreenBrightness = v) } }
        range("Burn-in drift", s.aodShift, 4f..40f, "${s.aodShift.toInt()} dp") { v -> set { it.copy(aodShift = v) } }
        range("Go very dim after", s.aodDimAfter.toFloat(), 0f..60f, if (s.aodDimAfter == 0) "Never" else "${s.aodDimAfter} min") { v -> set { it.copy(aodDimAfter = v.toInt()) } }
        range("Close when paused for", s.aodExitOnPause.toFloat(), 0f..30f, if (s.aodExitOnPause == 0) "Never" else "${s.aodExitOnPause} min") { v -> set { it.copy(aodExitOnPause = v.toInt()) } }
        SwitchRow("24 hour clock", null, s.aod24h) { v -> set { it.copy(aod24h = v) } }
        SwitchRow("Show seconds", null, s.aodSeconds) { v -> set { it.copy(aodSeconds = v) } }
        SwitchRow("Swipe to change song", null, s.aodSwipe) { v -> set { it.copy(aodSwipe = v) } }
        SwitchRow("Lock to landscape", "Desk or car dock", s.aodLandscapeLock) { v -> set { it.copy(aodLandscapeLock = v) } }
        ClickRow("Your text", s.aodText) { typing = true }
        TextButton(onClick = { set { it.copy(aodItems = defaultAodItems) } }) { Text("Reset positions") }
        Button(onClick = { app.navigate("ambient") }, Modifier.fillMaxWidth()) { Text("Start now") }
    }
}
