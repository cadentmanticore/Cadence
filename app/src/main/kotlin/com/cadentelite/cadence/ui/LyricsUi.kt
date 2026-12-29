package com.cadentelite.cadence.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.data.LyricsEntity
import com.cadentelite.cadence.lyrics.Line
import com.cadentelite.cadence.lyrics.LyricsFormat
import com.cadentelite.cadence.lyrics.Word
import com.cadentelite.cadence.settings.LyricsAlign
import com.cadentelite.cadence.settings.WordStyle
import kotlin.math.abs

@Composable
fun SyncedLyrics(entity: LyricsEntity) {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val lines = remember(entity.synced) { LyricsFormat.parse(entity.synced.orEmpty()) }

    // Word highlighting needs a per frame clock, smoothed between player position reads.
    var position by remember { mutableLongStateOf(app.player.position) }
    LaunchedEffect(Unit) {
        while (true) {
            androidx.compose.runtime.withFrameMillis { }
            position = app.player.position
        }
    }
    val active by remember(lines, entity.offsetMs) {
        androidx.compose.runtime.derivedStateOf { lines.indexOfLast { it.startMs <= position + entity.offsetMs + 150 } }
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
        val lead = constraints.maxHeight / 3
        LaunchedEffect(active) {
            if (active >= 0 && !dragged && System.currentTimeMillis() > holdUntil) list.animateScrollToItem(active, -lead)
        }
        LazyColumn(state = list, contentPadding = PaddingValues(horizontal = 24.dp, vertical = maxHeight / 3)) {
            itemsIndexed(lines) { index, line ->
                val on = index == active
                val distance = if (active < 0) 1 else abs(index - active)
                val alpha by animateFloatAsState(if (on) 1f else (0.55f - distance * 0.06f).coerceAtLeast(0.22f), label = "a")
                val color by animateColorAsState(
                    if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, label = "c",
                )
                val blur = if (settings.lyricsBlur && !on && !dragged && Build.VERSION.SDK_INT >= 31) (distance.coerceAtMost(4) * 0.8f).dp else 0.dp
                val align = when {
                    line.second && settings.lyricsAlign == LyricsAlign.LEFT -> LyricsAlign.RIGHT
                    else -> settings.lyricsAlign
                }
                val textAlign = when (align) {
                    LyricsAlign.LEFT -> TextAlign.Start
                    LyricsAlign.CENTER -> TextAlign.Center
                    LyricsAlign.RIGHT -> TextAlign.End
                }
                val style = TextStyle(
                    fontSize = settings.lyricsSize.sp, lineHeight = (settings.lyricsSize * 1.25f).sp,
                    fontWeight = FontWeight.Bold, fontFamily = MaterialTheme.typography.titleMedium.fontFamily,
                )
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { app.player.seekTo(line.startMs - entity.offsetMs) }
                        .padding(vertical = 8.dp)
                        .then(if (blur > 0.dp) Modifier.blur(blur) else Modifier),
                ) {
                    if (on && settings.wordByWord && line.words.isNotEmpty() && settings.wordStyle != WordStyle.LINE) {
                        Words(line, { position + entity.offsetMs }, style, align, settings.wordStyle)
                    } else {
                        Text(
                            line.text.ifBlank { "• • •" }, Modifier.fillMaxWidth(),
                            color = color.copy(alpha = alpha), style = style, textAlign = textAlign,
                        )
                    }
                    extra?.getOrNull(index)?.let {
                        Text(
                            it, Modifier.fillMaxWidth(), textAlign = textAlign, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.8f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Words(line: Line, clock: () -> Long, style: TextStyle, align: LyricsAlign, mode: WordStyle) {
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
    val lit = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    // Read the frame clock here so only the line being sung redraws each frame.
    val now = clock()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = arrangement) {
        groups.forEach { group ->
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Bottom) {
                group.forEach { word ->
                    val progress = ((now - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                    val singing = progress > 0f && progress < 1f
                    var lift: Dp = 0.dp
                    val wordStyle = when (mode) {
                        WordStyle.FILL -> when {
                            progress >= 1f -> style.copy(color = lit)
                            progress <= 0f -> style.copy(color = dim)
                            else -> style.copy(
                                brush = Brush.horizontalGradient(
                                    0f to lit, progress to lit, (progress + 0.001f).coerceAtMost(1f) to dim, 1f to dim,
                                ),
                            )
                        }
                        WordStyle.GLOW -> style.copy(
                            color = if (progress > 0f) lit else dim,
                            shadow = if (singing) Shadow(lit, Offset.Zero, 28f) else null,
                        )
                        WordStyle.BOUNCE -> {
                            if (singing) lift = (-5 * kotlin.math.sin(progress * Math.PI).toFloat()).dp
                            style.copy(color = if (progress > 0f) lit else dim)
                        }
                        else -> style.copy(color = if (singing) MaterialTheme.colorScheme.tertiary else if (progress >= 1f) lit else dim)
                    }
                    Text(word.text, Modifier.offset(y = lift), style = wordStyle)
                }
            }
        }
    }
}
