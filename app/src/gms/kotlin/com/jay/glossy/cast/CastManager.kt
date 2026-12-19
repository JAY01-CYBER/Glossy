package com.jay.glossy.cast

import android.content.Context
import androidx.media3.cast.CastPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.jay.glossy.cast.protocol.*
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastState
import com.google.android.gms.cast.framework.CastStateListener
import com.google.android.gms.cast.framework.SessionAvailabilityListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Manages Google Cast integration for the music player.
 * Handles switching between local ExoPlayer and remote CastPlayer.
 *
 * This class now uses the protocol abstraction layer to support multiple casting protocols
 * (Google Cast, F-Cast, Sonos, DLNA) with a fallback ordering of Google Cast → F-Cast → Sonos → DLNA.
 */
class CastManager(
    private val context: Context
) : SessionAvailabilityListener, CastStateListener {

    private val protocolManager = ProtocolManager(context, CoroutineScope(Dispatchers.Main))

    private var castContext: CastContext? = null
    private var castPlayer: CastPlayer? = null

    // Expose protocol manager state flows as CastManager state flows
    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _castState = MutableStateFlow(CastState.NO_DEVICES_AVAILABLE)
    val castState: StateFlow<Int> = _castState.asStateFlow()

    private var onCastSessionStarted: ((CastPlayer) -> Unit)? = null
    private var onCastSessionEnded: (() -> Unit)? = null

    private var initJob: kotlinx.coroutines.Job? = null

    /**
     * Initialize the Cast context and protocol manager. Should be called when the activity is created.
     * This is safe to call even if Google Play Services is not available.
     * @suppress "DEPRECATION" - Google Cast SDK deprecation is expected and handled
     */
    @Suppress("DEPRECATION")
    fun initialize() {
        try {
            castContext = CastContext.getSharedInstance(context)
            castContext?.addCastStateListener(this)

            // Initialize protocol manager which handles fallback ordering
            initJob = CoroutineScope(Dispatchers.Main).launch {
                protocolManager.initialize()
                // Sync protocol manager state flows with CastManager state flows
                protocolManager.isCasting.collectLatest { _isCasting.value = it }
                protocolManager.castState?.collectLatest { castState ->
                    _castState.value = when (castState) {
                        1 -> CastState.CONNECTED
                        2 -> CastState.CONNECTING
                        else -> CastState.NO_DEVICES_AVAILABLE
                    }
                }
            }

            Timber.d("CastManager initialized successfully with protocol management")
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize CastManager - Cast may not be available on this device")
            castContext = null
            castPlayer = null
        }
    }

    /**
     * Set callbacks for cast session events.
     */
    fun setSessionCallbacks(
        onStarted: (CastPlayer) -> Unit,
        onEnded: () -> Unit
    ) {
        onCastSessionStarted = onStarted
        onCastSessionEnded = onEnded
    }

    /**
     * Get the CastPlayer instance if available.
     */
    fun getCastPlayer(): CastPlayer? = castPlayer

    /**
     * Check if casting is currently active.
     */
    @Suppress("DEPRECATION")
    fun isCastSessionAvailable(): Boolean = castPlayer?.isCastSessionAvailable == true

    /**
     * Get the current playback position from the cast player.
     */
    fun getCurrentPosition(): Long = castPlayer?.currentPosition ?: 0

    /**
     * Get whether the cast player is currently playing.
     */
    fun isPlaying(): Boolean = castPlayer?.isPlaying == true

    /**
     * Load media items into the cast player.
     */
    fun loadMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0
    ) {
        castPlayer?.let { player ->
            player.setMediaItems(mediaItems, startIndex, startPositionMs)
            player.prepare()
            player.play()
        }

        // Also delegate to protocol manager for multi-protocol support
        protocolManager.loadMedia(
            mediaItems.map { convertToCastMediaItem(it) },
            startIndex = startIndex,
            startPositionMs = startPositionMs
        )
    }

    /**
     * Convert a MediaItem to a CastMediaItem (protocol-agnostic).
     */
    private fun convertToCastMediaItem(mediaItem: MediaItem): CastMediaItem {
        // Extract metadata from MediaItem
        val title = mediaItem.title
        val artist = mediaItem.artist ?: ""
        val albumTitle = mediaItem.album ?: null
        val artworkUrl = mediaItem.albumArtworkUri?.toString()
        val durationMs = mediaItem.durationMillis
        val mediaId = mediaItem.mediaId ?: ""

        // Build stream URL
        val streamUrl = mediaItem.dataSource.let { dataSource ->
            when {
                dataSource is android.net.Uri -> dataSource.toString()
                is String -> dataSource
                else -> ""
            }
        }

        return CastMediaItem(
            mediaId = mediaId,
            streamUrl = streamUrl,
            contentType = "audio/mp4",
            title = title,
            artist = artist,
            albumTitle = albumTitle,
            artworkUrl = artworkUrl,
            durationMs = durationMs
        )
    }

    /**
     * Add a listener to the cast player.
     */
    fun addListener(listener: Player.Listener) {
        castPlayer?.addListener(listener)
    }

    /**
     * Remove a listener from the cast player.
     */
    fun removeListener(listener: Player.Listener) {
        castPlayer?.removeListener(listener)
    }

    override fun onCastStateChanged(state: Int) {
        _castState.value = state
        Timber.d("Cast state changed: $state")
    }

    override fun onCastSessionAvailable() {
        _isCasting.value = true
        castPlayer?.let { player ->
            onCastSessionStarted?.invoke(player)
        }
        Timber.d("Cast session available")
    }

    override fun onCastSessionUnavailable() {
        _isCasting.value = false
        onCastSessionEnded?.invoke()
        Timber.d("Cast session unavailable")
    }

    /**
     * Release resources. Should be called when the service is destroyed.
     */
    @Suppress("DEPRECATION")
    fun release() {
        protocolManager.stopDiscovery()
        initJob?.cancel()
        castContext?.removeCastStateListener(this)
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        castPlayer = null
        castContext = null
    }

    companion object {
        /**
         * Check if Cast is available on this device.
         */
        fun isCastAvailable(context: Context): Boolean {
            return try {
                CastContext.getSharedInstance(context)
                true
            } catch (e: Exception) {
                Timber.d("Cast not available: ${e.message}")
                false
            }
        }
    }
}