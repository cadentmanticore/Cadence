package com.cadentelite.cadence.ui.emoji

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Tabs, search by name, and the ones you used this session first. */
private val recents = ArrayDeque<String>()

fun searchEmoji(query: String): List<String> {
    val q = query.trim().lowercase()
    return cadenceEmoji.filter { q in it.removePrefix(":cd_").removeSuffix(":") }
}

@Composable
fun EmojiPicker(animate: Boolean, modifier: Modifier = Modifier, leadMs: Long = 0L, onPick: (String) -> Unit) {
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
                // Still frames in the grid keep scrolling smooth; the chat shows them moving.
                TapEmoji(code, 36.dp, animate && shown.size <= 32, Modifier.size(48.dp), leadMs) {
                    recents.remove(code); recents.addFirst(code); while (recents.size > 24) recents.removeLast(); onPick(code)
                }
            }
        }
    }
}

/** A large sticker-like emoji: tap it and it pops, wobbles and throws sparks. */
@Composable
fun BigEmoji(code: String, size: Dp, animate: Boolean) {
    TapEmoji(code, size, animate, Modifier.size(size)) {}
}
