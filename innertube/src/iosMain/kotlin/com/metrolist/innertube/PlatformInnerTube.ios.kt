package com.metrolist.innertube

import com.metrolist.innertube.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSLocale

internal actual fun createInnerTubeHttpClient(
    proxy: ProxyServer?,
    proxyAuth: String?,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient =
    HttpClient(Darwin) {
        configure()
    }

internal actual fun defaultYouTubeLocale(): YouTubeLocale {
    val locale = NSLocale.currentLocale
    return YouTubeLocale(
        gl = locale.countryCode ?: "US",
        hl = locale.languageCode ?: "en",
    )
}

internal actual fun newPipePlayer(videoId: String): List<Pair<Int, String>> = emptyList()

internal actual fun <T> platformRunBlocking(block: suspend () -> T): T = runBlocking { block() }
