package com.cadentelite.cadence.playback

import com.cadentelite.cadence.settings.PeqBand
import com.cadentelite.cadence.settings.PeqType
import com.cadentelite.cadence.settings.Settings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Cadence's stereo sound stage, one sample pair at a time in the range of 16 bit audio.
 *
 * Every control glides towards its target and every filter keeps its state between buffers,
 * so nothing can click, buzz or "flutter" when a buffer boundary falls in the middle of a sweep.
 */
class SoundEngine {
    class Params(
        val gain: Float = 1f,
        val mono: Boolean = false,
        val balance: Float = 0f,
        val spatial: Boolean = false,
        val circleSeconds: Float = 10f,
        val depth: Float = 0.7f,
        val room: Float = 0.2f,
        val crossfeed: Float = 0f,
        val stable: Boolean = false,
        val stableStrength: Float = 0.5f,
        val hiss: Float = 0f,
        val clarity: Float = 0f,
        val bass: Float = 0f,
        val width: Float = 1f,
        val bands: FloatArray? = null,
        val q: Float = 1.2f,
        val bassDb: Float = 0f,
        val trebleDb: Float = 0f,
        val compressor: Float = 0f,
        val warmth: Float = 0f,
        val vocal: Float = 0f,
        val punch: Float = 0f,
        val sub: Float = 0f,
        val parametric: List<PeqBand> = emptyList(),
    ) {
        val filtered: Boolean get() = bands?.any { it != 0f } == true || bassDb != 0f || trebleDb != 0f || parametric.isNotEmpty()
        val neutral: Boolean
            get() = gain == 1f && !mono && balance == 0f && !spatial && crossfeed == 0f && !stable &&
                hiss == 0f && clarity == 0f && bass == 0f && width == 1f && !filtered && compressor == 0f && vocal == 0f && warmth == 0f && punch == 0f && sub == 0f

        companion object {
            fun from(s: Settings) = Params(
                gain = 10f.pow(s.preampDb / 20f), mono = s.mono, balance = s.balance.coerceIn(-1f, 1f),
                spatial = s.spatial, circleSeconds = s.spatialSeconds.coerceAtLeast(3f),
                depth = s.spatialDepth.coerceIn(0f, 1f), room = s.spatialRoom.coerceIn(0f, 1f),
                crossfeed = s.crossfeed.coerceIn(0f, 1f), stable = s.stableVolume,
                stableStrength = s.stableStrength.coerceIn(0f, 1f), hiss = s.hissReduction.coerceIn(0f, 1f),
                clarity = s.clarity.coerceIn(0f, 1f), bass = s.bassEnhance.coerceIn(0f, 1f),
                width = s.stereoWidth.coerceIn(0f, 2f),
                bands = if (s.studioEq) s.studioBands.toFloatArray() else null,
                q = s.studioQ.coerceIn(0.3f, 6f),
                bassDb = s.bassShelfDb.coerceIn(-12f, 12f), trebleDb = s.trebleShelfDb.coerceIn(-12f, 12f),
                compressor = s.compressor.coerceIn(0f, 1f), vocal = s.vocalReduce.coerceIn(0f, 1f), warmth = s.plus.warmth.coerceIn(0f, 1f),
                punch = s.plus.punch.coerceIn(0f, 1f), sub = s.plus.subBass.coerceIn(0f, 1f),
                // A flat bell does nothing, so it costs nothing.
                parametric = s.plus.parametric.take(10).filter { it.gainDb != 0f || it.type == PeqType.LOW_PASS || it.type == PeqType.HIGH_PASS },
            )
        }
    }

    @Volatile var params = Params()

    var left = 0f
        private set
    var right = 0f
        private set

    private var rate = 0
    private var phase = 0.0

    // Smoothed controls.
    private var gain = 1f
    private var balance = 0f
    private var width = 1f
    private var spatialMix = 0f

