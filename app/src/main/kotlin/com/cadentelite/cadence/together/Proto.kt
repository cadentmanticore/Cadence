package com.cadentelite.cadence.together

import java.io.ByteArrayOutputStream

/** Just enough of the protocol buffer wire format for the Listen Together relay. */
class Out {
    private val bytes = ByteArrayOutputStream()

    private fun varint(value: Long) {
        var v = value
        while (v and 0x7F.inv().toLong() != 0L) {
            bytes.write((v.toInt() and 0x7F) or 0x80)
            v = v ushr 7
        }
        bytes.write(v.toInt())
    }

    fun int(field: Int, value: Long) = apply {
        if (value != 0L) {
            varint((field shl 3).toLong())
            varint(value)
        }
    }

    fun bool(field: Int, value: Boolean) = int(field, if (value) 1 else 0)

    fun data(field: Int, value: ByteArray) = apply {
        varint(((field shl 3) or 2).toLong())
        varint(value.size.toLong())
        bytes.write(value)
    }

    fun text(field: Int, value: String) = apply { if (value.isNotEmpty()) data(field, value.toByteArray()) }
    fun message(field: Int, value: Out) = data(field, value.done())
    fun done(): ByteArray = bytes.toByteArray()
}

/** A decoded message: every field number with the values it carried. */
class In(data: ByteArray) {
    private val fields = HashMap<Int, MutableList<Any>>()

    init {
        var at = 0
        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (at < data.size && shift < 64) {
                val b = data[at++].toInt()
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            return result
        }
        while (at < data.size) {
            val key = varint().toInt()
            val value: Any? = when (key and 7) {
                0 -> varint()
                1 -> null.also { at += 8 }
                5 -> null.also { at += 4 }
                2 -> {
                    val length = varint().toInt()
                    if (length < 0 || at + length > data.size) break
                    data.copyOfRange(at, at + length).also { at += length }
                }
                else -> break
            }
            if (value != null) fields.getOrPut(key ushr 3) { mutableListOf() }.add(value)
        }
    }

    fun has(field: Int) = field in fields
    fun int(field: Int): Long = fields[field]?.lastOrNull() as? Long ?: 0
    fun bool(field: Int) = int(field) != 0L
    fun data(field: Int): ByteArray = fields[field]?.lastOrNull() as? ByteArray ?: ByteArray(0)
    fun text(field: Int): String = String(data(field))
    fun message(field: Int): In? = if (has(field)) In(data(field)) else null
    fun messages(field: Int): List<In> = fields[field].orEmpty().mapNotNull { (it as? ByteArray)?.let(::In) }
}
