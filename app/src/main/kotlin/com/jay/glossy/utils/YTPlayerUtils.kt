/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

import com.jay.glossy.R

import android.net.ConnectivityManager
import android.net.Uri
import androidx.media3.common.PlaybackException
import com.metrolist.innertube.NewPipeExtractor
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.proxy
import com.metrolist.innertube.models.YouTubeClient
import com.metrolist.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.metrolist.innertube.models.response.PlayerResponse
import com.jay.glossy.shared.youtube.SharedAudioQuality
import com.jay.glossy.shared.youtube.SharedExtractedPlayback
import com.jay.glossy.shared.youtube.SharedInnerTubeEngine
import com.metrolist.innertube.models.Thumbnail
import com.metrolist.innertube.models.Thumbnails
import com.metrolist.innertube.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertube.strategy.ContentHints
import com.jay.glossy.constants.AudioQuality
import com.jay.glossy.lossless.LosslessSource
import com.jay.glossy.lossless.LosslessStream
import com.jay.glossy.utils.YTPlayerUtils.MAIN_CLIENT
import com.jay.glossy.utils.YTPlayerUtils.validateStatus
import com.jay.glossy.utils.cipher.CipherDeobfuscator
import com.jay.glossy.utils.cipher.FunctionNameExtractor
import com.jay.glossy.utils.cipher.PlayerJsFetcher
import com.jay.glossy.utils.potoken.PoTokenGenerator
import com.jay.glossy.utils.potoken.PoTokenResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber

object YTPlayerUtils {
    private const val logTag = "YTPlayerUtils"
    private const val TAG = "YTPlayerUtils"

    /** [PlaybackData.streamClient] for a master that came from the lossless source. */
    private const val LOSSLESS_CLIENT = "lossless-source"

    private val httpClient = OkHttpClient.Builder()
        .proxy(YouTube.proxy)
        .build()

    private val poTokenGenerator = PoTokenGenerator()