    // Filter and envelope state.
    private var crossL = 0f
    private var crossR = 0f
    private var shadowL = 0f
    private var shadowR = 0f
    private var bassL = 0f
    private var bassR = 0f
    private var bassL2 = 0f
    private var bassR2 = 0f
    private var airL = 0f
    private var airR = 0f
    private var hissL = 0f
    private var hissR = 0f
    private var hissEnv = 0f
    private var power = 0f
    private var vocalLow = 0f
    private var leveller = 1f
    private var peakGain = 1f

    private var delayL = FloatArray(1)
    private var delayR = FloatArray(1)
    private var roomL = FloatArray(1)
    private var roomR = FloatArray(1)
    private var at = 0
    private var roomAt = 0

    private var aSmooth = 0f
    private var aCross = 0f
    private var aShadow = 0f
    private var aBass = 0f
    private var aAir = 0f
    private var aHiss = 0f
    private var aAttack = 0f
    private var aRelease = 0f
    private var aPower = 0f
    private var aLevel = 0f
    private var aPeakRelease = 0f

    private fun lowPass(hz: Float) = (1 - exp(-2.0 * PI * hz / rate)).toFloat()
    private fun time(seconds: Float) = (1 - exp(-1.0 / (seconds * rate))).toFloat()

    private var aBeat = 0f
    private var aFastUp = 0f
    private var aSlowUp = 0f
    private var aFall = 0f
    private var beatL = 0f
    private var beatR = 0f
    private var amplitude = 0f
    private var fast = 0f
    private var slow = 0f
    private var subL = 0f
    private var subR = 0f

    private var filtersFor: Params? = null
    private var filters: Array<Biquad> = emptyArray()
    private var compEnv = 0f

    private fun buildFilters(p: Params) {
        val list = ArrayList<Biquad>()
        p.bands?.forEachIndexed { i, gainDb ->
            val hz = 31.25f * (1 shl i)
            if (gainDb != 0f && hz < rate * 0.45f) list.add(Biquad.peak(rate, hz, p.q, gainDb))
        }
        if (p.bassDb != 0f) list.add(Biquad.shelf(rate, 120f, p.bassDb, high = false))
        if (p.trebleDb != 0f) list.add(Biquad.shelf(rate, 6000f, p.trebleDb, high = true))
        // Keep the running state when only the gains moved, so dragging a slider never clicks.
        p.parametric.forEach { band -> if (band.hz < rate * 0.45f) list.add(Biquad.of(rate, band)) }
        if (list.size == filters.size) list.forEachIndexed { i, f -> f.adopt(filters[i]) }
        filters = list.toTypedArray()
        filtersFor = p
    }

    fun configure(sampleRate: Int) {
        if (sampleRate == rate) return
        filtersFor = null
        filters = emptyArray()
        rate = sampleRate
        aSmooth = time(0.03f)
        aCross = lowPass(700f)
        aShadow = lowPass(2200f)
        aBass = lowPass(110f)
        aAir = lowPass(3500f)
        aHiss = lowPass(5500f)
        aAttack = time(0.004f)
        aRelease = time(0.12f)
        aPower = time(0.4f)
        aLevel = time(0.8f)
        aPeakRelease = time(0.15f)
        aBeat = lowPass(160f)
        aFastUp = time(0.001f)
        aSlowUp = time(0.03f)
        aFall = time(0.09f)
        delayL = FloatArray(rate / 500 + 4)
        delayR = FloatArray(delayL.size)
        roomL = FloatArray(rate * 37 / 1000 + 1)
        roomR = FloatArray(rate * 29 / 1000 + 1)
        reset()
        val p = params
        gain = p.gain
        balance = p.balance
        width = p.width
    }

    /** Forgets audio history (after a seek) without restarting the 8D orbit. */
    fun reset() {
        delayL.fill(0f); delayR.fill(0f); roomL.fill(0f); roomR.fill(0f)
        crossL = 0f; crossR = 0f; shadowL = 0f; shadowR = 0f; bassL = 0f; bassR = 0f; bassL2 = 0f; bassR2 = 0f
        airL = 0f; airR = 0f; hissL = 0f; hissR = 0f; hissEnv = 0f; power = 0f; leveller = 1f; peakGain = 1f
        at = 0; roomAt = 0
        beatL = 0f; beatR = 0f; amplitude = 0f; fast = 0f; slow = 0f; subL = 0f; subR = 0f
    }

