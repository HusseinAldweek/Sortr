package com.sortr.data.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GallerySyncStateTest {

    @Test
    fun `volume marks survive saving`() {
        val marks = mapOf(
            "external_primary" to VolumeMark("1.2.3:4", 98_765L),
            "1a2b-3c4d" to VolumeMark("abc", 0L),
        )
        assertEquals(marks, GallerySyncState.decode(GallerySyncState.encode(marks)))
    }

    @Test
    fun `a damaged value reads as nothing saved`() {
        assertNull(GallerySyncState.decode("external_primary\tonly-two-parts"))
        assertNull(GallerySyncState.decode("external_primary\tv\tnot-a-number"))
    }
}
