package com.sortr.app.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ProblemLogTest {

    @Test
    fun `paths and photo names are blanked out`() {
        val scrubbed = ProblemLog.scrub(
            "open failed: /storage/emulated/0/DCIM/Camera/IMG_20260101_120000.jpg (No such file)",
        )
        assertEquals("open failed: <path> (No such file)", scrubbed)
        assertEquals("can't decode <file>", ProblemLog.scrub("can't decode Holiday_Beach.HEIC"))
        // Spaces in folders and names are covered when the full path is given, as errors do.
        assertEquals(
            "open failed: <path>: EACCES",
            ProblemLog.scrub("open failed: /storage/emulated/0/Pictures/My Trip/Beach day 2.JPG: EACCES"),
        )
        assertEquals("bad video <file>, retrying", ProblemLog.scrub("bad video VID_1.mp4, retrying"))
        assertFalse("PXL_1.dng" in ProblemLog.scrub("raw PXL_1.dng"))
    }

    @Test
    fun `ordinary text is untouched`() {
        val text = "java.lang.IllegalStateException: Album not found\n\tat com.sortr.app.ui.albums.MoveFlow.move(MoveFlow.kt:129)"
        assertEquals(text, ProblemLog.scrub(text))
        assertEquals("content://media/external/images/media/42", ProblemLog.scrub("content://media/external/images/media/42"))
    }
}
