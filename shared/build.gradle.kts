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
    }

    jvm("desktop")

    sourceSets {
        all {
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
        commonMain.dependencies {
            api("com.github.MetrolistGroup.innertubex:innertubex:$innerTubeXVersion")
                implementation(libs.kaml)
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.ui.util)
            api(libs.cmp.material3)
            implementation(libs.cmp.ui.backhandler)
            implementation(libs.cmp.lifecycle.runtime)
            api(libs.shimmer)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.encoding)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }
    }
}

composeCompiler {
    includeTraceMarkers.set(false)
}
