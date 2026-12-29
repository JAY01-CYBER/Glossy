package com.jay.glossy.shared.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

actual fun createLyricsHttpClient(): HttpClient =
    HttpClient(Darwin) {
        configureLyricsClient()
    }
