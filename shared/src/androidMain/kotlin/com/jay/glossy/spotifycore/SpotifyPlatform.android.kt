package com.jay.glossy.spotifycore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun createSpotifyHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        block()
    }

internal actual fun platformTimeZoneId(): String = java.util.TimeZone.getDefault().id
