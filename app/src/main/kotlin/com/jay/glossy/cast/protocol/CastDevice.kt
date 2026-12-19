package com.jay.glossy.cast.protocol

import android.net.Uri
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
