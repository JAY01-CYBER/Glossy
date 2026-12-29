package com.jay.glossy.spotifycore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSTimeZone

internal actual fun createSpotifyHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin) {
        block()
    }

@OptIn(ExperimentalForeignApi::class)
internal actual fun platformTimeZoneId(): String = NSTimeZone.localTimeZone.name ?: "UTC"
