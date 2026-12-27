package com.jay.glossy.shared.youtube

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamExtractor
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.YtConfigParser
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlin.time.Clock

enum class SharedAudioQuality {
    AUTO,
    LOW,
    HIGH,
    MP4,
}

data class SharedThumbnail(
    val url: String,
    val width: Int?,
    val height: Int?,
)

data class SharedExtractedPlayback(
    val videoId: String,
    val audioUrl: String,
    val headers: Map<String, String>,
    val loudnessDb: Double?,
    val perceptualLoudnessDb: Double?,
    val expiresInSeconds: Int,
    val contentLengthBytes: Long?,
    val itag: Int,
    val mimeType: String,
    val codecs: String,
    val bitrate: Int,
    val sampleRate: Int?,
    val clientName: String,
    val profileId: String,
    val title: String?,
    val author: String?,
    val channelId: String?,
    val durationSeconds: Long?,
    val musicVideoType: String?,
    val viewCount: String?,
    val thumbnails: List<SharedThumbnail>,
    val playbackUrl: String?,
    val watchtimeUrl: String?,
)

internal fun HttpClientConfig<*>.configureInnerTubeClient() {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                encodeDefaults = true
            },
        )
    }
    install(ContentEncoding) {
        gzip()
        deflate()
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
    }
    expectSuccess = false
}

internal expect fun createInnerTubeHttpClient(): HttpClient

internal expect fun createPlatformTokenProvider(logger: InnerTubeLogger): TokenProvider?

internal expect fun logInnerTubeEvent(event: InnerTubeLogEvent)

private object SharedPlayerConfigRepository : PlayerConfigRepository {
    private const val DEFAULT_FARADAY_URL =
        "https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json"

    override val enabled: Boolean = true
    override val sourceUrl: String get() = DEFAULT_FARADAY_URL
    override val defaultSourceUrl: String get() = DEFAULT_FARADAY_URL

    override var cachedJson: String = ""
    override var cachedAtMs: Long = 0L
    override var cachedSourceUrl: String = ""
    override var cachedEtag: String = ""
}

object SharedInnerTubeEngine {
    private val logger = InnerTubeLogger { event -> logInnerTubeEvent(event) }

    val httpClient: HttpClient by lazy { createInnerTubeHttpClient() }

    val innerTube: InnerTube by lazy {
        InnerTube(
            httpClient = httpClient,
            logger = logger,
        )
    }

    private val remotePlayerConfigStore: RemotePlayerConfigStore by lazy {
        RemotePlayerConfigStore(
            httpClient = httpClient,
            repository = SharedPlayerConfigRepository,
            logger = logger,
        )
    }

    private val cipherService: YouTubeCipherService by lazy {
        YouTubeCipherService(
            httpClient = httpClient,
            remotePlayerConfigStore = remotePlayerConfigStore,
            logger = logger,
        )
    }

    private val configParser: YtConfigParser by lazy {
        YtConfigParserImpl(
            httpClient = httpClient,
            innerTube = innerTube,
            remotePlayerConfigStore = remotePlayerConfigStore,
            logger = logger,
            cipherService = cipherService,
        )
    }

    private val tokenProvider: TokenProvider? by lazy {
        createPlatformTokenProvider(logger)
    }

    val extractor: StreamExtractor by lazy {
        InnerTubeExtractor(
            configParser = configParser,
            cipherService = cipherService,
            innerTube = innerTube,
            tokenProvider = tokenProvider,
            logger = logger,
        )
    }

    fun syncSession(
        cookie: String?,
        visitorData: String?,
        dataSyncId: String?,
        gl: String?,
        hl: String?,
    ) {
        val tube = innerTube
        if (tube.cookie != cookie) tube.cookie = cookie
        if (tube.visitorData != visitorData) tube.visitorData = visitorData
        if (tube.dataSyncId != dataSyncId) tube.dataSyncId = dataSyncId
        val loggedIn = !cookie.isNullOrBlank()
        if (tube.useLoginForBrowse != loggedIn) tube.useLoginForBrowse = loggedIn
        if (!gl.isNullOrBlank() && !hl.isNullOrBlank()) {
            val targetLocale = YouTubeLocale(gl = gl, hl = hl)
            if (tube.locale != targetLocale) {
                tube.locale = targetLocale
            }
        }
    }

