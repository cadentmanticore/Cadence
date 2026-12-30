package com.cadentelite.cadence.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cadentelite.cadence.R
import com.cadentelite.cadence.settings.AppFont

fun AppFont.resource(): Int? = when (this) {
    AppFont.JAKARTA -> R.font.jakarta
    AppFont.FIGTREE -> R.font.figtree
    AppFont.MANROPE -> R.font.manrope
    AppFont.OUTFIT -> R.font.outfit
    AppFont.NUNITO -> R.font.nunito
    else -> null
}

private val families = HashMap<AppFont, FontFamily>()

@OptIn(ExperimentalTextApi::class)
fun fontFamilyFor(font: AppFont): FontFamily = families.getOrPut(font) {
    val id = font.resource()
    when {
        id != null -> FontFamily(
            (3..9).map { it * 100 }.map { w ->
                Font(id, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            },
        )
        font == AppFont.SERIF -> FontFamily.Serif
        font == AppFont.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
}

/** A thick, roomy type scale shaped by the typography settings. */
fun cadenceTypography(s: com.cadentelite.cadence.settings.Settings): Typography {
    val body = fontFamilyFor(s.appFont)
    val head = if (s.headingFontSeparate) fontFamilyFor(s.headingFont) else body
    val boost = s.textWeight
    fun style(size: Int, line: Int, weight: Int, tracking: Float, heading: Boolean = false): TextStyle {
        val scale = if (heading) s.headingScale else 1f
        val base = if (heading) weight + (s.headingWeight - 800) else weight
        return TextStyle(
            fontFamily = if (heading) head else body,
            fontSize = (size * scale).sp,
            lineHeight = (line * scale * s.lineHeightScale).sp,
            fontWeight = FontWeight((base + boost).coerceIn(300, 900)),
            letterSpacing = (tracking + s.letterSpacing).em,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    }
    return Typography(
        displayLarge = style(58, 64, 800, -0.035f, true), displayMedium = style(46, 52, 800, -0.03f, true),
        displaySmall = style(37, 44, 800, -0.025f, true), headlineLarge = style(33, 40, 800, -0.025f, true),
        headlineMedium = style(29, 36, 800, -0.022f, true), headlineSmall = style(25, 31, 800, -0.018f, true),
        titleLarge = style(22, 28, 800, -0.015f, true), titleMedium = style(17, 23, 700, -0.008f),
        titleSmall = style(15, 20, 700, -0.004f), bodyLarge = style(16, 24, 500, 0f),
        bodyMedium = style(14, 21, 500, 0.002f), bodySmall = style(13, 18, 500, 0.004f),
        labelLarge = style(14, 20, 700, 0.002f), labelMedium = style(12, 16, 700, 0.01f),
        labelSmall = style(11, 15, 700, 0.012f),
    )
}
