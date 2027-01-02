/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.utils

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ExpressiveMotion {
    val spatialSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 340f,
    )

    val sizeSpring = spring<IntSize>(
        dampingRatio = 0.84f,
        stiffness = 380f,
    )

    val pressSpring = spring<Float>(
        dampingRatio = 0.68f,
        stiffness = 520f,
    )
}

fun Modifier.expressiveStaggerEntrance(
    index: Int,
    stepDelayMs: Long = 45L,
    travelPx: Float = 26f,
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        if (index > 0) delay(index * stepDelayMs)
        launch {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = ExpressiveMotion.spatialSpring,
            )
        }
    }
    graphicsLayer {
        val p = progress.value.coerceIn(0f, 1.15f)
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * travelPx
        val s = 0.968f + (0.032f * p)
        scaleX = s
        scaleY = s
    }
}

@Composable
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.975f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.pressSpring,
        label = "expressive_press_scale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
