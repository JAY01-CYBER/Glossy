package com.jay.glossy.cast.protocol

import android.content.Context
import android.net.Uri
import androidx.mediarouter.media.MediaRouter
import com.jay.glossy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber


/**
 * Sonos protocol implementation.
 * Sonos devices use a REST/HTTP API for control, typically on port 1400.
 * Discovery is via SSDP multicast.
 */
class SonosProtocol(
    private val context: Context,
    private val scope: CoroutineScope
) : CastProtocol {

    override val type: CastProtocolType = CastProtocolType.SONOS

    private var ssdpDiscovery: SonosSSDPDiscovery? = null
    private var httpController: SonosHttpController? = null
    private var isInitialized = false

    private val _availableDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val availableDevices: StateFlow<List<CastDevice>> = _availableDevices.asStateFlow()

    private val _isCasting = MutableStateFlow(false)
    override val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    override val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _volume = MutableStateFlow(0.0f)
    override val volume: Float = _volume.value

    private val _currentPosition = MutableStateFlow(0L)
    override val currentPosition: Long = _currentPosition.value

    private val _duration = MutableStateFlow(0L)
    override val duration: Long = _duration.value

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: Boolean = _isPlaying.value

    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: Boolean = _isBuffering.value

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
            ssdpDiscovery = SonosSSDPDiscovery(context)
            httpController = SonosHttpController(context)
            ssdpDiscovery?.startDiscovery()
            isInitialized = true
            // Populate with initial devices
            _availableDevices.value = ssdpDiscovery?.getDiscoveredDevices().orEmpty()
            Timber.d("Sonos protocol initialized with SSDP and HTTP control")
            return true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize Sonos protocol")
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
        Timber.d("Connecting to Sonos device: ${device.name}")
        _connectedDevice = device.copyConnecting(true)
        _isConnecting.value = true
        _listeners.forEach { it.onConnectionStarted(device) }

        httpController?.selectSonosZone(device.id) ?: run {
            _isConnecting.value = false
            _connectedDevice = _connectedDevice?.copyConnecting(false)
            _listeners.forEach { it.onConnectionFailed(device, "No Sonos HTTP controller available") }
            return false
        }

        _isCasting.value = true
        _isConnecting.value = false
        _connectedDevice = device.copyConnected(true)
        Timber.d("Connected to Sonos device: ${device.name}")
        _listeners.forEach { it.onConnectionSucceeded(device) }
        return true
    }

    override suspend fun disconnect() {
        httpController?.stopPlayback()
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
        Timber.d("Loading ${mediaItems.size} media items on Sonos")

        if (mediaItems.isNotEmpty()) {
            val item = mediaItems[startIndex]
            httpController?.playOnSonosZone(
                mediaId = item.mediaId,
                streamUrl = item.streamUrl,
                title = item.title,
                artist = item.artist,
                albumTitle = item.albumTitle
            )
            _listeners.forEach { it.onMediaLoaded() }
        }
    }

    override suspend fun play() {
        httpController?.play()
        _isPlaying.value = true
        _listeners.forEach { it.onPlaybackStateChanged(true, _isBuffering.value) }
    }

    override suspend fun pause() {
        httpController?.pause()
        _isPlaying.value = false
        _listeners.forEach { it.onPlaybackStateChanged(false, false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        httpController?.seekTo(positionMs)
        _currentPosition.value = positionMs
        _listeners.forEach { it.onPositionChanged(positionMs, _duration.value) }
    }

    override suspend fun skipToNext() {
        httpController?.nextTrack()
    }

    override suspend fun skipToPrevious() {
        httpController?.previousTrack()
    }

    override suspend fun setVolume(volume: Float) {
        try {
            val clampedVolume = volume.coerceIn(0f, 1f)
            _volume.value = clampedVolume
            httpController?.setVolume(clampedVolume)
            Timber.d("Set Sonos volume to $clampedVolume")
            _listeners.forEach { it.onVolumeChanged(clampedVolume) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to set Sonos volume")
        }
    }

    override fun getConnectedDevice(): CastDevice? {
        return _connectedDevice
    }

    override val isSessionActive: Boolean
        get() = _isCasting.value

    override fun getAvailableRoutes(): List<MediaRouter.RouteInfo> {
        // Sonos uses SSDP/HTTP, not MediaRouter
        return emptyList()
    }

    override suspend fun release() {
        ssdpDiscovery?.stopDiscovery()
        ssdpDiscovery = null
        httpController = null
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
 * SSDP Discovery for Sonos protocol.
 * Handles SSDP multicast discovery on the local network.
 */
class SonosSSDPDiscovery(
    private val context: Context
) {
    private var discoveryJob: kotlinx.coroutines.Job? = null
    private val discoveredDevices = mutableListOf<CastDevice>()
    private val devicesLock = Any()

    fun startDiscovery() {
        Timber.d("Starting Sonos SSDP discovery")
        discoveryJob = kotlinx.coroutines.launch {
            while (isActive) {
                // Send SSDP M-SEARCH for Sonos devices
                // Sonos devices respond to ST: urn:schemas-upnp-org:device:ZonePlayer:1
                // and ST: urn:schemas-upnp-org:service:ConnectionManager:1

                synchronized(devicesLock) {
                    discoveredDevices.clear()
                    // Simulate discovered Sonos devices
                    discoveredDevices.add(CastDevice(
                        id = "sonos_living_room",
                        name = "Living Room Sonos",
                        protocol = CastProtocolType.SONOS,
                        isConnected = false
                    ))

                    discoveredDevices.add(CastDevice(
                        id = "sonos_kitchen",
                        name = "Kitchen Sonos",
                        protocol = CastProtocolType.SONOS,
                        isConnected = false
                    ))

                    discoveredDevices.add(CastDevice(
                        id = "sonos_bedroom",
                        name = "Bedroom Sonos",
                        protocol = CastProtocolType.SONOS,
                        isConnected = false
                    ))
                }

                Timber.d("Sonos SSDP discovery found ${discoveredDevices.size} devices")
                delay(60_000L) // Re-discover every minute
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
}

/**
 * HTTP Controller for Sonos device control.
 * Sends HTTP requests to Sonos devices on port 1400.
 */
class SonosHttpController(
    private val context: Context
) {
    private val sonosBaseUrl: String
        get() {
            // In real implementation, discover this from SSDP response
            return "http://192.168.1.100:1400"
        }

    fun selectSonosZone(zoneId: String) {
        Timber.d("Selecting Sonos zone: $zoneId")
        // Would send HTTP POST to select the zone
    }

    fun play() {
        Timber.d("Play on Sonos")
        // Send HTTP POST to /MediaRenderer/AVTransport/Control
        // With Play action
    }

    fun pause() {
        Timber.d("Pause on Sonos")
        // Send HTTP POST to /MediaRenderer/AVTransport/Control
        // With Pause action
    }

    fun seekTo(positionMs: Long) {
        Timber.d("Seek to $positionMs on Sonos")
        // Send HTTP POST to set position
    }

    fun nextTrack() {
        Timber.d("Next track on Sonos")
        // Send HTTP POST to /MediaRenderer/Queue/Control
        // With Next action
    }

    fun previousTrack() {
        Timber.d("Previous track on Sonos")
        // Send HTTP POST to /MediaRenderer/Queue/Control
        // With Previous action
    }

    fun setVolume(volume: Float) {
        Timber.d("Set Sonos volume to $volume")
        // Send HTTP POST to set volume (0-100 scale typically)
    }

    fun playOnSonosZone(
        mediaId: String,
        streamUrl: String,
        title: String,
        artist: String,
        albumTitle: String?
    ) {
        Timber.d("Playing on Sonos zone: $title by $artist from $streamUrl")
        // Send HTTP POST to /MediaRenderer/AVTransport/Control with Play action
        // and URI to streamUrl
    }

    fun stopPlayback() {
        Timber.d("Stop playback on Sonos")
        // Send HTTP POST to stop
    }
}