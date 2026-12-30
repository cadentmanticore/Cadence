package com.cadentelite.cadence.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.data.LyricsEntity
import com.cadentelite.cadence.lyrics.Line
import com.cadentelite.cadence.lyrics.LyricsFormat
import com.cadentelite.cadence.lyrics.Word
import com.cadentelite.cadence.settings.LyricsAlign
import com.cadentelite.cadence.settings.LyricsAnim
import com.cadentelite.cadence.settings.LyricsColor
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun SyncedLyrics(entity: LyricsEntity) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val lines = remember(entity.synced) { LyricsFormat.parse(entity.synced.orEmpty()) }

    // A per frame clock. Only draw and layer blocks read it for words, so frames stay cheap.
    val position = remember { mutableLongStateOf(app.player.position) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { }
            position.longValue = app.player.position
        }
    }
    val active by remember(lines, entity.offsetMs, settings.lyricsLeadMs) {
        derivedStateOf { lines.indexOfLast { it.startMs <= position.longValue + entity.offsetMs + settings.lyricsLeadMs } }
    }

    var extra by remember(entity.synced, settings.translate, settings.translateTo, settings.romanize) { mutableStateOf<List<String?>?>(null) }
    LaunchedEffect(entity.synced, settings.translate, settings.translateTo, settings.romanize) {
        val roman = if (settings.romanize) lines.map { app.graph.lyrics.romanize(it.text) } else null
        val translated = if (settings.translate) app.graph.lyrics.translate(lines.map { it.text }, settings) else null
        extra = lines.indices.map { i ->
            listOfNotNull(roman?.getOrNull(i), translated?.getOrNull(i)?.takeIf { it != lines[i].text && it != "-" })
                .joinToString("\n").ifBlank { null }
        }
    }

    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var holdUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) { if (!dragged) holdUntil = System.currentTimeMillis() + 2500 }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight
        val anchor = settings.lyricsAnchor.coerceIn(0.1f, 0.6f)
        LaunchedEffect(active) {
            if (active < 0 || dragged || System.currentTimeMillis() <= holdUntil) return@LaunchedEffect
            val target = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == active }
            if (target == null) {
                list.animateScrollToItem(active, -(height * anchor).toInt() + list.layoutInfo.beforeContentPadding)
            } else {
                // A spring with a little give carries the next line into place.
                val wanted = height * anchor - list.layoutInfo.beforeContentPadding
                val calm = settings.lyricsAnim == LyricsAnim.CLASSIC
                list.animateScrollBy(
                    target.offset - wanted,
                    spring(dampingRatio = if (calm) 1f else 0.82f, stiffness = 110f * settings.lyricsScrollSpeed),
                )
            }
        }
        LazyColumn(state = list, contentPadding = PaddingValues(horizontal = 24.dp, vertical = maxHeight * anchor)) {
            itemsIndexed(lines) { index, line ->
                LyricLine(
                    line = line,
                    index = index,
                    on = index == active,
                    past = index < active,
                    distance = if (active < 0) 1 else abs(index - active),
                    scrolling = dragged,
                    extra = extra?.getOrNull(index),
                    clock = { position.longValue + entity.offsetMs },
                    onClick = { app.player.seekTo(line.startMs - entity.offsetMs) },
                )
            }
        }
    }
}

@Composable
private fun LyricLine(
    line: Line,
    index: Int,
    on: Boolean,
    past: Boolean,
    distance: Int,
    scrolling: Boolean,
    extra: String?,
    clock: () -> Long,
    onClick: () -> Unit,
) {
    val settings = LocalSettings.current
    val anim = settings.lyricsAnim
    val still = anim == LyricsAnim.CLASSIC
    val align = if (line.second && settings.lyricsAlign == LyricsAlign.LEFT) LyricsAlign.RIGHT else settings.lyricsAlign
    val textAlign = when (align) {
        LyricsAlign.LEFT -> TextAlign.Start
        LyricsAlign.CENTER -> TextAlign.Center
        LyricsAlign.RIGHT -> TextAlign.End
    }
    val dim = settings.lyricsDim
    val alpha by animateFloatAsState(if (on) 1f else (dim + 0.2f - distance * 0.05f).coerceIn(dim * 0.6f, 1f), label = "alpha")
    val focus by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 220f), label = "focus")
    val lit = when (settings.lyricsColor) {
        LyricsColor.WHITE -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.primary
    }
    val color by animateColorAsState(if (on) lit else MaterialTheme.colorScheme.onSurface, label = "color")
    val blur = if (settings.lyricsBlurAmount > 0f && settings.lyricsBlur && !on && !scrolling && Build.VERSION.SDK_INT >= 31) {
        (distance.coerceAtMost(4) * settings.lyricsBlurAmount).dp
    } else {
        0.dp
    }
    val gradient = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
    val style = TextStyle(
        fontSize = settings.lyricsSize.sp,
        lineHeight = (settings.lyricsSize * settings.lyricsSpacing).sp,
        fontWeight = FontWeight(settings.lyricsWeight.coerceIn(300, 900)),
        fontFamily = if (settings.lyricsFontSeparate) fontFamilyFor(settings.lyricsFont) else MaterialTheme.typography.titleMedium.fontFamily,
        letterSpacing = (-0.018).em,
    )
    val pivot = TransformOrigin(if (align == LyricsAlign.LEFT) 0f else if (align == LyricsAlign.RIGHT) 1f else 0.5f, 0.5f)
    Column(
        Modifier.fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = settings.lyricsGap.dp)
            .lyricsEntrance(index, on)
            .graphicsLayer {
                // Inactive lines sit slightly smaller so the active one can grow without reflowing.
                val big = settings.lyricsActiveScale
                val scale = if (still) 1f else (1f + (big - 1f) * focus) / big
                scaleX = scale
                scaleY = scale
                transformOrigin = pivot
                if (anim == LyricsAnim.SLIDE) translationX = (1f - focus) * -14.dp.toPx()
            }
            .then(if (blur > 0.dp) Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded) else Modifier),
    ) {
        if (on && settings.wordByWord && line.words.isNotEmpty()) {
            Words(line, clock, style, align, anim, lit, settings.lyricsColor == LyricsColor.GRADIENT)
        } else {
            val glow = on && anim == LyricsAnim.GLOW
            Text(
                line.text.ifBlank { "• • •" },
                Modifier.fillMaxWidth(),
                color = if (on && settings.lyricsColor == LyricsColor.GRADIENT) Color.Unspecified else color.copy(alpha = if (past && !on) alpha * 0.85f else alpha),
                style = style.copy(
                    brush = if (on && settings.lyricsColor == LyricsColor.GRADIENT) gradient else null,
                    shadow = if (glow) Shadow(lit.copy(alpha = settings.lyricsGlow), Offset.Zero, 36f) else null,
                ),
                textAlign = textAlign,
            )
        }
        extra?.let {
            Text(
                it, Modifier.fillMaxWidth(), textAlign = textAlign, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.75f),
            )
        }
    }
}

