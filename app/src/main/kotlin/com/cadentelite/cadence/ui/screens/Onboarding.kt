package com.cadentelite.cadence.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.R
import com.cadentelite.cadence.settings.AccentSource
import com.cadentelite.cadence.settings.ThemeMode
import com.cadentelite.cadence.ui.LocalSettings
import com.cadentelite.cadence.ui.resonance.Eyebrow
import com.cadentelite.cadence.ui.resonance.Pill
import com.cadentelite.cadence.ui.resonance.display
import kotlin.math.PI
import kotlin.math.sin

/** Slow waves like sound travelling across the dark. */
@Composable
private fun SoundField(ink: Color) {
    val time = rememberInfiniteTransition(label = "field").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "t")
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        repeat(14) { line ->
            val y = size.height * (0.12f + line * 0.062f)
            val strength = sin(line / 13f * PI).toFloat()
            val path = Path()
            var x = 0f
            while (x <= size.width + 12f) {
                val envelope = sin(x / size.width * PI).toFloat().coerceAtLeast(0f)
                val wave = sin(x / 90f + t * (1 + line % 3) + line * 0.7f) + 0.5f * sin(x / 37f - t * 2 + line)
                val py = y + wave * 26f * envelope * strength * density / 2
                if (x == 0f) path.moveTo(x, py) else path.lineTo(x, py)
                x += 12f
            }
            drawPath(path, ink.copy(alpha = 0.04f + 0.13f * strength), style = Stroke(1.4f * density, cap = StrokeCap.Round))
        }
    }
}

internal val regions = listOf("Global / US" to "US", "UK" to "GB", "India" to "IN", "Korea" to "KR", "Japan" to "JP", "Brazil" to "BR", "Mexico" to "MX", "France" to "FR", "Germany" to "DE", "Nigeria" to "NG", "Same as phone" to "")

internal fun suggestionsFor(region: String) = when (region) {
    "IN" -> listOf("Arijit Singh", "A. R. Rahman", "Shreya Ghoshal", "Anuv Jain", "Diljit Dosanjh", "The Weeknd", "Taylor Swift", "AP Dhillon")
    "KR" -> listOf("BTS", "NewJeans", "IU", "BLACKPINK", "Stray Kids", "The Weeknd", "Billie Eilish", "DAY6")
    else -> listOf("Taylor Swift", "The Weeknd", "Billie Eilish", "Drake", "Bad Bunny", "Daft Punk", "Hans Zimmer", "Kendrick Lamar")
}

