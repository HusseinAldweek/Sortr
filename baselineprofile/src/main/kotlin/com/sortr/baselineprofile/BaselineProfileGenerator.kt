package com.sortr.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records Sortr's speed profile: which code start-up and everyday use run, so Android can prepare
 * it ahead of time instead of while you wait. Run it with gradle :app:generateBaselineProfile on
 * the emulator; the result is saved under app/src/release/generated/baselineProfiles.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = PACKAGE,
        // A few rounds are enough for one walk; the emulator is slow, so keep it short.
        maxIterations = 4,
        stableIterations = 2,
    ) {
        grantPhotoAccess()
        pressHome()
        startActivityAndWait()
        walkThroughSortr()
    }
}
