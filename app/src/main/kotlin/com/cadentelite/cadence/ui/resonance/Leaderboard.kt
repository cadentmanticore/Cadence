package com.cadentelite.cadence.ui.resonance

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.resonance.Board
import com.cadentelite.cadence.resonance.BoardRow
import com.cadentelite.cadence.ui.ErrorState
import com.cadentelite.cadence.ui.Load
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.Skeleton
import com.cadentelite.cadence.ui.emoji.Emoji
import com.cadentelite.cadence.ui.rememberLoad

private val METRICS = listOf("listening" to "Listening", "tracks" to "Songs", "streak" to "Streak", "messages" to "Chatter", "reactions" to "Loved", "hosted" to "Hosts")
private val PERIODS = listOf("day" to "Today", "week" to "Week", "month" to "Month", "all" to "All time")

private fun show(metric: String, value: Long) = when (metric) {
    "listening" -> if (value >= 3600) "${value / 3600}h ${value % 3600 / 60}m" else "${value / 60}m"
    "streak" -> "$value d"
    else -> "$value"
}

/** Full screen leaderboard: choose what is ranked and over which time. */
@Composable
fun LeaderboardScreen() {
    val app = LocalApp.current
    var metric by rememberSaveable { mutableStateOf("listening") }
    var period by rememberSaveable { mutableStateOf("week") }
    val (state, retry) = rememberLoad("$metric $period") { app.graph.api.get<Board>("leaderboard?metric=$metric&period=$period") }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                Eyebrow("Cadence community")
                Text(METRICS.first { it.first == metric }.second, style = display(64))
                Text("Leaderboard · ${PERIODS.first { it.first == period }.second}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Pills(METRICS.map { it.first }, metric, { key -> METRICS.first { it.first == key }.second }) { metric = it } }
        if (metric != "streak") item { Pills(PERIODS.map { it.first }, period, { key -> PERIODS.first { it.first == key }.second }) { period = it } }
        when (state) {
            Load.Loading -> item { Skeleton() }
            is Load.Failed -> item { ErrorState(state.message, retry) }
            is Load.Ready -> {
                val board = state.value
                if (board.top.isEmpty()) item { Card { Text("Nobody is on this board yet. Press play.") } }
                else item { Podium(board.top.take(3), metric) }
                items(board.top.drop(3), key = { it.user.id }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("${row.rank}", style = display(26), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Avatar(row.user)
                        NameLine(row.user, Modifier.weight(1f))
                        Text(show(metric, row.value), style = MaterialTheme.typography.titleLarge)
                    }
                }
                board.me?.let { mine ->
                    item {
                        Card(strong = true) {
                            Text("You are #${mine.rank}", style = display(36), color = MaterialTheme.colorScheme.surface)
                            Text(show(metric, mine.value), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.surface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Podium(top: List<BoardRow>, metric: String) {
    var shown by remember(top) { mutableStateOf(false) }
    LaunchedEffect(top) { shown = true }
    val grow by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 120f), label = "podium")
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        listOf(1, 0, 2).forEach { index ->
            val row = top.getOrNull(index)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (row != null) {
                    if (index == 0) Emoji(":cd_crown:", 42.dp)
                    Avatar(row.user, if (index == 0) 76.dp else 56.dp)
                    Text(row.user.name, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                    Text(show(metric, row.value), style = MaterialTheme.typography.titleMedium)
                    val height = listOf(150, 112, 84)[index]
                    Box(
                        Modifier.fillMaxWidth().height((height * grow).coerceAtLeast(1f).dp).clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                            .background(if (index == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Text("${index + 1}", Modifier.padding(top = 8.dp), style = display(44), textAlign = TextAlign.Center, color = if (index == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface)
                    }
                } else {
                    Box(Modifier.clip(CircleShape))
                }
            }
        }
    }
}