@Composable
private fun Words(line: Line, clock: () -> Long, style: TextStyle, align: LyricsAlign, anim: LyricsAnim, lit: Color, gradient: Boolean) {
    val arrangement = when (align) {
        LyricsAlign.LEFT -> Arrangement.Start
        LyricsAlign.CENTER -> Arrangement.Center
        LyricsAlign.RIGHT -> Arrangement.End
    }
    // Syllables without a space between them belong to one unbreakable word.
    val groups = remember(line) {
        val out = ArrayList<MutableList<Word>>()
        var open = false
        line.words.forEach {
            if (open) out.last().add(it) else out.add(mutableListOf(it))
            open = !it.text.endsWith(" ")
        }
        out
    }
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = LocalSettings.current.lyricsDim)
    val second = MaterialTheme.colorScheme.tertiary
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = arrangement) {
        var index = 0
        groups.forEach { group ->
            Row(verticalAlignment = Alignment.Bottom) {
                group.forEach { word ->
                    SungWord(word, index++, clock, style, anim, lit, if (gradient) second else lit, dim)
                }
            }
        }
    }
}

@Composable
private fun SungWord(word: Word, index: Int, clock: () -> Long, style: TextStyle, anim: LyricsAnim, lit: Color, litEnd: Color, dim: Color) {
    val glowAmount = LocalSettings.current.lyricsGlow
    fun progress(): Float = ((clock() - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(
        Modifier.graphicsLayer {
            val p = progress()
            val arc = sin(p * Math.PI).toFloat()
            when (anim) {
                LyricsAnim.APPLE -> {
                    translationY = -2.5.dp.toPx() * (1f - (1f - p) * (1f - p))
                    if (word.endMs - word.startMs > 900) {
                        scaleX = 1f + 0.06f * arc
                        scaleY = 1f + 0.06f * arc
                    }
                }
                LyricsAnim.BOUNCE -> translationY = -7.dp.toPx() * arc
                LyricsAnim.ZOOM -> {
                    scaleX = 1f + 0.16f * arc
                    scaleY = 1f + 0.16f * arc
                }
                LyricsAnim.SLIDE -> translationX = -6.dp.toPx() * arc
                LyricsAnim.WAVE -> translationY = 3.dp.toPx() * sin(clock() / 170f - index * 0.8f)
                else -> Unit
            }
        },
    ) {
        Text(word.text, style = style.copy(color = dim))
        // The lit copy is revealed through a soft-edged mask that follows the singer.
        Text(
            word.text,
            Modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                val p = progress()
                alpha = when (anim) {
                    LyricsAnim.FADE -> p
                    LyricsAnim.CLASSIC -> if (p > 0f) 1f else 0f
                    else -> 1f
                }
            }.drawWithContent {
                drawContent()
                if (anim != LyricsAnim.FADE && anim != LyricsAnim.CLASSIC) {
                    val p = progress()
                    val soft = if (anim == LyricsAnim.FLOW) 0.6f else 0.18f
                    val edge = -soft + p * (1f + soft)
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(Color.Black, Color.Transparent),
                            startX = size.width * edge, endX = size.width * (edge + soft) + 0.5f,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
            style = style.copy(brush = Brush.horizontalGradient(listOf(lit, litEnd))),
        )
        if (anim == LyricsAnim.GLOW) {
            Text(
                word.text,
                Modifier.graphicsLayer { alpha = sin(progress() * Math.PI).toFloat() * glowAmount },
                style = style.copy(color = lit, shadow = Shadow(lit, Offset.Zero, 34f)),
            )
        }
    }
}
