package com.music.spotui.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqProfileTest {
    @Test fun parsesAutoEqJsonParametricEq() {
        val text = """
            {
              "type": "parametric_eq",
              "parameters": {
                "preamp": -6.2,
                "bands": [
                  {"type": "LOW_SHELF", "frequency": 105.0, "gain_db": 5.5, "q": 0.7},
                  {"type": "PEAKING", "frequency": 1000.0, "gain_db": -2.0, "q": 1.41},
                  {"type": "HIGH_SHELF", "frequency": 10000.0, "gain_db": 3.0, "q": 0.7},
                  {"type": "PEAKING", "frequency": 0.0, "gain_db": 3.0, "q": 1.0}
                ]
              }
            }
        """.trimIndent()
        val p = AutoEqProfile.parse(text)
        assertNotNull(p)
        assertEquals(-6.2f, p!!.preampDb, 0.001f)
        assertEquals(3, p.filters.size)
        assertEquals(AutoEqProfile.FilterType.LOW_SHELF, p.filters[0].type)
        assertEquals(AutoEqProfile.FilterType.PEAK, p.filters[1].type)
        assertEquals(AutoEqProfile.FilterType.HIGH_SHELF, p.filters[2].type)
    }

    @Test fun parsesAutoEqTextFormat() {
        val text = """
            Preamp: -5.0 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.0 dB Q 0.70
            Filter 2: ON PK Fc 1000 Hz Gain -2.5 dB Q 1.41
            Filter 3: OFF HSC Fc 10000 Hz Gain 2.0 dB Q 0.70
        """.trimIndent()
        val p = AutoEqProfile.parse(text)
        assertNotNull(p)
        assertEquals(-5.0f, p!!.preampDb, 0.001f)
        assertEquals(2, p.filters.size)
        assertEquals(1000f, p.filters[1].frequencyHz, 0.001f)
        assertEquals(-2.5f, p.filters[1].gainDb, 0.001f)
    }

    @Test fun rejectsGarbageAndEmptyProfiles() {
        assertNull(AutoEqProfile.parse(""))
        assertNull(AutoEqProfile.parse("not an autoeq profile"))
        assertNull(AutoEqProfile.parse("""{"parameters":{"bands":[]}}"""))
    }

    @Test fun responseAndTenBandFitKeepTheTone() {
        val p = AutoEqProfile(
            name = "Test",
            preampDb = -4f,
            filters = listOf(AutoEqProfile.AutoEqFilter(AutoEqProfile.FilterType.PEAK, 1000f, 6f, 1.41f)),
        )
        // A +6 dB bell at 1 kHz lifts the 1 kHz band and leaves the far bands nearly alone.
        assertTrue(p.responseDb(1000f) > 5.5f)
        assertTrue(p.responseDb(31f) < 0.2f)
        val (gains, preamp) = p.toTenBand()
        assertEquals(10, gains.size)
        assertTrue(gains[5] > 4.5f)
        assertTrue(gains[0] < 0.2f)
        assertEquals(-4f, preamp, 0.001f)
    }

    @Test fun noPreampAddsHeadroomForPositiveCurves() {
        val p = AutoEqProfile(null, 0f, listOf(AutoEqProfile.AutoEqFilter(AutoEqProfile.FilterType.PEAK, 500f, 6f, 1.41f)))
        val (_, preamp) = p.toTenBand()
        assertTrue(preamp < 0f)
        assertTrue(preamp >= -12f)
    }
}
