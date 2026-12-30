package com.example.dram_app.audio

import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.VelocityLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * High-quality procedural drum sample synthesizer (48 kHz mono float PCM, pre-rendered in RAM).
 * Synthesizes 3 distinct velocity layers (Light / Medium / Heavy) per pad across all 3 kits:
 *  - Acoustic Rock Kit ("南加风情")
 *  - Chinese Percussion ("中国打击乐")
 *  - Electronic 808 Kit ("电子808")
 *
 * Pre-rendering to memory ensures zero file I/O and sub-millisecond voice dispatch on trigger.
 */
object DrumSampleSynthesizer {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    fun generateKitBank(kit: DrumKitType): Map<DrumPadId, Map<VelocityLevel, FloatArray>> {
        return DrumPadId.entries.associateWith { pad ->
            VelocityLevel.entries.associateWith { vel ->
                synthesizePad(kit, pad, vel)
            }
        }
    }

    fun generateMetronomeClick(accent: Boolean): FloatArray {
        val durationSec = if (accent) 0.055 else 0.040
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = FloatArray(count)
        val baseFreq = if (accent) 1680.0 else 1120.0
        val overtone = if (accent) 2640.0 else 1740.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * (if (accent) 75.0 else 95.0))
            val attack = (i / (SAMPLE_RATE * 0.0012)).coerceAtMost(1.0)
            val s = 0.75 * sin(TWO_PI * baseFreq * t) + 0.35 * sin(TWO_PI * overtone * t)
            out[i] = (s * env * attack * 0.65).toFloat()
        }
        return out
    }

    private fun synthesizePad(kit: DrumKitType, pad: DrumPadId, velocity: VelocityLevel): FloatArray {
        val intensity = when (velocity) {
            VelocityLevel.LIGHT -> 0.25
            VelocityLevel.MEDIUM -> 0.65
            VelocityLevel.HEAVY -> 1.15
        }
        val raw = when (kit) {
            DrumKitType.ACOUSTIC_ROCK -> when (pad) {
                DrumPadId.KICK -> synthAcousticKick(intensity)
                DrumPadId.SNARE -> synthAcousticSnare(intensity)
                DrumPadId.HIHAT_CLOSED -> synthHiHat(closed = true, intensity = intensity, electronic = false)
                DrumPadId.TOM_HIGH -> synthTom(225.0, 132.0, 0.36, intensity)
                DrumPadId.TOM_MID -> synthTom(172.0, 96.0, 0.42, intensity)
                DrumPadId.TOM_FLOOR -> synthTom(122.0, 62.0, 0.52, intensity)
                DrumPadId.CRASH -> synthCymbal(isRide = false, intensity = intensity)
                DrumPadId.RIDE -> synthCymbal(isRide = true, intensity = intensity)
            }

            DrumKitType.CHINESE_PERCUSSION -> when (pad) {
                DrumPadId.KICK -> synthChineseBigDrum(intensity)
                DrumPadId.SNARE -> synthChineseTanggu(195.0, 125.0, 0.34, intensity)
                DrumPadId.TOM_HIGH -> synthChineseTanggu(255.0, 175.0, 0.28, intensity)
                DrumPadId.TOM_MID -> synthChineseTanggu(165.0, 108.0, 0.38, intensity)
                DrumPadId.HIHAT_CLOSED -> synthChineseRimClack(intensity)
                DrumPadId.CRASH -> synthChineseCymbal(small = false, intensity = intensity)
                DrumPadId.RIDE -> synthChineseGong(intensity)
                DrumPadId.TOM_FLOOR -> synthWoodblock(intensity)
            }

            DrumKitType.ELECTRONIC_808 -> when (pad) {
                DrumPadId.KICK -> synth808Kick(intensity)
                DrumPadId.SNARE -> synth808Snare(intensity)
                DrumPadId.HIHAT_CLOSED -> synthHiHat(closed = true, intensity = intensity, electronic = true)
                DrumPadId.TOM_HIGH -> synth808Tom(270.0, 145.0, 0.28, intensity)
                DrumPadId.TOM_MID -> synth808Tom(195.0, 102.0, 0.32, intensity)
                DrumPadId.TOM_FLOOR -> synth808Clap(intensity)
                DrumPadId.CRASH -> synthCymbal(isRide = false, intensity = intensity * 0.92)
                DrumPadId.RIDE -> synth808Cowbell(intensity)
            }
        }
        return normalizePeak(raw, targetPeak = 0.92f)
    }

    private fun synthAcousticKick(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.44).toInt()
        val out = FloatArray(count)
        val rng = Random(101)
        var phase = 0.0
        var subPhase = 0.0
        var lpNoise = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 46.0 + (125.0 + 35.0 * intensity) * exp(-t * 34.0)
            phase += TWO_PI * freq / SAMPLE_RATE
            subPhase += TWO_PI * (freq * 0.5) / SAMPLE_RATE

            val bodyEnv = exp(-t * 7.8)
            val attack = (i / (SAMPLE_RATE * 0.0015)).coerceAtMost(1.0)
            val body = (sin(phase) * 0.85 + sin(subPhase) * 0.25) * bodyEnv

            // Beater click transient
            val white = rng.nextDouble(-1.0, 1.0)
            lpNoise = lpNoise * 0.72 + white * 0.28
            val clickEnv = exp(-t * 160.0)
            val click = (lpNoise * 0.55 + sin(TWO_PI * 1950.0 * t) * 0.35) * clickEnv * (0.4 + 0.6 * intensity)

            val driven = tanh((body + click) * (1.25 + 0.45 * intensity))
            out[i] = (driven * attack).toFloat()
        }
        return out
    }

    private fun synthAcousticSnare(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.34).toInt()
        val out = FloatArray(count)
        val rng = Random(202)
        var phase1 = 0.0
        var phase2 = 0.0
        var hpPrevIn = 0.0
        var hpPrevOut = 0.0
        var lpState = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val f1 = 178.0 + 85.0 * exp(-t * 48.0)
            val f2 = 328.0 + 95.0 * exp(-t * 52.0)
            phase1 += TWO_PI * f1 / SAMPLE_RATE
            phase2 += TWO_PI * f2 / SAMPLE_RATE

            val shellEnv = exp(-t * 15.5)
            val shell = (sin(phase1) * 0.65 + sin(phase2) * 0.35) * shellEnv

            // Crisp snare wire buzz (band-passed noise)
            val white = rng.nextDouble(-1.0, 1.0)
            val hp = 0.86 * (hpPrevOut + white - hpPrevIn)
            hpPrevIn = white
            hpPrevOut = hp
            lpState = lpState * (0.38 - 0.16 * intensity) + hp * (0.62 + 0.16 * intensity)

            val wireEnv = exp(-t * (12.0 - 2.0 * intensity))
            val crackEnv = exp(-t * 110.0)
            val wires = lpState * wireEnv * (0.60 + 0.45 * intensity)
            val crack = hp * crackEnv * (0.45 + 0.45 * intensity)

            val attack = (i / (SAMPLE_RATE * 0.0008)).coerceAtMost(1.0)
            out[i] = (tanh((shell * 0.85 + wires + crack) * 1.3) * attack).toFloat()
        }
        return out
    }

    private fun synthTom(startHz: Double, endHz: Double, durationSec: Double, intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = FloatArray(count)
        val rng = Random(startHz.toInt())
        var phase = 0.0
        var overPhase = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = endHz + (startHz - endHz) * exp(-t * 18.0)
            phase += TWO_PI * freq / SAMPLE_RATE
            overPhase += TWO_PI * (freq * 1.58) / SAMPLE_RATE

            val env = exp(-t * (5.8 / durationSec * 0.48))
            val overEnv = exp(-t * 16.0)
            val stickEnv = exp(-t * 120.0)
            val stick = rng.nextDouble(-1.0, 1.0) * stickEnv * (0.25 + 0.35 * intensity)

            val tone = sin(phase) * env + sin(overPhase) * overEnv * (0.18 + 0.22 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.0012)).coerceAtMost(1.0)
            out[i] = (tanh((tone + stick) * 1.2) * attack).toFloat()
        }
        return out
    }

    private fun synthHiHat(closed: Boolean, intensity: Double, electronic: Boolean): FloatArray {
        val durationSec = if (closed) 0.095 else 0.46
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = FloatArray(count)
        val rng = Random(if (closed) 303 else 304)
        // Classic 6 inharmonic metallic ratios
        val freqs = if (electronic) {
            doubleArrayOf(263.0, 400.0, 421.0, 474.0, 587.0, 845.0)
        } else {
            doubleArrayOf(312.0, 448.0, 567.0, 718.0, 962.0, 1340.0)
        }
        var hp1In = 0.0
        var hp1Out = 0.0
        var hp2In = 0.0
        var hp2Out = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var metal = 0.0
            for (f in freqs) {
                val s = sin(TWO_PI * f * t)
                metal += if (s >= 0.0) 0.16 else -0.16
            }
            val noise = rng.nextDouble(-1.0, 1.0) * (if (electronic) 0.55 else 0.85)
            val src = metal * (0.55 + 0.25 * intensity) + noise

            // 2-stage high-pass filter for airy bright sizzle
            val h1 = 0.91 * (hp1Out + src - hp1In)
            hp1In = src
            hp1Out = h1
            val h2 = 0.88 * (hp2Out + h1 - hp2In)
            hp2In = h1
            hp2Out = h2

            val decayRate = if (closed) 42.0 else 6.8
            val env = exp(-t * decayRate)
            val attack = (i / (SAMPLE_RATE * 0.001)).coerceAtMost(1.0)
            out[i] = (h2 * env * attack).toFloat()
        }
        return out
    }

    private fun synthCymbal(isRide: Boolean, intensity: Double): FloatArray {
        val durationSec = if (isRide) 0.85 else 1.15
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = FloatArray(count)
        val rng = Random(if (isRide) 404 else 405)
        val partials = if (isRide) {
            doubleArrayOf(415.0, 678.0, 1120.0, 1890.0, 2940.0, 4420.0)
        } else {
            doubleArrayOf(338.0, 514.0, 795.0, 1240.0, 2130.0, 3480.0)
        }
        var hpIn = 0.0
        var hpOut = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var shimmer = 0.0
            for (k in partials.indices) {
                val f = partials[k]
                val mod = sin(TWO_PI * (f * 1.414) * t) * (1.2 + intensity)
                shimmer += sin(TWO_PI * f * t + mod) * (0.24 / (1.0 + k * 0.25))
            }
            val white = rng.nextDouble(-1.0, 1.0)
            val hp = 0.90 * (hpOut + white - hpIn)
            hpIn = white
            hpOut = hp

            val washEnv = exp(-t * (if (isRide) 3.4 else 2.6))
            val pingEnv = exp(-t * (if (isRide) 24.0 else 40.0))
            val ping = sin(TWO_PI * (if (isRide) 2720.0 else 1980.0) * t) * pingEnv * (if (isRide) 0.55 else 0.25)

            val mix = shimmer * washEnv * 0.65 + hp * washEnv * (if (isRide) 0.35 else 0.62) + ping * (0.6 + 0.4 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.002)).coerceAtMost(1.0)
            out[i] = (tanh(mix * 1.15) * attack).toFloat()
        }
        return out
    }

    // --- Chinese Percussion Kit ("中国打击乐") ---

    private fun synthChineseBigDrum(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.72).toInt()
        val out = FloatArray(count)
        val rng = Random(501)
        var phase = 0.0
        var overPhase = 0.0
        var lp = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val f = 54.0 + (58.0 + 18.0 * intensity) * exp(-t * 14.0)
            phase += TWO_PI * f / SAMPLE_RATE
            overPhase += TWO_PI * (f * 1.52) / SAMPLE_RATE

            val body = (sin(phase) * 0.82 + sin(overPhase) * 0.28 * exp(-t * 6.0)) * exp(-t * 4.2)
            val n = rng.nextDouble(-1.0, 1.0)
            lp = lp * 0.82 + n * 0.18
            val skinSlap = lp * exp(-t * 75.0) * (0.45 + 0.45 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.002)).coerceAtMost(1.0)

            out[i] = (tanh((body + skinSlap) * 1.35) * attack).toFloat()
        }
        return out
    }

    private fun synthChineseTanggu(startHz: Double, endHz: Double, durationSec: Double, intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = FloatArray(count)
        val rng = Random(startHz.toInt() + 17)
        var phase = 0.0
        var p2 = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val f = endHz + (startHz - endHz) * exp(-t * 22.0)
            phase += TWO_PI * f / SAMPLE_RATE
            p2 += TWO_PI * (f * 1.68) / SAMPLE_RATE
            val env = exp(-t * 9.0)
            val slap = rng.nextDouble(-1.0, 1.0) * exp(-t * 95.0) * (0.3 + 0.35 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.0012)).coerceAtMost(1.0)
            out[i] = (tanh((sin(phase) * 0.78 + sin(p2) * 0.32 * exp(-t * 14.0)) * env + slap) * attack).toFloat()
        }
        return out
    }

    private fun synthChineseRimClack(intensity: Double): FloatArray {
        // Horizontal strike / 敲大鼓边缘木声 (per teacher's PPT 创意空气鼓.pdf!)
        val count = (SAMPLE_RATE * 0.11).toInt()
        val out = FloatArray(count)
        val rng = Random(505)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 42.0)
            val wood = sin(TWO_PI * 860.0 * t) * 0.65 +
                sin(TWO_PI * 1540.0 * t) * 0.42 * exp(-t * 65.0) +
                sin(TWO_PI * 2410.0 * t) * 0.22 * exp(-t * 90.0)
            val click = rng.nextDouble(-1.0, 1.0) * exp(-t * 160.0) * (0.3 + 0.4 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.0006)).coerceAtMost(1.0)
            out[i] = (tanh((wood * env + click) * 1.3) * attack).toFloat()
        }
        return out
    }

    private fun synthChineseGong(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 1.25).toInt()
        val out = FloatArray(count)
        val rng = Random(506)
        var basePhase = 0.0
        val ratios = doubleArrayOf(1.0, 1.34, 1.89, 2.47, 3.18)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            // Iconic Chinese opera gong subtle downward pitch bend + shimmer
            val fundamental = 158.0 - 16.0 * (1.0 - exp(-t * 3.5))
            basePhase += TWO_PI * fundamental / SAMPLE_RATE
            val shimmerLfo = 1.0 + 0.14 * sin(TWO_PI * 7.5 * t)
            var sum = 0.0
            for (k in ratios.indices) {
                val r = ratios[k]
                val amp = 0.48 / (1.0 + k * 0.55)
                val partialDecay = exp(-t * (1.9 + k * 0.6))
                sum += sin(basePhase * r + 0.4 * sin(TWO_PI * (fundamental * r * 0.5) * t)) * amp * partialDecay
            }
            val splash = rng.nextDouble(-1.0, 1.0) * exp(-t * 12.0) * (0.2 + 0.25 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.004)).coerceAtMost(1.0)
            out[i] = (tanh((sum * shimmerLfo + splash) * 1.25) * attack).toFloat()
        }
        return out
    }

    private fun synthChineseCymbal(small: Boolean, intensity: Double): FloatArray {
        val duration = if (small) 0.42 else 0.78
        val count = (SAMPLE_RATE * duration).toInt()
        val out = FloatArray(count)
        val rng = Random(if (small) 507 else 508)
        val base = if (small) 780.0 else 440.0
        var hpIn = 0.0
        var hpOut = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val w = rng.nextDouble(-1.0, 1.0)
            val hp = 0.85 * (hpOut + w - hpIn)
            hpIn = w
            hpOut = hp
            val clash = sin(TWO_PI * base * t + 2.2 * sin(TWO_PI * base * 1.47 * t)) * 0.5 +
                sin(TWO_PI * base * 2.13 * t) * 0.35 + hp * 0.75
            val env = exp(-t * (if (small) 8.5 else 4.2))
            val attack = (i / (SAMPLE_RATE * 0.0015)).coerceAtMost(1.0)
            out[i] = (tanh(clash * env * (1.0 + 0.3 * intensity)) * attack).toFloat()
        }
        return out
    }

    private fun synthWoodblock(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.14).toInt()
        val out = FloatArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 32.0)
            val tone = sin(TWO_PI * 685.0 * t) * 0.75 +
                sin(TWO_PI * 1045.0 * t) * 0.32 * exp(-t * 50.0) +
                cos(TWO_PI * 1920.0 * t) * 0.14 * exp(-t * 95.0) * intensity
            val attack = (i / (SAMPLE_RATE * 0.0008)).coerceAtMost(1.0)
            out[i] = (tone * env * attack).toFloat()
        }
        return out
    }

    // --- Electronic 808 Kit ---

    private fun synth808Kick(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.62).toInt()
        val out = FloatArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 42.0 + 135.0 * exp(-t * 42.0)
            phase += TWO_PI * freq / SAMPLE_RATE
            val env = exp(-t * 4.6)
            val attack = (i / (SAMPLE_RATE * 0.001)).coerceAtMost(1.0)
            out[i] = (tanh(sin(phase) * env * (1.35 + 0.4 * intensity)) * attack).toFloat()
        }
        return out
    }

    private fun synth808Snare(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.28).toInt()
        val out = FloatArray(count)
        val rng = Random(808)
        var hpIn = 0.0
        var hpOut = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val tone = (sin(TWO_PI * 188.0 * t) + 0.6 * sin(TWO_PI * 332.0 * t)) * exp(-t * 22.0)
            val w = rng.nextDouble(-1.0, 1.0)
            val hp = 0.88 * (hpOut + w - hpIn)
            hpIn = w
            hpOut = hp
            val noise = hp * exp(-t * 14.0) * (0.55 + 0.45 * intensity)
            val attack = (i / (SAMPLE_RATE * 0.0007)).coerceAtMost(1.0)
            out[i] = (tanh((tone * 0.75 + noise) * 1.25) * attack).toFloat()
        }
        return out
    }

    private fun synth808Tom(startHz: Double, endHz: Double, duration: Double, intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * duration).toInt()
        val out = FloatArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = endHz + (startHz - endHz) * exp(-t * 25.0)
            phase += TWO_PI * freq / SAMPLE_RATE
            val env = exp(-t * 9.5)
            val attack = (i / (SAMPLE_RATE * 0.001)).coerceAtMost(1.0)
            out[i] = (tanh(sin(phase) * env * (1.2 + 0.3 * intensity)) * attack).toFloat()
        }
        return out
    }

    private fun synth808Clap(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.26).toInt()
        val out = FloatArray(count)
        val rng = Random(809)
        var bp1 = 0.0
        var bp2 = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            // 3 staggered clap bursts + reverberant tail
            val burst = when {
                t < 0.011 -> exp(-t * 260.0)
                t < 0.022 -> exp(-(t - 0.011) * 260.0)
                t < 0.033 -> exp(-(t - 0.022) * 240.0)
                else -> exp(-(t - 0.033) * 18.0) * 0.85
            }
            val n = rng.nextDouble(-1.0, 1.0)
            bp1 += 0.28 * (n - bp1)
            bp2 += 0.14 * (bp1 - bp2)
            val band = bp1 - bp2
            out[i] = (tanh(band * burst * (3.2 + intensity))).toFloat()
        }
        return out
    }

    private fun synth808Cowbell(intensity: Double): FloatArray {
        val count = (SAMPLE_RATE * 0.24).toInt()
        val out = FloatArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val sq1 = if (sin(TWO_PI * 540.0 * t) >= 0) 1.0 else -1.0
            val sq2 = if (sin(TWO_PI * 800.0 * t) >= 0) 1.0 else -1.0
            val env = 0.4 * exp(-t * 60.0) + 0.6 * exp(-t * 14.0)
            val attack = (i / (SAMPLE_RATE * 0.0008)).coerceAtMost(1.0)
            out[i] = ((sq1 * 0.55 + sq2 * 0.45) * env * attack * (0.55 + 0.2 * intensity)).toFloat()
        }
        return out
    }

    private fun normalizePeak(samples: FloatArray, targetPeak: Float): FloatArray {
        var maxAbs = 0f
        for (s in samples) {
            val a = if (s >= 0f) s else -s
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs < 1e-5f) return samples
        val scale = targetPeak / maxAbs
        for (i in samples.indices) {
            samples[i] *= scale
        }
        return samples
    }
}
