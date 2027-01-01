/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.artwork

import com.jay.glossy.constants.AnimatedCoverCacheJsonKey
import com.jay.glossy.constants.AnimatedCoverResolutionKey
import com.jay.glossy.constants.AppleMusicArtistCacheJsonKey
import com.jay.glossy.constants.AppleMusicArtistVideoResolutionKey
import com.jay.glossy.constants.CanvasOnMobileDataKey
import com.jay.glossy.constants.CanvasThumbnailAnimationKey
import com.jay.glossy.constants.SpotlightCanvasKey
import com.jay.glossy.constants.ContentCountryKey
import com.jay.glossy.constants.ContentLanguageKey
import com.jay.glossy.constants.EnableAppleMusicArtistImagesKey
import com.jay.glossy.constants.EnableAppleMusicArtistVideosKey
import com.jay.glossy.settings.GlossyDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlin.concurrent.Volatile
import kotlinx.coroutines.launch

enum class AnimatedCoverResolution {
    LOW_360,
    MEDIUM_720,
    HIGH_1080,
    ORIGINAL,
    ;

    companion object {
        fun fromStored(value: String?): AnimatedCoverResolution =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: MEDIUM_720
    }
}

data class ArtworkPlaybackResource(
    val durationSeconds: Long? = null,
    val hasSabrVideo: Boolean = false,
)

internal object ArtworkLogger {
    var onLog: ((level: Char, tag: String, message: String) -> Unit)? = null

    fun d(tag: String, message: String) {
        onLog?.invoke('D', tag, message)
    }

    fun w(tag: String, message: String) {
        onLog?.invoke('W', tag, message)
    }

    fun e(tag: String, message: String) {
        onLog?.invoke('E', tag, message)
    }
}

/**
 * KMP settings & cache bridge for [AnimatedArtworkService], backed by [GlossyDataStore].
 */
class AnimatedArtworkSettings private constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var _animatedCoverCacheJson: String = "{}"

    @Volatile
    private var _appleMusicArtistCacheJson: String = "{}"

    @Volatile
    var enableAnimatedCovers: Boolean = true

    @Volatile
    var animatedCoverResolution: AnimatedCoverResolution = AnimatedCoverResolution.MEDIUM_720

    @Volatile
    var enableAppleMusicArtistImages: Boolean = true

    @Volatile
    var enableAppleMusicArtistVideos: Boolean = true

    @Volatile
    var appleMusicArtistVideoResolution: AnimatedCoverResolution = AnimatedCoverResolution.MEDIUM_720

    @Volatile
    var allowOnMobileData: Boolean = true

    @Volatile
    var lastResolvedContentCountry: String = "US"

    @Volatile
    var lastResolvedContentLanguage: String = "en"

    @Volatile
    var networkAllowedOverride: (() -> Boolean)? = null

    init {
        scope.launch {
            runCatching {
                GlossyDataStore.dataStore.data.collect { prefs ->
                    prefs[AnimatedCoverCacheJsonKey]?.let { _animatedCoverCacheJson = it }
                    prefs[AppleMusicArtistCacheJsonKey]?.let { _appleMusicArtistCacheJson = it }
                    enableAnimatedCovers = (prefs[CanvasThumbnailAnimationKey] ?: true) || (prefs[SpotlightCanvasKey] ?: true)
                    allowOnMobileData = prefs[CanvasOnMobileDataKey] ?: true
                    animatedCoverResolution = AnimatedCoverResolution.fromStored(prefs[AnimatedCoverResolutionKey])
                    enableAppleMusicArtistImages = prefs[EnableAppleMusicArtistImagesKey] ?: true
                    enableAppleMusicArtistVideos = prefs[EnableAppleMusicArtistVideosKey] ?: true
                    appleMusicArtistVideoResolution =
                        AnimatedCoverResolution.fromStored(prefs[AppleMusicArtistVideoResolutionKey])
                    prefs[ContentCountryKey]?.takeIf { it.isNotBlank() && it != "SYSTEM" }?.let {
                        lastResolvedContentCountry = it
                    }
                    prefs[ContentLanguageKey]?.takeIf { it.isNotBlank() && it != "SYSTEM" }?.let {
                        lastResolvedContentLanguage = it
                    }
                }
            }
        }
    }

    suspend fun awaitInitialLoad() {
        runCatching {
            val prefs = GlossyDataStore.dataStore.data.first()
            prefs[AnimatedCoverCacheJsonKey]?.let { _animatedCoverCacheJson = it }
            prefs[AppleMusicArtistCacheJsonKey]?.let { _appleMusicArtistCacheJson = it }
            enableAnimatedCovers = (prefs[CanvasThumbnailAnimationKey] ?: true) || (prefs[SpotlightCanvasKey] ?: true)
            allowOnMobileData = prefs[CanvasOnMobileDataKey] ?: true
            animatedCoverResolution = AnimatedCoverResolution.fromStored(prefs[AnimatedCoverResolutionKey])
            enableAppleMusicArtistImages = prefs[EnableAppleMusicArtistImagesKey] ?: true
            enableAppleMusicArtistVideos = prefs[EnableAppleMusicArtistVideosKey] ?: true
            appleMusicArtistVideoResolution =
                AnimatedCoverResolution.fromStored(prefs[AppleMusicArtistVideoResolutionKey])
        }
    }

    var animatedCoverCacheJson: String
        get() = _animatedCoverCacheJson
        set(value) {
            _animatedCoverCacheJson = value
            scope.launch {
                GlossyDataStore.edit { it[AnimatedCoverCacheJsonKey] = value }
            }
        }

    var appleMusicArtistCacheJson: String
        get() = _appleMusicArtistCacheJson
        set(value) {
            _appleMusicArtistCacheJson = value
            scope.launch {
                GlossyDataStore.edit { it[AppleMusicArtistCacheJsonKey] = value }
            }
        }

    fun isAnimatedArtworkAllowedOnNetwork(): Boolean =
        networkAllowedOverride?.invoke() ?: true

    companion object {
        val shared: AnimatedArtworkSettings by lazy { AnimatedArtworkSettings() }
    }
}
