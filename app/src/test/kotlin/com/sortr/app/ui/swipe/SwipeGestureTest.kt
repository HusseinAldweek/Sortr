package com.sortr.app.ui.swipe

import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.model.SwipeSetup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SwipeGestureTest {

    private val width = 1000f
    private val height = 1600f
    private val fling = 3000f
    private val all = SwipeDirection.entries.toSet()
    private val noUp = setOf(SwipeDirection.RIGHT, SwipeDirection.LEFT, SwipeDirection.DOWN)

    private fun resolve(
        dx: Float,
        dy: Float,
        vx: Float = 0f,
        vy: Float = 0f,
        enabled: Set<SwipeDirection> = all,
    ) = resolveSwipe(dx, dy, vx, vy, width, height, fling, enabled)

    @Test
    fun `dragging past the threshold commits in each direction`() {
        assertEquals(SwipeDirection.RIGHT, resolve(dx = 300f, dy = 20f))
        assertEquals(SwipeDirection.LEFT, resolve(dx = -300f, dy = 20f))
        assertEquals(SwipeDirection.UP, resolve(dx = 10f, dy = -300f))
        assertEquals(SwipeDirection.DOWN, resolve(dx = 10f, dy = 300f))
    }

    @Test
    fun `a short slow drag springs back`() {
        assertNull(resolve(dx = 200f, dy = 0f))
        assertNull(resolve(dx = 0f, dy = 250f))
        assertNull(resolve(dx = 0f, dy = 0f))
    }

    @Test
    fun `a fast flick commits before the distance threshold`() {
        assertEquals(SwipeDirection.RIGHT, resolve(dx = 100f, dy = 0f, vx = 4000f))
        assertEquals(SwipeDirection.LEFT, resolve(dx = -100f, dy = 0f, vx = -4000f))
    }

    @Test
    fun `a flick needs some movement and must go the same way as the drag`() {
        // Barely moved.
        assertNull(resolve(dx = 20f, dy = 0f, vx = 5000f))
        // Dragged right but flung back left.
        assertNull(resolve(dx = 100f, dy = 0f, vx = -5000f))
    }

    @Test
    fun `the dominant axis decides the direction`() {
        assertEquals(SwipeDirection.RIGHT, resolve(dx = 400f, dy = 350f))
        assertEquals(SwipeDirection.DOWN, resolve(dx = 300f, dy = 450f))
    }

    @Test
    fun `disabled directions spring back`() {
        assertNull(resolve(dx = 0f, dy = -600f, enabled = noUp))
        assertEquals(SwipeDirection.DOWN, resolve(dx = 0f, dy = 600f, enabled = noUp))
    }

    @Test
    fun `progress grows to one at the commit distance`() {
        assertEquals(0f, dragProgress(0f, 0f, width, height))
        assertEquals(0.5f, dragProgress(width * HORIZONTAL_COMMIT_FRACTION / 2, 0f, width, height), 0.001f)
        assertEquals(1f, dragProgress(width, 0f, width, height))
        assertEquals(1f, dragProgress(0f, -height * VERTICAL_COMMIT_FRACTION, width, height), 0.001f)
    }

    @Test
    fun `nothing resolves before the card has been measured`() {
        assertNull(resolveSwipe(500f, 0f, 0f, 0f, 0f, 0f, fling, all))
        assertEquals(0f, dragProgress(500f, 0f, 0f, 0f))
    }

    @Test
    fun `normal mode is keep, delete, private and skip`() {
        val mode = SwipeMode.NORMAL
        assertEquals(SwipeChoice.KEEP, mode.choiceFor(SwipeDirection.RIGHT))
        assertEquals(SwipeChoice.DELETE, mode.choiceFor(SwipeDirection.LEFT))
        assertEquals(SwipeChoice.PRIVATE, mode.choiceFor(SwipeDirection.UP))
        assertEquals(SwipeChoice.SKIP, mode.choiceFor(SwipeDirection.DOWN))
    }

    @Test
    fun `GF mode is GF, general, delete and where to`() {
        val mode = SwipeMode.GF
        assertEquals(SwipeChoice.GF, mode.choiceFor(SwipeDirection.RIGHT))
        assertEquals(SwipeChoice.GENERAL, mode.choiceFor(SwipeDirection.LEFT))
        assertEquals(SwipeChoice.DELETE, mode.choiceFor(SwipeDirection.UP))
        assertEquals(SwipeChoice.WHERE_TO, mode.choiceFor(SwipeDirection.DOWN))
        assertEquals(SwipeDirection.UP, mode.directionOf(SwipeChoice.DELETE))
    }

    @Test
    fun `GF mode's album choices keep the photo, and delete still goes to the Trash`() {
        assertEquals(SwipeAction.KEEP, SwipeChoice.GF.action)
        assertEquals(SwipeAction.KEEP, SwipeChoice.GENERAL.action)
        assertEquals(SwipeAction.KEEP, SwipeChoice.WHERE_TO.action)
        assertEquals(SwipeAction.DELETE, SwipeChoice.DELETE.action)
        assertEquals("Pictures/My GF/", GF_ALBUM)
    }

    @Test
    fun `rapid mode commits a short flick in its direction`() {
        val all = SwipeDirection.entries.toSet()
        assertEquals(SwipeDirection.RIGHT, resolveRapidSwipe(dx = 50f, dy = 10f, minDistance = 40f, enabled = all))
        assertEquals(SwipeDirection.LEFT, resolveRapidSwipe(dx = -41f, dy = 5f, minDistance = 40f, enabled = all))
        assertEquals(SwipeDirection.UP, resolveRapidSwipe(dx = 3f, dy = -45f, minDistance = 40f, enabled = all))
        assertEquals(SwipeDirection.DOWN, resolveRapidSwipe(dx = -12f, dy = 60f, minDistance = 40f, enabled = all))
    }

    @Test
    fun `rapid mode ignores tiny moves and disabled directions`() {
        val all = SwipeDirection.entries.toSet()
        assertNull(resolveRapidSwipe(dx = 30f, dy = 25f, minDistance = 40f, enabled = all))
        assertNull(resolveRapidSwipe(dx = 0f, dy = 0f, minDistance = 40f, enabled = all))
        assertNull(resolveRapidSwipe(dx = 80f, dy = 0f, minDistance = 40f, enabled = setOf(SwipeDirection.LEFT)))
        assertNull(resolveRapidSwipe(dx = 80f, dy = 0f, minDistance = 0f, enabled = all))
    }

    @Test
    fun `rapid progress fills up over the flick distance`() {
        assertEquals(0f, rapidProgress(0f, 0f, 40f), 0.001f)
        assertEquals(0.5f, rapidProgress(-20f, 5f, 40f), 0.001f)
        assertEquals(1f, rapidProgress(0f, 120f, 40f), 0.001f)
    }

    @Test
    fun `a custom setup sends each direction where it was told`() {
        val setup = SwipeSetup(
            id = 1,
            name = "Receipts",
            color = 0,
            right = SetupStep(SetupAction.MOVE, "Pictures/Receipts/"),
            left = SetupStep(SetupAction.TRASH),
            up = SetupStep(SetupAction.FAVORITE),
            down = SetupStep(SetupAction.ASK),
        )
        val mode = SwipeMode.from(setup)
        assertEquals(SwipeChoice.MOVE_RIGHT, mode.choiceFor(SwipeDirection.RIGHT))
        assertEquals("Pictures/Receipts/", mode.albumFor(SwipeChoice.MOVE_RIGHT))
        assertEquals(SwipeChoice.DELETE, mode.choiceFor(SwipeDirection.LEFT))
        assertEquals(SwipeChoice.FAVORITE, mode.choiceFor(SwipeDirection.UP))
        assertEquals(SwipeChoice.WHERE_TO, mode.choiceFor(SwipeDirection.DOWN))
        assertEquals(SwipeDirection.DOWN, mode.directionOf(SwipeChoice.WHERE_TO))
        assertNull(mode.albumFor(SwipeChoice.DELETE))
        assertEquals(SwipeAction.KEEP, SwipeChoice.MOVE_RIGHT.action)
        assertEquals(SwipeAction.KEEP, SwipeChoice.FAVORITE.action)
        assertTrue(mode.moves)
        assertFalse(SwipeMode.NORMAL.moves)
        assertEquals(GF_ALBUM, SwipeMode.GF.albumFor(SwipeChoice.GF))
    }
}
