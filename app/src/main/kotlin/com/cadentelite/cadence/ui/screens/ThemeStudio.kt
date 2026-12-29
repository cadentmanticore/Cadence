package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.CustomTheme
import com.cadentelite.cadence.ui.ColorPicker
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import kotlin.math.roundToInt

private enum class Part(val label: String) { BACKGROUND("Background"), SURFACE("Cards"), ACCENT("Accent"), ACCENT2("Second accent"), TEXT("Text"), PILL("Player pill") }

private fun CustomTheme.get(part: Part) = when (part) {
    Part.BACKGROUND -> background
    Part.SURFACE -> surface
    Part.ACCENT -> accent
    Part.ACCENT2 -> accent2
    Part.TEXT -> text
    Part.PILL -> pill
}

private fun CustomTheme.with(part: Part, color: Long) = when (part) {
    Part.BACKGROUND -> copy(background = color)
    Part.SURFACE -> copy(surface = color)
    Part.ACCENT -> copy(accent = color)
    Part.ACCENT2 -> copy(accent2 = color)
    Part.TEXT -> copy(text = color)
    Part.PILL -> copy(pill = color)
}

private val tray: List<Long> = listOf(
    0xFF000000, 0xFF0D1117, 0xFF101014, 0xFF14213D, 0xFF0F2A27, 0xFF231A2E, 0xFF2B1215, 0xFF2A2118, 0xFF37474F, 0xFFF5F1E8,
    0xFFFFFFFF, 0xFFEF5350, 0xFFFF7043, 0xFFFFB300, 0xFFFFEE58, 0xFF9CCC65, 0xFF26A69A, 0xFF29B6F6, 0xFF42A5F5, 0xFF5C6BC0,
    0xFF7E57C2, 0xFFAB47BC, 0xFFEC407A, 0xFFFFC1D9, 0xFFB2EBF2, 0xFFC5E1A5,
)

private val starters = listOf(
    CustomTheme("s1", "Midnight", 0xFF0B0E17, 0xFF171C2B, 0xFF7C9CFF, 0xFFFF8AB3, 0xFFF2F4FF, 0xFF1F2740),
    CustomTheme("s2", "Ember", 0xFF120B09, 0xFF22140F, 0xFFFF7A45, 0xFFFFC857, 0xFFFFF3EC, 0xFF33201A),
    CustomTheme("s3", "Moss", 0xFF0B120E, 0xFF142019, 0xFF7BD88F, 0xFFE6D67A, 0xFFEFF8F0, 0xFF1D2F23),
    CustomTheme("s4", "Paper", 0xFFF7F3EC, 0xFFFFFFFF, 0xFF8C4A2F, 0xFF2F6F6A, 0xFF221D18, 0xFFEDE5D8),
)

/** Build a theme by dragging colors onto a preview of the app. */
@Composable
fun ThemeStudio() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val editing = settings.customThemes.firstOrNull { "custom:${it.id}" == settings.paletteId }
    var draft by remember { mutableStateOf(editing ?: CustomTheme("t${System.currentTimeMillis()}", "My theme ${settings.customThemes.size + 1}")) }
    var selected by remember { mutableStateOf(Part.ACCENT) }
    var held by remember { mutableStateOf<Long?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val areas = remember { HashMap<Part, Rect>() }
    // The smallest area under the finger wins, so buttons sit above cards above the background.
    fun under(at: Offset) = areas.entries.filter { it.value.contains(at) }.minByOrNull { it.value.width * it.value.height }?.key
    val hovering = if (held != null) under(finger) else null

    fun Modifier.target(part: Part, shape: androidx.compose.ui.graphics.Shape) = this
        .onGloballyPositioned { areas[part] = it.boundsInRoot() }
        .then(if (hovering == part || (held == null && selected == part)) Modifier.border(2.dp, Color(draft.accent2), shape) else Modifier)
        .clickable { selected = part }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Theme studio", style = MaterialTheme.typography.titleLarge)
            }
            // The preview stays on screen while the colors below scroll.
            val card = RoundedCornerShape(22.dp)
            Column(
                Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(card).background(Color(draft.background))
                    .target(Part.BACKGROUND, card).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val ink = Color(draft.text)
                Text("Good evening", color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.target(Part.TEXT, RoundedCornerShape(6.dp)))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(draft.surface)).target(Part.SURFACE, RoundedCornerShape(16.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(draft.accent), Color(draft.accent2)))).target(Part.ACCENT2, RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("Song title", color = ink)
                        Text("Artist", color = ink.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall)
                    }
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(draft.accent)).target(Part.ACCENT, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color(draft.background))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(Color(draft.pill)).target(Part.PILL, CircleShape).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(draft.accent2)))
                    Text("Now playing", Modifier.weight(1f).padding(start = 10.dp), color = ink)
                    Icon(Icons.Rounded.PlayArrow, null, tint = ink)
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = LocalBottomSpace.current + 24.dp)) {
                Text("Drag a color onto the preview, or tap a part and fine tune it.", Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tray.forEach { color ->
                        val current by rememberUpdatedState(color)
                        var at = remember { Offset.Zero }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Color(color)).border(1.dp, Color.Gray, CircleShape)
                                .onGloballyPositioned { at = it.positionInRoot() }
                                .pointerInput(Unit) { detectTapGestures { draft = draft.with(selected, current) } }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { held = current; finger = at + it },
                                        onDragEnd = {
                                            under(finger)?.let { part -> draft = draft.with(part, current); selected = part }
                                            held = null
                                        },
                                        onDragCancel = { held = null },
                                    ) { change, amount ->
                                        change.consume()
                                        finger += amount
                                    }
                                },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Part.entries.forEach { FilterChip(selected == it, { selected = it }, { Text(it.label) }) }
                }
                ColorPicker(Color(draft.get(selected)), Modifier.padding(vertical = 12.dp)) { draft = draft.with(selected, it) }
                Text("Start from", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    starters.forEach { s -> FilterChip(false, { draft = s.copy(id = draft.id, name = draft.name) }, { Text(s.name) }) }
                }
                OutlinedTextField(draft.name, { draft = draft.copy(name = it.take(24)) }, Modifier.fillMaxWidth().padding(vertical = 10.dp), label = { Text("Name") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        app.graph.settings.update { s ->
                            s.copy(customThemes = s.customThemes.filterNot { it.id == draft.id } + draft, paletteId = "custom:${draft.id}")
                        }
                        app.toast("Theme saved and applied")
                    }) { Text("Save and apply") }
                    IconButton(onClick = { draft = CustomTheme("t${System.currentTimeMillis()}", "My theme ${settings.customThemes.size + 1}") }) { Icon(Icons.Rounded.Add, "New theme") }
                    if (settings.customThemes.any { it.id == draft.id }) IconButton(onClick = {
                        app.graph.settings.update { s -> s.copy(customThemes = s.customThemes.filterNot { it.id == draft.id }, paletteId = "dynamic") }
                        app.back()
                    }) { Icon(Icons.Rounded.Delete, "Delete theme") }
                }
            }
        }
        held?.let { color ->
            Box(
                Modifier.offset { IntOffset((finger.x - origin.x).roundToInt() - 28.dp.roundToPx(), (finger.y - origin.y).roundToInt() - 70.dp.roundToPx()) }
                    .size(56.dp).clip(CircleShape).background(Color(color)).border(3.dp, Color.White, CircleShape),
            )
        }
    }
}
