package com.cadentelite.cadence.ui

import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.cadentelite.cadence.settings.AccentSource
import com.cadentelite.cadence.settings.AppBackground
import com.cadentelite.cadence.settings.FontStyleOption
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.ThemeMode

val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalRadius = staticCompositionLocalOf { 20.dp }

data class Accent(val hue: Float, val saturation: Float)

fun hsl(h: Float, s: Float, l: Float) = Color.hsl(((h % 360) + 360) % 360, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

private fun scheme(a: Accent, dark: Boolean, black: Boolean): ColorScheme {
    val h = a.hue
    val s = a.saturation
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

/** Extracts the dominant accent from cover art. */
@Composable
private fun artworkAccent(url: String?, fallback: Accent): Accent {
    val context = LocalContext.current
    var accent by remember { mutableStateOf<Accent?>(null) }
    LaunchedEffect(url) {
        if (url == null) {
            accent = null
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val palette = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Palette.from(bitmap).generate() }
        val swatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch
        accent = swatch?.hsl?.let { Accent(it[0], it[1].coerceIn(0.12f, 0.75f)) }
    }
    return accent ?: fallback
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
    val custom = Accent(settings.accentHue, settings.accentSaturation)
    val art = artworkAccent(artUrl.takeIf { settings.accent == AccentSource.ARTWORK }, custom)
    val accent = if (settings.accent == AccentSource.ARTWORK) art else custom

    val target = if (named != null) {
        named.scheme()
    } else if (settings.accent == AccentSource.WALLPAPER && Build.VERSION.SDK_INT >= 31) {
        val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (settings.theme == ThemeMode.BLACK) dynamic.copy(background = Color.Black, surface = Color.Black) else dynamic
    } else {
        scheme(accent, dark, settings.theme == ThemeMode.BLACK)
    }

    // Applied at once: animating the scheme recomposed every screen on every frame.
    var colors = target
    if (settings.background != AppBackground.OFF) {
        // Let the chosen background show through cards; sheets and dialogs stay nearly solid.
        val a = settings.surfaceOpacity
        colors = colors.copy(
            surfaceContainer = colors.surfaceContainer.copy(alpha = a),
            surfaceContainerHigh = colors.surfaceContainerHigh.copy(alpha = maxOf(a, 0.9f)),
        )
    }

    val family = when (settings.fontStyle) {
        FontStyleOption.DEFAULT -> FontFamily.SansSerif
        FontStyleOption.SERIF -> FontFamily.Serif
        FontStyleOption.MONO -> FontFamily.Monospace
        FontStyleOption.CONDENSED -> FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
    }
    val base = Typography()
    fun TextStyle.f(weight: FontWeight? = null) = copy(fontFamily = family, fontWeight = weight ?: fontWeight)
    val type = Typography(
        displayLarge = base.displayLarge.f(FontWeight.Bold), displayMedium = base.displayMedium.f(FontWeight.Bold),
        displaySmall = base.displaySmall.f(FontWeight.Bold), headlineLarge = base.headlineLarge.f(FontWeight.Bold),
        headlineMedium = base.headlineMedium.f(FontWeight.Bold).copy(letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.f(FontWeight.Bold), titleLarge = base.titleLarge.f(FontWeight.Bold),
        titleMedium = base.titleMedium.f(FontWeight.SemiBold), titleSmall = base.titleSmall.f(),
        bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
        labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
    )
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
