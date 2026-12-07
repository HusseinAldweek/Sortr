package com.sortr.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.sortr.app.ui.swipe.SWIPE_CARD_TAG
import org.junit.Test

/** Sorting by swiping and with the buttons, Undo, and the Trash. */
class SortingTest : ScreenTest() {

    private fun swipe(direction: String) {
        compose.onNodeWithTag(SWIPE_CARD_TAG).performTouchInput {
            when (direction) {
                "right" -> swipeRight()
                "left" -> swipeLeft()
                "up" -> swipeUp()
                else -> swipeDown()
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun everySwipeDirectionAndUndo() {
        sortTestAlbum()

        swipe("right") // Keep
        waitForProgress(2)
        swipe("left") // Delete
        waitForProgress(3)
        swipe("down") // Skip
        waitForProgress(4)

        // Up is Private, which needs the vault first: Sortr offers to set it up.
        swipe("up")
        waitFor(str(R.string.swipe_vault_setup_title))
        tap(str(R.string.action_cancel))
        waitForProgress(4)

        repeat(3) { tap(str(R.string.swipe_undo)) }
        waitForProgress(1)
    }

    @Test
    fun buttonsSortToo() {
        sortTestAlbum()
        tapDescription(str(R.string.action_keep))
        waitForProgress(2)
        tapDescription(str(R.string.action_skip))
        waitForProgress(3)
        tapDescription(str(R.string.action_delete))
        waitForProgress(4)
    }

    @Test
    fun trashRestoreAndEmpty() {
        sortTestAlbum()
        tapDescription(str(R.string.action_delete))
        waitForProgress(2)
        tapDescription(str(R.string.action_delete))
        waitForProgress(3)
        backToHome()

        tap(str(R.string.home_trash))
        waitFor(str(R.string.trash_title))
        tap(str(R.string.trash_restore_all))
        waitFor(str(R.string.trash_empty_title))
        back()

        // Restored photos count as kept, so three are left to sort.
        openAlbum(TestPhotos.ALBUM_A)
        tap(str(R.string.album_sort_this))
        waitForProgress(1, total = 3)
        tapDescription(str(R.string.action_delete))
        waitForProgress(2, total = 3)
        backToHome()

        tap(str(R.string.home_trash))
        tap(str(R.string.trash_empty_action))
        // Android asks; saying no deletes nothing.
        check(tapSystemButton("Deny", "Cancel", "Don't allow")) { "Android's delete confirmation didn't appear" }
        waitFor(str(R.string.trash_delete_cancelled))
        waitFor(hasContentDescription(str(R.string.trash_photo_description, "").trim(), substring = true))
    }
}
