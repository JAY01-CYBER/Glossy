package com.jay.glossy.shared.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

actual fun createLyricsHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        configureLyricsClient()
    }
