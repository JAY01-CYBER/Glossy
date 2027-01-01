/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Android Hilt wrapper delegating directly to the KMP [SharedSponsorBlockRepository].
 */

package com.jay.glossy.sponsorblock

import android.content.Context
import com.jay.glossy.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SponsorBlockRepository
    @Inject
    constructor(
        @Suppress("UNUSED_PARAMETER")
        @ApplicationContext private val context: Context,
    ) {
        private val shared =
            SharedSponsorBlockRepository(
                userAgent = "Glossy/${BuildConfig.VERSION_NAME}",
                onWarn = { message, throwable ->
                    if (throwable != null) Timber.tag(TAG).w(throwable, message) else Timber.tag(TAG).w(message)
                },
            )

        fun observeSettings(): Flow<SponsorBlockSettings> = shared.observeSettings()

        suspend fun setEnabled(enabled: Boolean) = shared.setEnabled(enabled)

        suspend fun setPodcastOnly(podcastOnly: Boolean) = shared.setPodcastOnly(podcastOnly)

        suspend fun setCategories(categories: Set<SponsorBlockCategory>) = shared.setCategories(categories)

        suspend fun getSegments(
            videoId: String,
            settings: SponsorBlockSettings,
        ): List<SponsorBlockSegment>? = shared.getSegments(videoId, settings)

        suspend fun prefetchSegments(
            videoIds: Collection<String>,
            settings: SponsorBlockSettings,
        ) = shared.prefetchSegments(videoIds, settings)

        private companion object {
            const val TAG = "SponsorBlock"
        }
    }
