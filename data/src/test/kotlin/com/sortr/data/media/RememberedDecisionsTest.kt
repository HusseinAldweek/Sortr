package com.sortr.data.media

import com.sortr.data.db.RememberedDecisionEntity
import com.sortr.domain.model.PhotoStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RememberedDecisionsTest {

    private fun decision(id: Long, name: String, status: PhotoStatus = PhotoStatus.KEPT) =
        RememberedDecisionEntity(id, "DCIM/Camera/", name, 100, status, 1, 2)

    @Test
    fun `matches by id first`() {
        val r = RememberedDecisions(listOf(decision(1, "a.jpg"), decision(2, "b.jpg", PhotoStatus.TRASHED)))
        assertEquals(PhotoStatus.TRASHED, r.match(2, "elsewhere/", "x.jpg", 5)?.status)
        assertEquals(listOf(2L), r.used)
    }

    @Test
    fun `falls back to album, name and size`() {
        val r = RememberedDecisions(listOf(decision(1, "a.jpg")))
        assertEquals(1L, r.match(99, "DCIM/Camera/", "a.jpg", 100)?.mediaStoreId)
        assertNull(r.match(98, "DCIM/Camera/", "a.jpg", 100), "used only once")
    }

    @Test
    fun `different size or album is a different photo`() {
        val r = RememberedDecisions(listOf(decision(1, "a.jpg")))
        assertNull(r.match(99, "DCIM/Camera/", "a.jpg", 101))
        assertNull(r.match(99, "Pictures/", "a.jpg", 100))
        assertEquals(emptyList(), r.used)
    }
}
