package com.dawray.edity.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipOrderTest {
    @Test fun addKeepsPickOrderAndSkipsDuplicates() {
        val first = ClipOrder.add(emptyList(), listOf("a", "b"))
        assertEquals(listOf("a", "b"), first)
        assertEquals(listOf("a", "b", "c"), ClipOrder.add(first, listOf("b", "c", "c")))
    }

    @Test fun removeClosesTheGap() {
        val clips = listOf("a", "b", "c")
        val after = ClipOrder.remove(clips, "b")
        assertEquals(listOf("a", "c"), after)
        assertEquals(2, ClipOrder.numberOf(after, "c"))
        assertNull(ClipOrder.numberOf(after, "b"))
    }

    @Test fun unknownStyleFallsBackToFirstPreset() {
        assertEquals(StylePresets.first(), presetById("nope"))
        assertEquals("hype-fast-cut", presetById("hype-fast-cut").id)
    }
}
