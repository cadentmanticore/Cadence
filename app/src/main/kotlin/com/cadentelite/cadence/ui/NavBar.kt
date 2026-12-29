package com.cadentelite.cadence.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cadentelite.cadence.settings.NavIndicator
import com.cadentelite.cadence.settings.NavStyle
import com.cadentelite.cadence.settings.Tab
import kotlin.math.abs

private fun icon(tab: Tab, on: Boolean) = when (tab) {
    Tab.HOME -> if (on) Icons.Rounded.Home else Icons.Outlined.Home
    Tab.SEARCH -> if (on) Icons.Rounded.Search else Icons.Outlined.Search
    Tab.LIBRARY -> if (on) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
    Tab.STATS -> if (on) Icons.Rounded.BarChart else Icons.Outlined.BarChart
}

/**
 * The bottom bar. There is exactly one highlight, drawn once behind all tabs, and it travels
 * between them. Tabs have no ripple or background of their own, so nothing can double up.
 */
@Composable
fun NavBar(tabs: List<Tab>, current: String?, height: Dp, navInset: Dp, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val settings = LocalSettings.current
    val floating = settings.navStyle == NavStyle.FLOATING
    val haptic = rememberHaptic()
    val corner = settings.navCorner.dp
    val shape = if (floating) RoundedCornerShape(corner) else RoundedCornerShape(topStart = corner, topEnd = corner)
    val scheme = MaterialTheme.colorScheme
    val motion = settings.motionStyle
    val index = tabs.indexOfFirst { it.name.lowercase() == current }
    // Remember the last tab so the highlight does not jump to the start on detail screens.
    val last = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    if (index >= 0) last.intValue = index
    val position by animateFloatAsState(
        last.intValue.toFloat().coerceAtMost((tabs.size - 1).toFloat()),
        spring(motion.damping, motion.stiffness * settings.animationSpeed), label = "indicator",
    )
    val strength by animateFloatAsState(if (index >= 0) 1f else 0f, label = "indicatorAlpha")
    val select by rememberUpdatedState(onSelect)

    Box(
        modifier
            .padding(
                start = if (floating) settings.navSideMargin.dp else 0.dp,
                end = if (floating) settings.navSideMargin.dp else 0.dp,
                bottom = if (floating) navInset + 8.dp else 0.dp,
            )
            .cadenceSurface(shape, scheme.surfaceContainerHigh)
            .padding(bottom = if (floating) 0.dp else navInset)
            .fillMaxWidth().height(height),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            val labels = settings.navLabels
            Canvas(Modifier.fillMaxSize()) {
                val slot = size.width / tabs.size
                val cx = slot * (position + 0.5f)
                val cy = if (labels) size.height * 0.37f else size.height / 2
                val color = scheme.primaryContainer.copy(alpha = strength)
                // Liquid blobs stretch while they are between two tabs.
                val travel = abs(position - position.toInt() - if (position - position.toInt() > 0.5f) 1 else 0)
                when (settings.navIndicator) {
                    NavIndicator.PILL, NavIndicator.BLOB -> {
                        val stretch = if (settings.navIndicator == NavIndicator.BLOB) travel * 1.6f else 0f
                        val w = minOf(60.dp.toPx(), slot * 0.9f) * (1 + stretch)
                        val h = 32.dp.toPx() * (1 - stretch * 0.3f)
                        drawRoundRect(color, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h / 2))
                    }
                    NavIndicator.LINE -> drawRoundRect(
                        scheme.primary.copy(alpha = strength), Offset(cx - 16.dp.toPx(), 0f), Size(32.dp.toPx(), 4.dp.toPx()), CornerRadius(4.dp.toPx()),
                    )
                    NavIndicator.DOT -> drawCircle(scheme.primary.copy(alpha = strength), 3.dp.toPx(), Offset(cx, size.height - 5.dp.toPx()))
                    NavIndicator.NONE -> Unit
                }
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                tabs.forEachIndexed { i, tab ->
                    val on = i == index
                    val pill = settings.navIndicator == NavIndicator.PILL || settings.navIndicator == NavIndicator.BLOB
                    val tint = if (!on) scheme.onSurfaceVariant else if (pill) scheme.onPrimaryContainer else scheme.primary
                    val lift by animateDpAsState(if (on && !pill) (-2).dp else 0.dp, spring(stiffness = Spring.StiffnessMedium), label = "lift")
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .pointerInput(tab) { detectTapGestures { haptic(); select(tab) } }
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = on
                                onClick { select(tab); true }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            if (labels) Modifier.fillMaxHeight(0.74f) else Modifier.fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon(tab, on), tab.label, Modifier.graphicsLayer { translationY = lift.toPx() }, tint = tint) }
                        if (labels) Text(
                            tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
