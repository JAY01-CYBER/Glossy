/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.utils

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jay.glossy.shared.ui.components.ExpressiveMotion as SharedExpressiveMotion
import com.jay.glossy.shared.ui.components.expressivePressScale as sharedPressScale
import com.jay.glossy.shared.ui.components.expressiveStaggerEntrance as sharedStaggerEntrance

typealias ExpressiveMotion = SharedExpressiveMotion

fun Modifier.expressiveStaggerEntrance(
    index: Int,
    stepDelayMs: Long = 40L,
    travelPx: Float = 24f,
): Modifier = sharedStaggerEntrance(index, stepDelayMs, travelPx)

@Composable
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.982f,
): Modifier = sharedPressScale(interactionSource, pressedScale)
