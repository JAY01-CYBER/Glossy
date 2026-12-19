package com.jay.glossy.cast.protocol

import android.content.Context
import android.net.Uri
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
import com.google.android.gms.cast.CastContext
import com.google.android.gms.cast.CastDevice as GcCastDevice
import com.google.android.gms.cast.CastMediaMetadata
import com.google.android.gms.cast.CastMediaStatus
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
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
 * Google Cast protocol implementation.
 * Wraps the existing Google Cast SDK functionality with the protocol abstraction layer.
 *
 * Note: This maintains compatibility with the existing Google Cast integration patterns
 * from CastManager.kt while exposing them through the CastProtocol interface.
 */
class GoogleCastProtocol(
    private val context: Context,
    private val scope: CoroutineScope
) : CastProtocol {

    override val type: CastProtocolType = CastProtocolType.GOOGLE_CAST

    private var castContext: CastContext? = null
    private var sessionManager: SessionManager? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var remoteMediaClient: RemoteMediaClient? = null
    private var castSession: CastSession? = null
    private var gcCastDevice: GcCastDevice? = null
    private var discoveryCallback: MediaRouter.Callback? = null
    private var discoveryTimeoutJob: kotlinx.coroutines.Job? = null
    private var positionUpdateJob: kotlinx.coroutines.Job? = null
    private var initialized = false

    private val _availableDevices = MutableStateFlow<List<CastDevice>>(emptyList())
    override val availableDevices: StateFlow<List<CastDevice>> = _availableDevices.asStateFlow()

    private val _availableRoutes = MutableStateFlow<List<MediaRouter.RouteInfo>>(emptyList())

    // Protocol-specific state flows
    private val _isCasting = MutableStateFlow(false)
    override val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    override val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private var _castDeviceName = MutableStateFlow<String?>(null)
    private var _connectedDevice: CastDevice? = null

    // Media state flows
    private val _currentPosition = MutableStateFlow(0L)
    private val _duration = MutableStateFlow(0L)
    private val _isPlaying = MutableStateFlow(false)
    private val _isBuffering = MutableStateFlow(false)
    private val _volume = MutableStateFlow(0.0f)

    override val currentPosition: Long
        get() = _currentPosition.value

    override val duration: Long
        get() = _duration.value

    override val isPlaying: Boolean
        get() = _isPlaying.value

    override val isBuffering: Boolean
        get() = _isBuffering.value

    override val volume: Float
        get() = _volume.value

    override val connectedDevice: CastDevice?
        get() = _connectedDevice

    // Listener management
    private val _listeners = mutableListOf<CastProtocolListener>()
    override fun addListener(listener: CastProtocolListener) { _listeners.add(listener) }
    override fun removeListener(listener: CastProtocolListener) { _listeners.remove(listener) }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(sessionManager: SessionManager, session: CastSession) {
            Timber.d("Cast session started")
            _isCasting.value = true
            gcCastDevice = session.castDevice
            remoteMediaClient = session.remoteMediaClient
            _connectedDevice = getConnectedDevice()
            _listeners.forEach { it.onConnectionSucceeded(_connectedDevice) }
            // Start position updates
            startPositionUpdates()
        }

        override fun onSessionStarted(sessionManager: SessionManager, session: CastSession, mediaInfo: MediaInfo) {
            onSessionStarted(sessionManager, session)
        }

        override fun onSessionResume(sessionManager: SessionManager, session: CastSession, mediaInfo: MediaInfo) {
            onSessionStarted(sessionManager, session)
        }

        override fun onSessionResume(sessionManager: SessionManager, session: CastSession, mediaInfo: MediaInfo, l: Long) {
            onSessionResume(sessionManager, session, mediaInfo)
        }

        override fun onSessionEnded(sessionManager: SessionManager, session: CastSession, i: Int) {
            _isCasting.value = false
            _isConnecting.value = false
            gcCastDevice = null
            remoteMediaClient = null
            castSession = null
            val device = _connectedDevice
            _connectedDevice = null
            _listeners.forEach { it.onDisconnected(device, null) }
        }

        override fun onSessionEnding(sessionManager: SessionManager, session: CastSession) {
            // Session is ending
        }

        override fun onSessionInterrupted(sessionManager: SessionManager, session: CastSession, i: Int) {
            _isCasting.value = false
            _isConnecting.value = false
        }

        override fun onSessionSuspended(sessionManager: SessionManager, session: CastSession, i: Int) {
            // Session is suspended
        }

        override fun onSessionDisconnected(sessionManager: SessionManager, session: CastSession) {
            _isCasting.value = false
        }

        override fun onSessionUnavailable(sessionManager: SessionManager, session: CastSession, i: Int) {
            _isCasting.value = false
        }
    }

    init {
        scope.launch {
            initialize()
        }
    }

    override suspend fun initialize(): Boolean {
        if (initialized) return true
        try {
            castContext = CastContext.getSharedInstance(context)
            sessionManager = castContext?.sessionManager
            mediaRouter = androidx.mediarouter.media.MediaRouter.getInstance(context)

            // Build route selector for Google Cast
            routeSelector = MediaRouteSelector.Builder()
                .addControlCategory(CastMediaControlIntent.categoryForCast(DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
                .build()

            // Start discovery
            refreshDiscovery()

            // Register session listener
            sessionManager?.addSessionManagerListener(sessionManagerListener, CastSession::class.java)

            // Check if already connected
            sessionManager?.currentCastSession?.let { session ->
                _isCasting.value = true
                gcCastDevice = session.castDevice
                remoteMediaClient = session.remoteMediaClient
                _connectedDevice = getConnectedDevice()
                _listeners.forEach { it.onConnectionSucceeded(_connectedDevice) }
                startPositionUpdates()
            }

            initialized = true
            Timber.d("Google Cast protocol initialized successfully")
            return true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize Google Cast protocol")
            return false
        }
    }

    override suspend fun startDiscovery() {
        // mDNS discovery is handled by refreshDiscovery()
        refreshDiscovery()
    }

    override suspend fun stopDiscovery() {
        stopDiscoveryInternal()
    }

    override suspend fun connect(device: CastDevice): Boolean {
        // Select the route for the specified device
        val route = findRouteForDevice(device)
        if (route != null) {
            Timber.d("Connecting to Google Cast device: ${device.name}")
            mediaRouter?.selectRoute(route, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            _isConnecting.value = true
            _listeners.forEach { it.onConnectionStarted(device) }
            return true
        } else {
            Timber.w("No suitable route found for Google Cast device: ${device.name}")
            _listeners.forEach { it.onConnectionFailed(device, "No suitable route found") }
            return false
        }
    }

    override suspend fun disconnect() {
        sessionManager?.endCurrentSession(true)
        _isCasting.value = false
        _isConnecting.value = false
        gcCastDevice = null
        remoteMediaClient = null
        castSession = null
        _connectedDevice = null
        _listeners.forEach { it.onDisconnected(_connectedDevice, null) }
    }

    override suspend fun loadMedia(
        mediaItems: List<CastMediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0
    ) {
        Timber.d("Loading ${mediaItems.size} media items on Google Cast")

        remoteMediaClient?.let { client ->
            // Convert CastMediaItem to MediaMetadata
            val metadata = buildMediaMetadata(mediaItems[startIndex])

            // Convert to MediaInfo
            val mediaInfo = MediaInfo.Builder(mediaItems[startIndex].streamUrl)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType("audio/mp4")
                .setMetadata(metadata)
                .setCustomData(org.json.JSONObject().apply {
                    put("mediaId", mediaItems[startIndex].mediaId)
                    put("title", mediaItems[startIndex].title)
                    put("artist", mediaItems[startIndex].artist)
                })
                .build()

            client.loadMedia(mediaInfo, startPositionMs, org.json.JSONObject())
            Timber.d("Loaded media on Google Cast: ${mediaItems[startIndex].title}")
        }
    }

    override suspend fun play() {
        remoteMediaClient?.play()
        _isPlaying.value = true
        _listeners.forEach { it.onPlaybackStateChanged(true, _isBuffering.value) }
    }

    override suspend fun pause() {
        remoteMediaClient?.pause()
        _isPlaying.value = false
        _listeners.forEach { it.onPlaybackStateChanged(false, false) }
    }

    override suspend fun seekTo(positionMs: Long) {
        remoteMediaClient?.seek(
            androidx.mediarouter.media.MediaSeekOptions.Builder().setPosition(positionMs).build()
        )
        _currentPosition.value = positionMs
        _listeners.forEach { it.onPositionChanged(positionMs, _duration.value) }
    }

    override suspend fun skipToNext() {
        remoteMediaClient?.next()
    }

    override suspend fun skipToPrevious() {
        remoteMediaClient?.previous()
    }

    override suspend fun setVolume(volume: Float) {
        try {
            val clampedVolume = volume.coerceIn(0f, 1f)
            castSession?.volume = clampedVolume.toDouble()
            _volume.value = clampedVolume
            Timber.d("Set Google Cast volume to $clampedVolume")
            _listeners.forEach { it.onVolumeChanged(clampedVolume) }
        } catch (e: Exception) {
            Timber.e(e, "Failed to set Google Cast volume")
        }
    }

    override fun getConnectedDevice(): CastDevice? {
        if (!_isCasting.value) return null
        return CastDevice(
            id = gcCastDevice?.getType().toString() ?: "",
            name = gcCastDevice?.friendlyName ?: "",
            protocol = type,
            iconUrl = gcCastDevice?.iconUrl?.toUri(),
            modelName = gcCastDevice?.getModelName(),
            isConnected = _isCasting.value,
            isConnecting = false,
            metadata = mapOf("isCasting" to _isCasting.value.toString())
        ).also { _connectedDevice = it }
    }

    override val isSessionActive: Boolean
        get() = _isCasting.value

    override fun getAvailableRoutes(): List<MediaRouter.RouteInfo> {
        return _availableRoutes.value
    }

    fun refreshDiscovery() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return

        // Remove old callback
        discoveryCallback?.let { router.removeCallback(it) }

        discoveryCallback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRoutePresentationDisplayChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
        }

        router.addCallback(selector, discoveryCallback!!, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        publishRoutes()

        // Timeout after discovery window
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = scope.launch {
            delay(DISCOVERY_WINDOW_MS)
            stopDiscoveryInternal()
            _availableRoutes.value = emptyList()
        }
    }

    private fun publishRoutes() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        val routes = router.routes.filter { route ->
            route.matchesSelector(selector) && !route.isDefault
        }
        if (routes.size != _availableRoutes.value.size) {
            Timber.d("Google Cast discovery: ${routes.size} receiver(s) visible")
        }
        _availableRoutes.value = routes
        _availableDevices.value = routes.map { route ->
            CastDevice(
                id = route.routeId,
                name = route.name,
                protocol = type,
                iconUrl = route.iconUri,
                isConnected = route.isCasting,
                isConnecting = false,
                metadata = mapOf("routeId" to route.routeId)
            )
        }
    }

    private fun findRouteForDevice(device: CastDevice): MediaRouter.RouteInfo? {
        return mediaRouter?.routes?.find { it.name == device.name }
    }

    private fun stopDiscoveryInternal() {
        discoveryCallback?.let { mediaRouter?.removeCallback(it) }
        discoveryCallback = null
    }

    override fun release() {
        stopPositionUpdates()
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        stopDiscoveryInternal()
        _availableRoutes.value = emptyList()
        sessionManager?.removeSessionManagerListener(sessionManagerListener, CastSession::class.java)
        sessionManager = null
        castContext = null
        mediaRouter = null
        routeSelector = null
        initialized = false
        _isCasting.value = false
        _isConnecting.value = false
    }

    private fun stopPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = null
    }

    private suspend fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = scope.launch {
            while (isActive && _isCasting.value) {
                remoteMediaClient?.let { client ->
                    _currentPosition.value = client.approximateStreamPosition ?: 0L
                }
                delay(500)
            }
        }
    }

    private fun buildMediaMetadata(item: CastMediaItem): MediaMetadata {
        return MediaMetadata(MediaMetadata.METADATA_TYPE_MUSIC)
            .apply {
                put(MediaMetadata.METADATA_KEY_TITLE, item.title)
                put(MediaMetadata.METADATA_KEY_ARTIST, item.artist.ifEmpty { "Unknown" })
                if (item.albumTitle != null) {
                    put(MediaMetadata.METADATA_KEY_ALBUM, item.albumTitle)
                }
                // Note: Artwork would be fetched separately via HTTP and converted to Bitmap
                // For now, we skip the artwork to avoid complexity
            }
    }

    private companion object {
        const val DISCOVERY_WINDOW_MS = 120_000L
    }
}