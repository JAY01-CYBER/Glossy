plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

val innerTubeXVersion = providers.gradleProperty("innerTubeXVersion").get()

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.jay.glossy.shared"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 26
        androidResources.enable = true
    }

    jvm("desktop")

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        all {
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
        commonMain.dependencies {
            api("com.github.MetrolistGroup.innertubex:innertubex:$innerTubeXVersion")
            implementation(project(":innertube"))
            implementation(project(":lastfm"))
            implementation(project(":canvas"))
            implementation(project(":netease"))
            implementation(project(":youlyplus"))
            implementation(libs.kaml)
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.ui.util)
            api(libs.cmp.material3)
            implementation(libs.cmp.ui.backhandler)
            implementation(libs.cmp.lifecycle.runtime)
            api(libs.shimmer)
            implementation(libs.coil)
            implementation(libs.compose.components.resources)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.encoding)
            implementation(libs.ktor.client.websockets)
            implementation(libs.coroutines.core)
            implementation(libs.datastore.preferences.core)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.media3)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.okhttp)
                implementation(libs.coil.network.ktor3)
            }
        }
        matching { it.name == "iosMain" }.configureEach {
            dependencies {
                implementation(libs.ktor.client.darwin)
                implementation(libs.coil.network.ktor3)
            }
        }
    }
}

composeCompiler {
    includeTraceMarkers.set(false)
}
