package com.music.spotui.data.preferences

import com.music.spotui.di.EqBands
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One AutoEQ parametric-EQ profile (the JSON ParametricEQ files and the classic "Filter N: ON …"
 * text files from the AutoEQ project). The app's equalizer is a fixed ten-band graphic equalizer,
 * so [toTenBand] samples the profile's combined frequency response at the ten band centres and
 * clamps the result; the curve keeps the profile's tone and preamp even though it is not a
 * one-to-one biquad copy. Pure Kotlin, no Android dependencies, so it is unit-tested directly.
 */
data class AutoEqProfile(
    val name: String?,
    val preampDb: Float,
    val filters: List<AutoEqFilter>,
) {
    data class AutoEqFilter(
        val type: FilterType,
        val frequencyHz: Float,
        val gainDb: Float,
        val q: Float,
    )

    enum class FilterType { PEAK, LOW_SHELF, HIGH_SHELF }

    /** The profile's response in dB at [frequencyHz] (48 kHz reference, enough for the 31 Hz–16 kHz bands). */
    fun responseDb(frequencyHz: Float): Float {
        var sum = 0.0
        val fs = 48_000.0
        val w = 2.0 * PI * frequencyHz.toDouble().coerceIn(1.0, fs * 0.45) / fs
        for (f in filters) {
            if (abs(f.gainDb) < 0.001f) continue
            val f0 = f.frequencyHz.toDouble().coerceIn(1.0, fs * 0.45)
            val w0 = 2.0 * PI * f0 / fs
            val a = 10.0.pow(f.gainDb.toDouble() / 40.0)
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * f.q.toDouble().coerceAtLeast(0.05))
            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double
            when (f.type) {
                FilterType.PEAK -> {
                    b0 = 1 + alpha * a
                    b1 = -2 * cosW0
                    b2 = 1 - alpha * a
                    a0 = 1 + alpha / a
                    a1 = -2 * cosW0
                    a2 = 1 - alpha / a
                }
                FilterType.LOW_SHELF -> {
                    val twoSqrtAAlpha = 2 * sqrt(a) * alpha
                    b0 = a * ((a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha)
                    b1 = 2 * a * ((a - 1) - (a + 1) * cosW0)
                    b2 = a * ((a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha
                    a1 = -2 * ((a - 1) + (a + 1) * cosW0)
                    a2 = (a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha
                }
                FilterType.HIGH_SHELF -> {
                    val twoSqrtAAlpha = 2 * sqrt(a) * alpha
                    b0 = a * ((a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha)
                    b1 = -2 * a * ((a - 1) + (a + 1) * cosW0)
                    b2 = a * ((a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha
                    a1 = 2 * ((a - 1) - (a + 1) * cosW0)
                    a2 = (a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha
                }
            }
            val cos1 = cos(w)
            val sin1 = sin(w)
            val cos2 = cos(2 * w)
            val sin2 = sin(2 * w)
            val nr = b0 + b1 * cos1 + b2 * cos2
            val ni = -b1 * sin1 - b2 * sin2
            val dr = a0 + a1 * cos1 + a2 * cos2
            val di = -a1 * sin1 - a2 * sin2
            val num = nr * nr + ni * ni
            val den = dr * dr + di * di
            val mag = sqrt(num / den.coerceAtLeast(1e-15))
            sum += 20.0 * log10(mag.coerceAtLeast(1e-9))
        }
        return sum.toFloat()
    }

    /**
     * Combines the profile into the app's 10 graphic bands and preamp. The preamp is the
     * profile's own (or, when it omitted one, just enough to keep the curve from clipping).
     */
    fun toTenBand(): Pair<FloatArray, Float> {
        val gains = FloatArray(EqBands.FREQUENCIES.size) { i ->
            responseDb(EqBands.FREQUENCIES[i]).coerceIn(EqBands.MIN_DB, EqBands.MAX_DB)
        }
        val peak = EqBands.FREQUENCIES.indices.maxOfOrNull { responseDb(EqBands.FREQUENCIES[it]) } ?: 0f
        val preamp = if (preampDb != 0f) preampDb else -peak.coerceAtLeast(0f)
        return gains to preamp.coerceIn(EqBands.PREAMP_MIN_DB, EqBands.PREAMP_MAX_DB)
    }

    companion object {
        /**
         * Parses either AutoEQ format; null when neither format yields a usable profile.
         * JSON keys are read defensively because AutoEQ and third-party exporters differ in
         * casing and in `gain_db` vs `gain`.
         */
        fun parse(text: String): AutoEqProfile? {
            val trimmed = text.trim().removePrefix("\uFEFF")
            if (trimmed.isEmpty()) return null
            val json = if (trimmed.startsWith("{")) parseJson(trimmed) else null
            return json ?: parseText(trimmed)
        }

        private fun parseJson(text: String): AutoEqProfile? = runCatching {
            val root = JSONObject(text)
            val parameters = root.optJSONObject("parameters") ?: root
            val bands = parameters.optJSONArray("bands") ?: parameters.optJSONArray("filters") ?: return null
            val filters = ArrayList<AutoEqFilter>()
            for (i in 0 until bands.length()) {
                val b = bands.optJSONObject(i) ?: continue
                val type = parseType(b.optString("type")) ?: continue
                val freq = (b.optDouble("frequency", Double.NaN)).takeIf { !it.isNaN() }?.toFloat()
                    ?: b.optDouble("fc", Double.NaN).takeIf { !it.isNaN() }?.toFloat() ?: continue
                val gain = (b.optDouble("gain_db", Double.NaN)).takeIf { !it.isNaN() }?.toFloat()
                    ?: b.optDouble("gain", Double.NaN).takeIf { !it.isNaN() }?.toFloat() ?: continue
                val q = b.optDouble("q", 0.707).toFloat().takeIf { it > 0f } ?: 0.707f
                if (freq <= 0f || gain.isNaN()) continue
                filters += AutoEqFilter(type, freq, gain, q)
            }
            if (filters.isEmpty()) return null
            val preamp = (parameters.optDouble("preamp", Double.NaN)).takeIf { !it.isNaN() }?.toFloat()
                ?: parameters.optDouble("preamp_db", 0.0).toFloat()
            AutoEqProfile(root.optString("name").takeIf { it.isNotBlank() } ?: root.optString("model").takeIf { it.isNotBlank() }, preamp, filters)
        }.getOrNull()

        private fun parseText(text: String): AutoEqProfile? {
            var preamp = 0f
            var sawPreamp = false
            val filters = ArrayList<AutoEqFilter>()
            val filterLine = Regex(
                """Filter\s+\d+\s*:\s*(ON|OFF)\s+(\w+)\s+Fc\s+([\d.]+)\s*Hz\s+Gain\s+([+-]?[\d.]+)\s*dB\s+Q\s+([\d.]+)""",
                RegexOption.IGNORE_CASE,
            )
            val preampLine = Regex("""Preamp\s*:\s*([+-]?[\d.]+)\s*dB""", RegexOption.IGNORE_CASE)
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                val pm = preampLine.find(line)
                if (pm != null) {
                    preamp = pm.groupValues[1].toFloatOrNull() ?: preamp
                    sawPreamp = true
                    continue
                }
                val m = filterLine.find(line) ?: continue
                if (!m.groupValues[1].equals("ON", ignoreCase = true)) continue
                val type = parseType(m.groupValues[2]) ?: continue
                val freq = m.groupValues[3].toFloatOrNull() ?: continue
                val gain = m.groupValues[4].toFloatOrNull() ?: continue
                val q = m.groupValues[5].toFloatOrNull()?.takeIf { it > 0f } ?: 0.707f
                filters += AutoEqFilter(type, freq, gain, q)
            }
            if (filters.isEmpty()) return null
            return AutoEqProfile(null, if (sawPreamp) preamp else 0f, filters)
        }

        private fun parseType(raw: String): FilterType? = when (raw.trim().uppercase()) {
            "PEAK", "PEAKING", "PK", "BELL", "PK_EQ" -> FilterType.PEAK
            "LOW_SHELF", "LOWSHELF", "LS", "LSC", "LSQ" -> FilterType.LOW_SHELF
            "HIGH_SHELF", "HIGHSHELF", "HS", "HSC", "HSQ" -> FilterType.HIGH_SHELF
            else -> null
        }
    }
}
