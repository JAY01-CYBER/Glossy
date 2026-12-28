/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

expect val isDesktop: Boolean
expect val pacesLyricsFrames: Boolean

expect fun ImageBitmap.finalizeMaskPixels(): ImageBitmap

expect fun ImageBitmap.filteredImageShader(): Shader?

expect fun supportsNativeBlur(): Boolean

@Composable
expect fun Modifier.artworkVerticalProgressiveBlur(
    topStartFraction: () -> Float = { 0f },
    topEndFraction: () -> Float = { 0f },
    bottomStartFraction: () -> Float = { 0.55f },
    bottomEndFraction: () -> Float = { 0.70f },
    maxRadius: Dp = 56.dp,
    enabled: Boolean = true,
): Modifier

val LyricsSyncIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LyricsSync",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 4f)
            verticalLineTo(1f)
            lineTo(8f, 5f)
            lineToRelative(4f, 4f)
            verticalLineTo(6f)
            curveToRelative(3.31f, 0f, 6f, 2.69f, 6f, 6f)
            curveToRelative(0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
            lineToRelative(1.46f, 1.46f)
            curveTo(19.54f, 15.03f, 20f, 13.57f, 20f, 12f)
            curveToRelative(0f, -4.42f, -3.58f, -8f, -8f, -8f)
            close()
            moveTo(12f, 18f)
            curveToRelative(-3.31f, 0f, -6f, -2.69f, -6f, -6f)
            curveToRelative(0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
            lineTo(5.24f, 7.74f)
            curveTo(4.46f, 8.97f, 4f, 10.43f, 4f, 12f)
            curveToRelative(0f, 4.42f, 3.58f, 8f, 8f, 8f)
            verticalLineToRelative(3f)
            lineToRelative(4f, -4f)
            lineToRelative(-4f, -4f)
            verticalLineToRelative(3f)
            close()
        }
    }.build()
}

expect class LyricsLock()

expect fun <T> withLyricsLock(
    lock: LyricsLock,
    block: () -> T,
): T
