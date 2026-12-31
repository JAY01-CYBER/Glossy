package com.metrolist.innertube

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** Proxy settings shared by every platform engine. */
enum class ProxyType {
    HTTP,
    SOCKS,
}

data class ProxyServer(
    val type: ProxyType,
    val host: String,
    val port: Int,
)

internal enum class InnerTubeLogLevel {
    DEBUG,
    WARN,
    ERROR,
}

/** Small logging facade so common code does not depend on a JVM logging library. */
object InnerTubeLog {
    fun d(message: String) = platformLog(InnerTubeLogLevel.DEBUG, null, message)

    fun w(message: String) = platformLog(InnerTubeLogLevel.WARN, null, message)

    fun w(t: Throwable, message: String) = platformLog(InnerTubeLogLevel.WARN, t, message)

    fun e(message: String) = platformLog(InnerTubeLogLevel.ERROR, null, message)

    fun e(t: Throwable, message: String) = platformLog(InnerTubeLogLevel.ERROR, t, message)
}

internal expect fun platformLog(level: InnerTubeLogLevel, throwable: Throwable?, message: String)

internal expect fun createInnerTubeHttpClient(
    proxy: ProxyServer?,
    proxyAuth: String?,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient

internal expect fun defaultYouTubeLocale(): com.metrolist.innertube.models.YouTubeLocale

internal expect fun newPipePlayer(videoId: String): List<Pair<Int, String>>

internal expect fun <T> platformRunBlocking(block: suspend () -> T): T
