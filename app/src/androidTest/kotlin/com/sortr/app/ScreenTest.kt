package com.sortr.app

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import java.text.NumberFormat
import java.util.regex.Pattern

/**
 * Base for the screen tests. Each test starts from a freshly installed Sortr (the test runner
 * clears its data), with photo access already granted and the photos from [TestPhotos].
 */
@RunWith(AndroidJUnit4::class)
abstract class ScreenTest {

    protected val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    protected val device: UiDevice get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val photos = TestPhotos { InstrumentationRegistry.getInstrumentation().targetContext }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    /** A picture of the screen when a test fails, next to the screenshots of [ScreenshotsTest]. */
    @get:Rule(order = 3)
    val failureShot = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) {
            runCatching {
                saveScreenshot("failures/${description.testClass.simpleName}.${description.methodName}.png")
            }
        }
    }

    protected open fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /**
     * A picture of the whole screen, so menus and dialogs are in it too. The build copies it off
     * the phone after the tests.
     */
    protected fun saveScreenshot(path: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        TestStorage().openOutputFile(path).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        context.resources.getQuantityString(id, count, *args)

    protected fun exists(matcher: SemanticsMatcher): Boolean =
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    protected fun exists(text: String): Boolean = exists(hasText(text))

    protected fun waitFor(matcher: SemanticsMatcher, timeoutMs: Long = TIMEOUT_MS) {
        compose.waitUntil(timeoutMs) { exists(matcher) }
    }

    protected fun waitFor(text: String, timeoutMs: Long = TIMEOUT_MS) = waitFor(hasText(text), timeoutMs)

    protected fun waitForGone(text: String, timeoutMs: Long = TIMEOUT_MS) {
        compose.waitUntil(timeoutMs) { !exists(text) }
    }

    /** The first node matching, scrolled into view if a list holds it. */
    protected fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        if (!exists(matcher)) {
            for (list in compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().indices) {
                if (runCatching { compose.onAllNodes(hasScrollAction())[list].performScrollToNode(matcher) }.isSuccess) break
            }
        }
        waitFor(matcher)
        val node = compose.onAllNodes(matcher).onFirst()
        // Composed but off screen, in a scrolling page: bring it into view so a tap reaches it.
        if (runCatching { node.assertIsDisplayed() }.isFailure) runCatching { node.performScrollTo() }
        return node
    }

    protected fun tap(text: String) {
        find(hasText(text)).performClick()
        compose.waitForIdle()
    }

    protected fun tapDescription(description: String) {
        find(hasContentDescription(description)).performClick()
        compose.waitForIdle()
    }

    protected fun back() = tapDescription(str(R.string.action_back))

    /** Home is the only screen with the Settings button. */
    private val onHome: SemanticsMatcher get() = hasContentDescription(str(R.string.action_settings))

    protected fun backToHome() {
        repeat(6) {
            if (exists(onHome)) return
            back()
        }
        waitFor(onHome)
    }

    /** Past the welcome screen, to Home with the gallery read. */
    protected fun openHome() {
        val getStarted = str(R.string.onboarding_get_started)
        val start = str(R.string.home_hero_start)
        compose.waitUntil(LONG_TIMEOUT_MS) { exists(getStarted) || exists(start) }
        if (exists(getStarted)) tap(getStarted)
        waitFor(start, LONG_TIMEOUT_MS)
    }

    protected fun openAlbum(name: String) {
        tap(str(R.string.tile_albums))
        tap(name)
    }

    /** Browse → Albums → the test album → Sort this album. Leaves the first photo on screen. */
    protected fun sortTestAlbum() {
        openHome()
        openAlbum(TestPhotos.ALBUM_A)
        tap(str(R.string.album_sort_this))
        waitForProgress(1)
    }

    /** A count as the app shows it, e.g. "٥" in Arabic. */
    protected open fun number(count: Int): String = NumberFormat.getIntegerInstance().format(count)

    protected fun progress(position: Int, total: Int = TestPhotos.COUNT_A) =
        str(R.string.swipe_progress, number(position), number(total))

    protected fun waitForProgress(position: Int, total: Int = TestPhotos.COUNT_A) = waitFor(progress(position, total))

    /** Taps a button in one of Android's own dialogs, such as the delete confirmation. */
    protected fun tapSystemButton(vararg labels: String, timeoutMs: Long = TIMEOUT_MS): Boolean {
        val pattern = Pattern.compile(labels.joinToString("|") { "(?i)${Pattern.quote(it)}" })
        val button = device.wait(Until.findObject(By.text(pattern).clickable(true)), timeoutMs)
            ?: device.wait(Until.findObject(By.text(pattern)), 1_000)
            ?: return false
        button.click()
        return true
    }

    companion object {
        const val TIMEOUT_MS = 15_000L
        const val LONG_TIMEOUT_MS = 60_000L
    }
}
