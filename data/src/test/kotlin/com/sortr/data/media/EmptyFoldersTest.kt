package com.sortr.data.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmptyFoldersTest {

    @Test
    fun `only sub-folders of DCIM and Pictures can be removed`() {
        assertTrue(EmptyFolders.mayRemove("Pictures/Old trip/"))
        assertTrue(EmptyFolders.mayRemove("DCIM/Restored/Nested/"))
        assertFalse(EmptyFolders.mayRemove("Pictures/"))
        assertFalse(EmptyFolders.mayRemove("DCIM/"))
        assertFalse(EmptyFolders.mayRemove("Download/Stuff/"))
        assertFalse(EmptyFolders.mayRemove("Android/media/com.whatsapp/"))
    }

    @Test
    fun `the camera and screenshot folders always stay`() {
        assertFalse(EmptyFolders.mayRemove("DCIM/Camera/"))
        assertFalse(EmptyFolders.mayRemove("DCIM/camera/"))
        assertFalse(EmptyFolders.mayRemove("Pictures/Screenshots/"))
    }

    @Test
    fun `paths are normalised`() {
        assertEquals("Pictures/Old/", EmptyFolders.normalize("Pictures/Old"))
        assertEquals("Pictures/Old/", EmptyFolders.normalize("/Pictures/Old/"))
        assertEquals("Pictures", EmptyFolders.rootOf("Pictures/Old/"))
    }
}
