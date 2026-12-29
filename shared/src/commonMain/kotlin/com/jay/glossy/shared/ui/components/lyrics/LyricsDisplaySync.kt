/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.runtime.Composable
import kotlin.math.roundToLong

const val MAX_DISPLAY_PRESENTATION_LEAD_MS = 120L

interface LyricsPresentationLeadProvider {
    /** Wall-clock milliseconds from now until a frame built at [frameTimeNanos] scans out on screen. */
    fun leadMs(frameTimeNanos: Long = 0L): Long
}

object ZeroLyricsPresentationLeadProvider : LyricsPresentationLeadProvider {
    override fun leadMs(frameTimeNanos: Long): Long = 0L
}

fun scaledDisplayLeadMs(
    leadMs: Long,
    playbackSpeed: Float,
): Long {
    if (leadMs <= 0L || !playbackSpeed.isFinite() || playbackSpeed <= 0f) return 0L
    return (leadMs * playbackSpeed.toDouble()).roundToLong().coerceAtLeast(0L)
}

@Composable
expect fun rememberLyricsPresentationLeadProvider(
    active: Boolean,
    continuous: Boolean,
): LyricsPresentationLeadProvider
