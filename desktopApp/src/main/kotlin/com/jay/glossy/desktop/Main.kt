package com.jay.glossy.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.jay.glossy.shared.ui.GlossyApp

fun main() =
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Glossy",
        ) {
            GlossyApp()
        }
    }
