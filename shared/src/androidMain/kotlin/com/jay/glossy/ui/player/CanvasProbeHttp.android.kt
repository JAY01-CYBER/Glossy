package com.jay.glossy.ui.player

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun createCanvasProbeHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        configureCanvasProbeClient()
    }