@Composable
fun Onboarding(graph: Graph) {
    val settings = LocalSettings.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { androidx.compose.runtime.mutableStateOf(settings.greetingName) }
    var artists by rememberSaveable { androidx.compose.runtime.mutableStateOf(settings.plus.interests.joinToString("\u001f")) }
    val last = 6
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { step = last }
    val colors = MaterialTheme.colorScheme
    val logo = remember { Animatable(0f) }
    LaunchedEffect(Unit) { logo.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    BackHandler(step > 0) { step-- }

    fun chosen() = artists.split('\u001f').map { it.trim() }.filter { it.isNotEmpty() }
    fun finish(route: String? = null) {
        graph.settings.update { it.copy(greetingName = name.trim(), onboarded = true).plus { copy(interests = chosen()) } }
        if (route != null) com.cadentelite.cadence.ui.pendingRoute.value = route
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        SoundField(colors.onBackground)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(28.dp)) {
            AnimatedContent(
                step,
                Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { slideInVertically { it / 6 } + fadeIn(tween(450)) togetherWith slideOutVertically { -it / 8 } + fadeOut(tween(250)) },
                label = "step",
            ) { current ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                    when (current) {
                        0 -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                painterResource(R.drawable.ic_brand), null,
                                Modifier.size(190.dp).graphicsLayer {
                                    alpha = logo.value
                                    scaleX = 0.7f + 0.3f * logo.value
                                    scaleY = scaleX
                                },
                            )
                            Text("Cadence", Modifier.graphicsLayer { alpha = logo.value; translationY = (1f - logo.value) * 60f }, style = display(64))
                        }
                        1 -> {
                            Eyebrow("1 of 5")
                            Text("What should\nwe call you?", style = display(46))
                            OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth().padding(top = 24.dp), placeholder = { Text("Your name") }, singleLine = true, shape = CircleShape)
                        }
                        2 -> {
                            Eyebrow("2 of 5")
                            Text("Black or\nwhite?", style = display(46))
                            Text("Your choice stays put. Colour only changes by itself if you ask it to.", Modifier.padding(vertical = 14.dp), color = colors.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("White on black" to ThemeMode.BLACK, "Black on white" to ThemeMode.LIGHT, "Match phone" to ThemeMode.SYSTEM).forEach { (label, mode) ->
                                    Pill(label, settings.theme == mode) { graph.settings.update { it.copy(theme = mode) } }
                                }
                            }
                            Text("Accent colour", Modifier.padding(top = 24.dp, bottom = 10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("None, keep it clean", settings.accent == AccentSource.CUSTOM) {
                                    graph.settings.update { it.copy(accent = AccentSource.CUSTOM, accentHue = 0f, accentSaturation = 0f) }
                                }
                                Pill("Follow the song", settings.accent == AccentSource.ARTWORK) { graph.settings.update { it.copy(accent = AccentSource.ARTWORK) } }
                                if (Build.VERSION.SDK_INT >= 31) Pill("From wallpaper", settings.accent == AccentSource.WALLPAPER) { graph.settings.update { it.copy(accent = AccentSource.WALLPAPER) } }
                            }
                        }
                        3 -> {
                            Eyebrow("3 of 5")
                            Text("Where is your\nmusic from?", style = display(40))
                            Text("This decides charts and new releases, so they are not just whatever your SIM card says.", Modifier.padding(vertical = 14.dp), color = colors.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                regions.forEach { (label, code) ->
                                    Pill(label, settings.region == code) { graph.settings.update { it.copy(region = code) } }
                                }
                            }
                            Text("How adventurous should suggestions be?", Modifier.padding(top = 28.dp, bottom = 10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Familiar" to 0.1f, "Balanced" to 0.25f, "Explore" to 0.65f).forEach { (label, value) ->
                                    Pill(label, settings.plus.discovery == value) { graph.settings.update { it.plus { copy(discovery = value) } } }
                                }
                            }
                        }
                        4 -> {
                            Eyebrow("4 of 5")
                            Text("Who do you\nplay most?", style = display(46))
                            Text("Search anyone. Home starts from these, then learns from what you finish and skip.", Modifier.padding(vertical = 14.dp), color = colors.onSurfaceVariant)
                            ArtistPicker(graph, chosen(), suggestionsFor(settings.region)) { artists = it.joinToString("\u001f") }
                        }
                        5 -> {
                            Eyebrow("5 of 5")
                            Text("Two quick\npermissions.", style = display(46))
                            Text("Notifications show playback controls and pings. Audio access lists the music already on your phone.", Modifier.padding(top = 14.dp), color = colors.onSurfaceVariant)
                        }
                        else -> {
                            Eyebrow("Ready")
                            Text("Music works.\nNow the people.", style = display(46))
                            Text("A Cadence account opens Resonance: rooms, spaces and leaderboards. You can also do this later.", Modifier.padding(vertical = 14.dp), color = colors.onSurfaceVariant)
                            Pill("Create a Cadence account or use GitHub", filled = true) { finish("together") }
                        }
                    }
                }
            }
            Pill(
                if (step == 0) "Begin" else if (step == last) "Start listening" else "Continue", filled = step != last,
                modifier = Modifier.fillMaxWidth(),
            ) {
                when (step) {
                    5 -> permissions.launch(
                        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_AUDIO)
                        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                    )
                    last -> finish()
                    else -> step++
                }
            }
            Text("v${com.cadentelite.cadence.BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth().padding(top = 10.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}
