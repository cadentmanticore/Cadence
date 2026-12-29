package com.cadentelite.cadence.yt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Small, forgiving helpers for walking deeply nested InnerTube JSON. */
internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
internal operator fun JsonElement?.get(index: Int): JsonElement? = (this as? JsonArray)?.getOrNull(index)
internal val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
internal val JsonElement?.num: Double? get() = (this as? JsonPrimitive)?.content?.toDoubleOrNull()
internal val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

internal fun JsonElement?.path(vararg keys: String): JsonElement? {
    var cur = this
    for (k in keys) cur = cur[k]
    return cur
}

/** Depth first search for the first value stored under [key]. */
internal fun JsonElement?.findFirst(key: String): JsonElement? {
    when (this) {
        is JsonObject -> {
            this[key]?.let { return it }
            for (v in values) v.findFirst(key)?.let { return it }
        }
        is JsonArray -> for (v in this) v.findFirst(key)?.let { return it }
        else -> {}
    }
    return null
}

internal fun JsonElement?.findAll(key: String, out: MutableList<JsonElement> = mutableListOf()): List<JsonElement> {
    when (this) {
        is JsonObject -> for ((k, v) in this) if (k == key) out.add(v) else v.findAll(key, out)
        is JsonArray -> for (v in this) v.findAll(key, out)
        else -> {}
    }
    return out
}

internal val JsonElement?.runs: List<JsonElement> get() = this["runs"].list
internal val JsonElement?.runsText: String
    get() = this["simpleText"].str ?: runs.joinToString("") { it["text"].str.orEmpty() }
