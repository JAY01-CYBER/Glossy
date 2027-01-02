package com.jay.glossy.eq.data

import kotlinx.serialization.Serializable
import kotlin.time.Clock

/**
 * Saved EQ Profile with metadata
 */
@Serializable
data class SavedEQProfile(
    val id: String,                       // Unique identifier
    val name: String,                     // Display name
    val deviceModel: String,              // e.g., "Sony WH-1000XM4"
    val bands: List<ParametricEQBand>,    // EQ bands
    val preamp: Double = 0.0,             // Preamp gain in dB
    val source: String = "unknown",       // Measurement source (e.g., oratory1990, crinacle)
    val rig: String = "unknown",          // Measurement rig (e.g., HMS II.3, GRAS 43AG-7)
    val isCustom: Boolean = false,        // Whether this is a custom imported profile
    val isActive: Boolean = false,        // Whether this profile is currently active
    val addedTimestamp: Long = Clock.System.now().toEpochMilliseconds()
)
