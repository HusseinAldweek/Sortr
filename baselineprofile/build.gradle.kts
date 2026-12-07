plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

/**
 * Records Sortr's speed profile (baseline profile) on the emulator, and measures start-up with
 * and without it. Never part of the app itself.
 *
 * Record the profile: gradle :app:generateBaselineProfile
 * Measure start-up:   gradle :baselineprofile:connectedBenchmarkReleaseAndroidTest
 */
android {
    namespace = "com.sortr.baselineprofile"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 30
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Timings from an emulator aren't as steady as a phone's, but they're fine for a
        // with/without comparison on the same machine.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }

    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    // Uses the emulator that's already running (see TESTING.md).
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
