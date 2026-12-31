package com.metrolist.innertube

import com.metrolist.innertube.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.Locale
import java.util.concurrent.TimeUnit

internal actual fun createInnerTubeHttpClient(
    proxy: ProxyServer?,
    proxyAuth: String?,
    configure: HttpClientConfig<*>.() -> Unit,
): HttpClient =
    HttpClient(OkHttp) {
        configure()
        engine {
            config {
                connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
                connectTimeout(30, TimeUnit.SECONDS)
                readTimeout(60, TimeUnit.SECONDS)
                writeTimeout(60, TimeUnit.SECONDS)
                protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
                retryOnConnectionFailure(true)
                cache(
                    okhttp3.Cache(
                        directory = File(System.getProperty("java.io.tmpdir"), "http_cache"),
                        maxSize = 50L * 1024L * 1024L,
                    ),
                )
                proxy?.let { proxy(it.toJavaProxy()) }
                proxyAuth?.let { auth ->
                    proxyAuthenticator { _, response ->
                        response.request.newBuilder()
                            .header("Proxy-Authorization", auth)
                            .build()
                    }
                }
            }
        }
    }

internal actual fun defaultYouTubeLocale(): YouTubeLocale =
    YouTubeLocale(
        gl = Locale.getDefault().country,
        hl = Locale.getDefault().toLanguageTag(),
    )

internal actual fun <T> platformRunBlocking(block: suspend () -> T): T = runBlocking { block() }

fun ProxyServer.toJavaProxy(): Proxy =
    Proxy(
        when (type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS -> Proxy.Type.SOCKS
        },
        InetSocketAddress(host, port),
    )

fun Proxy.toProxyServer(): ProxyServer? {
    val address = address() as? InetSocketAddress ?: return null
    return ProxyServer(
        type = when (type()) {
            Proxy.Type.SOCKS -> ProxyType.SOCKS
            else -> ProxyType.HTTP
        },
        host = address.hostString,
        port = address.port,
    )
}

/** JVM/Android callers keep using the [java.net.Proxy] type on [YouTube]. */
var YouTube.proxy: Proxy?
    get() = proxyServer?.toJavaProxy()
    set(value) {
        proxyServer = value?.toProxyServer()
    }
