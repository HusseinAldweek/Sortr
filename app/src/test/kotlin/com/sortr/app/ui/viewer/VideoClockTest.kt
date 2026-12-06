package com.sortr.app.ui.viewer

import kotlin.test.Test
import kotlin.test.assertEquals

class VideoClockTest {
    @Test
    fun `times read like the phone's own player`() {
        assertEquals("0:00", formatClock(0))
        assertEquals("0:07", formatClock(7_400))
        assertEquals("12:34", formatClock(754_000))
        assertEquals("1:02:03", formatClock(3_723_000))
        assertEquals("0:00", formatClock(-5))
    }
}
