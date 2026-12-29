package com.jay.glossy.spotifycore

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

internal expect fun createSpotifyHttpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient

internal expect fun platformTimeZoneId(): String
