package com.dawray.edity.look

import com.dawray.edity.plan.Grade
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorGradeTest {
    @Test fun neutralGradeIsIdentity() {
        val m = ColorGrade.columnMajor(Grade())
        val id = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        assertArrayEquals(id, m, 1e-6f)
        assertTrue(Grade().isNeutral)
    }

    @Test fun monoMakesGrey() {
        val c = ColorGrade.apply(Grade(filter = "mono"), 0.9, 0.2, 0.1)
        assertEquals(c[0], c[1], 1e-9)
        assertEquals(c[1], c[2], 1e-9)
    }

    @Test fun brightnessLiftsAndContrastSpreads() {
        assertTrue(ColorGrade.apply(Grade(brightness = 0.5), 0.5, 0.5, 0.5)[0] > 0.5)
        val hi = ColorGrade.apply(Grade(contrast = 0.5), 0.8, 0.8, 0.8)[0]
        val lo = ColorGrade.apply(Grade(contrast = 0.5), 0.2, 0.2, 0.2)[0]
        assertTrue(hi > 0.8 && lo < 0.2)
        // Mid grey stays put under contrast.
        assertEquals(0.5, ColorGrade.apply(Grade(contrast = 0.7), 0.5, 0.5, 0.5)[0], 1e-9)
    }

    @Test fun warmthTiltsRedOverBlue() {
        val c = ColorGrade.apply(Grade(warmth = 1.0), 0.5, 0.5, 0.5)
        assertTrue(c[0] > c[2])
    }

    @Test fun filterStrengthScales() {
        val half = ColorGrade.combined(Grade(filter = "warm", intensity = 0.5))
        assertEquals(0.3, half[3], 1e-9)
    }
}
