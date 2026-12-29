package com.cadentelite.cadence.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.cadentelite.cadence.settings.Settings

/** A named theme: background, raised surface and two accents. Everything else is derived. */
data class Palette(
    val id: String,
    val name: String,
    val advanced: Boolean,
    val bg: Color,
    val surface: Color,
    val primary: Color,
    val tertiary: Color,
    val text: Color? = null,
    val pill: Color? = null,
) {
    val light: Boolean get() = bg.luminance() > 0.5f

    fun scheme(): ColorScheme {
        val ink = text ?: if (light) Color(0xFF15131A) else Color(0xFFF4F2F8)
        val on = if (primary.luminance() > 0.35f) Color(0xFF101014) else Color.White
        fun step(f: Float) = lerp(bg, surface, f)
        val base = if (light) lightColorScheme() else darkColorScheme()
        return base.copy(
            primary = primary, onPrimary = on,
            primaryContainer = lerp(bg, primary, 0.34f), onPrimaryContainer = lerp(ink, primary, 0.15f),
            secondary = lerp(primary, ink, 0.3f), onSecondary = bg,
            secondaryContainer = lerp(surface, primary, 0.22f), onSecondaryContainer = ink,
            tertiary = tertiary, onTertiary = bg,
            tertiaryContainer = lerp(bg, tertiary, 0.32f), onTertiaryContainer = ink,
            background = bg, onBackground = ink, surface = bg, onSurface = ink,
            surfaceVariant = step(1f), onSurfaceVariant = lerp(ink, bg, 0.3f),
            surfaceContainerLowest = step(0.15f), surfaceContainerLow = step(0.55f),
            surfaceContainer = step(0.75f), surfaceContainerHigh = step(1f),
            surfaceContainerHighest = pill ?: lerp(surface, ink, 0.07f),
            outline = lerp(ink, bg, 0.55f), outlineVariant = lerp(ink, bg, 0.82f),
        )
    }
}

private fun p(id: String, name: String, bg: Long, surface: Long, primary: Long, tertiary: Long, advanced: Boolean = true) =
    Palette(id, name, advanced, Color(bg), Color(surface), Color(primary), Color(tertiary))

