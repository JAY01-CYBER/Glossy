package com.jay.glossy.shared.lyrics

import com.jay.glossy.shared.youtube.SharedInnerTubeEngine
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

internal fun HttpClientConfig<*>.configureLyricsClient() {
    install(ContentNegotiation) {
        json(
            Json {
                isLenient = true
                ignoreUnknownKeys = true
            },
        )
    }
    install(ContentEncoding) {
        gzip()
        deflate()
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
    }
    expectSuccess = false
}

expect fun createLyricsHttpClient(): HttpClient

object SharedLyricsEngine {
    val httpClient: HttpClient by lazy { createLyricsHttpClient() }

    val youtubeLyricsApi: YouTubeLyricsApi by lazy {
        InnerTubeLyricsApi(SharedInnerTubeEngine.innerTube)
    }

    val kuGou: KuGouLyricsProvider by lazy { KuGouLyricsProvider(httpClient) }
    val simpMusic: SimpMusicLyricsProvider by lazy { SimpMusicLyricsProvider(httpClient) }
    val betterLyrics: BetterLyricsProvider by lazy { BetterLyricsProvider(httpClient) }
    val unison: UnisonProvider by lazy { UnisonProvider(httpClient) }
    val limusic: LimusicLyricsProvider by lazy { LimusicLyricsProvider(httpClient) }
    val lrcred: LrcredLyricsProvider by lazy { LrcredLyricsProvider(httpClient) }
    val lrcLib: LrcLibLyricsProvider by lazy { LrcLibLyricsProvider(httpClient) }
    val paxsenix: PaxsenixLyricsProvider by lazy { PaxsenixLyricsProvider(httpClient) }
    val youtube: YouTubeLyricsProvider by lazy { YouTubeLyricsProvider(youtubeLyricsApi) }
    val youtubeSubtitle: YouTubeSubtitleLyricsProvider by lazy { YouTubeSubtitleLyricsProvider(youtubeLyricsApi) }

    private var lyprioProvider: LyprioLyricsProvider? = null

    val lyprio: LyprioLyricsProvider?
        get() = lyprioProvider

    fun configureLyprio(
        baseUrl: String,
        signingKeyBase64: String,
        allowInsecureHttp: Boolean = false,
    ) {
        lyprioProvider =
            LyprioLyricsProvider.createOrNull(
                httpClient = httpClient,
                baseUrl = baseUrl,
                signingKeyBase64 = signingKeyBase64,
                allowInsecureHttp = allowInsecureHttp,
            )
    }
}
