package com.sortr.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipeSetupTest {

    private val work = SwipeSetup(
        id = 7,
        name = "Work · receipts",
        color = 3,
        right = SetupStep(SetupAction.MOVE, "Pictures/Receipts/"),
        left = SetupStep(SetupAction.TRASH),
        up = SetupStep(SetupAction.MOVE, "Pictures/Documents/"),
        down = SetupStep(SetupAction.SKIP),
    )

    @Test
    fun `setups survive saving`() {
        val other = SwipeSetup.blank(8, color = 1).copy(name = "Faves", up = SetupStep(SetupAction.FAVORITE), down = SetupStep(SetupAction.ASK))
        assertEquals(listOf(work, other), SwipeSetup.decode(SwipeSetup.encode(listOf(work, other))))
    }

    @Test
    fun `nothing saved means no setups`() {
        assertEquals(emptyList(), SwipeSetup.decode(null))
        assertEquals(emptyList(), SwipeSetup.decode(""))
    }

    @Test
    fun `unreadable setups are skipped`() {
        val saved = SwipeSetup.encode(listOf(work)) + "\u001Egarbage"
        assertEquals(listOf(work), SwipeSetup.decode(saved))
    }

    @Test
    fun `a move needs an album and a setup needs a name`() {
        assertTrue(work.isComplete)
        assertFalse(work.copy(name = " ").isComplete)
        assertFalse(work.copy(right = SetupStep(SetupAction.MOVE)).isComplete)
    }
}