val palettes: List<Palette> = listOf(
    // Basic
    p("mono", "Monochrome", 0xFF000000, 0xFF151515, 0xFFFFFFFF, 0xFFBBBBBB, false),
    p("paper", "Paper", 0xFFFAFAF7, 0xFFEDECE6, 0xFF1C1C1C, 0xFF5C5C5C, false),
    p("slate", "Slate", 0xFF101418, 0xFF1D242B, 0xFF9FC1DB, 0xFFB7C7D3, false),
    p("indigo", "Indigo", 0xFF0F0E1A, 0xFF1C1A30, 0xFFADA6FF, 0xFFFFB0D8, false),
    p("teal", "Teal", 0xFF081312, 0xFF132422, 0xFF5EE6CF, 0xFFA8E66B, false),
    p("rose", "Rose", 0xFF170D11, 0xFF2A181F, 0xFFFF8FAB, 0xFFFFC38F, false),
    p("amber", "Amber", 0xFF15100A, 0xFF281E11, 0xFFFFC04D, 0xFFFF8A65, false),
    p("daylight", "Daylight", 0xFFF6F8FF, 0xFFE4E9F8, 0xFF3D5AFE, 0xFF8E24AA, false),
    // Advanced
    p("cozy", "Cozy", 0xFF1A120E, 0xFF2D1F18, 0xFFE8A87C, 0xFFC7B377),
    p("azure", "Azure", 0xFF03101F, 0xFF0A2140, 0xFF38B6FF, 0xFF7CF5E3),
    p("toxic", "Toxic", 0xFF050A03, 0xFF122108, 0xFFB6FF00, 0xFFD24DFF),
    p("inferno", "Inferno", 0xFF100302, 0xFF2A0904, 0xFFFF5A1F, 0xFFFFC400),
    p("water", "Water", 0xFF02131A, 0xFF062A36, 0xFF4DD8E6, 0xFF5B9CFF),
    p("celestial", "Celestial", 0xFF09071C, 0xFF171238, 0xFFD9C27A, 0xFF9D8CFF),
    p("sakura", "Sakura", 0xFF1C1017, 0xFF311B29, 0xFFFFA9CF, 0xFFC5F0B8),
    p("matcha", "Matcha", 0xFF0F150C, 0xFF1E2918, 0xFFB5D58A, 0xFFF0DDB0),
    p("sunset", "Sunset", 0xFF1B0B1E, 0xFF331435, 0xFFFF7A70, 0xFFFFC66B),
    p("nebula", "Nebula", 0xFF0D0518, 0xFF210C3A, 0xFFE05CFF, 0xFF3FE0FF),
    p("abyss", "Abyss", 0xFF000509, 0xFF03141F, 0xFF1FA2B8, 0xFF2D6BFF),
    p("forest", "Forest", 0xFF07120B, 0xFF112419, 0xFF63C785, 0xFFD9B56C),
    p("lavender", "Lavender", 0xFFF7F3FF, 0xFFE9E0FA, 0xFF6F4FC9, 0xFFC04F8A),
    p("mocha", "Mocha", 0xFF1E1816, 0xFF302623, 0xFFD2B29A, 0xFFE0C9A6),
    p("rosegold", "Rose gold", 0xFF181011, 0xFF2B1D1E, 0xFFE9B4A6, 0xFFF2D7A6),
    p("cyberpunk", "Cyberpunk", 0xFF0A0614, 0xFF1A1030, 0xFFFCEE09, 0xFF00F0FF),
    p("vaporwave", "Vaporwave", 0xFF150B2E, 0xFF2A1652, 0xFFFF71CE, 0xFF01CDFE),
    p("dracula", "Night count", 0xFF1E1F29, 0xFF2E3040, 0xFFBD93F9, 0xFFFF79C6),
    p("nordic", "Nordic", 0xFF2E3440, 0xFF3B4252, 0xFF88C0D0, 0xFFA3BE8C),
    p("frost", "Frost", 0xFFF2F8FB, 0xFFDDEBF2, 0xFF0E7490, 0xFF4F6BD8),
    p("ember", "Ember", 0xFF121010, 0xFF241C1A, 0xFFFF8364, 0xFFB98CFF),
    p("royal", "Royal", 0xFF0B0A24, 0xFF17154A, 0xFFF4C95D, 0xFF7FA8FF),
    p("mint", "Mint cream", 0xFFF1FBF6, 0xFFDAF2E6, 0xFF0F7A55, 0xFF3C6FB0),
    p("blood", "Crimson moon", 0xFF0D0204, 0xFF22070C, 0xFFFF3355, 0xFFE8D5B5),
    p("galaxy", "Galaxy", 0xFF04040F, 0xFF10102B, 0xFF7C9CFF, 0xFFFF8CE6),
    p("candy", "Candy", 0xFFFFF5FA, 0xFFFDE1EE, 0xFFD6336C, 0xFF1C7ED6),
    p("gold", "Black gold", 0xFF000000, 0xFF16130A, 0xFFE5C158, 0xFFFFF1C1),
)

/** null means "follow the artwork / wallpaper / accent settings". */
fun paletteFor(s: Settings): Palette? = when {
    s.paletteId == "dynamic" -> null
    s.paletteId.startsWith("custom:") -> s.customThemes.firstOrNull { "custom:${it.id}" == s.paletteId }?.let {
        Palette(s.paletteId, it.name, true, Color(it.background), Color(it.surface), Color(it.accent), Color(it.accent2), Color(it.text), Color(it.pill))
    }
    else -> palettes.firstOrNull { it.id == s.paletteId }
}
