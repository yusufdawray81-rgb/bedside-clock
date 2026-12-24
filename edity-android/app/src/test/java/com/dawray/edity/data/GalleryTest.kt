package com.dawray.edity.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryTest {
    @Test fun `asks for the right thing on each Android`() {
        assertArrayEquals(arrayOf("android.permission.READ_EXTERNAL_STORAGE"), Gallery.permissionsFor(32, false))
        assertArrayEquals(arrayOf("android.permission.READ_MEDIA_VIDEO"), Gallery.permissionsFor(33, false))
        assertArrayEquals(arrayOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"), Gallery.permissionsFor(36, true))
    }

    @Test fun `biggest albums come first and nameless ones get no button`() {
        val names = listOf("WhatsApp", "Camera", "Camera", "", "")
        assertEquals(listOf("Camera", "WhatsApp"), Gallery.albums(names))
        assertEquals(listOf("Camera"), Gallery.albums(names, most = 1))
    }
}
