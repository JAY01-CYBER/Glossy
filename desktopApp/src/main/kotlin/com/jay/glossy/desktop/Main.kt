package com.jay.glossy.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jay.glossy.playback.PortablePlaybackController
import com.jay.glossy.shared.ui.GlossyApp

fun main() =
    application {
        val windowState = rememberWindowState(size = DpSize(1100.dp, 760.dp))
        val playbackController = remember { PortablePlaybackController() }
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Glossy",
        ) {
            GlossyApp(playbackController = playbackController)
        }
    }