    /** Soft, slightly asymmetric saturation on the 16 bit scale: adds harmonics, never clips harder. */
    private fun warm(x: Float, amount: Float): Float {
        val n = x / 32768f
        val drive = 1f + amount * 1.6f
        val shaped = (kotlin.math.tanh(n * drive + 0.08f * amount) - kotlin.math.tanh(0.08f * amount)) / kotlin.math.tanh(drive)
        return (n + (shaped - n) * amount) * 32768f
    }

    private fun harmonics(x: Float): Float {
        val n = x / 32768f
        // Even and odd harmonics of the low band, with the fundamental taken back out.
        return (kotlin.math.tanh(n * 4f + n * abs(n) * 4f) / 4f - n) * 32768f
    }

    fun process(inL: Float, inR: Float) {
        val p = params
        var l = inL
        var r = inR
        gain += aSmooth * (p.gain - gain)
        balance += aSmooth * (p.balance - balance)
        width += aSmooth * (p.width - width)
        spatialMix += aSmooth * ((if (p.spatial) 1f else 0f) - spatialMix)

        if (p.hiss > 0f) {
            // Downward expander on the top band only: quiet tape hiss drops, loud cymbals pass.
            hissL += aHiss * (l - hissL)
            hissR += aHiss * (r - hissR)
            val hl = l - hissL
            val hr = r - hissR
            val level = max(abs(hl), abs(hr))
            hissEnv += (if (level > hissEnv) aAttack else aRelease) * (level - hissEnv)
            val open = (hissEnv / 900f).coerceIn(0f, 1f)
            val keep = 1f - p.hiss * 0.9f * (1f - open)
            l = hissL + hl * keep
            r = hissR + hr * keep
        }
        if (filtersFor !== p) buildFilters(p)
        for (f in filters) {
            l = f.left(l)
            r = f.right(r)
        }
        if (p.vocal > 0f) {
            // Lead vocals sit in the centre: remove the centre but keep its bass.
            val centre = (l + r) * 0.5f
            vocalLow += aCross * 0.4f * (centre - vocalLow)
            val cut = (centre - vocalLow) * p.vocal
            l -= cut
            r -= cut
        }
        if (p.mono) {
            val m = (l + r) * 0.5f
            l = m
            r = m
        } else if (width != 1f) {
            val m = (l + r) * 0.5f
            val s = (l - r) * 0.5f * width
            l = m + s
            r = m - s
        }
        if (p.bass > 0f) {
            bassL += aBass * (l - bassL); bassL2 += aBass * (bassL - bassL2)
            bassR += aBass * (r - bassR); bassR2 += aBass * (bassR - bassR2)
            l += bassL2 * p.bass * 1.1f
            r += bassR2 * p.bass * 1.1f
        }
        if (p.sub > 0f) {
            // Adds harmonics of the deepest notes, so small speakers and earbuds can suggest them too.
            subL += aBass * (l - subL)
            subR += aBass * (r - subR)
            l += (harmonics(subL) * 0.8f + subL * 0.45f) * p.sub
            r += (harmonics(subR) * 0.8f + subR * 0.45f) * p.sub
        }
        if (p.punch > 0f) {
            // Transient shaper: lifts the start of each kick and snare, leaves the sustain alone.
            beatL += aBeat * (l - beatL)
            beatR += aBeat * (r - beatR)
            // Amplitude first, so a held bass note reads as level rather than as a stream of hits.
            val hit = max(abs(beatL), abs(beatR))
            amplitude = max(hit, amplitude - aFall * amplitude)
            fast += (if (amplitude > fast) aFastUp else aFall) * (amplitude - fast)
            slow += (if (amplitude > slow) aSlowUp else aFall) * (amplitude - slow)
            val attack = ((fast - slow * 1.12f) / (slow + 400f)).coerceIn(0f, 1.4f) * p.punch
            l += beatL * attack * 1.3f + (l - beatL) * attack * 0.25f
            r += beatR * attack * 1.3f + (r - beatR) * attack * 0.25f
        }
        if (p.clarity > 0f) {
            airL += aAir * (l - airL)
            airR += aAir * (r - airR)
            l += (l - airL) * p.clarity * 0.6f
            r += (r - airR) * p.clarity * 0.6f
        }
        if (p.crossfeed > 0f) {
            crossL += aCross * (l - crossL)
            crossR += aCross * (r - crossR)
            val mix = p.crossfeed * 0.45f
            val nl = (l + crossR * mix) / (1f + mix)
            r = (r + crossL * mix) / (1f + mix)
            l = nl
        }

        // Delay lines are fed all the time so switching 8D on never replays stale audio.
        delayL[at] = l
        delayR[at] = r
        if (spatialMix > 0.001f) {
            phase += 2 * PI / (p.circleSeconds * rate)
            if (phase > 2 * PI) phase -= 2 * PI
            val pan = sin(phase).toFloat()
            val behind = max(0f, -cos(phase).toFloat())
            val depth = p.depth * spatialMix
            val toRight = max(0f, pan) * depth
            val toLeft = max(0f, -pan) * depth
            // The far ear hears the sound a fraction later, softer and duller, like a real head.
            var sl = delayed(delayL, toRight * 0.00055f * rate)
            var sr = delayed(delayR, toLeft * 0.00055f * rate)
            shadowL += aShadow * (sl - shadowL)
            shadowR += aShadow * (sr - shadowR)
            sl += (shadowL - sl) * toRight * 0.7f
            sr += (shadowR - sr) * toLeft * 0.7f
            val rear = 1f - behind * 0.12f * depth
            sl *= (1f - toRight * 0.6f) * rear
            sr *= (1f - toLeft * 0.6f) * rear
            val wet = p.room * 0.28f * spatialMix
            val echoL = roomL[roomAt % roomL.size]
            val echoR = roomR[roomAt % roomR.size]
            roomL[roomAt % roomL.size] = sl + echoR * 0.3f
            roomR[roomAt % roomR.size] = sr + echoL * 0.3f
            roomAt = (roomAt + 1) % (roomL.size * roomR.size)
            l = (sl + echoR * wet) / (1f + wet * 0.5f)
            r = (sr + echoL * wet) / (1f + wet * 0.5f)
        }
        at = (at + 1) % delayL.size

        if (p.stable) {
            power += aPower * ((l * l + r * r) * 0.5f - power)
            val rms = sqrt(max(power, 0f))
            // Below the gate (silence, fade outs) hold the gain instead of pumping up noise.
            if (rms > 150f) {
                val target = (4200f / rms).pow(p.stableStrength).coerceIn(0.4f, 2.5f)
                leveller += aLevel * (target - leveller)
            }
        } else {
            leveller += aSmooth * (1f - leveller)
        }

        if (p.warmth > 0f) {
            l = warm(l, p.warmth)
            r = warm(r, p.warmth)
        }

        var squeeze = 1f
        if (p.compressor > 0f) {
            val level = max(abs(l), abs(r))
            compEnv += (if (level > compEnv) aAttack else aRelease) * (level - compEnv)
            val threshold = 9000f
            val ratio = 1f + p.compressor * 5f
            if (compEnv > threshold) squeeze = (compEnv / threshold).pow(1f / ratio - 1f)
            squeeze *= 1f + p.compressor * 0.7f
        }
        val g = gain * leveller * squeeze
        l *= g
        r *= g
        if (balance > 0) l *= 1 - balance else r *= 1 + balance

        // Linked peak limiter, then a soft knee as the last safety.
        val peak = max(abs(l), abs(r))
        val needed = if (peak > CEILING) CEILING / peak else 1f
        peakGain = if (needed < peakGain) needed else peakGain + aPeakRelease * (needed - peakGain)
        left = knee(l * peakGain)
        right = knee(r * peakGain)
    }

