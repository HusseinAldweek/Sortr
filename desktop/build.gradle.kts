import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * Sortr for Windows: sorts photos in folders on the PC, with the same swipes, Trash and checks as
 * the phone. Reuses the :domain module as it is.
 *
 * Run it:              gradle :desktop:run
 * Windows installer:   gradle :desktop:packageMsi          (on Windows)
 * Portable .zip:       gradle :desktop:packagePortableZip  (on Windows)
 */
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val sortrVersion = providers.gradleProperty("sortr.versionName").get()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":domain"))

    implementation(compose.desktop.currentOs)
    implementation(libs.desktop.compose.material3)
    implementation(libs.desktop.compose.icons)
    implementation(libs.desktop.compose.resources)
    // Only the image loader itself: no coil-network module, so it can't fetch anything.
    implementation(libs.coil.compose)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.bundled)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.resources {
    packageOfResClass = "com.sortr.desktop.resources"
    generateResClass = always
}

compose.desktop {
    application {
        mainClass = "com.sortr.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8", "-Xmx2g", "-Dsortr.version=$sortrVersion")

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Sortr"
            packageVersion = sortrVersion
            description = "Sort photos by swiping, offline"
            vendor = "Sortr"
            copyright = "Sortr"
            // Only what Sortr uses, so the bundled Java runtime stays small. jdk.localedata gives
            // Arabic dates and numbers.
            modules("java.desktop", "java.logging", "java.management", "java.prefs", "jdk.localedata", "jdk.unsupported")

            windows {
                iconFile.set(project.file("icons/sortr.ico"))
                menuGroup = "Sortr"
                // Keep this the same forever: Windows uses it to install new versions over old ones.
                upgradeUuid = "6f1c2a9e-4d7b-4c55-9a0e-3b8f2d61c7a4"
                perUserInstall = true
                dirChooser = true
                shortcut = true
                menu = true
            }
            linux {
                iconFile.set(project.file("icons/sortr.png"))
            }
        }
    }
}

/** The folder version of the app, with its own Java runtime, zipped: runs without installing. */
val packagePortableZip = tasks.register<Zip>("packagePortableZip") {
    group = "compose desktop"
    description = "Zips the app folder (with its own Java runtime) to run without installing."
    dependsOn("createDistributable")
    from(layout.buildDirectory.dir("compose/binaries/main/app"))
    archiveFileName.set("Sortr-$sortrVersion-portable.zip")
    destinationDirectory.set(layout.buildDirectory.dir("compose/binaries/main/zip"))
}

/**
 * Sortr for Windows must never reach the network. This fails the build if a library that makes
 * network calls (an HTTP client, a cloud SDK, Coil's network module) reaches the app.
 */
abstract class VerifyNoNetworkLibraries : DefaultTask() {

    @get:Input
    abstract val libraries: ListProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val banned = listOf(
            "com.squareup.okhttp", "com.squareup.okhttp3", "com.squareup.retrofit2", "io.ktor:ktor-client",
            "io.coil-kt.coil3:coil-network", "org.apache.httpcomponents", "com.google.firebase", "com.google.cloud",
            "io.grpc", "io.sentry", "com.microsoft.appcenter", "org.java-websocket", "com.squareup.okio:okio-fakefilesystem",
        )
        val found = libraries.get().filter { library -> banned.any { library.startsWith(it) } }
        if (found.isNotEmpty()) {
            throw GradleException("Sortr for Windows must stay offline, but these network libraries reached it: ${found.joinToString()}")
        }
        report.get().asFile.writeText(libraries.get().sorted().joinToString(separator = "\n", postfix = "\n"))
    }
}

val verifyNoNetworkLibraries = tasks.register<VerifyNoNetworkLibraries>("verifyNoNetworkLibraries") {
    libraries.set(
        configurations.named("runtimeClasspath").map { classpath ->
            classpath.incoming.resolutionResult.allComponents.map { it.moduleVersion.toString() }
        },
    )
    report.set(layout.buildDirectory.file("reports/libraries.txt"))
}

tasks.named("check") { dependsOn(verifyNoNetworkLibraries) }
tasks.named("classes") { dependsOn(verifyNoNetworkLibraries) }
