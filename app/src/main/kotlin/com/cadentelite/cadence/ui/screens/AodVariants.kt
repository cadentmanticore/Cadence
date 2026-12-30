package com.cadentelite.cadence.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.cadentelite.cadence.settings.*
import com.cadentelite.cadence.ui.LocalApp
import com.cadentelite.cadence.ui.LocalSettings
import java.util.Calendar

private fun at(kind: AodKind, y: Float, scale: Float = 1f, x: Float = 0.5f) = AodItem(kind, x, y, scale)

/** Ready designed always-on screens. "My layout" is whatever the user arranged. */
fun Settings.aodPreset(variant: AodVariant = aodVariant): Settings = when (variant) {
    AodVariant.CUSTOM -> this
    AodVariant.MINIMAL -> copy(
        aodClock = AodClock.THIN, aodBackdrop = AodBackdrop.BLACK,
        aodItems = listOf(at(AodKind.CLOCK, 0.42f, 1.15f), at(AodKind.DATE, 0.54f), at(AodKind.TITLE, 0.82f, 0.8f), at(AodKind.BATTERY, 0.93f, 0.8f)),
    )
    AodVariant.NOW_PLAYING -> copy(
        aodBackdrop = AodBackdrop.GLOW,
        aodItems = listOf(
            at(AodKind.CLOCK, 0.11f, 0.6f), at(AodKind.ART, 0.4f, 1.35f), at(AodKind.TITLE, 0.64f, 1.15f), at(AodKind.ARTIST, 0.695f),
            at(AodKind.PROGRESS, 0.76f), at(AodKind.CONTROLS, 0.85f), at(AodKind.NEXT, 0.94f, 0.8f),
        ),
    )
    AodVariant.LYRIC_STAGE -> copy(
        aodBackdrop = AodBackdrop.BLACK,
        aodItems = listOf(at(AodKind.CLOCK, 0.09f, 0.45f), at(AodKind.LYRIC, 0.46f, 1.7f), at(AodKind.TITLE, 0.82f, 0.85f), at(AodKind.ARTIST, 0.86f, 0.8f), at(AodKind.PROGRESS, 0.92f)),
    )
    AodVariant.NIGHTSTAND -> copy(
        aodClock = AodClock.STACKED, aodColor = AodColor.AMBER, aodBackdrop = AodBackdrop.BLACK,
        aodItems = listOf(at(AodKind.CLOCK, 0.4f, 1.3f), at(AodKind.DATE, 0.64f), at(AodKind.BATTERY, 0.72f), at(AodKind.TITLE, 0.9f, 0.75f)),
    )
    AodVariant.POSTER -> copy(
        aodClock = AodClock.OUTLINE, aodBackdrop = AodBackdrop.ART,
        aodItems = listOf(at(AodKind.CLOCK, 0.2f, 1.25f), at(AodKind.DATE, 0.33f), at(AodKind.TITLE, 0.76f, 1.6f), at(AodKind.ARTIST, 0.83f, 1.15f), at(AodKind.BARS, 0.91f)),
    )
    AodVariant.VINYL -> copy(
        aodClock = AodClock.ANALOG, aodBackdrop = AodBackdrop.GLOW,
        aodItems = listOf(at(AodKind.CLOCK, 0.17f, 0.75f), at(AodKind.ART, 0.5f, 1.45f), at(AodKind.BARS, 0.71f), at(AodKind.TITLE, 0.78f), at(AodKind.ARTIST, 0.83f), at(AodKind.CONTROLS, 0.91f)),
    )
}

/** The chosen variant, dimmed and warmed during the night hours. */
fun Settings.effectiveAod(): Settings {
    val base = aodPreset()
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val night = if (aodNightFrom > aodNightTo) hour >= aodNightFrom || hour < aodNightTo else hour in aodNightFrom until aodNightTo
    return if (aodNightDim && night) base.copy(aodColor = AodColor.AMBER, aodBrightness = base.aodBrightness * 0.6f, aodScreenBrightness = 0.03f) else base
}

/** Opens the always-on screen when the phone starts charging with Cadence in front. */
@Composable
fun ChargingWatcher() {
    val enabled = LocalSettings.current.aodAutoCharging
    val context = LocalContext.current
    val app = LocalApp.current
    DisposableEffect(enabled) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) = app.navigate("ambient")
        }
        if (enabled) ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_POWER_CONNECTED), ContextCompat.RECEIVER_EXPORTED)
        onDispose { if (enabled) context.unregisterReceiver(receiver) }
    }
}