    suspend fun prewarm(mintPoToken: Boolean = false) {
        extractor.prewarm(mintPoToken = mintPoToken)
    }

    suspend fun refreshCipherAfterRejection(): Boolean =
        runCatching { cipherService.refreshAfterStreamRejection() }.getOrDefault(false)

    suspend fun extractStream(
        videoId: String,
        audioQuality: SharedAudioQuality = SharedAudioQuality.AUTO,
        isExplicit: Boolean? = null,
        isKidsContent: Boolean? = null,
        isLive: Boolean? = null,
        isUploaded: Boolean? = null,
        excludedClients: Set<String> = emptySet(),
    ): SharedExtractedPlayback? {
        val hints =
            ContentHints(
                isExplicit = isExplicit,
                isKidsContent = isKidsContent,
                isLive = isLive,
                isUploaded = isUploaded,
            ).withStreamCapabilities(
                allowHls = true,
                allowSabr = false,
                allowBoundedRange = true,
                allowProgressive = false,
            )

        val targetQuality =
            when (audioQuality) {
                SharedAudioQuality.AUTO -> AudioQuality.AUTO
                SharedAudioQuality.LOW -> AudioQuality.LOW
                SharedAudioQuality.HIGH -> AudioQuality.HIGH
                SharedAudioQuality.MP4 -> AudioQuality.MP4
            }

        val extracted =
            extractor.extract(
                videoId = videoId,
                hints = hints,
                excludedClients = excludedClients,
                audioQuality = targetQuality,
            ) ?: return null

        if (extracted.audioUrl.isBlank()) return null

        val rawMime = extracted.mimeType?.takeIf { it.isNotBlank() } ?: "audio/webm"
        val baseMime = rawMime.substringBefore(';').trim()
        val codec =
            extracted.codecs?.takeIf { it.isNotBlank() }
                ?: rawMime
                    .substringAfter("codecs=", "")
                    .substringBefore(';')
                    .trim()
                    .trim('"')
                    .takeIf { it.isNotBlank() }
                ?: if (baseMime.contains("mp4", ignoreCase = true)) "mp4a.40.2" else "opus"
        val combinedMime =
            if (rawMime.contains("codecs=", ignoreCase = true)) {
                rawMime
            } else {
                "$baseMime; codecs=\"$codec\""
            }
        val expiresInSeconds =
            extracted.expiresAt
                ?.let { (it - Clock.System.now()).inWholeSeconds.toInt().coerceAtLeast(300) }
                ?: 21_600

        val meta = extracted.mediaMetadata
        val tracking = extracted.playbackTracking

        return SharedExtractedPlayback(
            videoId = extracted.videoId,
            audioUrl = extracted.audioUrl,
            headers = extracted.headers,
            loudnessDb = extracted.loudnessDb,
            perceptualLoudnessDb = extracted.perceptualLoudnessDb,
            expiresInSeconds = expiresInSeconds,
            contentLengthBytes = extracted.contentLengthBytes,
            itag = extracted.itag,
            mimeType = combinedMime,
            codecs = codec,
            bitrate = extracted.bitrate ?: 128_000,
            sampleRate = extracted.sampleRate,
            clientName = extracted.clientName,
            profileId = extracted.profileId,
            title = meta?.title,
            author = meta?.author,
            channelId = meta?.channelId,
            durationSeconds = meta?.durationSeconds,
            musicVideoType = meta?.musicVideoType,
            viewCount = meta?.viewCount,
            thumbnails =
                meta?.thumbnails.orEmpty().map {
                    SharedThumbnail(url = it.url, width = it.width, height = it.height)
                },
            playbackUrl = tracking?.playbackUrl,
            watchtimeUrl = tracking?.watchtimeUrl,
        )
    }
}
