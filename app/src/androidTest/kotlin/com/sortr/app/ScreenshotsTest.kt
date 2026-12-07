package com.sortr.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.LocaleList
import android.util.Log
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import org.junit.After
import org.junit.Test
import java.text.NumberFormat
import java.util.Locale

/**
 * Screenshots of every main screen, in Arabic (right to left) and in English, for checking the
 * layout and for the Arabic review. They're copied off the phone into
 * `app/build/outputs/connected_android_test_additional_output/`.
 *
 * The vault isn't included: Android blanks screenshots of it on purpose.
 */
class ScreenshotsTest : ScreenTest() {

    private var language = "en"
    private val missed = mutableListOf<String>()

    override fun str(id: Int, vararg args: Any): String = localized().getString(id, *args)

    override fun number(count: Int): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag(language)).format(count)

    private fun localized(): Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) },
    )

    private fun useLanguage(tag: String) {
        language = tag
        val locales = if (tag == "en") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        context.getSystemService(LocaleManager::class.java).applicationLocales = locales
        // The screen is rebuilt in the new language.
        Thread.sleep(SETTLE_MS)
        compose.waitForIdle()
    }

    @After
    fun backToPhoneLanguage() {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.getEmptyLocaleList()
    }

    @Test
    fun arabic() = everyScreen("ar")

    @Test
    fun english() = everyScreen("en")

    private fun everyScreen(tag: String) {
        useLanguage(tag)
        val getStarted = str(R.string.onboarding_get_started)
        compose.waitUntil(LONG_TIMEOUT_MS) { exists(getStarted) }
        shot("01_welcome")
        openHome()
        Thread.sleep(SETTLE_MS)
        shot("02_home")
        scrollDown()
        shot("03_home_lower")
        scrollDown()
        shot("04_home_bottom")
        backToTop()

        visit("05_albums", R.string.tile_albums) {
            tap(TestPhotos.ALBUM_A)
            settle()
            shot("06_album")
            tap(str(R.string.album_sort_this))
            waitForProgress(1)
            settle()
            shot("07_sorting")
            tapDescription(str(R.string.swipe_setup_switch))
            shot("08_setup_menu")
            device.pressBack()
            back()
            back()
        }
        visit("09_by_date", R.string.tile_by_date)
        visit("10_duplicates", R.string.tile_duplicates)
        visit("11_similar", R.string.tile_similar)
        visit("12_videos", R.string.tile_videos)
        visit("13_categories", R.string.tile_categories)
        visit("14_search", R.string.tile_search)
        visit("15_places", R.string.tile_places)
        // Only there once the face scan has found someone.
        if (exists(str(R.string.home_people_see_all))) visit("16_people", R.string.home_people_see_all)
        visit("17_quick_clean", R.string.quick_clean_title)
        visit("18_trash", R.string.home_trash)
        visit("19_recent", R.string.recent_tile)
        visit("20_stats", R.string.home_stats)
        openFromHome(R.string.action_settings, byDescription = true) {
            shot("21_settings")
            scrollDown()
            shot("22_settings_lower")
            scrollDown()
            shot("23_settings_bottom")
            tap(str(R.string.setups_title))
            settle()
            shot("24_swipe_setups")
            tap(str(R.string.setups_new))
            settle()
            shot("25_new_setup")
        }
        check(missed.isEmpty()) { "Screens not reached in $tag: $missed" }
    }

    /** Opens a screen from Home, takes its picture, and goes back to Home. */
    private fun visit(name: String, label: Int, then: () -> Unit = {}) = openFromHome(label) {
        shot(name)
        then()
    }

    private fun openFromHome(label: Int, byDescription: Boolean = false, then: () -> Unit) {
        val opened = runCatching {
            if (byDescription) tapDescription(str(label)) else tap(str(label))
            settle()
            then()
        }
        if (opened.isFailure) {
            Log.w(TAG, "Couldn't open ${str(label)}", opened.exceptionOrNull())
            missed += str(label)
        }
        backToHome()
        backToTop()
    }

    private fun settle() {
        compose.waitForIdle()
        Thread.sleep(SETTLE_MS)
    }

    private fun scrollDown() {
        runCatching { compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() } }
        settle()
    }

    private fun backToTop() {
        runCatching { compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0) }
        waitFor(str(R.string.home_hero_start))
        settle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        // The whole screen, so menus and dialogs are in the picture too.
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        TestStorage().openOutputFile("screens/$language/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        const val TAG = "ScreenshotsTest"
        const val SETTLE_MS = 1_500L
    }
}
