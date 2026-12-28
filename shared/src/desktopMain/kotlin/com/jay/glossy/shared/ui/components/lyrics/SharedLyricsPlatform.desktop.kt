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

actual val isDesktop: Boolean = true
actual val pacesLyricsFrames: Boolean = true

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

@Composable
actual fun rememberLyricsPresentationLeadProvider(
    active: Boolean,
    continuous: Boolean,
): LyricsPresentationLeadProvider = ZeroLyricsPresentationLeadProvider

actual class LyricsLock actual constructor()

actual fun <T> withLyricsLock(
    lock: LyricsLock,
    block: () -> T,
): T = kotlin.synchronized(lock, block)
