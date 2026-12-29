package com.jay.glossy.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

internal expect fun currentEpochMillis(): Long

/**
 * Platform-neutral sleep timer: timed pause, pause-at-end-of-song, optional
 * fade-out and automatic startup rules. The player integration (Media3 on
 * Android, platform audio elsewhere) only has to supply pause/position/duration
 * callbacks and forward song-end events.
 */
class SleepTimerController(
    private val scope: CoroutineScope,
    private val pausePlayback: () -> Unit,
    private val currentPositionProvider: () -> Long = { 0L },
    private val durationProvider: () -> Long = { 0L },
    private val onVolumeMultiplierChanged: (Float) -> Unit = {},
) {
    private companion object {
        const val TIMER_TICK_MS = 1000L
        const val FADE_OUT_WINDOW_MS = 60_000L
    }

    private var sleepTimerJob: Job? = null

    var triggerTime by mutableLongStateOf(-1L)
        private set
    var pauseWhenSongEnd by mutableStateOf(false)
        private set
    var stopAfterCurrentSongOnTimeout by mutableStateOf(false)
        private set
    var fadeOutEnabled by mutableStateOf(false)
        private set

    val isActive: Boolean
        get() = triggerTime != -1L || pauseWhenSongEnd

    fun start(minute: Int) {
        start(
            minute = minute,
            stopAfterCurrentSong = false,
            fadeOut = false,
        )
    }

    fun start(
        minute: Int,
        stopAfterCurrentSong: Boolean,
        fadeOut: Boolean,
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        updateVolumeMultiplier(1f)
        fadeOutEnabled = fadeOut

        if (minute == -1) {
            pauseWhenSongEnd = true
            stopAfterCurrentSongOnTimeout = false
            triggerTime = -1L
            if (fadeOutEnabled) {
                sleepTimerJob =
                    scope.launch {
                        while (this@SleepTimerController.isActive) {
                            updateVolumeMultiplierForCurrentSong()
                            delay(TIMER_TICK_MS)
                        }
                    }
            }
        } else {
            pauseWhenSongEnd = false
            stopAfterCurrentSongOnTimeout = stopAfterCurrentSong
            triggerTime = currentEpochMillis() + minute.minutes.inWholeMilliseconds
            sleepTimerJob =
                scope.launch {
                    while (this@SleepTimerController.isActive) {
                        if (triggerTime != -1L) {
                            val remainingMs = triggerTime - currentEpochMillis()
                            if (remainingMs <= 0L) {
                                triggerTime = -1L
                                if (stopAfterCurrentSongOnTimeout) {
                                    pauseWhenSongEnd = true
                                    stopAfterCurrentSongOnTimeout = false
                                    if (!fadeOutEnabled) {
                                        break
                                    }
                                } else {
                                    completeTimerAndPause()
                                    break
                                }
                            } else if (fadeOutEnabled && !stopAfterCurrentSongOnTimeout) {
                                updateVolumeMultiplierForRemainingTime(remainingMs)
                            }
                        } else if (pauseWhenSongEnd && fadeOutEnabled) {
                            updateVolumeMultiplierForCurrentSong()
                        }

                        delay(TIMER_TICK_MS)
                    }
                }
        }
    }

    /**
     * Notify the sleep timer that a song transition has occurred outside of
     * normal player callbacks (for example during a crossfade player swap).
     */
    fun notifySongTransition() {
        if (pauseWhenSongEnd) {
            completeTimerAndPause()
        }
    }

    /** Call when the player reaches the end of the current song. */
    fun onSongEnded() {
        if (pauseWhenSongEnd) {
            completeTimerAndPause()
        }
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        pauseWhenSongEnd = false
        stopAfterCurrentSongOnTimeout = false
        fadeOutEnabled = false
        triggerTime = -1L
        updateVolumeMultiplier(1f)
    }

    private fun completeTimerAndPause() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        pauseWhenSongEnd = false
        stopAfterCurrentSongOnTimeout = false
        fadeOutEnabled = false
        triggerTime = -1L
        updateVolumeMultiplier(1f)
        pausePlayback()
    }

    private fun updateVolumeMultiplierForRemainingTime(remainingMs: Long) {
        updateVolumeMultiplier(volumeMultiplierForRemainingTime(remainingMs))
    }

    private fun updateVolumeMultiplierForCurrentSong() {
        val duration = durationProvider()
        if (duration <= 0L) {
            updateVolumeMultiplier(1f)
            return
        }

        val remainingMs = (duration - currentPositionProvider()).coerceAtLeast(0L)
        updateVolumeMultiplierForRemainingTime(remainingMs)
    }

    private fun volumeMultiplierForRemainingTime(remainingMs: Long): Float {
        if (remainingMs >= FADE_OUT_WINDOW_MS) return 1f
        return (remainingMs.toFloat() / FADE_OUT_WINDOW_MS).coerceIn(0f, 1f)
    }

    private fun updateVolumeMultiplier(multiplier: Float) {
        onVolumeMultiplierChanged(multiplier)
    }
}
