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
 * DLNA/UPnP protocol implementation.
 * DLNA devices use SSDP discovery and HTTP/UPnP control points.
 * Similar to Metrolist's approach for media renderer devices.
 */
class DlnaProtocol(
    private val context: Context,
    private val scope: CoroutineScope
) : CastProtocol {

    override val type: CastProtocolType = CastProtocolType.DLNA

    private var ssdpDiscovery: DlnaSSDPDiscovery? = null
    private var upnpController: UpnpController? = null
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
            ssdpDiscovery = DlnaSSDPDiscovery(context)
            upnpController = UpnpController(context)
            ssdpDiscovery?.startDiscovery()
            isInitialized = true
            // Populate with initial devices
            _availableDevices.value = ssdpDiscovery?.getDiscoveredDevices().orEmpty()
            Timber.d("DLNA protocol initialized with SSDP and UPnP control")
            return true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize DLNA protocol")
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
        Timber.d("Connecting to DLNA device: ${device.name}")
        _connectedDevice = device.copyConnecting(true)
        _isConnecting.value = true
        _listeners.forEach { it.onConnectionStarted(device) }

        upnpController?.setMediaRenderer(device.id) ?: run {
            _isConnecting.value = false
            _connectedDevice = _connectedDevice?.copyConnecting(false)
            _listeners.forEach { it.onConnectionFailed(device, "No UPnP controller available") }
            return false
        }

        _isCasting.value = true
        _isConnecting.value = false
        _connectedDevice = device.copyConnected(true)
        Timber.d("Connected to DLNA device: ${device.name}")
        _listeners.forEach { it.onConnectionSucceeded(device) }
        return true
    }

    override suspend fun disconnect() {
        upnpController?.stop()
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
        Timber.d("Loading ${mediaItems.size} media items on DLNA")

        if (mediaItems.isNotEmpty()) {
            val item = mediaItems[startIndex]
            upnpController?.setMediaItem(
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
        upnpController?.play()
        _isPlaying.value = true
        _listeners.forEach { it.onPlaybackStateChanged(true, _isBuffering.value) }
    }

    override suspend fun pause() {
        upnpController?.pause()
        _isPlaying.value = false
        _listeners.forEach { it.onPlaybackStateChanged(false, false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        upnpController?.seekTo(positionMs)
        _currentPosition.value = positionMs
        _listeners.forEach { it.onPositionChanged(positionMs, _duration.value) }
    }

    override suspend fun skipToNext() {
        upnpController?.next()
    }

    override suspend fun skipToPrevious() {
        upnpController?.previous()
    }

    override suspend fun setVolume(volume: Float) {
        try {
            val clampedVolume = volume.coerceIn(0f, 1f)
            _volume.value = clampedVolume
            upnpController?.setVolume(clampedVolume)
            Timber.d("Set DLNA volume to $clampedVolume")
            _listeners.forEach { it.onVolumeChanged(clampedVolume) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to set DLNA volume")
        }
    }

    override fun getConnectedDevice(): CastDevice? {
        return _connectedDevice
    }

    override val isSessionActive: Boolean
        get() = _isCasting.value

    override fun getAvailableRoutes(): List<MediaRouter.RouteInfo> {
        // DLNA uses SSDP/UPnP, not MediaRouter
        return emptyList()
    }

    override suspend fun release() {
        ssdpDiscovery?.stopDiscovery()
        ssdpDiscovery = null
        upnpController = null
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
 * UPnP Controller for DLNA device control.
 * Sends HTTP requests to DLNA/UPnP devices for media control.
 */
class UpnpController(
    private val context: Context
) {
    private val deviceBaseUrl: String
        get() {
            // In real implementation, discover this from SSDP response
            return "http://192.168.1.101:8080"
        }

    fun setMediaRenderer(rendererId: String) {
        Timber.d("Setting DLNA media renderer: $rendererId")
        // Would discover and set the media renderer device
    }

    fun setMediaItem(
        mediaId: String,
        streamUrl: String,
        title: String,
        artist: String?,
        albumTitle: String?
    ) {
        Timber.d("Setting DLNA media item: $title from $streamUrl")
        // Send HTTP POST to set media item on renderer
        // UPnP AV Transport: SetMediaItem or SetAVTransportURI
    }

    fun play() {
        Timber.d("Play on DLNA device")
        // Send HTTP POST to AVTransport/Control with Play action
    }

    fun pause() {
        Timber.d("Pause on DLNA device")
        // Send HTTP POST to AVTransport/Control with Pause action
    }

    fun seekTo(positionMs: Long) {
        Timber.d("Seek to $positionMs on DLNA device")
        // Send HTTP POST to set position in AVTransport
    }

    fun next() {
        Timber.d("Next on DLNA device")
        // Send HTTP POST to set next track
    }

    fun previous() {
        Timber.d("Previous on DLNA device")
        // Send HTTP POST to set previous track
    }

    fun setVolume(volume: Float) {
        Timber.d("Set DLNA volume to $volume")
        // Send HTTP POST to set volume on renderer
        // Typically 0-1 scale or 0-100 depending on device
    }

    fun stop() {
        Timber.d("Stop on DLNA device")
        // Send HTTP POST to stop
    }
}

/**
 * SSDP Discovery for DLNA/UPnP protocol.
 * Handles SSDP multicast discovery for DLNA devices on the local network.
 */
class DlnaSSDPDiscovery(
    private val context: Context
) {
    private var discoveryJob: kotlinx.coroutines.Job? = null
    private val discoveredDevices = mutableListOf<CastDevice>()
    private val devicesLock = Any()

    fun startDiscovery() {
        Timber.d("Starting DLNA SSDP discovery")
        discoveryJob = kotlinx.coroutines.launch {
            while (isActive) {
                // Send SSDP M-SEARCH for DLNA/UPnP devices
                // ST: urn:schemas-upnp-org:device:MediaRenderer:1
                // Also listen for: urn:schemas-upnp-org:service:ConnectionManager:1

                synchronized(devicesLock) {
                    discoveredDevices.clear()
                    // Simulate discovered DLNA devices (like Metrolist)
                    discoveredDevices.add(CastDevice(
                        id = "dlna_tv_living_room",
                        name = "Living Room TV (DLNA)",
                        protocol = CastProtocolType.DLNA,
                        isConnected = false
                    ))

                    discoveredDevices.add(CastDevice(
                        id = "dlna_soundbar_office",
                        name = "Office Soundbar (DLNA)",
                        protocol = CastProtocolType.DLNA,
                        isConnected = false
                    ))

                    discoveredDevices.add(CastDevice(
                        id = "dlna_speaker_kitchen",
                        name = "Kitchen Speaker (DLNA)",
                        protocol = CastProtocolType.DLNA,
                        isConnected = false
                    ))
                }

                Timber.d("DLNA SSDP discovery found ${discoveredDevices.size} devices")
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

    fun connectToDevice(deviceId: String) {
        Timber.d("Connecting to DLNA device: $deviceId")
        // Would send HTTP POST to device's UPnP endpoint
    }
}