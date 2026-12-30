package com.cadentelite.cadence.ui.screens

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import com.cadentelite.cadence.settings.CustomWidget
import com.cadentelite.cadence.settings.WidgetElement
import com.cadentelite.cadence.settings.WidgetFill
import com.cadentelite.cadence.settings.WidgetPart
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.TextPrompt
import com.cadentelite.cadence.widget.CustomWidgetPainter
import com.cadentelite.cadence.widget.CustomWidgetProvider
import com.cadentelite.cadence.widget.WidgetPinned
import com.cadentelite.cadence.widget.WidgetState
import com.cadentelite.cadence.widget.Widgets

private val swatches = listOf(
    0xFFFFFFFF, 0xFF101014, 0xFF9DB4FF, 0xFF5B3FD1, 0xFFFF8AB3, 0xFFE5484D, 0xFFFFB224, 0xFF46A758, 0xFF12A594, 0xFF0091FF, 0xFF6E5846, 0xFFF4E9DC,
)

private val templates: List<CustomWidget> = listOf(
    CustomWidget("", "Player card"),
    CustomWidget(
        "", "Big clock", WidgetFill.ARTWORK, elements = listOf(
            WidgetElement(WidgetPart.CLOCK, 0.5f, 0.3f, 0.44f), WidgetElement(WidgetPart.DATE, 0.5f, 0.6f, 0.13f),
            WidgetElement(WidgetPart.TITLE, 0.5f, 0.8f, 0.12f), WidgetElement(WidgetPart.PLAY, 0.9f, 0.8f, 0.24f),
        ),
    ),
    CustomWidget(
        "", "Controls bar", WidgetFill.GRADIENT, corner = 0.5f, elements = listOf(
            WidgetElement(WidgetPart.LOGO, 0.1f, 0.5f, 0.5f), WidgetElement(WidgetPart.LIKE, 0.28f, 0.5f, 0.3f),
            WidgetElement(WidgetPart.PREVIOUS, 0.45f, 0.5f, 0.34f), WidgetElement(WidgetPart.PLAY, 0.6f, 0.5f, 0.6f),
            WidgetElement(WidgetPart.NEXT, 0.75f, 0.5f, 0.34f), WidgetElement(WidgetPart.SHUFFLE, 0.9f, 0.5f, 0.3f),
        ),
    ),
)

