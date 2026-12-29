/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.unit.Dp
import platform.Foundation.NSLock
import kotlinx.cinterop.ExperimentalForeignApi

actual val isDesktop: Boolean = false
actual val pacesLyricsFrames: Boolean = false

actual fun ImageBitmap.finalizeMaskPixels(): ImageBitmap = this

actual fun ImageBitmap.filteredImageShader(): Shader? = null

actual fun supportsNativeBlur(): Boolean = false

@Composable
actual fun Modifier.artworkVerticalProgressiveBlur(
    topStartFraction: () -> Float,
    topEndFraction: () -> Float,
    bottomStartFraction: () -> Float,
    bottomEndFraction: () -> Float,
    maxRadius: Dp,
    enabled: Boolean,
): Modifier = this

@OptIn(ExperimentalForeignApi::class)
actual class LyricsLock actual constructor() {
    private val lock = NSLock()
    internal fun lock() = lock.lock()
    internal fun unlock() = lock.unlock()
}

actual fun <T> withLyricsLock(
    lock: LyricsLock,
    block: () -> T,
): T {
    lock.lock()
    try {
        return block()
    } finally {
        lock.unlock()
    }
}