    private fun delayed(line: FloatArray, samples: Float): Float {
        val d = min(samples, (line.size - 2).toFloat())
        val whole = d.toInt()
        val part = d - whole
        val a = line[(at - whole + line.size) % line.size]
        val b = line[(at - whole - 1 + line.size) % line.size]
        return a + (b - a) * part
    }

    private fun knee(v: Float): Float {
        val start = CEILING
        val a = abs(v)
        if (a <= start) return v
        val over = (a - start) / (32_767f - start)
        val shaped = start + (32_767f - start) * (over / (1f + over))
        return if (v < 0) -shaped else shaped
    }

    private companion object {
        const val CEILING = 31_000f
    }
}

/** RBJ cookbook filters, one state per channel. */
class Biquad private constructor(private val b0: Float, private val b1: Float, private val b2: Float, private val a1: Float, private val a2: Float) {
    /** Gain in dB at one frequency, for drawing the response curve. */
    fun response(rate: Int, hz: Float): Float {
        val w = 2 * PI * hz / rate
        fun power(x: Double, y: Double, z: Double): Double {
            val re = x + y * cos(w) + z * cos(2 * w)
            val im = y * sin(w) + z * sin(2 * w)
            return re * re + im * im
        }
        return (10 * kotlin.math.log10(max(1e-12, power(b0.toDouble(), b1.toDouble(), b2.toDouble()) / power(1.0, a1.toDouble(), a2.toDouble())))).toFloat()
    }

