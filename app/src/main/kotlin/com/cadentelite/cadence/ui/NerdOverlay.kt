package com.cadentelite.cadence.ui

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.playback.NerdStats
import com.cadentelite.cadence.settings.NerdField

private fun outputName(context: Context): String {
    val devices = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    fun has(vararg types: Int) = devices.any { it.type in types }
    return when {
        has(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE) -> "USB"
        has(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET) -> "Wired"
        has(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) -> "Bluetooth"
        else -> "Speaker"
    }
}

/** Technical details of the stream. Off unless turned on in Audio settings. */
@Composable
fun NerdOverlay(modifier: Modifier) {
    val settings = LocalSettings.current
    val info by NerdStats.state.collectAsState()
    val context = LocalContext.current
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = settings.nerdOpacity))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        settings.nerdFields.forEach { field ->
            val value = when (field) {
                NerdField.CODEC -> info.codec
                NerdField.BITRATE -> if (info.bitrate > 0) "${info.bitrate / 1000} kbps" else "—"
                NerdField.SAMPLE_RATE -> if (info.sampleRate > 0) "%.1f kHz".format(info.sampleRate / 1000f) else "—"
                NerdField.CHANNELS -> if (info.channels > 0) "${info.channels}" else "—"
                NerdField.BUFFER -> "%.1f s".format(info.bufferedMs / 1000f)
                NerdField.SOURCE -> info.source
                NerdField.GAIN -> "%+.1f dB".format(info.gainDb)
                NerdField.SESSION -> "${info.session}"
                NerdField.DEVICE -> outputName(context)
            }
            Text("${field.label}: $value", color = Color(0xFF8CFFB0), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
        }
    }
}
