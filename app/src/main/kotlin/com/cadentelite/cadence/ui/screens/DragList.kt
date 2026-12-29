package com.cadentelite.cadence.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cadentelite.cadence.ui.rememberHaptic
import kotlin.math.roundToInt

/** A drag-and-drop list with on/off switches. Selected items come first, in the user's order. */
@Composable
fun <T> OrderEditor(all: List<T>, selected: List<T>, label: (T) -> String, minimum: Int = 0, onChange: (List<T>) -> Unit) {
    val rowHeight = 56.dp
    val step = with(LocalDensity.current) { rowHeight.toPx() }
    val haptic = rememberHaptic()
    var dragging by remember { mutableStateOf<T?>(null) }
    var travel by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(selected)
    val change by rememberUpdatedState(onChange)
    val from = dragging?.let { selected.indexOf(it) } ?: -1
    val to = if (from >= 0) (from + (travel / step).roundToInt()).coerceIn(0, selected.lastIndex) else -1

    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        (selected + all.filter { it !in selected }).forEach { item ->
            key(item) {
                val index = selected.indexOf(item)
                val on = index >= 0
                val held = dragging == item
                // Neighbours slide out of the way to show where the item will land.
                val shift by animateDpAsState(
                    when {
                        held || index < 0 || from < 0 -> 0.dp
                        index in (from + 1)..to -> -rowHeight
                        index in to until from -> rowHeight
                        else -> 0.dp
                    },
                    label = "shift",
                )
                Surface(
                    modifier = Modifier.fillMaxWidth().height(rowHeight).padding(vertical = 3.dp)
                        .zIndex(if (held) 1f else 0f)
                        .offset { IntOffset(0, if (held) travel.roundToInt() else shift.roundToPx()) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (held) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = if (held) 8.dp else 0.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
                        Box(
                            Modifier.size(48.dp).pointerInput(item) {
                                detectDragGestures(
                                    onDragStart = {
                                        if (item in current) {
                                            dragging = item
                                            travel = 0f
                                            haptic()
                                        }
                                    },
                                    onDragEnd = {
                                        val start = current.indexOf(item)
                                        if (start >= 0) {
                                            val end = (start + (travel / step).roundToInt()).coerceIn(0, current.lastIndex)
                                            if (end != start) change(current.toMutableList().apply { add(end, removeAt(start)) })
                                        }
                                        dragging = null
                                        travel = 0f
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        travel = 0f
                                    },
                                ) { pointer, amount ->
                                    pointer.consume()
                                    travel += amount.y
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(Icons.Rounded.DragIndicator, "Drag to reorder") }
                        Text(label(item), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Switch(on, { checked ->
                            if (checked) onChange(selected + item) else if (selected.size > minimum) onChange(selected - item)
                        })
                    }
                }
            }
        }
    }
}
