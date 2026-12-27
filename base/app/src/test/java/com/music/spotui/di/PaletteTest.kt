package com.music.spotui.di

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    @Test fun paleCoverColoursAreDarkenedForWhiteText() {
        val pale = Color(0xFFFFF176)
        val out = Palette.readableUnderWhite(pale)
        assertTrue("still too bright: ${out.luminance()}", out.luminance() <= 0.14f + 0.001f)
        assertTrue(out.luminance() < pale.luminance())
    }

    @Test fun darkCoverColoursAreLeftAlone() {
        val dark = Color(0xFF102030)
        assertEquals(dark, Palette.readableUnderWhite(dark))
    }

    @Test fun neutralIsDarkEnoughForWhiteText() {
        assertTrue(Palette.NEUTRAL.luminance() <= 0.14f)
    }
}
