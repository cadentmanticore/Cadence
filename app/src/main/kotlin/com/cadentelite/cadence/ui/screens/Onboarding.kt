package com.cadentelite.cadence.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.R
import com.cadentelite.cadence.settings.AccentSource
import com.cadentelite.cadence.settings.ThemeMode
import com.cadentelite.cadence.ui.LocalSettings

@Composable
fun Onboarding(graph: Graph) {
    val settings = LocalSettings.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { step = 2 }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                step,
                transitionSpec = { slideInHorizontally { it / 3 } + fadeIn() togetherWith slideOutHorizontally { -it / 3 } + fadeOut() },
                label = "step",
            ) { current ->
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(132.dp).clip(MaterialTheme.shapes.extraLarge).background(Color(0xFF1A1533)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(166.dp))
                    }
                    Spacer(Modifier.height(28.dp))
                    val (title, body) = when (current) {
                        0 -> "Welcome to Cadence" to "Stream, download and play your own files. No ads, no API keys, no clutter."
                        1 -> "Two quick permissions" to "Notifications show playback controls. Audio access lists the music already on your phone."
                        else -> "Pick your look" to "You can fine tune every detail later in Settings."
                    }
                    Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(body, Modifier.padding(top = 10.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (current == 2) {
                        Spacer(Modifier.height(20.dp))
                        Group {
                            ChoiceRow("Theme", ThemeMode.entries, settings.theme, { it.label }) { v -> graph.settings.update { it.copy(theme = v) } }
                            ChoiceRow("Color", listOf(AccentSource.ARTWORK, AccentSource.CUSTOM), settings.accent, { if (it == AccentSource.ARTWORK) "Follow artwork" else "Fixed" }) { v ->
                                graph.settings.update { it.copy(accent = v) }
                            }
                            SliderRow("Corner roundness", settings.cornerRadius, 4f..36f, { "${it.toInt()}" }) { v -> graph.settings.update { it.copy(cornerRadius = v) } }
                        }
                    }
                }
            }
        }
        Button(
            onClick = {
                when (step) {
                    0 -> step = 1
                    1 -> {
                        val wanted = if (Build.VERSION.SDK_INT >= 33) {
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_AUDIO)
                        } else {
                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                        permissions.launch(wanted)
                    }
                    else -> graph.settings.update { it.copy(onboarded = true) }
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.large,
        ) { Text(if (step == 2) "Start listening" else "Continue", style = MaterialTheme.typography.titleMedium) }
    }
}
