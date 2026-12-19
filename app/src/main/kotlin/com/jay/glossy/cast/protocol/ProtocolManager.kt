package com.jay.glossy.cast.protocol

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mergeAll
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Protocol manager that handles fallback ordering and coordination
 * between multiple cast protocols: Google Cast → F-Cast → Sonos → DLNA
 *
 * The fallback ordering ensures we try the most capable protocol first,
 * and fall back to alternatives if the current protocol fails or has no devices.
 */
class ProtocolManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    /**
     * Protocols ordered by priority (higher priority = tried first).
     * The sorting ensures Google Cast (priority 100) is always first.
     */
    private val protocols = listOf(
        GoogleCastProtocol(context, scope),
        FCastProtocol(context, scope),
        SonosProtocol(context, scope),
        DlnaProtocol(context, scope)
    ).sortedBy { it.type.priority }

    // Track which protocol is currently active
    private var currentProtocolIndex = 0

    // State flows
    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _currentProtocol = MutableStateFlow<CastProtocolType?>(null)
    val currentProtocol: StateFlow<CastProtocolType?> = _currentProtocol.asStateFlow()

    private val _availableDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    val availableDevices: StateFlow<List<CastDevice>> = _availableDevices.asStateFlow()

    // Protocol-specific state flows that are exposed through the protocol interface
    private val _connectedDevice = MutableStateFlow<CastDevice?>(null)
    val connectedDevice: StateFlow<CastDevice?> = _connectedDevice.asStateFlow()

    // Cast state - mirrors MediaRouter state for backward compatibility
    val castState: Int
        get() {
            return when {
                _isCasting.value -> 1 // CastState.CONNECTED
                _availableDevices.value.isNotEmpty() -> 2 // CastState.CONNECTING
                else -> 0 // CastState.NO_DEVICES_AVAILABLE
            }
        }

    // Listener for protocol changes
    private val _listeners = mutableListOf<ProtocolManagerListener>()
    fun addListener(listener: ProtocolManagerListener) { _listeners.add(listener) }
    fun removeListener(listener: ProtocolManagerListener) { _listeners.remove(listener) }

    init {
        scope.launch {
            // Start with first protocol's discovery
            protocols.first().startDiscovery()
        }
    }

    /**
     * Get the currently active protocol, or null if none is available.
     */
    fun getCurrentProtocol(): CastProtocol? {
        return protocols.getOrNull(currentProtocolIndex)
    }

    /**
     * Initialize all protocols in order, starting with the highest priority.
     * Returns true if at least one protocol initialized successfully.
     */
    suspend fun initialize(): Boolean {
        for ((index, protocol) in protocols.withIndex()) {
            Timber.d("Trying to initialize protocol: ${protocol.type.displayName} (priority=${protocol.type.priority})")
            if (protocol.initialize()) {
                currentProtocolIndex = index
                _currentProtocol.value = protocol.type
                Timber.d("Successfully initialized protocol: ${protocol.type.displayName}")
                refreshDevices()
                return true
            } else {
                Timber.d("Failed to initialize protocol: ${protocol.type.displayName}, will try next")
            }
        }
        Timber.w("All protocols failed to initialize")
        return false
    }

    /**
     * Start discovery across all protocols.
     * Each protocol will discover devices via its own mechanism (mDNS, SSDP, etc.)
     */
    suspend fun startDiscovery() {
        // Start discovery for all protocols in parallel
        scope.launch {
            for (protocol in protocols) {
                protocol.startDiscovery()
            }
        }
        // Also refresh devices for the current protocol
        refreshDevices()
    }

    /**
     * Stop discovery across all protocols.
     */
    suspend fun stopDiscovery() {
        for (protocol in protocols) {
            protocol.stopDiscovery()
        }
    }

    /**
     * Connect to a specific device.
     * The protocol will be selected based on the device's protocol type,
     * or we'll try protocols in fallback order.
     */
    suspend fun connect(device: CastDevice) {
        Timber.d("Connecting to device: ${device.name} (protocol: ${device.protocol.displayName})")

        // Find the protocol that matches the device's protocol type
        var protocolIndex = protocols.indexOfFirst { it.type == device.protocol }

        if (protocolIndex >= 0) {
            // Use the matching protocol
            currentProtocolIndex = protocolIndex
            _currentProtocol.value = device.protocol
        } else {
            // Device protocol not in our list, try in fallback order
            // Find the first protocol that can handle this type of device
            for ((idx, protocol) in protocols.withIndex()) {
                if (protocol.type.priority >= device.protocol.priority) {
                    currentProtocolIndex = idx
                    _currentProtocol.value = protocol.type
                    break
                }
            }
        }

        // Connect using the selected protocol
        val selectedProtocol = protocols.getOrNull(currentProtocolIndex)
        selectedProtocol?.let { protocol ->
            protocol.connect(device).also { connected ->
                if (connected) {
                    _isCasting.value = true
                    _connectedDevice.value = device
                    _availableDevices.value = listOf(device)
                    Timber.d("Successfully connected to device: ${device.name} via ${protocol.type.displayName}")
                    _listeners.forEach { it.onProtocolConnected(protocol, device) }
                } else {
                    Timber.d("Failed to connect to device: ${device.name}, trying next protocol")
                    // Try next protocol in fallback order
                    tryNextProtocol(device)
                }
            }
        }
    }

    /**
     * Try the next protocol in the fallback order.
     */
    private fun tryNextProtocol(device: CastDevice) {
        if (currentProtocolIndex < protocols.size - 1) {
            currentProtocolIndex++
            _currentProtocol.value = protocols[currentProtocolIndex].type

            val protocol = protocols[currentProtocolIndex]
            scope.launch {
                protocol.connect(device).also { connected ->
                    if (connected) {
                        _isCasting.value = true
                        _connectedDevice.value = device
                        _availableDevices.value = listOf(device)
                        Timber.d("Connected to device: ${device.name} via fallback protocol: ${protocol.type.displayName}")
                        _listeners.forEach { it.onProtocolConnected(protocol, device) }
                    } else {
                        Timber.d("Fallback protocol also failed, trying next: ${protocols.getOrNull(currentProtocolIndex)?.type.displayName}")
                        tryNextProtocol(device)
                    }
                }
            }
        } else {
            Timber.e("All protocols failed to connect to device: ${device.name}")
            _listeners.forEach { it.onProtocolFailed(device, "All protocols failed") }
        }
    }

    /**
     * Disconnect from the current device.
     */
    suspend fun disconnect() {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.disconnect()
            _isCasting.value = false
            _connectedDevice.value = null
            _availableDevices.value = emptyList()
            _listeners.forEach { it.onProtocolDisconnected() }
        } else {
            _isCasting.value = false
            _connectedDevice.value = null
            _availableDevices.value = emptyList()
            _listeners.forEach { it.onProtocolDisconnected() }
        }
    }

    /**
     * Load media for playback on the current protocol/device.
     */
    suspend fun loadMedia(
        mediaItems: List<CastMediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0
    ) {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.loadMedia(mediaItems, startIndex, startPositionMs)
        } else {
            Timber.e("No active protocol to load media")
            _listeners.forEach { it.onError("No active protocol") }
        }
    }

    /**
     * Playback control methods that delegate to the current protocol.
     */
    suspend fun play() {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.play()
        } else {
            Timber.e("No active protocol for play")
            _listeners.forEach { it.onError("No active protocol for play") }
        }
    }

    suspend fun pause() {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.pause()
        } else {
            Timber.e("No active protocol for pause")
            _listeners.forEach { it.onError("No active protocol for pause") }
        }
    }

    suspend fun seekTo(positionMs: Long) {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.seekTo(positionMs)
        } else {
            Timber.e("No active protocol for seek")
        }
    }

    suspend fun skipToNext() {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.skipToNext()
        } else {
            Timber.e("No active protocol for skip next")
        }
    }

    suspend fun skipToPrevious() {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.skipToPrevious()
        } else {
            Timber.e("No active protocol for skip previous")
        }
    }

    suspend fun setVolume(volume: Float) {
        val protocol = protocols.getOrNull(currentProtocolIndex)
        if (protocol != null) {
            protocol.setVolume(volume)
        } else {
            Timber.e("No active protocol for volume setting")
        }
    }

    /** Get current position from the active protocol */
    val currentPosition: Long
        get() = protocols.getOrNull(currentProtocolIndex)?.currentPosition ?: 0L

    /** Get duration from the active protocol */
    val duration: Long
        get() = protocols.getOrNull(currentProtocolIndex)?.duration ?: 0L

    /** Check if currently playing */
    val isPlaying: Boolean
        get() = protocols.getOrNull(currentProtocolIndex)?.isPlaying ?: false

    /** Check if currently buffering */
    val isBuffering: Boolean
        get() = protocols.getOrNull(currentProtocolIndex)?.isBuffering ?: false

    /** Get current volume */
    val volume: Float
        get() = protocols.getOrNull(currentProtocolIndex)?.volume ?: 0.0f

    /** Check if a session is active */
    val isSessionActive: Boolean
        get() = _isCasting.value

    /** Get available devices from all protocols */
    fun getAllAvailableDevices(): List<CastDevice> {
        return protocols.map { it.availableDevices.value }.flatten()
    }

    /**
     * Refresh devices from the current protocol.
     * Called after discovery to update the device list.
     */
    private fun refreshDevices() {
        // Get devices from current protocol
        val currentProtocolDevices = protocols.getOrNull(currentProtocolIndex)?.availableDevices?.value ?: emptyList()
        _availableDevices.value = currentProtocolDevices

        // Notify listeners
        _listeners.forEach { it.onDevicesUpdated(currentProtocolDevices) }
    }

    /**
     * Interface for protocol manager listeners.
     */
    interface ProtocolManagerListener {
        fun onProtocolConnected(protocol: CastProtocol, device: CastDevice)
        fun onProtocolDisconnected()
        fun onProtocolFailed(device: CastDevice, error: String)
        fun onDevicesUpdated(devices: List<CastDevice>)
        fun onProtocolSwitched(oldProtocol: CastProtocolType?, newProtocol: CastProtocolType)
    }
}