package com.sortr.baselineprofile

import android.content.res.Resources
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

internal const val PACKAGE = "com.sortr.app"

private const val TIMEOUT_MS = 15_000L
private const val LONG_TIMEOUT_MS = 60_000L

/** Sortr's own texts, read from the installed app so the walk works in any language. */
private val sortr: Resources by lazy {
    InstrumentationRegistry.getInstrumentation().context.createPackageContext(PACKAGE, 0).resources
}

private fun text(name: String): String {
    val id = sortr.getIdentifier(name, "string", PACKAGE)
    check(id != 0) { "Sortr has no text called $name" }
    return sortr.getString(id)
}

/** Photo access, so Sortr opens on Home instead of asking for it. */
internal fun MacrobenchmarkScope.grantPhotoAccess() {
    for (permission in listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "ACCESS_MEDIA_LOCATION", "POST_NOTIFICATIONS")) {
        device.executeShellCommand("pm grant $PACKAGE android.permission.$permission")
    }
}

/** Past the welcome screen (shown once, after a fresh install), to Home with the gallery read. */
internal fun MacrobenchmarkScope.waitForHome() {
    val start = text("home_hero_start")
    val getStarted = text("onboarding_get_started")
    device.wait(Until.hasObject(By.text(anyOf(start, getStarted))), LONG_TIMEOUT_MS)
    device.findObject(By.text(getStarted))?.let {
        it.click()
        device.wait(Until.hasObject(By.text(start)), LONG_TIMEOUT_MS)
    }
}

/**
 * The everyday walk through Sortr: Home, a sorting session, Albums and People. What runs here
 * goes into the speed profile, so it's the code that gets prepared ahead of time.
 */
internal fun MacrobenchmarkScope.walkThroughSortr() {
    waitForHome()

    // Home, down to the bottom and back.
    device.flingPage()

    sortOnePhoto()
    openAndScroll(text("tile_albums"))
    openAndScroll(text("home_people_see_all"))
}

/** Opens a sorting session, keeps the first photo and undoes it, so nothing is changed. */
private fun MacrobenchmarkScope.sortOnePhoto() {
    device.findOnPage(text("home_hero_start"))?.click() ?: return
    val photo = text("swipe_card_description").substringBefore("%1")
    val video = text("swipe_video_description").substringBefore("%1")
    val card = device.wait(Until.findObject(By.desc(startsWithAny(photo, video))), TIMEOUT_MS)
    if (card != null) {
        val bounds = card.visibleBounds
        // Right is "keep" in the standard swipe setup.
        device.swipe(bounds.centerX(), bounds.centerY(), device.displayWidth - 8, bounds.centerY(), 20)
        device.wait(Until.findObject(By.text(text("swipe_undo")).enabled(true)), TIMEOUT_MS)?.click()
        device.waitForIdle()
    }
    device.pressBack()
    device.wait(Until.hasObject(By.text(text("home_hero_start"))), TIMEOUT_MS)
}

/** Opens a page from Home, scrolls through it, and goes back. */
private fun MacrobenchmarkScope.openAndScroll(label: String) {
    device.findOnPage(label)?.click() ?: return
    // Home has left the screen, so the list found next is the new page's.
    device.wait(Until.gone(By.text(text("home_hero_start"))), TIMEOUT_MS)
    device.waitForIdle()
    device.flingPage()
    device.pressBack()
    device.wait(Until.hasObject(By.text(text("home_hero_start"))), TIMEOUT_MS)
}

/** Down to the bottom of the page's list and back up. */
private fun UiDevice.flingPage() {
    repeat(3) {
        val page = wait(Until.findObject(By.scrollable(true)), TIMEOUT_MS) ?: return
        try {
            page.fling(Direction.DOWN)
            waitForIdle()
            page.fling(Direction.UP)
            waitForIdle()
            return
        } catch (_: StaleObjectException) {
            // The list was redrawn as new items arrived: find it again.
            waitForIdle()
        }
    }
}

/** Something on the current page, scrolling down to it if needed; null if it isn't there. */
private fun UiDevice.findOnPage(label: String): UiObject2? {
    findObject(By.text(label))?.let { return it }
    val page = findObject(By.scrollable(true)) ?: return null
    page.scroll(Direction.UP, 1f)
    repeat(8) {
        findObject(By.text(label))?.let { return it }
        if (!page.scroll(Direction.DOWN, 0.6f)) return findObject(By.text(label))
    }
    return findObject(By.text(label))
}

private fun anyOf(vararg texts: String): Pattern =
    Pattern.compile(texts.joinToString("|") { Pattern.quote(it) })

private fun startsWithAny(vararg prefixes: String): Pattern =
    Pattern.compile(prefixes.joinToString("|") { Pattern.quote(it) + ".*" }, Pattern.DOTALL)
