package com.cadentelite.cadence.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.PlayerBlock
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalBottomSpace
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.widget.WidgetKind

@Composable
internal fun ScreenHeader(title: String) {
    val app = LocalApp.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { app.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

/** Arrange the full player by dragging, with a small preview that follows. */
@Composable
fun PlayerLayoutScreen() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp).padding(bottom = LocalBottomSpace.current + 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader("Player layout")
        Surface(Modifier.width(220.dp).height(400.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val tone = MaterialTheme.colorScheme.primaryContainer
                val soft = MaterialTheme.colorScheme.surfaceContainerHighest
                @Composable
                fun bar(width: Int, height: Int) = Box(Modifier.size(width.dp, height.dp).clip(CircleShape).background(soft))
                settings.playerOrder.forEach { block ->
                    when (block) {
                        PlayerBlock.HEADER -> bar(180, 16)
                        PlayerBlock.ART -> Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large).background(tone))
                        PlayerBlock.TITLE -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) { bar(130, 14); bar(80, 8) }
                        PlayerBlock.PROGRESS -> bar(190, 8)
                        PlayerBlock.CONTROLS -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            bar(26, 26); Box(Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)); bar(26, 26)
                        }
                        PlayerBlock.ACTIONS -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(4) { bar(20, 20) } }
                    }
                }
            }
        }
        Text(
            "Drag the handle to move a block. Artwork and controls always stay.",
            Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OrderEditor(PlayerBlock.entries, settings.playerOrder, { it.label }, minimum = 2) { order ->
            app.graph.settings.update { it.copy(playerOrder = order) }
        }
        TextButton(onClick = { app.graph.settings.update { it.copy(playerOrder = PlayerBlock.entries) } }) { Text("Reset layout") }
    }
}

private val widgetNames = mapOf(
    WidgetKind.NOW to "Now playing", WidgetKind.POSTER to "Big type poster", WidgetKind.ARTCARD to "Artwork card",
    WidgetKind.ORB to "Play orb", WidgetKind.BAR to "Control bar", WidgetKind.UPNEXT to "Up next", WidgetKind.RING to "Progress ring",
    WidgetKind.CLOCK to "Clock and music", WidgetKind.SHORTCUTS to "Shortcuts", WidgetKind.VINYL to "Vinyl",
)

/** Asks the launcher to place a widget, where the launcher supports it. */
@Composable
internal fun PinWidgetRows() {
    val app = LocalApp.current
    val context = LocalContext.current
    WidgetKind.entries.forEach { kind ->
        ClickRow(widgetNames.getValue(kind), "Add to home screen", chevron = false) {
            val manager = AppWidgetManager.getInstance(context)
            if (Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(ComponentName(context, kind.provider), null, null)
            } else {
                app.toast("Long press your home screen and choose Widgets")
            }
        }
    }
}