    // Track videoIds whose WEB_REMIX stream URL 403'd on the ExoPlayer GET, so the next resolution
    // falls through to the fallback clients instead of skipping HEAD validation and looping.
    private val webRemixFailedIds = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<String, Boolean>(),
    )

    private val lastSharedClientByVideo = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val excludedSharedClientsByVideo = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()

    private fun syncSharedInnerTubeSession() {
        SharedInnerTubeEngine.syncSession(
            cookie = YouTube.cookie,
            visitorData = YouTube.visitorData,
            dataSyncId = YouTube.dataSyncId,
            gl = YouTube.locale.gl,
            hl = YouTube.locale.hl,
        )
    }

    fun markWebRemixFailed(videoId: String) {
        webRemixFailedIds.add(videoId)
        lastSharedClientByVideo[videoId]?.let { failedClient ->
            excludedSharedClientsByVideo
                .computeIfAbsent(videoId) { java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap()) }
                .add(failedClient)
        }
        cipherRefreshScope.launch {
            if (SharedInnerTubeEngine.refreshCipherAfterRejection()) {
                excludedSharedClientsByVideo.clear()
            }
        }
    }

    /**
     * Cleared when the cipher recovers (player config refreshed after a stream rejection): the
     * prior WEB_REMIX failures were caused by the stale cipher, so let resolution try WEB_REMIX
     * again instead of staying pinned to a lower fallback client for the rest of the process.
     */
    fun clearWebRemixFailures() {
        webRemixFailedIds.clear()
        excludedSharedClientsByVideo.clear()
    }

    // Fire-and-forget scope for the cipher config self-heal triggered when a cipher client fails
    // stream validation during resolution. Only WEB_REMIX skips HEAD validation (so its bad URL
    // 403s on ExoPlayer and hits MusicService's handler); WEB_CREATOR / TVHTML5 / WEB are validated
    // here and never reach ExoPlayer, so without this trigger a WEB_REMIX-disabled user would never
    // self-heal a stale/wrong cipher config. Kept off the resolution coroutine so the (network)
    // refresh never blocks falling through to the next client.
    private val cipherRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val MAIN_CLIENT: YouTubeClient = WEB_REMIX
    private val fallbackStrategy = ContentAwareFallbackStrategy()

    /** Client names disabled by the user in Settings → Stream sources. Updated reactively by MusicService. */
    @Volatile
    var disabledStreamClients: Set<String> = emptySet()

    // A stable video id used only to warm the local BotGuard token generator; the token is
    // discarded. PoToken generation is a local WebView computation (no YouTube /player call), so
    // this triggers no network request to YouTube for the video itself.
    private const val POTOKEN_WARMUP_VIDEO_ID = "jNQXAC9IVRw"

    /**
     * Best-effort warm-up of the PoToken/BotGuard generator (BotGuard cold-start is ~2–5s) so the
     * first real playback skips it. Requires a session (visitorData); the caller should gate this on
     * visitorData being ready. The cipher WebView warm-up is separate (CipherDeobfuscator.prewarm)
     * since it needs no session. Failure is swallowed; playback falls back to lazy init unchanged.
     */
    suspend fun prewarmPoToken() {
        runCatching {
            withContext(Dispatchers.IO) {
                syncSharedInnerTubeSession()
                SharedInnerTubeEngine.prewarm(mintPoToken = false)
            }
        }.onFailure { Timber.tag(TAG).w(it, "SharedInnerTubeEngine prewarm skipped: ${it.message}") }
        val sessionId = YouTube.visitorData ?: return
        if (!MAIN_CLIENT.useWebPoTokens) return
        runCatching {
            withContext(Dispatchers.IO) {
                poTokenGenerator.getWebClientPoToken(POTOKEN_WARMUP_VIDEO_ID, sessionId)
            }
        }.onFailure { Timber.tag(TAG).w(it, "PoToken prewarm skipped: ${it.message}") }
    }

    data class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val streamClient: String = "unknown",
        /**
         * The FLAC/ALAC master the lossless source handed over, when there is
         * one. Null is the normal case — YouTube's best stream is then what
         * [streamUrl] points at.
         */
        val lossless: LosslessStream? = null,
        val streamHeaders: Map<String, String> = emptyMap(),
    )
    /**
     * Custom player response intended to use for playback.
     * Metadata like audioConfig and videoDetails are from [MAIN_CLIENT].
     * Metadata and stream formats may come from different clients.
     */
    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
        contentHints: ContentHints = ContentHints(),
        /**
         * The library's own title, artist and runtime. The lossless source
         * matches on these; YouTube's `videoDetails` is a last resort, because
         * uploads often carry a channel name in `author` and a decorated title.
         */
        title: String? = null,
        artist: String? = null,
        durationSeconds: Int = 0,
    ): Result<PlaybackData> = coroutineScope {
        runCatching {
        Timber.tag(TAG).d("=== PLAYER RESPONSE FOR PLAYBACK ===")
        Timber.tag(TAG).d("videoId: $videoId")
        Timber.tag(TAG).d("playlistId: $playlistId")
        Timber.tag(TAG).d("audioQuality: $audioQuality")

        // Check if this is an uploaded/privately owned track
        val isUploadedTrack = contentHints.isUploaded == true ||
            playlistId == "MLPT" || playlistId?.contains("MLPT") == true
        Timber.tag(TAG).d("Content type detection (preliminary):")
        Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")

        val isLoggedIn = YouTube.cookie != null
        Timber.tag(TAG).d("Authentication status: ${if (isLoggedIn) "LOGGED_IN" else "ANONYMOUS"}")

        // Primary KMP playback resolution via Metrolist innertubex (:shared)
        val earlyLosslessDeferred =
            if (audioQuality == AudioQuality.LOSSLESS && !title.isNullOrBlank()) {
                async(Dispatchers.IO) {
                    runCatching {
                        LosslessSource.resolve(
                            videoId = videoId,
                            title = title,
                            artist = artist,
                            durationSeconds = durationSeconds,
                        )
                    }.getOrNull()
                }
            } else {
                null
            }

        val sharedExtracted: SharedExtractedPlayback? =
            runCatching {
                syncSharedInnerTubeSession()
                val sharedQuality =
                    when (audioQuality) {
                        AudioQuality.LOW -> SharedAudioQuality.LOW
                        AudioQuality.HIGH, AudioQuality.VERY_HIGH, AudioQuality.LOSSLESS -> SharedAudioQuality.HIGH
                        AudioQuality.AUTO ->
                            if (connectivityManager.isActiveNetworkMetered) {
                                SharedAudioQuality.LOW
                            } else {
                                SharedAudioQuality.AUTO
                            }
                    }
                val excluded = excludedSharedClientsByVideo[videoId]?.toSet().orEmpty()
                SharedInnerTubeEngine.extractStream(
                    videoId = videoId,
                    audioQuality = sharedQuality,
                    isExplicit = contentHints.isExplicit,
                    isKidsContent = contentHints.isKidsContent,
                    isLive = contentHints.isLive,
                    isUploaded = isUploadedTrack.takeIf { it },
                    excludedClients = excluded,
                )
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.tag(TAG).w(e, "SharedInnerTubeEngine extraction failed for $videoId; falling back to legacy pipeline")
            }.getOrNull()

        if (sharedExtracted != null) {
            lastSharedClientByVideo[videoId] = sharedExtracted.clientName
            val sharedAudioConfig =
                if (sharedExtracted.loudnessDb != null || sharedExtracted.perceptualLoudnessDb != null) {
                    PlayerResponse.PlayerConfig.AudioConfig(
                        loudnessDb = sharedExtracted.loudnessDb,
                        perceptualLoudnessDb = sharedExtracted.perceptualLoudnessDb,
                    )
                } else {
                    null
                }
            val sharedVideoDetails =
                sharedExtracted.title?.let { resolvedTitle ->
                    PlayerResponse.VideoDetails(
                        videoId = sharedExtracted.videoId,
                        title = resolvedTitle,
                        author = sharedExtracted.author,
                        channelId = sharedExtracted.channelId.orEmpty(),
                        lengthSeconds = (sharedExtracted.durationSeconds ?: durationSeconds.toLong()).toString(),
                        musicVideoType = sharedExtracted.musicVideoType,
                        viewCount = sharedExtracted.viewCount,
                        thumbnail =
                            Thumbnails(
                                sharedExtracted.thumbnails.map { t ->
                                    Thumbnail(url = t.url, width = t.width, height = t.height)
                                },
                            ),
                    )
                }
            val sharedTracking =
                if (sharedExtracted.playbackUrl != null || sharedExtracted.watchtimeUrl != null) {
                    PlayerResponse.PlaybackTracking(
                        videostatsPlaybackUrl =
                            sharedExtracted.playbackUrl?.let {
                                PlayerResponse.PlaybackTracking.VideostatsPlaybackUrl(baseUrl = it)
                            },
                        videostatsWatchtimeUrl =
                            sharedExtracted.watchtimeUrl?.let {
                                PlayerResponse.PlaybackTracking.VideostatsWatchtimeUrl(baseUrl = it)
                            },
                        atrUrl = null,
                    )
                } else {
                    null
                }
            val sharedFormat =
                PlayerResponse.StreamingData.Format(
                    itag = sharedExtracted.itag,
                    url = sharedExtracted.audioUrl,
                    mimeType = sharedExtracted.mimeType,
                    bitrate = sharedExtracted.bitrate,
                    width = null,
                    height = null,
                    contentLength = sharedExtracted.contentLengthBytes,
                    quality = "tiny",
                    fps = null,
                    qualityLabel = null,
                    averageBitrate = sharedExtracted.bitrate,
                    audioQuality =
                        when {
                            sharedExtracted.bitrate >= 120_000 -> "AUDIO_QUALITY_MEDIUM"
                            else -> "AUDIO_QUALITY_LOW"
                        },
                    approxDurationMs = sharedExtracted.durationSeconds?.times(1000L)?.toString(),
                    audioSampleRate = sharedExtracted.sampleRate,
                    audioChannels = 2,
                    loudnessDb = sharedExtracted.loudnessDb,
                    lastModified = null,
                    signatureCipher = null,
                    cipher = null,
                    audioTrack = null,
                )

            val sharedLossless =
                if (audioQuality == AudioQuality.LOSSLESS) {
                    earlyLosslessDeferred?.let { runCatching { it.await() }.getOrNull() }
                        ?: runCatching {
                            withContext(Dispatchers.IO) {
                                LosslessSource.resolve(
                                    videoId = videoId,
                                    title = title ?: sharedExtracted.title,
                                    artist = artist ?: sharedExtracted.author,
                                    durationSeconds =
                                        durationSeconds.takeIf { it > 0 }
                                            ?: sharedExtracted.durationSeconds?.toInt()
                                            ?: 0,
                                )
                            }
                        }.getOrNull()
                } else {
                    null
                }

            val finalLifetime =
                if (sharedLossless == null) {
                    sharedExtracted.expiresInSeconds
                } else {
                    minOf(sharedExtracted.expiresInSeconds, sharedLossless.expiresInSeconds)
                }

            Timber.tag(TAG).i(
                "Playback (innertubex): client=${sharedExtracted.clientName} (${sharedExtracted.profileId}), videoId=$videoId, mime=${sharedExtracted.mimeType}, bitrate=${sharedExtracted.bitrate}",
            )
            return@runCatching PlaybackData(
                audioConfig = sharedAudioConfig,
                videoDetails = sharedVideoDetails,
                playbackTracking = sharedTracking,
                format = if (sharedLossless != null) losslessFormat(sharedLossless) else sharedFormat,
                streamUrl = sharedLossless?.url ?: sharedExtracted.audioUrl,
                streamExpiresInSeconds = finalLifetime,
                streamClient = if (sharedLossless != null) LOSSLESS_CLIENT else "innertubex:${sharedExtracted.clientName}",
                lossless = sharedLossless,
                streamHeaders = if (sharedLossless != null) emptyMap() else sharedExtracted.headers,
            )
        } else {
            earlyLosslessDeferred?.cancel()
        }

        // Get signature timestamp (same as before for normal content)
        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        Timber.tag(logTag).d("Signature timestamp: ${signatureTimestamp.timestamp}")

        // Generate PoToken
        var poToken: PoTokenResult? = null
        val sessionId = YouTube.visitorData
        if (MAIN_CLIENT.useWebPoTokens && sessionId != null) {
            Timber.tag(logTag).d("Generating PoToken for WEB_REMIX with sessionId")
            try {
                poToken = poTokenGenerator.getWebClientPoToken(videoId, sessionId)
                if (poToken != null) {
                    Timber.tag(logTag).d("PoToken generated successfully")
                }
            } catch (e: Exception) {
                Timber.tag(logTag).e(e, "PoToken generation failed: ${e.message}")
            }
        }

        // Try WEB_REMIX with signature timestamp and poToken (same as before)
        Timber.tag(logTag).d("Attempting to get player response using MAIN_CLIENT: ${MAIN_CLIENT.clientName}")
        val mainPlayerResponse = YouTube
            .player(videoId, playlistId, MAIN_CLIENT, signatureTimestamp.timestamp, poToken?.playerRequestPoToken)
            .onFailure { Timber.tag(logTag).w(it, "Metadata client failed; continuing with playback fallbacks") }
            .getOrNull()

        // Debug uploaded track response
        if (isUploadedTrack || playlistId?.contains("MLPT") == true) {
            println("[PLAYBACK_DEBUG] Main player response status: ${mainPlayerResponse?.playabilityStatus?.status}")
            println("[PLAYBACK_DEBUG] Playability reason: ${mainPlayerResponse?.playabilityStatus?.reason}")
            println("[PLAYBACK_DEBUG] Video details: title=${mainPlayerResponse?.videoDetails?.title}, videoId=${mainPlayerResponse?.videoDetails?.videoId}")
            println("[PLAYBACK_DEBUG] Streaming data null? ${mainPlayerResponse?.streamingData == null}")
            println("[PLAYBACK_DEBUG] Adaptive formats count: ${mainPlayerResponse?.streamingData?.adaptiveFormats?.size ?: 0}")
        }

        // Check if WEB_REMIX response indicates age-restricted
        val mainStatus = mainPlayerResponse?.playabilityStatus?.status
        val isAgeRestrictedFromResponse = mainStatus in listOf("AGE_CHECK_REQUIRED", "AGE_VERIFICATION_REQUIRED", "LOGIN_REQUIRED", "CONTENT_CHECK_REQUIRED")
        val wasOriginallyAgeRestricted = isAgeRestrictedFromResponse

        var audioConfig = mainPlayerResponse?.playerConfig?.audioConfig
        var videoDetails = mainPlayerResponse?.videoDetails
        var playbackTracking = mainPlayerResponse?.playbackTracking
        var format: PlayerResponse.StreamingData.Format? = null
        var streamUrl: String? = null
        var streamExpiresInSeconds: Int? = null
        var streamPlayerResponse: PlayerResponse? = null

        // Ask the lossless source alongside YouTube instead of after it: the
        // addon search is an extra network round-trip, and a track that needs a
        // fallback client must not pay for the two one after the other.
        val losslessDeferred =
            if (audioQuality == AudioQuality.LOSSLESS) {
                val losslessTitle = title ?: videoDetails?.title
                val losslessArtist = artist ?: videoDetails?.author
                val losslessDuration =
                    durationSeconds.takeIf { it > 0 }
                        ?: videoDetails?.lengthSeconds?.toIntOrNull()
                        ?: 0
                async(Dispatchers.IO) {
                    // A source module is an optional extra: a malformed reply
                    // or a dead host must not be able to take playback down
                    // with it, so its answer is contained here.
                    runCatching {
                        LosslessSource.resolve(
                            videoId = videoId,
                            title = losslessTitle,
                            artist = losslessArtist,
                            durationSeconds = losslessDuration,
                        )
                    }.getOrNull()
                }
            } else {
                null
            }

        // Check current status
        val currentStatus = mainPlayerResponse?.playabilityStatus?.status
        val isAgeRestricted = currentStatus in listOf("AGE_CHECK_REQUIRED", "AGE_VERIFICATION_REQUIRED", "LOGIN_REQUIRED", "CONTENT_CHECK_REQUIRED")

        if (isAgeRestricted) {
            Timber.tag(logTag).d("Content is still age-restricted (status: $currentStatus), will try fallback clients")
            Timber.tag(TAG)
                .i("Age-restricted content detected: videoId=$videoId, status=$currentStatus")
        }

        val musicVideoType = mainPlayerResponse?.videoDetails?.musicVideoType.orEmpty()
        val effectiveHints = contentHints.copy(
            isExplicit = contentHints.isExplicit == true || isAgeRestrictedFromResponse,
            isKidsContent = contentHints.isKidsContent
                ?: musicVideoType.contains("KIDS", ignoreCase = true).takeIf { it },
            isLive = contentHints.isLive
                ?: musicVideoType.contains("LIVE", ignoreCase = true).takeIf { it },
            isUploaded = isUploadedTrack,
        )
        val streamClients = fallbackStrategy.resolveClients(effectiveHints)

        var bestFallbackFormat: PlayerResponse.StreamingData.Format? = null
        var bestFallbackUrl: String? = null
        var bestFallbackExpiry: Int? = null
        var bestFallbackResponse: PlayerResponse? = null
        var bestFallbackClient: String? = null
        var successClient: String? = null

        val hasHighQuality = mainPlayerResponse?.streamingData?.adaptiveFormats?.any { it.audioQuality == "AUDIO_QUALITY_HIGH" } == true

        // The two "give me the best" tiers both defer to a client that turned
        // out to serve the high-quality master, so the best stream found by either
        // of them is remembered and used rather than the first client's answer.
        val preferHighestQuality =
            audioQuality == AudioQuality.HIGH ||
                audioQuality == AudioQuality.VERY_HIGH ||
                audioQuality == AudioQuality.LOSSLESS

        for ((clientIndex, client) in streamClients.withIndex()) {
            // reset for each client
            format = null
            streamUrl = null
            streamExpiresInSeconds = null

            // decide which client to use for streams and load its player response
            val disabledClientName = if (client.clientName == "TVHTML5_SIMPLY") {
                "TVHTML5"
            } else {
                client.clientName
            }
            if (disabledClientName in disabledStreamClients) {
                Timber.tag(logTag).d("Skipping client ${client.clientName} - disabled in stream sources")
                continue
            }

            if (client.loginRequired && !isLoggedIn) {
                Timber.tag(logTag).d("Skipping client ${client.clientName} - requires login")
                continue
            }

            if (client.requirePoToken && poToken == null) {
                Timber.tag(logTag).d("Skipping client ${client.clientName} - requires a PoToken")
                continue
            }

            if (client == MAIN_CLIENT) {
                streamPlayerResponse = mainPlayerResponse
                Timber.tag(logTag).d("Reusing response from metadata client: ${client.clientName}")
            } else {
                Timber.tag(logTag).d("Trying fallback client ${clientIndex + 1}/${streamClients.size}: ${client.clientName}")
                Timber.tag(logTag).d("Fetching player response for fallback client: ${client.clientName}")
                // Only pass poToken for clients that support it
                val clientPoToken = if (client.useWebPoTokens) poToken?.playerRequestPoToken else null
                // Skip signature timestamp for age-restricted (faster), use it for normal content
                val clientSigTimestamp = if (wasOriginallyAgeRestricted) null else signatureTimestamp.timestamp
                streamPlayerResponse =
                    YouTube.player(videoId, playlistId, client, clientSigTimestamp, clientPoToken)
                        .onFailure {
                            Timber.tag(logTag).e(it, "player() request FAILED for %s", client.clientName)
                        }.getOrNull()
            }

            // process current client response
            if (streamPlayerResponse?.playabilityStatus?.status == "OK") {
                Timber.tag(logTag).d("Player response status OK for client: ${client.clientName}")
                videoDetails = videoDetails ?: streamPlayerResponse.videoDetails
                playbackTracking = playbackTracking ?: streamPlayerResponse.playbackTracking

                // Skip NewPipe for age-restricted content (NewPipe doesn't use our auth)
                val responseToUse = if (wasOriginallyAgeRestricted) {
                    Timber.tag(logTag).d("Skipping NewPipe for age-restricted content")
                    streamPlayerResponse
                } else {
                    // Try to get streams using newPipePlayer method
                    val newPipeResponse = YouTube.newPipePlayer(videoId, streamPlayerResponse)
                    newPipeResponse ?: streamPlayerResponse
                }

                if (audioConfig == null) {
                    audioConfig = responseToUse.playerConfig?.audioConfig

                    if (audioConfig != null) {
                        Timber.tag(logTag).d("AudioConfig obtained from response of client: ${client.clientName}")
                    } else {
                        Timber.tag(logTag).d("No audioConfig found in responseToUse.")
                    }
                }

                format =
                    findFormat(
                        responseToUse,
                        audioQuality,
                        connectivityManager,
                    )

                if (format == null) {
                    Timber.tag(logTag).d("No suitable format found for client: ${client.clientName}")
                    continue
                }

                Timber.tag(logTag).d("Format found: ${format.mimeType}, bitrate: ${format.bitrate}")

                streamUrl = findUrlOrNull(format, videoId, responseToUse, skipNewPipe = wasOriginallyAgeRestricted)
                if (streamUrl == null) {
                    Timber.tag(logTag).d("Stream URL not found for format")
                    continue
                }

                // Apply n-transform for throttle parameter handling
                val currentClient = client

                val musicVideoType = streamPlayerResponse.videoDetails?.musicVideoType

                Timber.tag(TAG).d("=== N-TRANSFORM DECISION ===")
                Timber.tag(TAG).d("Content type analysis:")
                Timber.tag(TAG).d("  musicVideoType: $musicVideoType")
                Timber.tag(TAG).d("  isUploadedTrack (from playlistId): $isUploadedTrack")
                Timber.tag(TAG).d("  wasOriginallyAgeRestricted: $wasOriginallyAgeRestricted")
                Timber.tag(TAG).d("Client analysis:")
                Timber.tag(TAG).d("  currentClient: ${currentClient.clientName}")
                Timber.tag(TAG).d("  useWebPoTokens: ${currentClient.useWebPoTokens}")

                // Apply n-transform and PoToken for web clients (WEB, WEB_REMIX, WEB_CREATOR, TVHTML5)
                val needsNTransform = currentClient.useWebPoTokens ||
                    currentClient.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")

                Timber.tag(TAG).d("N-transform decision:")
                Timber.tag(TAG).d("  needsNTransform: $needsNTransform")
                Timber.tag(TAG).d("  Reason: useWebPoTokens=${currentClient.useWebPoTokens}, " +
                    "clientInList=${currentClient.clientName in listOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")}")

                if (needsNTransform) {
                    try {
                        Timber.tag(TAG).d("Applying n-transform to stream URL...")
                        Timber.tag(TAG).d("  Original URL length: ${streamUrl.length}")
                        Timber.tag(TAG).d("  Original URL preview: ${streamUrl.take(100)}...")

                        val originalUrl = streamUrl
                        // Use CipherDeobfuscator for n-transform (fixed implementation)
                        streamUrl = CipherDeobfuscator.transformNParamInUrl(streamUrl)

                        Timber.tag(TAG).d("  Transformed URL length: ${streamUrl.length}")
                        Timber.tag(TAG).d("  URL changed: ${originalUrl != streamUrl}")

                        // Append pot= parameter with streaming data poToken
                        val needsPoToken = currentClient.useWebPoTokens && poToken?.streamingDataPoToken != null
                        Timber.tag(TAG).d("PoToken decision:")
                        Timber.tag(TAG).d("  needsPoToken: $needsPoToken")
                        Timber.tag(TAG).d("  hasStreamingDataPoToken: ${poToken?.streamingDataPoToken != null}")

                        if (needsPoToken) {
                            Timber.tag(TAG).d("Appending pot= parameter to stream URL")
                            val separator = if ("?" in streamUrl) "&" else "?"
                            streamUrl = "${streamUrl}${separator}pot=${Uri.encode(poToken.streamingDataPoToken)}"
                            Timber.tag(TAG).d("  Final URL length (with pot): ${streamUrl.length}")
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e // request superseded/cancelled — abort cleanly, don't validate an un-transformed URL
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "N-transform or pot append failed: ${e.message}")
                        Timber.tag(TAG).e("Stack trace: ${e.stackTraceToString().take(500)}")
                        // Continue with original URL
                    }
                } else {
                    Timber.tag(TAG).d("Skipping n-transform (not required for this client/content)")
                }

                streamExpiresInSeconds = streamPlayerResponse.streamingData?.expiresInSeconds
                if (streamExpiresInSeconds == null) {
                    Timber.tag(logTag).d("Stream expiration time not found")
                    continue
                }

                Timber.tag(logTag).d("Stream expires in: $streamExpiresInSeconds seconds")

                fun scoreFallbackQuality(quality: String?): Int = when (quality) {
                    "AUDIO_QUALITY_HIGH" -> 3
                    "AUDIO_QUALITY_MEDIUM" -> 2
                    "AUDIO_QUALITY_LOW" -> 1
                    else -> 0
                }

                fun scoreFallbackCodec(mimeType: String): Int = when {
                    mimeType.contains("opus", ignoreCase = true) -> 2
                    mimeType.contains("mp4a", ignoreCase = true) -> 1
                    else -> 0
                }

                if (preferHighestQuality && format.audioQuality != "AUDIO_QUALITY_HIGH" && hasHighQuality) {
                    val isBetter = bestFallbackFormat == null ||
                        compareValuesBy(
                            format, bestFallbackFormat,
                            { scoreFallbackQuality(it.audioQuality) },
                            { it.audioChannels ?: 2 },
                            { scoreFallbackCodec(it.mimeType) },
                            { it.bitrate }
                        ) > 0
                    if (isBetter) {
                        Timber.tag(logTag).d("Saving fallback format: ${format.mimeType}, bitrate: ${format.bitrate}")
                        bestFallbackFormat = format
                        bestFallbackUrl = streamUrl
                        bestFallbackExpiry = streamExpiresInSeconds
                        bestFallbackResponse = streamPlayerResponse
                        bestFallbackClient = currentClient.clientName
                    }
                    continue
                }

                if (clientIndex == streamClients.lastIndex) {
                    /** skip [validateStatus] for last client */
                    Timber.tag(logTag).d("Using last fallback client without validation: ${client.clientName}")
                    Timber.tag(TAG)
                        .i("Playback: client=${currentClient.clientName}, videoId=$videoId")
                    successClient = currentClient.clientName
                    break
                }

                // WEB_REMIX authenticated CDN URLs can 403 on HEAD yet serve fine on the byte-range
                // GET that ExoPlayer makes. Skip HEAD validation for the main client and let ExoPlayer
                // try directly, UNLESS this videoId already 403'd on GET (markWebRemixFailed) — then
                // fall through to the fallback clients. Saves a validateStatus round-trip per resolve.
                
                val isUgcOrPodcast = musicVideoType == "MUSIC_VIDEO_TYPE_UGC" ||
                                     musicVideoType?.contains("PODCAST") == true ||
                                     musicVideoType == null

                if (currentClient.clientName == "WEB_REMIX" &&
                    !webRemixFailedIds.contains(videoId) &&
                    !isUgcOrPodcast
                ) {
                    Timber.tag(logTag).d("WEB_REMIX — skipping HEAD validation, letting ExoPlayer try directly")
                    Timber.tag(TAG).i("Playback: client=${currentClient.clientName}, videoId=$videoId")
                    successClient = currentClient.clientName
                    break
                }

                if (validateStatus(streamUrl)) {
                    // working stream found
                    Timber.tag(logTag).d("Stream validated successfully with client: ${currentClient.clientName}")
                    // Log for release builds
                    Timber.tag(TAG).i("Playback: client=${currentClient.clientName}, videoId=$videoId")
                    successClient = currentClient.clientName
                    break
                } else {
                    Timber.tag(logTag).d("Stream validation failed for client: ${currentClient.clientName}")
                    // A cipher client failing validation can mean a wrong-but-non-throwing signature
                    // from a stale/wrong player config — caught here at resolution, so it never
                    // reaches ExoPlayer and MusicService's 403 handler never fires. Ask the cipher to
                    // re-fetch its config (rate-limited, off this coroutine); if it changes, the
                    // cipher rebuilds its WebView and the next resolution returns to this client — no
                    // app restart. This is what covers WEB_CREATOR/TVHTML5/WEB-only users.
                    if (needsNTransform) {
                        cipherRefreshScope.launch {
                            if (CipherDeobfuscator.onStreamRejected()) clearWebRemixFailures()
                        }
                    }
                }
            } else {
                Timber.tag(logTag).d("Player response status not OK: ${streamPlayerResponse?.playabilityStatus?.status}, reason: ${streamPlayerResponse?.playabilityStatus?.reason}")
            }
        }

        if (preferHighestQuality && format?.audioQuality != "AUDIO_QUALITY_HIGH" && bestFallbackFormat != null) {
            Timber.tag(logTag).d("Using best fallback format: ${bestFallbackFormat.mimeType}, bitrate: ${bestFallbackFormat.bitrate}")
            format = bestFallbackFormat
            streamUrl = bestFallbackUrl
            streamExpiresInSeconds = bestFallbackExpiry
            streamPlayerResponse = bestFallbackResponse
            successClient = bestFallbackClient
        }

        val lossless = losslessDeferred?.let { runCatching { it.await() }.getOrNull() }

        // A master can play on its own: when YouTube has no usable stream, the
        // track must still be listenable instead of failing outright. The
        // synthetic format carries the master's own MIME type so ExoPlayer
        // picks the right extractor without a YouTube stream behind it.
        fun losslessPlayback(stream: LosslessStream): PlaybackData =
            PlaybackData(
                audioConfig = audioConfig,
                videoDetails = videoDetails,
                playbackTracking = playbackTracking,
                format = losslessFormat(stream),
                streamUrl = stream.url,
                streamExpiresInSeconds = stream.expiresInSeconds,
                streamClient = LOSSLESS_CLIENT,
                lossless = stream,
            )

        if (streamPlayerResponse == null) {
            if (lossless != null) return@runCatching losslessPlayback(lossless)
            Timber.tag(logTag).e("Bad stream player response - all clients failed")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: All clients failed for uploaded track videoId=$videoId")
            }
            throw Exception("Bad stream player response")
        }

        if (streamPlayerResponse.playabilityStatus.status != "OK") {
            val errorReason = streamPlayerResponse.playabilityStatus.reason
            if (lossless != null) return@runCatching losslessPlayback(lossless)
            // YouTube often surfaces generic reasons (e.g. "error 2000") for restricted or
            // unavailable streams; Metrolist cannot recover those without official playback.
            Timber.tag(logTag).e("Playability status not OK: $errorReason")
            if (isUploadedTrack) {
                println("[PLAYBACK_DEBUG] FAILURE: Playability not OK for uploaded track - status=${streamPlayerResponse.playabilityStatus.status}, reason=$errorReason")
            }
            throw PlaybackException(
                errorReason,
                null,
                PlaybackException.ERROR_CODE_REMOTE_ERROR
            )
        }

        if (streamExpiresInSeconds == null) {
            if (lossless != null) return@runCatching losslessPlayback(lossless)
            Timber.tag(logTag).e("Missing stream expire time")
            throw Exception("Missing stream expire time")
        }

        if (format == null) {
            if (lossless != null) return@runCatching losslessPlayback(lossless)
            Timber.tag(logTag).e("Could not find format")
            throw Exception("Could not find format")
        }

        if (streamUrl == null) {
            if (lossless != null) return@runCatching losslessPlayback(lossless)
            Timber.tag(logTag).e("Could not find stream url")
            throw Exception("Could not find stream url")
        }

        Timber.tag(logTag).d("Successfully obtained playback data with format: ${format.mimeType}, bitrate: ${format.bitrate}")
        if (isUploadedTrack) {
            println("[PLAYBACK_DEBUG] SUCCESS: Got playback data for uploaded track - format=${format.mimeType}, streamUrl=${streamUrl.take(100)}...")
        }

        // The master's own lifetime can be shorter than YouTube's URL. Using
        // the shorter one keeps a stale master URL out of the stream cache,
        // which would otherwise hand a 403 to the next song that reuses it.
        val streamLifetime =
            if (lossless == null) {
                streamExpiresInSeconds
            } else {
                minOf(streamExpiresInSeconds, lossless.expiresInSeconds)
            }

        PlaybackData(
            audioConfig,
            videoDetails,
            playbackTracking,
            // When a master is played, the format describes the master rather
            // than the YouTube stream it replaced: its byte length, bitrate and
            // sample rate are what the player caches and the badge reports.
            if (lossless != null) losslessFormat(lossless) else format,
            lossless?.url ?: streamUrl,
            streamLifetime,
            streamClient = if (lossless != null) LOSSLESS_CLIENT else successClient ?: "unknown",
            lossless = lossless,
        )
        }.onFailure { e ->
            println("[PLAYBACK_DEBUG] EXCEPTION during playback for videoId=$videoId: ${e::class.simpleName}: ${e.message}")
            e.printStackTrace()
        }
    }
    /**
     * Player response intended for metadata / playback-tracking retrieval.
     * Stream URLs of this response might not work so don't use them.
     */
    suspend fun playerResponseForMetadata(
        videoId: String,
        playlistId: String? = null,
    ): Result<PlayerResponse> {
        Timber.tag(logTag).d("Fetching metadata player response for videoId: $videoId using MAIN_CLIENT: ${MAIN_CLIENT.clientName}")
        val signatureTimestamp = getSignatureTimestampOrNull(videoId)
        val sessionId = YouTube.visitorData
        var poToken: PoTokenResult? = null
        if (MAIN_CLIENT.useWebPoTokens && sessionId != null) {
            try {
                poToken = poTokenGenerator.getWebClientPoToken(videoId, sessionId)
            } catch (_: Exception) { }
        }
        return YouTube.player(videoId, playlistId, WEB_REMIX, signatureTimestamp.timestamp, poToken?.playerRequestPoToken)
            .onSuccess { Timber.tag(logTag).d("Successfully fetched metadata player response") }
            .onFailure { Timber.tag(logTag).e(it, "Failed to fetch metadata player response") }
    }

    /**
     * A [PlayerResponse.StreamingData.Format] that describes a lossless
     * master. ExoPlayer reads the MIME type from here, and the downloader and
     * format table copy its numbers, so a track that only the source can serve
     * is stored and played like any other.
     */
    private fun losslessFormat(stream: LosslessStream): PlayerResponse.StreamingData.Format =
        PlayerResponse.StreamingData.Format(
            itag = 0,
            url = stream.url,
            mimeType = stream.mimeType,
            bitrate = stream.bitrate,
            width = null,
            height = null,
            contentLength = stream.contentLength.takeIf { it > 0L },
            quality = "LOSSLESS",
            fps = null,
            qualityLabel = null,
            averageBitrate = stream.bitrate.takeIf { it > 0 },
            audioQuality = "AUDIO_QUALITY_HIGH",
            approxDurationMs = null,
            audioSampleRate = stream.sampleRateHz.takeIf { it > 0 },
            audioChannels = 2,
            loudnessDb = null,
            lastModified = null,
            signatureCipher = null,
            cipher = null,
            audioTrack = null,
        )

    private fun findFormat(
        playerResponse: PlayerResponse,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): PlayerResponse.StreamingData.Format? {
        Timber.tag(logTag).d("Finding format with audioQuality: $audioQuality, network metered: ${connectivityManager.isActiveNetworkMetered}")

        val adaptiveFormats = playerResponse.streamingData?.adaptiveFormats ?: return null

        val audioCapableFormats = adaptiveFormats.filter { it.isAudio }
        if (audioCapableFormats.isEmpty()) return null

        val maxBitrate = audioCapableFormats.maxOfOrNull { it.bitrate } ?: return null

        fun scoreCodec(mimeType: String): Int = when {
            mimeType.contains("opus", ignoreCase = true) -> 2
            mimeType.contains("mp4a", ignoreCase = true) -> 1
            else -> 0
        }

        val format = when (audioQuality) {
            AudioQuality.HIGH -> {
                audioCapableFormats.maxWithOrNull(
                    compareBy<PlayerResponse.StreamingData.Format> { format ->
                        when (format.audioQuality) {
                            "AUDIO_QUALITY_HIGH" -> 3
                            "AUDIO_QUALITY_MEDIUM" -> 2
                            "AUDIO_QUALITY_LOW" -> 1
                            else -> 0
                        }
                    }.thenBy { it.audioChannels ?: 2 }
                        .thenBy { scoreCodec(it.mimeType) }
                        .thenBy { it.bitrate }
                )
            }

            AudioQuality.VERY_HIGH, AudioQuality.LOSSLESS -> {
                // The best master the track offers, decided by bitrate rather
                // than by YouTube's own quality label, which is not reliable
                // enough to be the final word on which stream sounds best.
                // Original (non auto-dubbed) audio is preferred when it is
                // available, so a translated track is never chosen for its
                // slightly higher number.
                //
                // LOSSLESS lands here too: this is its fallback when the source
                // module has nothing, and the best YouTube stream is a better
                // answer than silence.
                // Bitrate first, then the codec: at the same number Opus keeps
                // more detail than AAC, and YouTube masters music in Opus. The
                // plain maxByOrNull left that tie to whatever order the
                // response happened to list formats in, which is not a choice.
                audioCapableFormats
                    .filter { it.isOriginal }
                    .ifEmpty { audioCapableFormats }
                    .maxWithOrNull(
                        compareBy<PlayerResponse.StreamingData.Format> { it.bitrate }
                            .thenBy { scoreCodec(it.mimeType) },
                    )
            }

            AudioQuality.LOW -> {
                val cappedFormats = audioCapableFormats.filter { it.bitrate <= 128000 }
                val lowFormat = cappedFormats
                    .filter { it.isOriginal }
                    .maxByOrNull { it.bitrate }
                    ?: cappedFormats.maxByOrNull { it.bitrate }
                    ?: audioCapableFormats
                        .filter { it.isOriginal }
                        .minByOrNull { kotlin.math.abs(it.bitrate.toDouble() - 128000.0) }
                    ?: audioCapableFormats.maxByOrNull { it.bitrate }

                if (lowFormat != null) {
                    Timber.tag(logTag).d("Selected LOW format: itag=${lowFormat.itag}, bitrate: ${lowFormat.bitrate}")
                }

                lowFormat
            }

            AudioQuality.AUTO -> {
                val targetBitrate = if (connectivityManager.isActiveNetworkMetered) 128000.0 else maxBitrate.toDouble()
                val cappedFormats = audioCapableFormats.filter { it.bitrate <= targetBitrate }
                val autoFormat = cappedFormats
                    .filter { it.isOriginal }
                    .maxByOrNull { it.bitrate }
                    ?: cappedFormats.maxByOrNull { it.bitrate }
                    ?: audioCapableFormats
                        .filter { it.isOriginal }
                        .minByOrNull { kotlin.math.abs(it.bitrate - targetBitrate) }
                    ?: audioCapableFormats.maxByOrNull { it.bitrate }

                if (autoFormat != null) {
                    Timber.tag(logTag).d("Selected AUTO format: itag=${autoFormat.itag}, bitrate: ${autoFormat.bitrate}")
                }

                autoFormat
            }
        }

        if (format != null) {
            Timber.tag(logTag).d("Selected format: itag=${format.itag}, mimeType=${format.mimeType}, bitrate=${format.bitrate}, audioQuality label: ${format.audioQuality}")
        } else {
            Timber.tag(logTag).d("No suitable audio format found")
        }

        return format
    }
    /**
     * Checks if the stream url returns a successful status.
     * If this returns true the url is likely to work.
     * If this returns false the url might cause an error during playback.
     */
    private fun validateStatus(url: String): Boolean {
        Timber.tag(logTag).d("Validating stream URL status")
        try {
            val requestBuilder = okhttp3.Request.Builder()
                .head()
                .url(url)

            // Add authentication cookie for privately owned tracks
            YouTube.cookie?.let { cookie ->
                requestBuilder.addHeader("Cookie", cookie)
                println("[PLAYBACK_DEBUG] Added cookie to validation request")
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                val isSuccessful = response.isSuccessful
                Timber.tag(logTag).d("Stream URL validation result: ${if (isSuccessful) "Success" else "Failed"} (${response.code})")
                return isSuccessful
            }
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "Stream URL validation failed with exception")
            reportException(e)
        }
        return false
    }
    data class SignatureTimestampResult(
        val timestamp: Int?,
        val isAgeRestricted: Boolean
    )

    private suspend fun getSignatureTimestampOrNull(videoId: String): SignatureTimestampResult {
        Timber.tag(logTag).d("Getting signature timestamp for videoId: $videoId")

        // Prefer the STS of the player the cipher actually deciphers with. The STS decides which
        // player generation YouTube mints the signatureCipher for; during A/B rollouts NewPipe's
        // independently fetched player can be a DIFFERENT generation, and a sig minted for one
        // player but deciphered by another 403s on the CDN. NewPipe is kept for age-restriction
        // detection and as the STS source only when the cipher player fetch fails.
        val cipherSts = try {
            CipherDeobfuscator.signatureTimestamp()
                ?.also { Timber.tag(logTag).d("Signature timestamp from cipher player: $it") }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // cooperative cancellation: don't swallow, let the playback coroutine unwind
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "Cipher player STS fetch failed")
            null
        }

        val result = NewPipeExtractor.getSignatureTimestamp(videoId)
        return result.fold(
            onSuccess = { timestamp ->
                val chosen = cipherSts ?: timestamp
                Timber.tag(logTag).d("Signature timestamp resolved: cipher=$cipherSts newpipe=$timestamp -> using $chosen")
                SignatureTimestampResult(chosen, isAgeRestricted = false)
            },
            onFailure = { error ->
                val isAgeRestricted = error.message?.contains("age-restricted", ignoreCase = true) == true ||
                    error.cause?.message?.contains("age-restricted", ignoreCase = true) == true
                when {
                    isAgeRestricted -> {
                        Timber.tag(logTag).d("Age-restricted content detected from NewPipe")
                        Timber.tag(TAG).i("Age-restricted detected early via NewPipe: videoId=$videoId")
                    }
                    cipherSts != null -> {
                        // Non-fatal: the cipher player's STS already covers us, so NewPipe is just
                        // a fallback here — don't report its failure as an exception (avoids noise).
                        Timber.tag(logTag).w("NewPipe STS unavailable, using cipher player STS: ${error.message}")
                    }
                    else -> {
                        Timber.tag(logTag).e(error, "Failed to get signature timestamp via NewPipe")
                        reportException(error)
                    }
                }
                // The cipher player's STS is exactly the one the cipher will decipher with.
                Timber.tag(logTag).d("Signature timestamp resolved: cipher=$cipherSts (NewPipe failed)")
                SignatureTimestampResult(cipherSts, isAgeRestricted)
            }
        )
    }

    private suspend fun findUrlOrNull(
        format: PlayerResponse.StreamingData.Format,
        videoId: String,
        playerResponse: PlayerResponse,
        skipNewPipe: Boolean = false
    ): String? {
        Timber.tag(logTag).d("Finding stream URL for format: ${format.mimeType}, videoId: $videoId, skipNewPipe: $skipNewPipe")

        // First check if format already has a URL
        if (!format.url.isNullOrEmpty()) {
            Timber.tag(logTag).d("Using URL from format directly")
            return format.url
        }

        // Try custom cipher deobfuscation for signatureCipher formats
        val signatureCipher = format.signatureCipher ?: format.cipher
        if (!signatureCipher.isNullOrEmpty()) {
            Timber.tag(logTag).d("Format has signatureCipher, using custom deobfuscation")
            val customDeobfuscatedUrl = CipherDeobfuscator.deobfuscateStreamUrl(signatureCipher, videoId)
            if (customDeobfuscatedUrl != null) {
                Timber.tag(logTag).d("Stream URL obtained via custom cipher deobfuscation")
                return customDeobfuscatedUrl
            }
            Timber.tag(logTag).d("Custom cipher deobfuscation failed")
        }

        // Always try NewPipe signature deobfuscation - it doesn't need auth,
        // it just applies the cipher algorithm from player.js.
        // This is critical for privately-owned tracks where skipNewPipe is true.
        val deobfuscatedUrl = NewPipeExtractor.getStreamUrl(format, videoId)
        if (deobfuscatedUrl != null) {
            Timber.tag(logTag).d("Stream URL obtained via NewPipe deobfuscation")
            return deobfuscatedUrl
        }

        // Skip StreamInfo fallback for age-restricted or private content
        // (StreamInfo fetch may fail without auth for these)
        if (skipNewPipe) {
            Timber.tag(logTag).d("Skipping StreamInfo fallback for age-restricted/private content")
            return null
        }

        // Fallback: try to get URL from StreamInfo
        Timber.tag(logTag).d("Trying StreamInfo fallback for URL")
        val streamUrls = YouTube.getNewPipeStreamUrls(videoId)
        if (streamUrls.isNotEmpty()) {
            val streamUrl = streamUrls.find { it.first == format.itag }?.second
            if (streamUrl != null) {
                Timber.tag(logTag).d("Stream URL obtained from StreamInfo")
                return streamUrl
            }

            // If exact itag not found, try to find any audio stream
            val audioStream = streamUrls.find { urlPair ->
                playerResponse.streamingData?.adaptiveFormats?.any {
                    it.itag == urlPair.first && it.isAudio
                } == true
            }?.second

            if (audioStream != null) {
                Timber.tag(logTag).d("Audio stream URL obtained from StreamInfo (different itag)")
                return audioStream
            }
        }

        Timber.tag(logTag).e("Failed to get stream URL")
        return null
    }

    fun forceRefreshForVideo(videoId: String) {
        Timber.tag(logTag).d("Force refreshing for videoId: $videoId")
    }
}
