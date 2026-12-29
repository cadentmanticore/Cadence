package com.cadentelite.cadence.ui.screens

import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cadentelite.cadence.ui.Artwork
import com.cadentelite.cadence.ui.LocalApp
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.abs

/** A calm, dim full screen view for desks and docks. Drifts slowly to protect OLED panels. */
@Composable
fun AmbientScreen() {
    val app = LocalApp.current
    val state by app.player.state.collectAsState()
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
    var time by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            time = DateFormat.getTimeFormat(context).format(Date())
            delay(5000)
        }
    }
    val transition = rememberInfiniteTransition(label = "drift")
    val x by transition.animateFloat(-24f, 24f, infiniteRepeatable(tween(47_000, easing = LinearEasing), RepeatMode.Reverse), label = "x")
    val y by transition.animateFloat(-40f, 40f, infiniteRepeatable(tween(71_000, easing = LinearEasing), RepeatMode.Reverse), label = "y")

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onTap = { app.player.toggle() }, onDoubleTap = { app.back() }) }
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (abs(total) > 120) if (total < 0) app.player.next() else app.player.previous() },
                ) { _, amount -> total += amount }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { translationX = x.dp.toPx(); translationY = y.dp.toPx(); alpha = 0.82f }.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(time, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
            state.track?.let {
                Artwork(it.art, Modifier.size(180.dp), androidx.compose.material3.MaterialTheme.shapes.extraLarge)
                Text(it.title, color = Color.White, fontSize = 20.sp, textAlign = TextAlign.Center, maxLines = 2)
                Text(it.artist, color = Color.Gray, maxLines = 1)
            }
            Text(if (state.isPlaying) "Tap to pause • double tap to exit" else "Tap to play • double tap to exit", color = Color.DarkGray, fontSize = 12.sp)
        }
    }
}
