/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope

/**
 * Android Media3 adapter for the shared [SleepTimerController]. The timer
 * logic lives in `:shared`; this class only forwards player state and pause
 * calls.
 */
class SleepTimer(
    scope: CoroutineScope,
    player: Player,
    onVolumeMultiplierChanged: (Float) -> Unit = {},
) : Player.Listener {
    var player: Player = player

    private val controller = SleepTimerController(
        scope = scope,
        pausePlayback = { this@SleepTimer.player.pause() },
        currentPositionProvider = { this@SleepTimer.player.currentPosition.coerceAtLeast(0L) },
        durationProvider = {
            val duration = this@SleepTimer.player.duration
            if (duration == C.TIME_UNSET || duration <= 0L) 0L else duration
        },
        onVolumeMultiplierChanged = onVolumeMultiplierChanged,
    )

    val triggerTime: Long
        get() = controller.triggerTime
    val pauseWhenSongEnd: Boolean
        get() = controller.pauseWhenSongEnd
    val stopAfterCurrentSongOnTimeout: Boolean
        get() = controller.stopAfterCurrentSongOnTimeout
    val fadeOutEnabled: Boolean
        get() = controller.fadeOutEnabled
    val isActive: Boolean
        get() = controller.isActive

    fun start(minute: Int) = controller.start(minute)

    fun start(
        minute: Int,
        stopAfterCurrentSong: Boolean,
        fadeOut: Boolean,
    ) = controller.start(minute, stopAfterCurrentSong, fadeOut)

    fun notifySongTransition() = controller.notifySongTransition()

    fun clear() = controller.clear()

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        controller.onSongEnded()
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_ENDED) {
            controller.onSongEnded()
        }
    }
}
