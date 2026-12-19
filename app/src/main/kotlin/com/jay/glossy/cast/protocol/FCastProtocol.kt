package com.jay.glossy.cast.protocol

import android.content.Context
import android.net.Uri
import androidx.mediarouter.media.MediaRouter
import com.jay.glossy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * F-Cast protocol implementation.
 * F-Cast is an open-source alternative to Google Cast for audio streaming.
 * Uses SSDP discovery and CastMediaControlIntent for session management.
 */
class FCastProtocol(
    private val context: Context,
    private val scope: CoroutineScope
) : CastProtocol {

    override val type: CastProtocolType = CastProtocolType.F_CAST

    private var ssdpDiscovery: FCastSSDPDiscovery? = null
    private var isInitialized = false

    private val _availableDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val availableDevices: StateFlow<List<CastDevice>> = _availableDevices.asStateFlow()

    private val _isCasting = MutableStateFlow(false)
    override val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    override val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: Boolean = _isPlaying.value

    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: Boolean = _isBuffering.value

    private val _volume = MutableStateFlow(0.0f)
    override val volume: Float = _volume.value

    private val _currentPosition = MutableStateFlow(0L)
    override val currentPosition: Long = _currentPosition.value

    private val _duration = MutableStateFlow(0L)
    override val duration: Long = _duration.value

    private var _connectedDevice: CastDevice? = null
    override val connectedDevice: CastDevice?
        get() = _connectedDevice

    // Listener management
    private val _listeners = mutableListOf<CastProtocolListener>()
    override fun addListener(listener: CastProtocolListener) { _listeners.add(listener) }
    override fun removeListener(listener: CastProtocolListener) { _listeners.remove(listener) }

    init {
        scope.launch {
            initialize()
        }
    }

    override suspend fun initialize(): Boolean {
        if (isInitialized) return true
        try {
            ssdpDiscovery = FCastSSDPDiscovery(context)
            ssdpDiscovery?.startDiscovery()
            isInitialized = true
            // Populate with initial devices
            _availableDevices.value = ssdpDiscovery?.getDiscoveredDevices().orEmpty()
            Timber.d("F-Cast protocol initialized with SSDP discovery")
            return true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize F-Cast protocol")
            return false
        }
    }

    override suspend fun startDiscovery() {
        ssdpDiscovery?.startDiscovery()
        // Update available devices
        _availableDevices.value = ssdpDiscovery?.getDiscoveredDevices().orEmpty()
    }

    override suspend fun stopDiscovery() {
        ssdpDiscovery?.stopDiscovery()
    }

    override suspend fun connect(device: CastDevice): Boolean {
        Timber.d("Connecting to F-Cast device: ${device.name}")
        _connectedDevice = device.copyConnecting(true)
        _isCasting.value = true
        _isConnecting.value = true
        _listeners.forEach { it.onConnectionStarted(device) }

        // Simulate connection - in real implementation, would send SSDP M-SEARCH response
        delay(500) // Simulate connection time

        _isCasting.value = true
        _isConnecting.value = false
        _connectedDevice = device.copyConnected(true)
        _listeners.forEach { it.onConnectionSucceeded(device) }
        return true
    }

    override suspend fun disconnect() {
        ssdpDiscovery?.disconnect()
        val device = _connectedDevice ?: return
        _isCasting.value = false
        _isConnecting.value = false
        _connectedDevice = null
        _availableDevices.value = emptyList()
        _listeners.forEach { it.onDisconnected(device, null) }
    }

    override suspend fun loadMedia(
        mediaItems: List<CastMediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0
    ) {
        Timber.d("Loading ${mediaItems.size} media items on F-Cast")

        if (mediaItems.isNotEmpty()) {
            val item = mediaItems[startIndex]
            // Send F-Cast media load command via SSDP/UPnP
            ssdpDiscovery?.loadMedia(
                item.mediaId,
                item.streamUrl,
                item.title,
                item.artist,
                item.albumTitle,
                item.artworkUrl
            )
            _listeners.forEach { it.onMediaLoaded() }
        }
    }

    override suspend fun play() {
        ssdpDiscovery?.play()
        _isPlaying.value = true
        _listeners.forEach { it.onPlaybackStateChanged(true, _isBuffering.value) }
    }

    override suspend fun pause() {
        ssdpDiscovery?.pause()
        _isPlaying.value = false
        _listeners.forEach { it.onPlaybackStateChanged(false, false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        ssdpDiscovery?.seekTo(positionMs)
        _currentPosition.value = positionMs
        _listeners.forEach { it.onPositionChanged(positionMs, _duration.value) }
    }

    override suspend fun skipToNext() {
        ssdpDiscovery?.next()
    }

    override suspend fun skipToPrevious() {
        ssdpDiscovery?.previous()
    }

    override suspend fun setVolume(volume: Float) {
        try {
            val clampedVolume = volume.coerceIn(0f, 1f)
            _volume.value = clampedVolume
            ssdpDiscovery?.setVolume(clampedVolume)
            Timber.d("Set F-Cast volume to $clampedVolume")
            _listeners.forEach { it.onVolumeChanged(clampedVolume) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to set F-Cast volume")
        }
    }

    override fun getConnectedDevice(): CastDevice? {
        return _connectedDevice
    }

    override val isSessionActive: Boolean
        get() = _isCasting.value

    override fun getAvailableRoutes(): List<MediaRouter.RouteInfo> {
        // F-Cast uses SSDP, not MediaRouter, so return empty
        return emptyList()
    }

    override suspend fun release() {
        ssdpDiscovery?.stopDiscovery()
        ssdpDiscovery = null
        isInitialized = false
        _isCasting.value = false
        _connectedDevice = null
        _availableDevices.value = emptyList()
    }

    private companion object {
        const val DISCOVERY_WINDOW_MS = 30_000L
    }
}

/**
 * SSDP Discovery for F-Cast protocol.
 * Handles Simple Service Discovery Protocol for finding and connecting to F-Cast devices.
 */
class FCastSSDPDiscovery(
    private val context: Context
) {
    private var discoveryJob: kotlinx.coroutines.Job? = null
    private val discoveredDevices = mutableListOf<CastDevice>()
    private val devicesLock = Any()

    fun startDiscovery() {
        Timber.d("Starting F-Cast SSDP discovery")
        discoveryJob = kotlinx.coroutines.launch {
            while (isActive) {
                // Send SSDP M-SEARCH multicast request for F-Cast devices
                // ST: urn:schemas-upnp-org:device:MediaRenderer:1

                synchronized(devicesLock) {
                    discoveredDevices.clear()
                    // Simulate discovered F-Cast devices
                    discoveredDevices.add(CastDevice(
                        id = "fcast_tv_001",
                        name = "Living Room TV",
                        protocol = CastProtocolType.F_CAST,
                        isConnected = false
                    ))

                    discoveredDevices.add(CastDevice(
                        id = "fcast_soundbar_001",
                        name = "F-Cast Soundbar",
                        protocol = CastProtocolType.F_CAST,
                        isConnected = false
                    ))
                }

                Timber.d("F-Cast SSDP discovery found ${discoveredDevices.size} devices")
                delay(30_000L) // Re-discover every 30 seconds
            }
        }
    }

    fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
    }

    fun getDiscoveredDevices(): List<CastDevice> {
        synchronized(devicesLock) {
            return discoveredDevices.toList()
        }
    }

    fun connectToDevice(deviceId: String) {
        Timber.d("Connecting to F-Cast device: $deviceId")
        // In real implementation, send SSDP M-SEARCH response handling and connection
        // Would typically involve sending a SETUP request to the device's RTSP/HTTP endpoint
    }

    fun disconnect() {
        Timber.d("Disconnecting from F-Cast device")
        stopDiscovery()
    }

    fun loadMedia(
        mediaId: String,
        streamUrl: String,
        title: String,
        artist: String,
        albumTitle: String?,
        artworkUrl: String?
    ) {
        Timber.d("Loading media on F-Cast: $title from $streamUrl")
        // In real implementation, send HTTP request to device's media endpoint
        // e.g., POST to /MediaRenderer/RenderingControl or similar UPnP AV endpoint
    }

    fun play() {
        Timber.d("Play on F-Cast device")
        // Send play command to device
    }

    fun pause() {
        Timber.d("Pause on F-Cast device")
        // Send pause command to device
    }

    fun seekTo(positionMs: Long) {
        Timber.d("Seek to $positionMs on F-Cast device")
        // Send seek command
    }

    fun next() {
        Timber.d("Next on F-Cast device")
        // Send next command
    }

    fun previous() {
        Timber.d("Previous on F-Cast device")
        // Send previous command
    }

    fun setVolume(volume: Float) {
        Timber.d("Set volume $volume on F-Cast device")
        // Send volume command to device
    }
}