    private var zl1 = 0f
    private var zl2 = 0f
    private var zr1 = 0f
    private var zr2 = 0f

    fun adopt(other: Biquad) {
        zl1 = other.zl1; zl2 = other.zl2; zr1 = other.zr1; zr2 = other.zr2
    }

    fun left(x: Float): Float {
        val y = b0 * x + zl1
        zl1 = b1 * x - a1 * y + zl2
        zl2 = b2 * x - a2 * y
        return y
    }

    fun right(x: Float): Float {
        val y = b0 * x + zr1
        zr1 = b1 * x - a1 * y + zr2
        zr2 = b2 * x - a2 * y
        return y
    }

    companion object {
        private fun of(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())

        fun peak(rate: Int, hz: Float, q: Float, gainDb: Float): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w = 2 * PI * hz / rate
            val alpha = sin(w) / (2 * q)
            return of(1 + alpha * a, -2 * cos(w), 1 - alpha * a, 1 + alpha / a, -2 * cos(w), 1 - alpha / a)
        }

        fun of(rate: Int, band: PeqBand): Biquad {
            val hz = band.hz.coerceIn(20f, 20_000f)
            val q = band.q.coerceIn(0.2f, 12f)
            val w = 2 * PI * hz / rate
            val c = cos(w)
            val alpha = sin(w) / (2 * q)
            return when (band.type) {
                PeqType.PEAK -> peak(rate, hz, q, band.gainDb.coerceIn(-18f, 18f))
                PeqType.LOW_SHELF -> shelf(rate, hz, band.gainDb.coerceIn(-18f, 18f), high = false)
                PeqType.HIGH_SHELF -> shelf(rate, hz, band.gainDb.coerceIn(-18f, 18f), high = true)
                PeqType.LOW_PASS -> of((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
                PeqType.HIGH_PASS -> of((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            }
        }

        fun shelf(rate: Int, hz: Float, gainDb: Float, high: Boolean): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w = 2 * PI * hz / rate
            val c = cos(w)
            val beta = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            val s = if (high) -1.0 else 1.0
            return of(
                a * ((a + 1) - s * (a - 1) * c + beta), s * 2 * a * ((a - 1) - s * (a + 1) * c), a * ((a + 1) - s * (a - 1) * c - beta),
                (a + 1) + s * (a - 1) * c + beta, -s * 2 * ((a - 1) + s * (a + 1) * c), (a + 1) + s * (a - 1) * c - beta,
            )
        }
    }
}
