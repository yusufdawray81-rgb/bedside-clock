package com.dawray.edity.render

import org.junit.Assert.assertTrue
import org.junit.Test

class SharedDisplayTest {
    @Test fun `previews get Edity's own count of the display, also the second time`() {
        assertTrue(SharedDisplay.install())
        assertTrue(SharedDisplay.install())
    }
}
