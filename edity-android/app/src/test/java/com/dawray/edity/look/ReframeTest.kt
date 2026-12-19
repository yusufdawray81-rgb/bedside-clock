package com.dawray.edity.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReframeTest {
    @Test fun portraitFootageNeedsNoReframe() {
        assertNull(Layout.cropCenter(0.3, 1080, 1920, 1080, 1920))
    }

    @Test fun wideFootageCentresOnTheFace() {
        // 16:9 into 9:16 shows 31.6% of the width.
        assertEquals(0.3, Layout.cropCenter(0.3, 1920, 1080, 1080, 1920)!!, 1e-9)
        val visible = (1080.0 / 1920) / (1920.0 / 1080)
        // A face at the very edge still keeps the crop inside the picture.
        assertEquals(visible / 2, Layout.cropCenter(0.02, 1920, 1080, 1080, 1920)!!, 1e-9)
        assertEquals(1 - visible / 2, Layout.cropCenter(0.99, 1920, 1080, 1080, 1920)!!, 1e-9)
    }

    @Test fun facesMoveIntoTheReframedCrop() {
        val face = Box(0.25, 0.3, 0.35, 0.5)
        // Centred crop: a face at 30% of a wide frame is off to the left, outside.
        val centred = Layout.toOutput(face, 1920, 1080, 1080, 1920)
        assertEquals(0.0, centred.left, 1e-9)
        // Reframed on the face: it sits in the middle.
        val framed = Layout.toOutput(face, 1920, 1080, 1080, 1920, centerX = 0.3)
        assertEquals(0.5, framed.centerX, 1e-6)
        // Default stays exactly as before.
        assertEquals(Layout.toOutput(face, 1080, 1920, 1080, 1920), Layout.toOutput(face, 1080, 1920, 1080, 1920, 0.5))
    }
}
