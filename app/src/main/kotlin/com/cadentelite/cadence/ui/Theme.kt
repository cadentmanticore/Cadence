package com.cadentelite.cadence.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.AccentSource
import com.cadentelite.cadence.settings.AppBackground
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.ThemeMode

val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalRadius = staticCompositionLocalOf { 20.dp }

data class Accent(val hue: Float, val saturation: Float, val second: Float? = null)

fun hsl(h: Float, s: Float, l: Float) = Color.hsl(((h % 360) + 360) % 360, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

private fun scheme(a: Accent, dark: Boolean, black: Boolean): ColorScheme {
    val h = a.hue
    val s = a.saturation
    // No saturation means true black and white rather than greys with a grey accent.
    if (s < 0.01f) return monochrome(dark, black)
    return if (dark) {
        val bg = if (black) Color.Black else hsl(h, s * 0.28f, 0.062f)
        fun level(l: Float) = hsl(h, s * 0.22f, if (black) l - 0.045f else l)
        darkColorScheme(
            primary = hsl(h, s, 0.76f),
            onPrimary = hsl(h, s * 0.7f, 0.13f),
            primaryContainer = hsl(h, s * 0.55f, 0.29f),
            onPrimaryContainer = hsl(h, s, 0.91f),
            secondary = hsl(h, s * 0.35f, 0.76f),
            onSecondary = hsl(h, s * 0.3f, 0.15f),
            secondaryContainer = hsl(h, s * 0.32f, if (black) 0.17f else 0.22f),
            onSecondaryContainer = hsl(h, s * 0.4f, 0.91f),
            tertiary = hsl(h + 55, s * 0.8f, 0.76f),
            background = bg,
            onBackground = hsl(h, s * 0.12f, 0.94f),
            surface = bg,
            onSurface = hsl(h, s * 0.12f, 0.94f),
            surfaceVariant = level(0.15f),
            onSurfaceVariant = hsl(h, s * 0.12f, 0.70f),
            surfaceContainerLowest = level(0.05f),
            surfaceContainerLow = level(0.095f),
            surfaceContainer = level(0.115f),
            surfaceContainerHigh = level(0.145f),
            surfaceContainerHighest = level(0.18f),
            outline = hsl(h, s * 0.12f, 0.45f),
            outlineVariant = hsl(h, s * 0.15f, 0.22f),
        )
    } else {
        val bg = hsl(h, s * 0.45f, 0.976f)
        lightColorScheme(
            primary = hsl(h, s * 0.85f, 0.42f),
            onPrimary = Color.White,
            primaryContainer = hsl(h, s * 0.8f, 0.89f),
            onPrimaryContainer = hsl(h, s, 0.16f),
            secondary = hsl(h, s * 0.3f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = hsl(h, s * 0.45f, 0.90f),
            onSecondaryContainer = hsl(h, s * 0.4f, 0.16f),
            tertiary = hsl(h + 55, s * 0.7f, 0.40f),
            background = bg,
            onBackground = hsl(h, s * 0.2f, 0.10f),
            surface = bg,
            onSurface = hsl(h, s * 0.2f, 0.10f),
            surfaceVariant = hsl(h, s * 0.25f, 0.91f),
            onSurfaceVariant = hsl(h, s * 0.12f, 0.36f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsl(h, s * 0.4f, 0.955f),
            surfaceContainer = hsl(h, s * 0.35f, 0.938f),
            surfaceContainerHigh = hsl(h, s * 0.3f, 0.915f),
            surfaceContainerHighest = hsl(h, s * 0.28f, 0.89f),
            outline = hsl(h, s * 0.1f, 0.55f),
            outlineVariant = hsl(h, s * 0.2f, 0.84f),
        )
    }
}

private fun monochrome(dark: Boolean, black: Boolean): ColorScheme {
    fun grey(v: Int) = Color(v, v, v)
    return if (dark) {
        val bg = if (black) Color.Black else grey(12)
        val lift = if (black) 0 else 10
        darkColorScheme(
            primary = Color.White, onPrimary = Color.Black, primaryContainer = grey(38 + lift), onPrimaryContainer = Color.White,
            secondary = grey(200), onSecondary = Color.Black, secondaryContainer = grey(42 + lift), onSecondaryContainer = Color.White,
            tertiary = grey(170), background = bg, onBackground = grey(245), surface = bg, onSurface = grey(245),
            surfaceVariant = grey(32 + lift), onSurfaceVariant = grey(160), surfaceContainerLowest = bg,
            surfaceContainerLow = grey(14 + lift), surfaceContainer = grey(18 + lift), surfaceContainerHigh = grey(26 + lift),
            surfaceContainerHighest = grey(36 + lift), outline = grey(110), outlineVariant = grey(48),
        )
    } else {
        lightColorScheme(
            primary = Color.Black, onPrimary = Color.White, primaryContainer = grey(226), onPrimaryContainer = Color.Black,
            secondary = grey(70), onSecondary = Color.White, secondaryContainer = grey(228), onSecondaryContainer = Color.Black,
            tertiary = grey(90), background = Color.White, onBackground = grey(10), surface = Color.White, onSurface = grey(10),
            surfaceVariant = grey(236), onSurfaceVariant = grey(90), surfaceContainerLowest = Color.White,
            surfaceContainerLow = grey(247), surfaceContainer = grey(242), surfaceContainerHigh = grey(235),
            surfaceContainerHighest = grey(228), outline = grey(140), outlineVariant = grey(214),
        )
    }
}

/** A background you chose. Text turns light or dark with it, and cards are tinted from it, so nothing disappears. */
internal fun withBackground(base: ColorScheme, argb: Long): ColorScheme {
    if (argb == 0L) return base
    val paper = Color(argb)
    val ink = if (paper.luminance() > 0.35f) Color(0xFF111111) else Color(0xFFF5F5F5)
    fun tint(amount: Float) = lerp(paper, ink, amount)
    return base.copy(
        background = paper, onBackground = ink, surface = paper, onSurface = ink, onSurfaceVariant = tint(0.72f),
        surfaceContainerLowest = paper, surfaceContainerLow = tint(0.04f), surfaceContainer = tint(0.07f),
        surfaceContainerHigh = tint(0.11f), surfaceContainerHighest = tint(0.15f), surfaceVariant = tint(0.11f),
        outline = tint(0.45f), outlineVariant = tint(0.2f), primary = if (base.primary.luminance() > 0.35f == paper.luminance() > 0.35f) ink else base.primary,
        onPrimary = if (base.primary.luminance() > 0.35f == paper.luminance() > 0.35f) paper else base.onPrimary,
    )
}

@Composable
fun CadenceTheme(settings: Settings, artUrl: String?, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val named = paletteFor(settings)
    val dark = if (named != null) !named.light else when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        else -> true
    }
    val follows = named == null && settings.accent == AccentSource.ARTWORK
    val custom = Accent(settings.accentHue, settings.accentSaturation)
    val song = songAccent(artUrl.takeIf { follows }, settings.plus.songColorStrength)
    val useWallpaper = named == null && Build.VERSION.SDK_INT >= 31 &&
        // With nothing playing, "follow the song" falls back to your wallpaper.
        (settings.accent == AccentSource.WALLPAPER || (follows && song == null))
    val accent = if (follows) song ?: timeOfDayAccent() else custom

    val target = if (named != null) {
        named.scheme()
    } else if (useWallpaper && Build.VERSION.SDK_INT >= 31) {
        val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (settings.theme == ThemeMode.BLACK) dynamic.copy(background = Color.Black, surface = Color.Black) else dynamic
    } else {
        val base = scheme(accent, dark, settings.theme == ThemeMode.BLACK)
        val second = song?.second
        // A second colour from the cover keeps two-tone artwork two-tone.
        if (follows && second != null) base.copy(tertiary = hsl(second, accent.saturation * 0.85f, if (dark) 0.76f else 0.4f)) else base
    }

    // Applied at once: animating the scheme recomposed every screen on every frame.
    var colors = withBackground(target, settings.plus.appBackground)
    if (settings.background != AppBackground.OFF) {
        // Let the chosen background show through cards; sheets and dialogs stay nearly solid.
        val a = settings.surfaceOpacity
        colors = colors.copy(
            surfaceContainer = colors.surfaceContainer.copy(alpha = a),
            surfaceContainerHigh = colors.surfaceContainerHigh.copy(alpha = maxOf(a, 0.9f)),
        )
    }

    val type = cadenceTypography(settings)
    val r = settings.cornerRadius
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((r * 0.35f).dp),
        small = RoundedCornerShape((r * 0.55f).dp),
        medium = RoundedCornerShape((r * 0.75f).dp),
        large = RoundedCornerShape(r.dp),
        extraLarge = RoundedCornerShape((r * 1.4f).dp),
    )
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalSettings provides settings,
        LocalRadius provides Dp(r),
        LocalDensity provides Density(density.density * settings.density, density.fontScale * settings.fontScale),
    ) {
        MaterialTheme(colorScheme = colors, typography = type, shapes = shapes, content = content)
    }
}

fun Color.argb() = toArgb()

/** Duration scaled by the user's animation speed. */
@Composable
fun motionMillis(base: Int = 300): Int = (base / LocalSettings.current.animationSpeed.coerceAtLeast(0.25f)).toInt()
