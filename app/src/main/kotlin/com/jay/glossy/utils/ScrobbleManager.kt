/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

import com.jay.glossy.shared.scrobble.ScrobbleTrack
import com.jay.glossy.shared.scrobble.SharedScrobbleEngine
import com.metrolist.models.MediaMetadata
import kotlinx.coroutines.CoroutineScope

class ScrobbleManager(
    scope: CoroutineScope,
    minSongDuration: Int = 30,
    scrobbleDelayPercent: Float = 0.5f,
    scrobbleDelaySeconds: Int = 50,
) {
    private val engine =
        SharedScrobbleEngine(
            scope = scope,
            minSongDuration = minSongDuration,
            scrobbleDelayPercent = scrobbleDelayPercent,
            scrobbleDelaySeconds = scrobbleDelaySeconds,
            onError = { reportException(it) },
        )

    var minSongDuration: Int
        get() = engine.minSongDuration
        set(value) {
            engine.minSongDuration = value
        }

    var scrobbleDelayPercent: Float
        get() = engine.scrobbleDelayPercent
        set(value) {
            engine.scrobbleDelayPercent = value
        }

    var scrobbleDelaySeconds: Int
        get() = engine.scrobbleDelaySeconds
        set(value) {
            engine.scrobbleDelaySeconds = value
        }

    var useNowPlaying: Boolean
        get() = engine.useNowPlaying
        set(value) {
            engine.useNowPlaying = value
        }

    var lastFmEnabled: Boolean
        get() = engine.lastFmEnabled
        set(value) {
            engine.lastFmEnabled = value
        }

    var listenBrainzToken: String?
        get() = engine.listenBrainzToken
        set(value) {
            engine.listenBrainzToken = value
        }

    fun destroy() = engine.destroy()

    fun flushPending(force: Boolean = true) = engine.triggerFlush(force)

    fun onSongStart(
        metadata: MediaMetadata?,
        duration: Long? = null,
    ) = engine.onSongStart(metadata?.toScrobbleTrack(), duration)

    fun onSongResume(metadata: MediaMetadata) = engine.onSongResume(metadata.toScrobbleTrack())

    fun onSongPause() = engine.onSongPause()

    fun onSongStop() = engine.onSongStop()

    fun onPlayerStateChanged(
        isPlaying: Boolean,
        metadata: MediaMetadata?,
        duration: Long? = null,
    ) = engine.onPlayerStateChanged(isPlaying, metadata?.toScrobbleTrack(), duration)

    private fun MediaMetadata.toScrobbleTrack(): ScrobbleTrack =
        ScrobbleTrack(
            id = id,
            title = title,
            artist = artists.joinToString { it.name },
            album = album?.title,
            durationSec = duration,
        )
}
