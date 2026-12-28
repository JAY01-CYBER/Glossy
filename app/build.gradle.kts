import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.time.Instant
import java.util.Properties
import javax.inject.Inject

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val baseApplicationId = "com.jay.glossy"
val applicationIdOverride = System.getenv("GLOSSY_APPLICATION_ID")?.takeIf { it.isNotBlank() }
val appNameOverride = System.getenv("GLOSSY_APP_NAME")?.takeIf { it.isNotBlank() }
val debugKeystorePathOverride = System.getenv("GLOSSY_DEBUG_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val debugKeystorePassword = System.getenv("GLOSSY_DEBUG_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
val debugKeyAlias = System.getenv("GLOSSY_DEBUG_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "androiddebugkey"
val debugKeyPassword = System.getenv("GLOSSY_DEBUG_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "android"
val persistentDebugKeystoreFile = file("persistent-debug.keystore")
val workflowDebugKeystoreFile = debugKeystorePathOverride?.let(::file)

plugins {
    id("com.android.application")
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

abstract class GenerateProtoTask : DefaultTask() {
    @get:Input
    abstract val protocUrls: ListProperty<String>

    @get:InputFile
    abstract val protoSourceFile: RegularFileProperty

    @get:Internal
    abstract val generatedSourcesDir: DirectoryProperty

    @get:Internal
    abstract val protocExecutable: RegularFileProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun generate() {
        val protoFile = protoSourceFile.get().asFile
        val outputDir = generatedSourcesDir.get().asFile
        val protocFile = protocExecutable.get().asFile

        outputDir.mkdirs()

        if (!protocFile.exists() || protocFile.length() == 0L) {
            val urls = protocUrls.get()
            if (urls.isEmpty()) {
                throw GradleException("No protoc download URLs configured")
            }
            protocFile.parentFile.mkdirs()
            val tempFile = protocFile.parentFile.resolve("${protocFile.name}.part")
            var lastError: Exception? = null
            var downloaded = false

            outer@ for (url in urls) {
                var attempt = 0
                while (attempt < 3) {
                    attempt++
                    logger.lifecycle(
                        "Downloading protoc ${url.substringAfterLast('/')} from $url (attempt $attempt/3)",
                    )
                    try {
                        val connection = URI(url).toURL().openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 30_000
                        connection.readTimeout = 60_000
                        connection.setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
                        )
                        val responseCode = connection.responseCode
                        if (responseCode !in 200..299) {
                            throw GradleException(
                                "Server returned HTTP response code $responseCode for URL: $url",
                            )
                        }
                        connection.inputStream.use { input ->
                            tempFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (tempFile.renameTo(protocFile) || (protocFile.delete() && tempFile.renameTo(protocFile))) {
                            downloaded = true
                            break@outer
                        }
                        throw GradleException("Failed to move downloaded protoc into place")
                    } catch (e: Exception) {
                        lastError = e
                        tempFile.delete()
                        if (attempt < 3) {
                            val backoffMs = 1_000L * attempt * attempt
                            logger.warn(
                                "protoc download failed (${e.message}); retrying in ${backoffMs}ms",
                            )
                            Thread.sleep(backoffMs)
                        }
                    }
                }
            }

            if (!downloaded) {
                throw GradleException(
                    "Failed to download protoc after retries from $urls",
                    lastError,
                )
            }
            protocFile.setExecutable(true)
        }

        logger.lifecycle("Generating protobuf files in $outputDir")
        execOperations.exec {
            executable = protocFile.absolutePath
            args(
                "--java_out=lite:$outputDir",
                "--kotlin_out=$outputDir",
                "-I=${protoFile.parentFile}",
                protoFile.absolutePath,
            )
        }
        logger.lifecycle("Protobuf files generated successfully")
    }
}

android {
    namespace = "com.jay.glossy"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = applicationIdOverride ?: baseApplicationId
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.0.5"
        resValue("string", "app_name", appNameOverride ?: "Glossy")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // LastFM API keys from GitHub Secrets
        val lastFmKey = localProperties.getProperty("LASTFM_API_KEY") ?: System.getenv("LASTFM_API_KEY") ?: ""
        val lastFmSecret = localProperties.getProperty("LASTFM_SECRET") ?: System.getenv("LASTFM_SECRET") ?: ""

        buildConfigField("String", "LASTFM_API_KEY", "\"$lastFmKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastFmSecret\"")

        // A release build can carry the lossless endpoint, so choosing the
        // Lossless tier needs no setup. Kept out of git the same way as the
        // Last.fm keys: local.properties locally, an environment variable in
        // CI. Blank keeps the tier on YouTube's best stream until a listener
        // saves an override.
        val losslessSourceUrl =
            (localProperties.getProperty("LOSSLESS_SOURCE_URL") ?: System.getenv("LOSSLESS_SOURCE_URL"))
                .orEmpty()
                .trim()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
        buildConfigField("String", "LOSSLESS_SOURCE_URL", "\"$losslessSourceUrl\"")

        val lyprioBaseUrl =
            (localProperties.getProperty("LYPRIO_BASE_URL") ?: System.getenv("LYPRIO_BASE_URL"))
                .orEmpty()
                .trim()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
        val lyprioHmacKey =
            (localProperties.getProperty("LYPRIO_HMAC_KEY") ?: System.getenv("LYPRIO_HMAC_KEY"))
                .orEmpty()
                .trim()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
        buildConfigField("String", "LYPRIO_BASE_URL", "\"$lyprioBaseUrl\"")
        buildConfigField("String", "LYPRIO_HMAC_KEY", "\"$lyprioHmacKey\"")

        buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        buildConfigField("Long", "DISCORD_APP_ID", "1447278780795064401L")

        // Shown at the foot of the Settings screen so a freshly built APK can be
        // told apart from the one already installed: versionCode/versionName are
        // identical for every build, so without this there was no way to verify
        // from inside the app which build is actually running. A new stamp on
        // every build is the point — accept the BuildConfig recompilation
        // trade-off.
        //
        // The commit is part of it because a timestamp alone was not enough to
        // settle the question it exists to answer. A build that carries a fix
        // and a build that predates it are both stamped with a plausible recent
        // time and the same 0.0.4, so "is the fix in this APK?" could only be
        // guessed at. CI answers it with the SHA it built; a local build says so.
        val buildRevision = System.getenv("GITHUB_SHA")?.take(7) ?: "local"
        buildConfigField("String", "BUILD_STAMP", "\"${Instant.now()} · $buildRevision\"")
    }

    flavorDimensions += listOf("variant")
    productFlavors {
        create("foss") {
            dimension = "variant"
            isDefault = true
            buildConfigField("Boolean", "CAST_AVAILABLE", "false")
            buildConfigField("Boolean", "UPDATER_AVAILABLE", "true")
        }
        create("gms") {
            dimension = "variant"
            buildConfigField("Boolean", "CAST_AVAILABLE", "true")
            buildConfigField("Boolean", "UPDATER_AVAILABLE", "true")
        }
        create("izzy") {
            dimension = "variant"
            buildConfigField("Boolean", "CAST_AVAILABLE", "false")
            buildConfigField("Boolean", "UPDATER_AVAILABLE", "false")
        }
    }

    signingConfigs {
        create("persistentDebug") {
            storeFile = persistentDebugKeystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("workflowDebug") {
            storeFile = workflowDebugKeystoreFile ?: persistentDebugKeystoreFile
            storePassword = debugKeystorePassword
            keyAlias = debugKeyAlias
            keyPassword = debugKeyPassword
        }
        create("release") {
            storeFile = file("keystore/release.keystore")
            storePassword = System.getenv("STORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
        getByName("debug") {
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storePassword = "android"
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            ndk {
                abiFilters.clear()
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
        
        maybeCreate("nonMinifiedRelease").apply {
            ndk {
                abiFilters.clear()
                abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
            }
        }

        debug {
            if (applicationIdOverride == null) {
                applicationIdSuffix = ".debug"
            }
            isDebuggable = true
            if (appNameOverride == null) {
                resValue("string", "app_name", "Glossy Debug")
            }
            signingConfig =
                if (workflowDebugKeystoreFile != null) {
                    signingConfigs.getByName("workflowDebug")
                } else if (persistentDebugKeystoreFile.exists()) {
                    signingConfigs.getByName("persistentDebug")
                } else {
                    signingConfigs.getByName("debug")
                }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            keepDebugSymbols +=
                listOf(
                    "**/libandroidx.graphics.path.so",
                    "**/libdatastore_shared_counter.so",
                )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/io.netty.versions.properties"
        }
    }
}

val protocVersion = libs.versions.protobuf.get()

fun getProtocUrl(): List<String> {
    val os = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()

    val osName = when {
        os.contains("linux") -> "linux"
        os.contains("mac") || os.contains("darwin") -> "osx"
        os.contains("windows") -> "windows"
        else -> "linux"
    }

    val archName = when {
        arch.contains("x86_64") || arch.contains("amd64") -> "x86_64"
        arch.contains("aarch64") || arch.contains("arm64") -> "aarch_64"
        arch.contains("x86") -> "x86_32"
        else -> "x86_64"
    }

    val artifactPath =
        "com/google/protobuf/protoc/$protocVersion/protoc-$protocVersion-$osName-$archName.exe"
    // Maven Central rate-limits (HTTP 429) aggressively; try several mirrors in
    // order so CI build downloads do not flake on a single overloaded host.
    return listOf(
        "https://repo.maven.apache.org/maven2/$artifactPath",
        "https://repo1.maven.org/maven2/$artifactPath",
        "https://maven-central.storage-download.googleapis.com/maven2/$artifactPath",
    )
}

val protoDir = rootProject.file("metroproto")
val protoFile = protoDir.resolve("listentogether.proto")

val generateProto = if (protoFile.exists()) {
    val protocUrls = getProtocUrl()
    val protocFileName = protocUrls.first().substringAfterLast('/')

    tasks.register<GenerateProtoTask>("generateProto") {
        group = "build"
        description = "Generate Kotlin protobuf files"

        protoSourceFile.set(protoFile)
        generatedSourcesDir.set(file("src/main/java"))
        this.protocUrls.set(protocUrls)
        protocExecutable.set(layout.buildDirectory.file("protoc/$protocFileName"))
    }
} else {
    logger.warn("Proto file not found at $protoFile. Skipping protobuf generation.")
    null
}

tasks.configureEach {
    if (name.startsWith("compile") || name.startsWith("assemble")) {
        generateProto?.let { dependsOn(it) }
    }
}

// ============================================================================
// Rust NDK Build Integration
// ============================================================================

val rustTargets = listOf("aarch64-linux-android", "armv7-linux-androideabi", "x86_64-linux-android", "i686-linux-android")

val rustBuild = tasks.register("buildRust") {
    group = "build"
    description = "Build Rust libraries for Android via cargo-ndk"
    doLast {
        val cargoNdk = System.getenv("CARGO_NDK") ?: "cargo-ndk"
        val ndkHome = System.getenv("ANDROID_NDK_HOME") ?: System.getenv("ANDROID_SDK_ROOT")?.let { "$it/ndk/$(ls $it/ndk | sort -V | tail -1)" } ?: ""
        val androidHome = System.getenv("ANDROID_SDK_ROOT") ?: ""
        
        if (ndkHome.isBlank() && androidHome.isBlank()) {
            logger.warn("Android NDK not found. Skipping Rust build. Set ANDROID_NDK_HOME or ANDROID_SDK_ROOT.")
            return@doLast
        }
        
        // Set up environment
        val env = mapOf(
            "ANDROID_NDK_HOME" to ndkHome,
            "ANDROID_SDK_ROOT" to androidHome,
            "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER" to "$ndkHome/toolchains/llvm/prebuilt/$(uname -s | tr '[:upper:]' '[:lower:]')-$(uname -m)/bin/aarch64-linux-android35-clang",
            "CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER" to "$ndkHome/toolchains/llvm/prebuilt/$(uname -s | tr '[:upper:]' '[:lower:]')-$(uname -m)/bin/armv7a-linux-androideabi35-clang",
            "CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER" to "$ndkHome/toolchains/llvm/prebuilt/$(uname -s | tr '[:upper:]' '[:lower:]')-$(uname -m)/bin/x86_64-linux-android35-clang",
            "CARGO_TARGET_I686_LINUX_ANDROID_LINKER" to "$ndkHome/toolchains/llvm/prebuilt/$(uname -s | tr '[:upper:]' '[:lower:]')-$(uname -m)/bin/i686-linux-android35-clang",
        )
        
        val rustDir = file("src/rust")
        val jniLibsDir = file("src/main/jniLibs")
        jniLibsDir.mkdirs()
        
        listOf("glossy-audio", "glossy-lyrics").forEach { crateName ->
            val crateDir = rustDir.resolve(crateName)
            if (!crateDir.exists()) {
                logger.warn("Rust crate $crateName not found at $crateDir")
                return@forEach
            }
            
            // Build for each target
            rustTargets.forEach { target ->
                val targetDir = crateDir.resolve("target").resolve(target).resolve("release")
                val libName = "lib${crateName.replace("-", "_")}.so"
                val srcLib = targetDir.resolve(libName)

                // Map Rust target to Android ABI folder name
                val abiFolder = when (target) {
                    "aarch64-linux-android" -> "arm64-v8a"
                    "armv7-linux-androideabi" -> "armeabi-v7a"
                    "x86_64-linux-android" -> "x86_64"
                    "i686-linux-android" -> "x86"
                    else -> target.replace("linux-android", "").replace("androideabi", "")
                }
                val dstDir = jniLibsDir.resolve(abiFolder)
                val dstLib = dstDir.resolve(libName)
                
                if (srcLib.exists()) {
                    dstDir.mkdirs()
                    srcLib.copyTo(dstLib, true)
                    logger.lifecycle("Copied $libName for $target to $dstDir")
                }
            }
        }
    }
}

// Ensure Rust build runs before compile tasks
tasks.configureEach {
    if (name.startsWith("compile") || name.startsWith("assemble")) {
        dependsOn(rustBuild)
        generateProto?.let { dependsOn(it) }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
        )
        suppressWarnings.set(false)
    }
}

configurations.configureEach {
    exclude(group = "org.json", module = "json")
    // Hilt 2.61 pulls kotlin-metadata-jvm 2.3.21 (max metadata 2.4.0); align it with Kotlin 2.5.0.
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
}

baselineProfile {
    // Commit generated, variant-specific profiles under src/<variant>/generated/baselineProfiles.
    saveInSrc = true
}

dependencies {
    // Installs/validates packaged Baseline Profiles on supported Android versions.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))

    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.hilt.navigation)
    implementation(libs.datastore)

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)
    implementation(libs.lifecycle.process)

    implementation(libs.material3)
    
    implementation(libs.palette)
    
    implementation(libs.materialKolor)

    implementation(libs.appcompat)

    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)
    implementation(libs.browser)

    implementation(libs.ucrop)

    implementation(libs.shimmer)

    implementation(libs.media3)
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.hls)

    // Google Cast - only included in GMS flavor (not available in F-Droid/FOSS builds)
    "gmsImplementation"(libs.media3.cast)
    "gmsImplementation"(libs.mediarouter)
    "gmsImplementation"(libs.cast.framework)

    implementation(libs.room.runtime)
    implementation(libs.kuromoji.ipadic)
    implementation(libs.tinypinyin)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.apache.lang3)
    implementation("androidx.graphics:graphics-shapes:1.1.0")

    implementation(libs.hilt)
    implementation(libs.jsoup)
    ksp(libs.hilt.compiler)

    implementation(project(":shared"))
    implementation(project(":innertube"))
    implementation(project(":lastfm"))
    implementation(project(":shazamkit"))
    implementation(project(":youlyplus"))
    implementation(project(":netease"))
    implementation(project(":canvas"))
    implementation(project(":applecanvas"))


    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.client.encoding)
    implementation(libs.ktor.serialization.json)

    // Protobuf for message serialization (lite version for Android)
    implementation(libs.protobuf.javalite)
    implementation(libs.protobuf.kotlin.lite)

    coreLibraryDesugaring(libs.desugaring)

    implementation(libs.timber)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.ktor.client.mock)

    implementation("androidx.compose.material:material-icons-extended:1.7.8")


    // submodule as a subproject (see settings.gradle.kts).
}

// Cache bust for spotifycore module update
