import com.android.build.api.artifact.SingleArtifact
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

// The key that signs release builds: the backed-up copy of the key already on your phone's Sortr
// (plan 6.1). Its path and passwords live in local.properties, which never goes to GitHub:
//   sortr.signing.storeFile=E\:\\android-toolchain\\keys\\sortr-release.keystore
//   sortr.signing.storePassword=android
//   sortr.signing.keyAlias=androiddebugkey
//   sortr.signing.keyPassword=android
// Without them, release builds fall back to this PC's debug key, as before.
val signingProperties = Properties()
rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { signingProperties.load(it) }
val releaseKeystore: File? = signingProperties.getProperty("sortr.signing.storeFile")?.let { path -> rootProject.file(path) }

android {
    namespace = "com.sortr.app"
    // Built against Android 17.2, which the newest AndroidX libraries need. This doesn't
    // change which phones Sortr runs on (minSdk) or how Android treats it (targetSdk).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.sortr.app"
        minSdk = 30
        targetSdk = 35
        // Set in gradle.properties, so there's one place to bump.
        versionCode = providers.gradleProperty("sortr.versionCode").get().toInt()
        versionName = providers.gradleProperty("sortr.versionName").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Screen tests: every test starts from a freshly installed app (no settings, no vault).
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        // Screenshots go through the test services app, so clearing Sortr's data between tests
        // doesn't delete them before they're copied off the phone.
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    // One APK per processor type, since ML Kit's native code is about 35 MB per type: most phones
    // need the arm64-v8a one. The universal APK holds all three, for when you're not sure.
    // 32-bit x86 only exists on old emulators and is left out.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        if (releaseKeystore != null && releaseKeystore.isFile) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = signingProperties.getProperty("sortr.signing.storePassword")
                keyAlias = signingProperties.getProperty("sortr.signing.keyAlias")
                keyPassword = signingProperties.getProperty("sortr.signing.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Personal, sideloaded app: signed with the backed-up key when local.properties names
            // it, otherwise with this PC's debug key (the same key, before it was backed up).
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Sortr is in English and Arabic: libraries' texts in other languages are left out.
        localeFilters += listOf("en", "ar")
        // ML Kit's face outline model: Sortr never asks for outlines (contour mode is off).
        ignoreAssetsPatterns += "!contours.tfl"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Keeps the universal APK to the three types above.
        jniLibs {
            excludes += "lib/x86/**"
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))

    implementation(libs.androidx.core.ktx)
    // Installs the speed profile on the phone, so start-up and scrolling are fast from the first run.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.androidx.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.coil.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)

    // Screen tests, run on the emulator: gradle :app:connectedDebugAndroidTest
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.androidx.test.storage)
    androidTestImplementation(libs.kotlin.test)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestUtil(libs.androidx.test.services)
}

/**
 * Sortr must never reach the network. Libraries can add permissions through manifest merging,
 * so this fails the build if any network permission survives into the final manifest.
 */
abstract class VerifyNoNetworkPermissions : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val banned = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
        )
        val manifest = mergedManifest.get().asFile.readText()
        val declared = Regex("""<uses-permission[^>]*?android:name="([^"]+)"""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toList()
        val offending = declared.filter { it in banned }
        if (offending.isNotEmpty()) {
            throw GradleException(
                "Sortr must stay offline, but the merged manifest requests: " +
                    offending.joinToString() +
                    ". Add a tools:node=\"remove\" entry for it in app/src/main/AndroidManifest.xml.",
            )
        }
        // Upload backends for Google's usage-logging library (pulled in by ML Kit).
        val telemetryBackends = Regex("""android:name="(backend:[^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toList()
        if (telemetryBackends.isNotEmpty()) {
            throw GradleException(
                "Sortr must stay offline, but the merged manifest registers telemetry upload backends: " +
                    telemetryBackends.joinToString() +
                    ". Remove them with tools:node=\"remove\" in app/src/main/AndroidManifest.xml.",
            )
        }
        report.get().asFile.writeText(declared.joinToString(separator = "\n", postfix = "\n"))
    }
}

androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<VerifyNoNetworkPermissions>("verify${variantName}NoNetworkPermissions") {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            report.set(layout.buildDirectory.file("reports/permissions/${variant.name}.txt"))
        }
        // Packaging covers assemble, install and bundle.
        tasks.matching { it.name == "package$variantName" }.configureEach { dependsOn(verify) }
    }
}
