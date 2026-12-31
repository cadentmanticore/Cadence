package com.cadentelite.cadence.ui.emoji

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Tabs, search by name, and the ones you used this session first. */
private val recents = ArrayDeque<String>()

fun searchEmoji(query: String): List<String> {
    val q = query.trim().lowercase()
    return cadenceEmoji.filter { q in it.removePrefix(":cd_").removeSuffix(":") }
}

@Composable
fun EmojiPicker(animate: Boolean, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val tabs = remember { (if (recents.isEmpty()) emptyList() else listOf("Recent" to recents.toList())) + emojiPacks }
    val shown = if (query.isBlank()) tabs[tab.coerceIn(0, tabs.lastIndex)].second else searchEmoji(query)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, (name, _) -> FilterChip(i == tab && query.isBlank(), { tab = i; query = "" }, { Text(name) }) }
        }
        OutlinedTextField(query, { query = it.take(20) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), placeholder = { Text("Search emoji") }, singleLine = true)
        LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.fillMaxWidth().height(180.dp).padding(horizontal = 8.dp)) {
            items(shown, key = { it }) { code ->
                Box(Modifier.size(48.dp).clickable { recents.remove(code); recents.addFirst(code); while (recents.size > 24) recents.removeLast(); onPick(code) }, contentAlignment = Alignment.Center) {
                    // Still frames in the grid keep scrolling smooth; the chat shows them moving.
                    Emoji(code, 36.dp, animate && shown.size <= 32)
                }
            }
        }
    }
}

/** A large emoji that bounces and throws a burst of sparks when tapped, like a sticker. */
@Composable
fun BigEmoji(code: String, size: Dp, animate: Boolean) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val burst = remember { Animatable(1f) }
    Box(
        Modifier.size(size).clickable {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(700)) }
        },
        contentAlignment = Alignment.Center,
    ) {
        val t = burst.value
        if (t < 1f) Canvas(Modifier.size(size)) {
            val center = Offset(this.size.width / 2, this.size.height / 2)
            repeat(10) { i ->
                val angle = i * 2 * PI / 10
                val reach = this.size.width * (0.35f + 0.55f * t)
                drawCircle(androidx.compose.ui.graphics.Color.hsl(i * 36f, 0.9f, 0.62f, 1f - t), 4.dp.toPx() * (1f - t * 0.5f), center + Offset((cos(angle) * reach).toFloat(), (sin(angle) * reach).toFloat()))
            }
        }
        Emoji(code, size, animate, Modifier.scale(1f + 0.28f * sin(t * PI).toFloat()))
    }
}
