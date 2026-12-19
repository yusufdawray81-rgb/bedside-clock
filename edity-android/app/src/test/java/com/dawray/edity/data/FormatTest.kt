package com.dawray.edity.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun ages() {
        val now = 1_000_000_000_000L
        assertEquals("now", Format.age(now, now - 30_000))
        assertEquals("2m", Format.age(now, now - 120_000))
        assertEquals("17h", Format.age(now, now - 17 * 3_600_000L))
        assertEquals("2d", Format.age(now, now - 2 * 86_400_000L))
        assertEquals("3w", Format.age(now, now - 21 * 86_400_000L))
        assertEquals("now", Format.age(now, now + 5000))
    }

    @Test fun sizes() {
        assertEquals("850 KB", Format.size(850_000))
        assertEquals("33 MB", Format.size(33_400_000))
        assertEquals("1.2 GB", Format.size(1_200_000_000))
        assertEquals("0 KB", Format.size(0))
    }

    @Test fun times() {
        assertEquals("00:00", Format.time(0.0))
        assertEquals("00:15", Format.time(15.9))
        assertEquals("01:02", Format.time(62.0))
        assertEquals("1:00:05", Format.time(3605.0))
    }
}
