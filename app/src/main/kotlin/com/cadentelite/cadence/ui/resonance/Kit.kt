package com.cadentelite.cadence.ui.resonance

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cadentelite.cadence.resonance.User
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.emoji.Emoji
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Oversized, tightly tracked headings: the voice of the 1.00 design. */
@Composable
fun display(size: Int): TextStyle = MaterialTheme.typography.displayLarge.copy(
    fontSize = size.sp, lineHeight = (size * 1.0f).sp, fontWeight = FontWeight.Black, letterSpacing = (-0.045).em,
)

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.22.em), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Presses sink in and spring back. */
@Composable
fun Modifier.springClick(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(source, null, onClick = onClick)
}

@Composable
fun Card(modifier: Modifier = Modifier, strong: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .then(if (onClick != null) Modifier.springClick(onClick) else Modifier)
            .clip(RoundedCornerShape(34.dp))
            .background(if (strong) colors.onSurface else colors.surfaceContainer)
            .padding(22.dp),
        content = content,
    )
}

@Composable
fun Pill(text: String, filled: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.springClick(onClick).clip(CircleShape).background(if (filled) colors.primary else colors.surfaceContainerHigh).padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (filled) colors.onPrimary else colors.onSurface) }
}

@Composable
fun <T> Pills(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option -> Pill(label(option), option == selected) { onPick(option) } }
    }
}

@Composable
fun Avatar(user: User?, size: Dp = 44.dp) {
    Box(Modifier.size(size)) {
        Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            val avatar = user?.avatar.orEmpty()
            when {
                avatar.startsWith("https://") -> AsyncImage(avatar, null, Modifier.size(size))
                avatar.startsWith(":cd_") -> Emoji(avatar, size * 0.8f, animate = false)
                else -> Text((user?.name ?: "?").take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (user?.online == true) {
            Box(Modifier.size(size * 0.3f).align(Alignment.BottomEnd).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp)) {
                Box(Modifier.size(size * 0.3f).clip(CircleShape).background(androidx.compose.ui.graphics.Color(0xFF3DDC84)))
            }
        }
    }
}

fun roleBadge(role: String): String = when (role) {
    "owner" -> "Owner"
    "admin" -> "Admin"
    "moderator" -> "Mod"
    "contributor" -> "Contributor"
    else -> ""
}

@Composable
fun NameLine(user: User, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(user.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        if (user.role == "owner") Emoji(":cd_crown:", 16.dp)
        if (user.role == "contributor") Emoji(":cd_gem:", 15.dp)
        val badge = roleBadge(user.role)
        if (badge.isNotEmpty()) Text(badge.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Runs a server action and says what went wrong in plain words. */
@Composable
fun rememberAct(): (suspend () -> Unit) -> Unit {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    return remember {
        { job ->
            scope.launch {
                try {
                    job()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    app.toast(e.message ?: "Something went wrong")
                }
            }
            Unit
        }
    }
}
