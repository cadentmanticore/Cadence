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

/** A thick, roomy type scale. [boost] shifts every weight lighter or heavier. */
fun cadenceTypography(font: AppFont, boost: Int): Typography {
    val family = fontFamilyFor(font)
    fun style(size: Int, line: Int, weight: Int, tracking: Float) = TextStyle(
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = FontWeight((weight + boost).coerceIn(300, 900)),
        letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    return Typography(
        displayLarge = style(58, 64, 800, -0.035f), displayMedium = style(46, 52, 800, -0.03f),
        displaySmall = style(37, 44, 800, -0.025f), headlineLarge = style(33, 40, 800, -0.025f),
        headlineMedium = style(29, 36, 800, -0.022f), headlineSmall = style(25, 31, 800, -0.018f),
        titleLarge = style(22, 28, 700, -0.015f), titleMedium = style(17, 23, 700, -0.008f),
        titleSmall = style(15, 20, 700, -0.004f), bodyLarge = style(16, 24, 500, 0f),
        bodyMedium = style(14, 21, 500, 0.002f), bodySmall = style(13, 18, 500, 0.004f),
        labelLarge = style(14, 20, 700, 0.002f), labelMedium = style(12, 16, 700, 0.01f),
        labelSmall = style(11, 15, 700, 0.012f),
    )
}
