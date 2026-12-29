package com.jay.glossy.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Media3 implementation of the shared [PlaybackController]. It adapts a
 * Media3 [Player] to the platform-neutral snapshot used by shared UI and keeps
 * the Media3 types out of `commonMain`.
 */
class Media3PlaybackController(
    private val player: Player,
) : PlaybackController, Player.Listener {
    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    override val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    init {
        player.addListener(this)
        syncFromPlayer()
    }

    override fun setQueue(items: List<PlaybackItem>, startIndex: Int, autoPlay: Boolean) {
        if (items.isEmpty()) {
            player.clearMediaItems()
            syncFromPlayer()
            return
        }
        val mediaItems = items.map { item ->
            MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(item.streamUrl?.let(Uri::parse))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.title)
                        .setArtist(item.artist)
                        .setArtworkUri(item.artworkUrl?.let(Uri::parse))
                        .build(),
                )
                .build()
        }
        player.setMediaItems(mediaItems, startIndex.coerceIn(0, items.lastIndex), 0L)
        player.prepare()
        if (autoPlay) player.play() else player.pause()
        syncFromPlayer()
    }

    override fun playAt(index: Int) {
        if (index !in 0 until player.mediaItemCount) return
        player.seekTo(index, 0L)
        player.play()
        syncFromPlayer()
    }

    override fun play() {
        player.play()
        syncFromPlayer()
    }

    override fun pause() {
        player.pause()
        syncFromPlayer()
    }

    override fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
        syncFromPlayer()
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        syncFromPlayer()
    }

    override fun skipToNext() {
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            syncFromPlayer()
        }
    }

    override fun skipToPrevious() {
        if (player.currentPosition > 3_000L || !player.hasPreviousMediaItem()) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
        }
        syncFromPlayer()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        syncFromPlayer()
    }

    /** Detach from the player when the controller is no longer needed. */
    fun release() {
        player.removeListener(this)
    }

    private fun syncFromPlayer() {
        val queue = buildList {
            for (index in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(index)
                val metadata = item.mediaMetadata
                add(
                    PlaybackItem(
                        id = item.mediaId,
                        title = metadata.title?.toString() ?: item.mediaId,
                        artist = metadata.artist?.toString().orEmpty(),
                        artworkUrl = metadata.artworkUri?.toString(),
                        streamUrl = item.localConfiguration?.uri?.toString(),
                        durationMs = metadata.durationMs ?: 0L,
                    ),
                )
            }
        }
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        _snapshot.value = PlaybackSnapshot(
            queue = queue,
            currentIndex = player.currentMediaItemIndex,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
        )
    }
}
