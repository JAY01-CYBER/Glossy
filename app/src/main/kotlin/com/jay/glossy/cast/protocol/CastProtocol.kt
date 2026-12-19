package com.jay.glossy.cast.protocol

import android.net.Uri
import androidx.mediarouter.media.MediaRouter
import kotlinx.coroutines.flow.StateFlow

/**
 * Represents a castable device discovered via any protocol.
 */
data class CastDevice(
    /** Unique identifier for this device */
    val id: String,
    /** Human-readable name of the device */
    val name: String,
    /** The protocol this device uses */
    val protocol: CastProtocolType,
    /** Optional icon/image URL for the device */
    val iconUrl: Uri? = null,
    /** Optional device model/manufacturer info */
    val modelName: String? = null,
    /** Whether the device is currently selected/connected */
    val isConnected: Boolean = false,
    /** Whether the device is currently in the process of connecting */
    val isConnecting: Boolean = false,
    /** Optional metadata specific to the protocol */
    val metadata: Map<String, String> = emptyMap(),
) {
    /**
     * Creates a copy with connection state updated.
     */
    fun copyConnected(isConnected: Boolean): CastDevice = copy(isConnected = isConnected)

    /**
     * Creates a copy with connecting state updated.
     */
    fun copyConnecting(isConnecting: Boolean): CastDevice = copy(isConnecting = isConnecting)
}

/**
 * Enum representing the supported casting protocols.
 */
enum class CastProtocolType(
    /** Display name for UI */
    val displayName: String,
    /** Icon resource ID for the protocol */
    val iconRes: Int,
    /** Priority for fallback ordering (higher = tried first) */
    val priority: Int
) {
    GOOGLE_CAST("Google Cast", 0, 100),
    F_CAST("F-Cast", 0, 80),
    SONOS("Sonos", 0, 60),
    DLNA("DLNA", 0, 40);
}

/**
 * Media item for casting - protocol-agnostic representation.
 */
data class CastMediaItem(
    /** Unique media ID (e.g., YouTube Music video ID) */
    val mediaId: String,
    /** Stream URL */
    val streamUrl: String,
    /** Content MIME type */
    val contentType: String,
    /** Title */
    val title: String,
    /** Artist(s) */
    val artist: String = "",
    /** Album title */
    val albumTitle: String? = null,
    /** Album art URL */
    val artworkUrl: String? = null,
    /** Duration in milliseconds */
    val durationMs: Long,
    /** Custom metadata for protocol-specific data */
    val customData: Map<String, String> = emptyMap(),
)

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