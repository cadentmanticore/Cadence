package com.cadentelite.cadence.recognize

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * Builds the compact spectral-peak signature the Shazam service matches against, from 16 kHz mono
 * audio. Only these peaks leave the phone, never the recording. The algorithm follows the publicly
 * documented format used by open source clients such as SongRec.
 */
object Fingerprint {
    const val SAMPLE_RATE = 16_000
    private const val SIZE = 2048
    private const val BINS = 1025
    private const val HOP = 128

    private class Peak(val pass: Int, val magnitude: Int, val bin: Int)

    private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * (it + 1) / (SIZE + 1)) }
    private val cosTable = DoubleArray(SIZE / 2) { cos(-2 * PI * it / SIZE) }
    private val sinTable = DoubleArray(SIZE / 2) { sin(-2 * PI * it / SIZE) }

    /** In place radix 2 transform. */
    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var length = 2
        while (length <= SIZE) {
            val step = SIZE / length
            for (start in 0 until SIZE step length) {
                for (k in 0 until length / 2) {
                    val a = start + k
                    val b = a + length / 2
                    val c = cosTable[k * step]
                    val s = sinTable[k * step]
                    val tr = re[b] * c - im[b] * s
                    val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
            }
            length = length shl 1
        }
    }

    fun signature(samples: ShortArray): ByteArray {
        val ring = DoubleArray(SIZE)
        var ringPos = 0
        val spectra = Array(256) { DoubleArray(BINS) }
        val spread = Array(256) { DoubleArray(BINS) }
        var pos = 0
        var count = 0
        val bands = Array(4) { ArrayList<Peak>() }
        val re = DoubleArray(SIZE)
        val im = DoubleArray(SIZE)

        var offset = 0
        while (offset + HOP <= samples.size) {
            for (i in 0 until HOP) {
                ring[ringPos] = samples[offset + i].toDouble()
                ringPos = (ringPos + 1) % SIZE
            }
            offset += HOP

            for (i in 0 until SIZE) {
                re[i] = ring[(ringPos + i) % SIZE] * window[i]
                im[i] = 0.0
            }
            fft(re, im)
            val spectrum = spectra[pos]
            for (i in 0 until BINS) spectrum[i] = max((re[i] * re[i] + im[i] * im[i]) / (1 shl 17), 1e-10)

            // Spread each peak over neighbouring bins and earlier passes.
            val current = spread[pos]
            spectrum.copyInto(current)
            for (bin in 0 until BINS) {
                if (bin < BINS - 2) current[bin] = max(current[bin], max(current[bin + 1], current[bin + 2]))
                var value = current[bin]
                for (back in intArrayOf(1, 3, 6)) {
                    val former = spread[(pos - back) and 255]
                    value = max(former[bin], value)
                    former[bin] = value
                }
            }
            pos = (pos + 1) and 255
            count++
            if (count >= 46) recognize(spectra, spread, pos, count, bands)
        }
        return encode(bands, samples.size)
    }

    private fun recognize(spectra: Array<DoubleArray>, spread: Array<DoubleArray>, pos: Int, count: Int, bands: Array<ArrayList<Peak>>) {
        val past = spectra[(pos - 46) and 255]
        val around = spread[(pos - 49) and 255]
        for (bin in 10 until 1015) {
            val value = past[bin]
            if (value < 1.0 / 64 || value < around[bin - 1]) continue
            var neighbour = 0.0
            for (o in intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)) neighbour = max(neighbour, around[bin + o])
            if (value <= neighbour) continue
            var other = neighbour
            for (o in intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)) {
                other = max(other, spread[(pos + o) and 255][bin - 1])
            }
            if (value <= other) continue

            fun level(v: Double) = ln(max(1.0 / 64, v)) * 1477.3 + 6144
            val here = level(value)
            val before = level(past[bin - 1])
            val after = level(past[bin + 1])
            val curve = here * 2 - before - after
            if (curve <= 0) continue
            val corrected = bin * 64 + (after - before) * 32 / curve
            val hz = corrected * (SAMPLE_RATE / 2.0 / 1024 / 64)
            val band = when {
                hz < 250 -> continue
                hz < 520 -> 0
                hz < 1450 -> 1
                hz < 3500 -> 2
                hz <= 5500 -> 3
                else -> continue
            }
            bands[band].add(Peak(count - 46, here.toInt(), corrected.toInt()))
        }
    }

    private fun ByteArrayOutputStream.int(v: Int) {
        write(v)
        write(v ushr 8)
        write(v ushr 16)
        write(v ushr 24)
    }

    private fun ByteArrayOutputStream.short(v: Int) {
        write(v)
        write(v ushr 8)
    }

    private fun encode(bands: Array<ArrayList<Peak>>, sampleCount: Int): ByteArray {
        val body = ByteArrayOutputStream()
        bands.forEachIndexed { band, peaks ->
            if (peaks.isEmpty()) return@forEachIndexed
            val data = ByteArrayOutputStream()
            var last = 0
            for (peak in peaks) {
                if (peak.pass - last >= 255) {
                    data.write(0xFF)
                    data.int(peak.pass)
                    last = peak.pass
                }
                data.write(peak.pass - last)
                data.short(peak.magnitude)
                data.short(peak.bin)
                last = peak.pass
            }
            body.int(0x60030040 + band)
            body.int(data.size())
            body.write(data.toByteArray())
            repeat((4 - data.size() % 4) % 4) { body.write(0) }
        }
        val size = body.size() + 8
        val out = ByteBuffer.allocate(48 + size).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0xcafe2580.toInt())
        out.putInt(0) // checksum, filled below
        out.putInt(size)
        out.putInt(0x94119c00.toInt())
        repeat(3) { out.putInt(0) }
        out.putInt(3 shl 27) // 16 kHz
        repeat(2) { out.putInt(0) }
        out.putInt(sampleCount + (SAMPLE_RATE * 0.24).toInt())
        out.putInt((15 shl 19) + 0x40000)
        out.putInt(0x40000000)
        out.putInt(size)
        out.put(body.toByteArray())
        val bytes = out.array()
        val crc = CRC32().apply { update(bytes, 8, bytes.size - 8) }.value.toInt()
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(4, crc)
        return bytes
    }
}
