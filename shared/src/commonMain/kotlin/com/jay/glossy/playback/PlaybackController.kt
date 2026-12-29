package com.jay.glossy.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Platform-neutral description of one playable track. Android fills
 * [streamUrl] from the resolved Media3 media item; other platforms can set it
 * when their audio engine resolves a stream.
 */
data class PlaybackItem(
    val id: String,
    val title: String,
    val artist: String = "",
    val artworkUrl: String? = null,
    val streamUrl: String? = null,
    val durationMs: Long = 0L,
)

data class PlaybackSnapshot(
    val queue: List<PlaybackItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
) {
    val current: PlaybackItem?
        get() = queue.getOrNull(currentIndex)
}

/**
 * Shared playback contract. Android implements it with Media3, desktop and iOS
 * implement it with their platform audio engine (currently the portable state
 * machine below).
 */
interface PlaybackController {
    val snapshot: StateFlow<PlaybackSnapshot>

    fun setQueue(items: List<PlaybackItem>, startIndex: Int = 0, autoPlay: Boolean = true)

    fun playAt(index: Int)

    fun play()

    fun pause()

    fun togglePlayPause()

    fun seekTo(positionMs: Long)

    fun skipToNext()

    fun skipToPrevious()
}

/**
 * Portable queue/progress state machine used by desktop and iOS until their
 * audio engines are connected. It owns queue movement, play/pause and seek
 * state, so the shared UI does not depend on Media3.
 */
class PortablePlaybackController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    initialQueue: List<PlaybackItem> = emptyList(),
    initialIndex: Int = -1,
) : PlaybackController {
    private val _snapshot = MutableStateFlow(
        PlaybackSnapshot(
            queue = initialQueue,
            currentIndex = initialIndex.takeIf { it in initialQueue.indices } ?: -1,
            durationMs = initialQueue.getOrNull(initialIndex)?.durationMs ?: 0L,
        ),
    )
    override val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    private var tickerJob: Job? = null

    override fun setQueue(items: List<PlaybackItem>, startIndex: Int, autoPlay: Boolean) {
        val index = if (items.isEmpty()) -1 else startIndex.coerceIn(0, items.lastIndex)
        _snapshot.value = PlaybackSnapshot(
            queue = items,
            currentIndex = index,
            isPlaying = autoPlay && items.isNotEmpty(),
            positionMs = 0L,
            durationMs = items.getOrNull(index)?.durationMs ?: 0L,
        )
        if (_snapshot.value.isPlaying) startTicker() else stopTicker()
    }

    override fun playAt(index: Int) {
        val queue = _snapshot.value.queue
        if (index !in queue.indices) return
        _snapshot.update {
            it.copy(
                currentIndex = index,
                positionMs = 0L,
                durationMs = queue[index].durationMs,
                isPlaying = true,
            )
        }
        startTicker()
    }

    override fun play() {
        val current = _snapshot.value
        if (current.queue.isEmpty()) return
        _snapshot.update {
            it.copy(
                currentIndex = if (it.currentIndex in it.queue.indices) it.currentIndex else 0,
                durationMs = if (it.currentIndex in it.queue.indices) it.durationMs else it.queue.first().durationMs,
                isPlaying = true,
            )
        }
        startTicker()
    }

    override fun pause() {
        _snapshot.update { it.copy(isPlaying = false) }
        stopTicker()
    }

    override fun togglePlayPause() {
        if (_snapshot.value.isPlaying) pause() else play()
    }

    override fun seekTo(positionMs: Long) {
        _snapshot.update { state ->
            val duration = state.durationMs.takeIf { it > 0 } ?: state.current?.durationMs ?: 0L
            val position = if (duration > 0) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
            state.copy(positionMs = position)
        }
    }

    override fun skipToNext() {
        val state = _snapshot.value
        val nextIndex = state.currentIndex + 1
        if (nextIndex !in state.queue.indices) return
        _snapshot.update {
            it.copy(
                currentIndex = nextIndex,
                positionMs = 0L,
                durationMs = state.queue[nextIndex].durationMs,
            )
        }
    }

    override fun skipToPrevious() {
        val state = _snapshot.value
        if (state.currentIndex !in state.queue.indices) return
        if (state.positionMs > 3_000L) {
            _snapshot.update { it.copy(positionMs = 0L) }
            return
        }
        val previousIndex = state.currentIndex - 1
        if (previousIndex !in state.queue.indices) {
            _snapshot.update { it.copy(positionMs = 0L) }
            return
        }
        _snapshot.update {
            it.copy(
                currentIndex = previousIndex,
                positionMs = 0L,
                durationMs = state.queue[previousIndex].durationMs,
            )
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                if (!_snapshot.value.isPlaying) break
                advance(TICK_MS)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun advance(stepMs: Long) {
        val state = _snapshot.value
        if (!state.isPlaying) return
        val duration = state.durationMs.takeIf { it > 0 } ?: state.current?.durationMs ?: 0L
        val nextPosition = state.positionMs + stepMs
        if (duration > 0 && nextPosition >= duration) {
            val nextIndex = state.currentIndex + 1
            if (nextIndex in state.queue.indices) {
                _snapshot.update {
                    it.copy(
                        currentIndex = nextIndex,
                        positionMs = 0L,
                        durationMs = state.queue[nextIndex].durationMs,
                    )
                }
            } else {
                _snapshot.update { it.copy(positionMs = duration, isPlaying = false) }
            }
        } else {
            _snapshot.update {
                it.copy(
                    positionMs = nextPosition,
                    durationMs = if (duration > 0) duration else it.durationMs,
                )
            }
        }
    }

    private companion object {
        const val TICK_MS = 250L
    }
}
