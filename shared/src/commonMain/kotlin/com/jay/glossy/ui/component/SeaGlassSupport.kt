/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object SeaGlassLook {
    const val BodyTopAlpha = 0.58f
    const val BodyBottomAlpha = 0.34f
    const val HighlightAlpha = 0.22f
    const val BounceAlpha = 0.08f
    const val RimAlpha = 0.32f
    val RimWidth = 1.dp
}

@Composable
fun seaGlassSurface(
    fill: Color,
    shape: Shape,
    cornerRadius: Dp,
): Modifier = Modifier.seaGlassFallback(fill = fill, shape = shape)

@Composable
fun Modifier.seaGlassFallback(
    fill: Color,
    shape: Shape,
): Modifier {
    val body = remember(fill) {
        Brush.verticalGradient(
            colors = listOf(
                fill.copy(alpha = SeaGlassLook.BodyTopAlpha),
                fill.copy(alpha = SeaGlassLook.BodyBottomAlpha),
            ),
        )
    }
    val sheen = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = SeaGlassLook.HighlightAlpha),
                Color.Transparent,
                Color.White.copy(alpha = SeaGlassLook.BounceAlpha),
            ),
        )
    }
    val rim = remember { Color.White.copy(alpha = SeaGlassLook.RimAlpha) }

    return this
        .clip(shape)
        .background(body)
        .background(sheen)
        .border(SeaGlassLook.RimWidth, rim, shape)
}
