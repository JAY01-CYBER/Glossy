/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
        dampingRatio = 0.65f,
        stiffness = 540f,
    )

    val cornerSpring = spring<Dp>(
        dampingRatio = 0.68f,
        stiffness = 520f,
    )
}

fun Modifier.expressiveStaggerEntrance(
    index: Int,
    stepDelayMs: Long = 40L,
    travelPx: Float = 24f,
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
        val s = 0.97f + (0.03f * p)
        scaleX = s
        scaleY = s
    }
}

@Composable
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.982f,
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

data class ExpressiveSettingsEntry(
    val title: String,
    val description: String,
    val icon: Painter? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * Pure KMP Material 3 Expressive stacked card group matching Metrolist's segmented look,
 * enhanced with bouncy corner-radius morphing, tactile press scale, tonal lift, and bounded ripple.
 */
@Composable
fun ExpressiveSettingsCardGroup(
    title: String?,
    items: List<ExpressiveSettingsEntry>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            items.forEachIndexed { idx, entry ->
                val isFirst = idx == 0
                val isLast = idx == items.lastIndex
                ExpressiveSettingsRowCard(
                    entry = entry,
                    baseTopCorner = if (isFirst) 24.dp else 6.dp,
                    baseBottomCorner = if (isLast) 24.dp else 6.dp,
                )
            }
        }
    }
}

@Composable
private fun ExpressiveSettingsRowCard(
    entry: ExpressiveSettingsEntry,
    baseTopCorner: Dp,
    baseBottomCorner: Dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val topCorner by animateDpAsState(
        targetValue = if (pressed) 18.dp else baseTopCorner,
        animationSpec = ExpressiveMotion.cornerSpring,
        label = "m3e_top_corner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed) 18.dp else baseBottomCorner,
        animationSpec = ExpressiveMotion.cornerSpring,
        label = "m3e_bottom_corner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "m3e_container_color",
    )
    val iconBoxColor by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        },
        label = "m3e_icon_bg",
    )

    val shape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )

    Surface(
        onClick = entry.onClick,
        enabled = entry.enabled,
        shape = shape,
        color = containerColor,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.985f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            entry.icon?.let { painter ->
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconBoxColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painter,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = entry.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ExpressiveExpandableToggleCard(
    sectionTitle: String?,
    title: String,
    subtitle: String,
    icon: Painter,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    expandedContent: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 18.dp else 24.dp,
        animationSpec = ExpressiveMotion.cornerSpring,
        label = "toggle_card_corner",
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "toggle_card_bg",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (!sectionTitle.isNullOrBlank()) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            )
        }
        Surface(
            onClick = { onCheckedChange(!checked) },
            shape = RoundedCornerShape(corner),
            color = bg,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .expressivePressScale(interactionSource, pressedScale = 0.988f)
                .animateContentSize(animationSpec = ExpressiveMotion.sizeSpring),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                    )
                }
                AnimatedVisibility(
                    visible = checked,
                    enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.sizeSpring),
                    exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.sizeSpring),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = expandedContent,
                    )
                }
            }
        }
    }
}
