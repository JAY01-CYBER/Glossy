package com.jay.glossy.ui.player

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

internal actual fun createCanvasProbeHttpClient(): HttpClient =
    HttpClient(Darwin) {
        configureCanvasProbeClient()
    }
