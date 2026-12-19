package com.jay.glossy.cast.protocol

import androidx.mediarouter.media.MediaRouter
import kotlinx.coroutines.flow.StateFlow

/**
 * Interface representing a cast protocol implementation.
 * Each protocol (Google Cast, F-Cast, Sonos, DLNA) implements this interface.
 */
interface CastProtocol {
    /** The type of this protocol */
    val type: CastProtocolType

    /**
     * Flow of currently discovered devices.
     * Updated as mDNS/SSDP discovery finds or loses devices.
     */
    val availableDevices: StateFlow<List<CastDevice>>

    /**
     * Flow indicating if a connection is in progress.
     */
    val isConnecting: StateFlow<Boolean>

    /**
     * Initialize the protocol (start discovery, register callbacks, etc.)
     * Returns true if initialization succeeded, false otherwise.
     */
    suspend fun initialize(): Boolean

    /**
     * Start a new device discovery scan.
     */
    suspend fun startDiscovery()

    /**
     * Stop the current device discovery scan.
     */
    suspend fun stopDiscovery()

    /**
     * Connect to a specific device.
     * Returns true if connection was initiated successfully.
     */
    suspend fun connect(device: CastDevice): Boolean

    /**
     * Disconnect from the currently connected device.
     */
    suspend fun disconnect()

    /**
     * Load media for playback on the connected device.
     * @param mediaItems List of media items to play
     * @param startIndex Index of the item to start playback from
     * @param startPositionMs Position to start playback from (in milliseconds)
     */
    suspend fun loadMedia(
        mediaItems: List<CastMediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0
    )

    /**
     * Start playback on the connected device.
     */
    suspend fun play()

    /**
     * Pause playback on the connected device.
     */
    suspend fun pause()

    /**
     * Seek to a specific position.
     * @param positionMs Position in milliseconds
     */
    suspend fun seekTo(positionMs: Long)

    /**
     * Skip to next item in the queue.
     */
    suspend fun skipToNext()

    /**
     * Skip to previous item in the queue.
     */
    suspend fun skipToPrevious()

    /**
     * Set volume (0.0 to 1.0).
     */
    suspend fun setVolume(volume: Float)

    /**
     * Get the current playback position in milliseconds.
     */
    val currentPosition: Long
        get()

    /**
     * Get the current playback duration in milliseconds.
     */
    val duration: Long
        get()

    /**
     * Check if currently playing.
     */
    val isPlaying: Boolean
        get()

    /**
     * Check if currently buffering.
     */
    val isBuffering: Boolean
        get()

    /**
     * Get the current volume (0.0 to 1.0).
     */
    val volume: Float
        get()

    /**
     * Get the currently connected device, if any.
     */
    val connectedDevice: CastDevice?

    /**
     * Check if a session is currently active.
     */
    val isSessionActive: Boolean

    /**
     * Get the currently connected device (read-only view).
     */
    fun getConnectedDevice(): CastDevice?

    /**
     * Get available routes from MediaRouter (Google Cast only).
     */
    fun getAvailableRoutes(): List<MediaRouter.RouteInfo>

    /**
     * Register a listener for protocol events.
     */
    fun addListener(listener: CastProtocolListener)

    /**
     * Unregister a listener.
     */
    fun removeListener(listener: CastProtocolListener)

    /**
     * Release all resources.
     */
    suspend fun release()
}

/**
 * Listener interface for protocol events.
 */
interface CastProtocolListener {
    /**
     * Called when a device is discovered.
     */
    fun onDeviceDiscovered(device: CastDevice) {}

    /**
     * Called when a device is lost.
     */
    fun onDeviceLost(deviceId: String) {}

    /**
     * Called when connection to a device starts.
     */
    fun onConnectionStarted(device: CastDevice) {}

    /**
     * Called when connection to a device succeeds.
     */
    fun onConnectionSucceeded(device: CastDevice) {}

    /**
     * Called when connection to a device fails.
     */
    fun onConnectionFailed(device: CastDevice, error: String) {}

    /**
     * Called when disconnected from a device.
     */
    fun onDisconnected(device: CastDevice?, error: String?) {}

    /**
     * Called when media loading starts.
     */
    fun onMediaLoading() {}

    /**
     * Called when media is loaded and ready to play.
     */
    fun onMediaLoaded() {}

    /**
     * Called when media playback state changes.
     */
    fun onPlaybackStateChanged(isPlaying: Boolean, isBuffering: Boolean) {}

    /**
     * Called when playback position updates.
     */
    fun onPositionChanged(positionMs: Long, durationMs: Long) {}

    /**
     * Called when volume changes.
     */
    fun onVolumeChanged(volume: Float) {}

    /**
     * Called when an error occurs.
     */
    fun onError(error: String) {}
}