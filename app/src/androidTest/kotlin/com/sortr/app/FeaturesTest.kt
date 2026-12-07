package com.sortr.app

import android.provider.MediaStore
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.sortr.app.ui.swipe.SWIPE_CARD_TAG
import org.junit.Test

/** The vault, moving photos between albums, GF mode and swipe setups. */
class FeaturesTest : ScreenTest() {

    private fun enterPin(pin: String) {
        pin.forEach { tap(it.toString()) }
        tapDescription(str(R.string.action_ok))
    }

    @Test
    fun vaultSetUpAddAndOpen() {
        sortTestAlbum()
        compose.onNodeWithTag(SWIPE_CARD_TAG).performTouchInput { swipeUp() }
        tap(str(R.string.swipe_vault_setup_action))

        waitFor(str(R.string.vault_setup_title))
        tap(str(R.string.vault_setup_continue))
        waitFor(str(R.string.vault_pin_create_title))
        enterPin(PIN)
        waitFor(str(R.string.vault_pin_confirm_title))
        enterPin(PIN)
        waitFor(str(R.string.vault_empty_title))
        back()

        // Now up locks the photo away.
        waitForProgress(1)
        compose.onNodeWithTag(SWIPE_CARD_TAG).performTouchInput { swipeUp() }
        waitForProgress(2)
        backToHome()

        tap(str(R.string.vault_title_short))
        val askedForPin = listOf(R.string.vault_unlock_title, R.string.auth_pin_title).map(::str)
        compose.waitUntil(TIMEOUT_MS) {
            askedForPin.any(::exists) || exists(hasContentDescription(vaultPhoto, substring = true))
        }
        if (askedForPin.any(::exists)) enterPin(PIN)
        waitFor(hasContentDescription(vaultPhoto, substring = true))
    }

    private val vaultPhoto get() = str(R.string.vault_photo_description, "").trim()

    @Test
    fun movePhotoToAnotherAlbum() {
        openHome()
        openAlbum(TestPhotos.ALBUM_A)
        tap(str(R.string.action_select))
        compose.onAllNodes(hasContentDescription(str(R.string.album_photo_description, "").trim(), substring = true))
            .onFirst()
            .performClick()
        tap(str(R.string.album_move_to))
        waitFor(str(R.string.album_move_title))
        tap(TestPhotos.ALBUM_B)
        // Android asks before moving a photo another app made; Sortr made these, so it may not.
        tapSystemButton("Allow", timeoutMs = 3_000)

        compose.waitUntil(LONG_TIMEOUT_MS) { photosIn(TestPhotos.ALBUM_B) == 2 }
        check(photosIn(TestPhotos.ALBUM_A) == TestPhotos.COUNT_A - 1)
    }

    private fun photosIn(album: String): Int = context.contentResolver.query(
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
        arrayOf(TestPhotos.pathOf(album)),
        null,
    )?.use { it.count } ?: 0

    @Test
    fun gfModeAndSwipeSetups() {
        openHome()
        tapDescription(str(R.string.action_settings))

        // GF mode is hidden until the version is tapped 7 times.
        // Quickly, as a person would: a pause of more than 0.8 s starts the count again.
        find(hasText(str(R.string.settings_version, "").trim(), substring = true)).performTouchInput {
            repeat(7) {
                click()
                advanceEventTime(150)
            }
        }
        waitFor(str(R.string.gf_unlocked))
        tap(str(R.string.settings_gf_title))

        // A setup of your own.
        tap(str(R.string.setups_title))
        tap(str(R.string.setups_new))
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(SETUP)
        tap(str(R.string.action_save))
        waitFor(SETUP)
        backToHome()

        // A new setup is the one in use, until another is picked.
        openAlbum(TestPhotos.ALBUM_A)
        tap(str(R.string.album_sort_this))
        waitFor(str(R.string.count_with_review, SETUP, progress(1)))
        tapDescription(str(R.string.action_keep))
        waitFor(str(R.string.count_with_review, SETUP, progress(2)))

        tapDescription(str(R.string.swipe_setup_switch))
        tap(str(R.string.swipe_gf_label))
        tapDescription(str(R.string.choice_gf))
        waitFor(str(R.string.count_with_review, str(R.string.swipe_gf_label), progress(3)))
    }

    private companion object {
        const val PIN = "1234"
        const val SETUP = "Receipts"
    }
}
