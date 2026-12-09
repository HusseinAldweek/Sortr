import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest
import javax.inject.Inject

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

/**
 * OpenCV's Java build carries native libraries for every platform (110 MB). Sortr takes the Java
 * classes from it, and only this computer's native library, which goes in the app folder (see
 * [prepareFaceFiles]).
 */
val opencvFull: Configuration by configurations.creating { isTransitive = false }

val opencvClasses = tasks.register<Jar>("opencvClasses") {
    description = "OpenCV's Java classes, without the native libraries."
    from({ zipTree(opencvFull.singleFile) }) {
        exclude("nu/pattern/opencv/**")
        exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    }
    archiveFileName.set("opencv-classes.jar")
    destinationDirectory.set(layout.buildDirectory.dir("opencv"))
}

dependencies {
    implementation(project(":domain"))
    opencvFull(libs.opencv)
    implementation(files(opencvClasses))

    implementation(compose.desktop.currentOs)
    implementation(libs.desktop.compose.material3)
    implementation(libs.desktop.compose.icons)
    implementation(libs.desktop.compose.resources)
    // Only the image loader itself: no coil-network module, so it can't fetch anything.
    implementation(libs.coil.compose)
    // Windows' own thumbnails (HEIC photos, video frames), as File Explorer shows them.
    implementation(libs.jna.platform)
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

/**
 * The two face models and their licences, from OpenCV's own model zoo on Hugging Face, pinned
 * to a revision and checked against their SHA-256 before use. They're downloaded when the app is built and ship
 * inside it; the app itself never goes online.
 *  - YuNet (face detection), MIT: huggingface.co/opencv/face_detection_yunet
 *  - SFace (face recognition), Apache 2.0: huggingface.co/opencv/face_recognition_sface
 */
abstract class PrepareFaceFiles : DefaultTask() {

    @get:InputFiles
    abstract val opencvJar: ConfigurableFileCollection

    @get:Input
    abstract val nativeFolder: Property<String>

    @get:Input
    abstract val models: MapProperty<String, String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val archives: ArchiveOperations

    @get:Inject
    abstract val fileSystem: FileSystemOperations

    @TaskAction
    fun prepare() {
        val root = output.get().asFile
        val models = File(root, "common/models").apply { mkdirs() }
        this.models.get().forEach { (name, source) ->
            val (url, sha256) = source.split(" ")
            val target = File(models, name)
            if (!target.isFile || sha256(target) != sha256) {
                val part = File(models, "$name.part")
                URI(url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                val got = sha256(part)
                if (got != sha256) {
                    part.delete()
                    throw GradleException("$name from $url has SHA-256 $got, expected $sha256. Not using it.")
                }
                part.renameTo(target)
            }
        }
        // This computer's OpenCV native library, next to the models.
        val os = File(root, nativeFolder.get().substringBefore('/')).apply { mkdirs() }
        fileSystem.copy {
            from(archives.zipTree(opencvJar.singleFile)) { include("nu/pattern/opencv/${nativeFolder.get()}/*opencv_java*") }
            into(os)
            eachFile { path = name }
            includeEmptyDirs = false
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/** The OpenCV folder for this computer: windows/x86_64, linux/x86_64, osx/ARMv8 and so on. */
val opencvNativeFolder: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch").lowercase().let { it.contains("aarch64") || it.contains("arm") }
    when {
        os.contains("win") -> "windows/x86_64"
        os.contains("mac") -> if (arm) "osx/ARMv8" else "osx/x86_64"
        else -> if (arm) "linux/ARMv8" else "linux/x86_64"
    }
}

val faceFiles = layout.buildDirectory.dir("appResources")

val prepareFaceFiles = tasks.register<PrepareFaceFiles>("prepareFaceFiles") {
    description = "Downloads and checks the face models, and takes this computer's OpenCV library."
    opencvJar.from(opencvFull)
    nativeFolder.set(opencvNativeFolder)
    models.put(
        "face_detection_yunet_2023mar.onnx",
        "https://huggingface.co/opencv/face_detection_yunet/resolve/3cc26e7f1014a5ee5d74a42acee58bafc9d0a310/" +
            "face_detection_yunet_2023mar.onnx 8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
    )
    models.put(
        "face_recognition_sface_2021dec.onnx",
        "https://huggingface.co/opencv/face_recognition_sface/resolve/3d7082438a6e4551e840c9b2bb60b71e8da4b524/" +
            "face_recognition_sface_2021dec.onnx 0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79",
    )
    // Their licences ship next to them, as both ask.
    models.put(
        "face_detection_yunet.LICENSE.txt",
        "https://huggingface.co/opencv/face_detection_yunet/resolve/3cc26e7f1014a5ee5d74a42acee58bafc9d0a310/" +
            "LICENSE c83b8120c50ccbd4c4f96edf53141bdd566ebb8f8e9227e415326aa1b1aba958",
    )
    models.put(
        "face_recognition_sface.LICENSE.txt",
        "https://huggingface.co/opencv/face_recognition_sface/resolve/3d7082438a6e4551e840c9b2bb60b71e8da4b524/" +
            "LICENSE cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30",
    )
    output.set(faceFiles)
}

tasks.withType<Test>().configureEach {
    dependsOn(prepareFaceFiles)
    // Tests find the models and OpenCV the way the app does.
    val os = opencvNativeFolder.substringBefore('/')
    systemProperty("sortr.faceFiles", faceFiles.get().asFile.absolutePath + "|" + os)
}

compose.desktop {
    application {
        mainClass = "com.sortr.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8", "-Xmx2g", "-Dsortr.version=$sortrVersion")

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            // The face models and OpenCV's library, as plain files in the app folder.
            appResourcesRootDir.set(faceFiles)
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
        }.zip(configurations.named("opencvFull")) { libraries, opencv ->
            libraries + opencv.incoming.resolutionResult.allComponents.map { it.moduleVersion.toString() }
        },
    )
    report.set(layout.buildDirectory.file("reports/libraries.txt"))
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(prepareFaceFiles) }

tasks.named("check") { dependsOn(verifyNoNetworkLibraries) }
tasks.named("classes") { dependsOn(verifyNoNetworkLibraries) }
