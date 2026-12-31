package com.cadentelite.cadence.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.playback.Biquad
import com.cadentelite.cadence.settings.PeqBand
import com.cadentelite.cadence.settings.PeqType
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.ui.resonance.Pill
import kotlin.math.ln
import kotlin.math.pow

/** A complete sound in one tap. Every value it sets stays adjustable afterwards. */
data class SoundPreset(
    val name: String, val about: String, val punch: Float = 0f, val sub: Float = 0f, val bass: Float = 0f,
    val width: Float = 1f, val clarity: Float = 0f, val warmth: Float = 0f, val compressor: Float = 0f,
    val crossfeed: Float = 0f, val bands: List<PeqBand> = emptyList(),
) {
    fun apply(s: Settings): Settings = s.copy(
        bassEnhance = bass, stereoWidth = width, clarity = clarity, crossfeed = crossfeed,
        extra = s.extra.copy(compressor = compressor),
    ).plus { copy(soundPreset = name, punch = this@SoundPreset.punch, subBass = sub, warmth = this@SoundPreset.warmth, parametric = bands) }
}

val soundPresets = listOf(
    SoundPreset("Reference", "Exactly as mastered"),
    SoundPreset("Punch", "Kicks and snares that hit", punch = 0.55f, bass = 0.2f, sub = 0.1f, bands = listOf(PeqBand(3000f, 1.5f, 0.9f))),
    SoundPreset("Club", "Big low end, wide stage", punch = 0.7f, sub = 0.4f, bass = 0.35f, width = 1.2f, bands = listOf(PeqBand(60f, 3f, 0.8f, PeqType.LOW_SHELF), PeqBand(350f, -2f, 1.1f), PeqBand(9000f, 2f, 0.7f, PeqType.HIGH_SHELF))),
    SoundPreset("Deep", "Warm sub for late nights", sub = 0.65f, punch = 0.25f, warmth = 0.2f, bands = listOf(PeqBand(45f, 3f, 1f), PeqBand(7000f, -1.5f, 0.7f, PeqType.HIGH_SHELF))),
    SoundPreset("Vocal", "Voices forward", clarity = 0.25f, punch = 0.15f, bands = listOf(PeqBand(250f, -2f, 1f), PeqBand(2500f, 3f, 0.9f))),
    SoundPreset("Headphones", "Relaxed, speaker-like imaging", crossfeed = 0.45f, punch = 0.2f, sub = 0.15f),
    SoundPreset("Night", "Quiet parts up, peaks down", compressor = 0.6f, clarity = 0.1f),
)

@Composable
fun SoundPresets(s: Settings, update: Update) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            soundPresets.forEach { preset -> Pill(preset.name, s.plus.soundPreset == preset.name) { update { preset.apply(it) } } }
        }
        Text(soundPresets.firstOrNull { it.name == s.plus.soundPreset }?.about ?: "Your own mix", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun hzLabel(hz: Float) = if (hz >= 1000) "%.1f kHz".format(hz / 1000) else "${hz.toInt()} Hz"
private fun toSlider(hz: Float) = (ln(hz / 20f) / ln(1000f)).coerceIn(0f, 1f)
private fun toHz(x: Float) = 20f * 1000f.pow(x)

@Composable
fun ParametricEq(s: Settings, update: Update) {
    var picked by remember { mutableIntStateOf(0) }
    val bands = s.plus.parametric
    fun set(next: List<PeqBand>) = update { it.plus { copy(parametric = next, soundPreset = "Custom") } }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Equaliser response curve" }) {
            val filters = bands.map { Biquad.of(48_000, it) }
            fun y(db: Float) = size.height * (0.5f - db.coerceIn(-18f, 18f) / 40f)
            listOf(-12f, 0f, 12f).forEach { drawLine(grid, Offset(0f, y(it)), Offset(size.width, y(it)), 1f) }
            val path = Path()
            for (i in 0..120) {
                val hz = toHz(i / 120f)
                val db = filters.fold(0f) { sum, f -> sum + f.response(48_000, hz) }
                val x = size.width * i / 120f
                if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
            }
            drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            bands.forEachIndexed { i, band -> Pill(hzLabel(band.hz), i == picked) { picked = i } }
            if (bands.size < 10) Pill("+ Band") { set(bands + PeqBand()); picked = bands.size }
        }
    }
    val band = bands.getOrNull(picked) ?: return
    fun change(next: PeqBand) = set(bands.mapIndexed { i, b -> if (i == picked) next else b })
    FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PeqType.entries.forEach { type -> Pill(type.label, band.type == type) { change(band.copy(type = type)) } }
        Pill("Remove") { set(bands.filterIndexed { i, _ -> i != picked }); picked = 0 }
    }
    SliderRow("Frequency", toSlider(band.hz), 0f..1f, { hzLabel(toHz(it)) }, live = false) { change(band.copy(hz = toHz(it))) }
    if (band.type != PeqType.LOW_PASS && band.type != PeqType.HIGH_PASS) SliderRow("Gain", band.gainDb, -15f..15f, { "%+.1f dB".format(it) }, live = false) { change(band.copy(gainDb = it)) }
    SliderRow("Width (Q)", band.q, 0.2f..8f, { "%.1f".format(it) }, live = false) { change(band.copy(q = it)) }
}