/** Make your own home screen widget: drag every piece where you want it. */
@Composable
fun WidgetStudio() {
    val app = LocalApp.current
    val context = LocalContext.current
    val settings = LocalSettings.current
    val player by app.graph.player.state.collectAsState()
    var editingId by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<WidgetPart?>(null) }
    var naming by remember { mutableStateOf(false) }
    var art by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(player.track?.art) {
        val url = player.track?.art ?: return@LaunchedEffect
        val result = context.imageLoader.execute(ImageRequest.Builder(context).data(url).size(384).allowHardware(false).build())
        art = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
    }
    val design = settings.customWidgets.firstOrNull { it.id == editingId } ?: settings.customWidgets.firstOrNull()

    fun save(next: CustomWidget) {
        app.graph.settings.update { s -> s.copy(extra = s.extra.copy(customWidgets = s.customWidgets.map { if (it.id == next.id) next else it })) }
    }
    fun create(template: CustomWidget) {
        val made = template.copy(id = "w" + System.currentTimeMillis(), name = "${template.name} ${settings.customWidgets.size + 1}")
        app.graph.settings.update { it.copy(extra = it.extra.copy(customWidgets = it.customWidgets + made)) }
        editingId = made.id
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, LocalBottomSpace.current + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row {
                IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Widget studio", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Text("Start a new design", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                templates.forEach { t -> OutlinedButton(onClick = { create(t) }) { Text(t.name) } }
                OutlinedButton(onClick = { create(CustomWidget("", "Blank", elements = emptyList())) }) { Text("Blank") }
            }
        }
        if (design == null) return@LazyColumn
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.customWidgets.forEach { w -> FilterChip(w.id == design.id, { editingId = w.id }, { Text(w.name) }) }
            }
        }
        item {
            val preview = remember(design, player, art, settings.widgetFont) {
                CustomWidgetPainter.paint(context, design, WidgetState(player.track, player.isPlaying), art, 840, 420).asImageBitmap()
            }
            Text("Drag pieces to move them", style = MaterialTheme.typography.bodySmall)
            Box(Modifier.fillMaxWidth().aspectRatio(2f).clip(MaterialTheme.shapes.medium).background(Color(0xFF3A3A44))) {
                var working by remember(design.id) { mutableStateOf(design) }
                if (working.elements.size != design.elements.size || working != design && selected == null) working = design
                Image(
                    preview, "Widget preview",
                    Modifier.fillMaxSize().pointerInput(design.id, design.elements.size) {
                        detectDragGestures(
                            onDragStart = { at ->
                                val current = app.graph.settings.value.customWidgets.firstOrNull { it.id == design.id } ?: design
                                working = current
                                selected = current.elements.minByOrNull {
                                    val dx = it.x * size.width - at.x
                                    val dy = it.y * size.height - at.y
                                    dx * dx + dy * dy
                                }?.part
                            },
                        ) { change, drag ->
                            change.consume()
                            working = working.copy(
                                elements = working.elements.map {
                                    if (it.part != selected) it
                                    else it.copy(x = (it.x + drag.x / size.width).coerceIn(0.03f, 0.97f), y = (it.y + drag.y / size.height).coerceIn(0.05f, 0.95f))
                                },
                            )
                            save(working)
                        }
                    },
                )
            }
        }
        item {
            Text("Pieces", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WidgetPart.entries.forEach { part ->
                    val present = design.elements.any { it.part == part }
                    FilterChip(present, {
                        if (present && selected == part) {
                            save(design.copy(elements = design.elements.filterNot { it.part == part }))
                            selected = null
                        } else {
                            if (!present) save(design.copy(elements = design.elements + WidgetElement(part)))
                            selected = part
                        }
                    }, { Text(if (selected == part) "● ${part.label}" else part.label) })
                }
            }
            Text("Tap to add or select. Tap the selected piece again to remove it.", style = MaterialTheme.typography.bodySmall)
        }
        val element = design.elements.firstOrNull { it.part == selected }
        if (element != null) item {
            fun change(next: WidgetElement) = save(design.copy(elements = design.elements.map { if (it.part == next.part) next else it }))
            SliderRow("${element.part.label} size", element.size, 0.05f..1f, { "${(it * 100).toInt()}%" }) { change(element.copy(size = it)) }
            SliderRow("Across", element.x, 0.03f..0.97f, { "${(it * 100).toInt()}%" }) { change(element.copy(x = it)) }
            SliderRow("Down", element.y, 0.05f..0.95f, { "${(it * 100).toInt()}%" }) { change(element.copy(y = it)) }
        }
        item {
            ChoiceRow("Background", WidgetFill.entries, design.fill, { it.label }) { save(design.copy(fill = it)) }
            SliderRow("Corners", design.corner, 0f..0.5f, { "${(it * 200).toInt()}%" }) { save(design.copy(corner = it)) }
            SliderRow("Background opacity", design.opacity, 0f..1f, { "${(it * 100).toInt()}%" }) { save(design.copy(opacity = it)) }
            if (design.fill == WidgetFill.ARTWORK) SliderRow("Darken artwork", design.dim, 0f..0.9f, { "${(it * 100).toInt()}%" }) { save(design.copy(dim = it)) }
        }
        listOf<Triple<String, Long, (Long) -> CustomWidget>>(
            Triple("Background colour", design.color) { c -> design.copy(color = c) },
            Triple("Second colour", design.color2) { c -> design.copy(color2 = c) },
            Triple("Text and icons", design.ink) { c -> design.copy(ink = c) },
            Triple("Accent", design.accent) { c -> design.copy(accent = c) },
        ).forEach { (label, current, make) ->
            item {
                Text(label, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(c.toInt()))
                                .border(if (c == current) 3.dp else 1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (c == current) 1f else 0.3f), CircleShape)
                                .clickable { save(make(c)) },
                        )
                    }
                }
            }
        }
        item {
            if (naming) TextPrompt("Widget text and name", design.text, "Your words", onDismiss = { naming = false }) { value ->
                if (value.isNotBlank()) save(design.copy(text = value, name = value.take(24)))
            }
            ClickRow("Your text and design name", design.text) { naming = true }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val manager = AppWidgetManager.getInstance(context)
                    if (manager.isRequestPinAppWidgetSupported) {
                        val done = PendingIntent.getBroadcast(
                            context, design.id.hashCode(), Intent(context, WidgetPinned::class.java).putExtra("design", design.id),
                            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                        manager.requestPinAppWidget(ComponentName(context, CustomWidgetProvider::class.java), null, done)
                    } else app.toast("Add “Cadence custom” from your home screen's widget list")
                    Widgets.refresh(context)
                }) { Text("Add to home screen") }
                OutlinedButton(onClick = {
                    app.graph.settings.update { s -> s.copy(extra = s.extra.copy(customWidgets = s.customWidgets.filterNot { it.id == design.id })) }
                    editingId = ""
                }) { Text("Delete design") }
            }
        }
    }
}
