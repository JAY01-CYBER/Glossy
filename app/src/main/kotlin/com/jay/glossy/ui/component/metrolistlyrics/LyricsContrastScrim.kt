/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.jay.glossy.shared.ui.components.lyrics.LyricsContrastScrimContent

@Composable
fun LyricsContrastScrim(
    backgroundColors: List<Color>,
    artworkUrl: String? = null,
    artworkScrimAlpha: Float = 0f,
    artworkWhiteAlpha: Float = 0f,
    artworkSaturation: Float = 1f,
    isLiquid: Boolean = false,
    visible: Boolean = true,
    foregroundColor: Color = Color.White,
) {
    val context = LocalContext.current
    val bitmap =
        if (artworkUrl != null) {
            val request =
                remember(context, artworkUrl) {
                    ImageRequest
                        .Builder(context)
                        .data(artworkUrl)
                        .size(128)
                        .allowHardware(false)
                        .build()
                }
            val painter = key(artworkUrl) { rememberAsyncImagePainter(request) }
            val state by painter.state.collectAsState()
            remember(state) { (state as? AsyncImagePainter.State.Success)?.result?.image?.toBitmap()?.asImageBitmap() }
        } else {
            null
        }
    LyricsContrastScrimContent(
        backgroundColors = backgroundColors,
        artworkBitmap = bitmap,
        hasArtworkUrl = artworkUrl != null,
        artworkScrimAlpha = artworkScrimAlpha,
        artworkWhiteAlpha = artworkWhiteAlpha,
        artworkSaturation = artworkSaturation,
        isLiquid = isLiquid,
        visible = visible,
        foregroundColor = foregroundColor,
    )
}
