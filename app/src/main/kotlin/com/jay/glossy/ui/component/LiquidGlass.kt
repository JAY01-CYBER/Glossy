/**
 * Glossy Project (C) 2026
 * Liquid Glass Physics officially matching Simp Music configuration
 */
package com.jay.glossy.ui.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost

import com.kyant.backdrop.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sign
import kotlin.math.tanh

@Composable
@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
fun rememberBackdrop(color: Color = Color.Unspecified): Backdrop {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { 
        LayerBackdrop(graphicsLayer = graphicsLayer, onDraw = {}) 
    }
}

@Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
fun Modifier.layerBackdrop(backdrop: Backdrop): Modifier {
    return if (backdrop is LayerBackdrop) {
        this.then(Modifier.kyantLayerBackdrop(backdrop))
    } else {
        this
    }
}

@Composable
fun rememberGlassInteraction(): InteractiveHighlight {
    val animationScope = rememberCoroutineScope()
    return remember(animationScope) { InteractiveHighlight(animationScope) }
}

fun Modifier.drawInteractiveGlass(
    isDark: Boolean,
    backdrop: Backdrop,
    layer: GraphicsLayer?,
    luminanceAnimation: Float,
    shape: Shape,
    interaction: InteractiveHighlight?
): Modifier = composed {
    this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            val l = (luminanceAnimation * 2f - 1f).let { sign(it) * it * it }
            val press = interaction?.pressProgress ?: 0f
            
            // EXACT SIMP MUSIC FORMULA
            vibrancy()
            colorControls(brightness = 0.05f, contrast = 1f, saturation = 1.5f)
            
            val blurRadius = if (l > 0f) {
                androidx.compose.ui.util.lerp(8f.dp.toPx(), 16f.dp.toPx(), l)
            } else {
                androidx.compose.ui.util.lerp(8f.dp.toPx(), 2f.dp.toPx(), -l)
            }
            blur(blurRadius + 2f.dp.toPx() * press)
            
            lens(size.minDimension / 4f + 2f.dp.toPx() * press, size.minDimension / 2f, false)
        },
        layerBlock = {
            if (interaction != null) {
                val width = size.width
                val height = size.height
                val progress = interaction.pressProgress
                val scale = androidx.compose.ui.util.lerp(1f, 1.12f, progress) // 1.12 press scale
                
                val maxOffset = size.minDimension
                val initialDerivative = 0.05f
                val offset = interaction.offset
                
                translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)
                
                val maxDragScale = 4f.dp.toPx() / size.height
                val offsetAngle = atan2(offset.y, offset.x)
                scaleX = scale + maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension) * (width / height).fastCoerceAtMost(1f)
                scaleY = scale + maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension) * (height / width).fastCoerceAtMost(1f)
            }
        },
        onDrawSurface = {
            // Darken more as the background brightens so the glass never washes out
            val darken = androidx.compose.ui.util.lerp(0.12f, 0.5f, ((luminanceAnimation - 0.3f) / 0.5f).coerceIn(0f, 1f))
            val baseColor = if (isDark) Color.Black else Color.White
            drawRect(baseColor.copy(alpha = darken))
            
            val press = interaction?.pressProgress ?: 0f
            if (press > 0f) {
                // Simp Music Radial Glow Effect
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.18f * press),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.minDimension * 1.2f
                    ),
                    blendMode = BlendMode.Plus
                )
            }
        }
    )
    .border(0.5.dp, Color.White.copy(alpha = 0.20f), shape)
    .then(interaction?.modifier ?: Modifier)
    .then(interaction?.gestureModifier ?: Modifier)
}

fun Modifier.liquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    isInteractive: Boolean = true
): Modifier = composed {
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) { InteractiveHighlight(animationScope) }
    
    this.drawInteractiveGlass(
        isDark = true, // Force dark mode aesthetic for music players
        backdrop = backdrop,
        layer = null,
        luminanceAnimation = 0.5f, // Neutral static luminance
        shape = shape,
        interaction = if (isInteractive) interactiveHighlight else null
    )
}

/** Directional rim light: bright at the top-left, fading round the corners. */
private val SurfaceGlassHighlight =
    Highlight(
        width = 1.dp,
        blurRadius = 0.75.dp,
        alpha = 0.9f,
        style =
            HighlightStyle.Default(
                color = Color.White.copy(alpha = 0.62f),
                blendMode = BlendMode.Plus,
                angle = 45f,
                falloff = 1.1f,
            ),
    )

/** Soft contact shadow under the pane; callers with their own elevation can keep it. */
private val SurfaceGlassShadow =
    Shadow(
        radius = 12.dp,
        offset = DpOffset(0.dp, 4.dp),
        color = Color.Black.copy(alpha = 0.12f),
        alpha = 0.75f,
    )

/**
 * A static liquid-glass pane over whatever [Modifier.layerBackdrop] recorded
 * behind it. Unlike [liquidGlass] this does not install a press interaction,
 * so it can sit under a row of tabs without stealing their gestures.
 * [tint] is the body colour of the glass; keep it translucent so the refracted
 * backdrop stays visible through it.
 *
 * Blur needs a RenderEffect (Android 12), and the lens shader needs Android 13.
 * Older devices get the flat translucent [tint] instead, which matches the
 * non-glass fallback rather than leaving the bar transparent.
 */
fun Modifier.liquidGlassSurface(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color,
): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        clip(shape).background(tint)
    } else {
        drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                // Scale the lens to the pane: a tall pane wants a wide clear rim,
                // while a chip or row would warp end to end under the full values.
                // The attach pass can run before layout, when size is still
                // unspecified, so fall back to a mid-size pane for that pass.
                val measuredSide = size.minDimension
                val minSide =
                    if (measuredSide.isFinite() && measuredSide > 0f) {
                        measuredSide
                    } else {
                        200.dp.toPx()
                    }
                val refractionHeight = minOf(20.dp.toPx(), minSide * 0.36f)
                val refractionAmount = minOf(34.dp.toPx(), minSide * 0.56f)
                val blurRadius = minOf(6.dp.toPx(), minSide * 0.20f)

                vibrancy()
                colorControls(brightness = 0.04f, contrast = 1.04f, saturation = 1.35f)
                blur(blurRadius)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = refractionHeight,
                        refractionAmount = refractionAmount,
                        // Bend the backdrop towards the centre so the surface reads
                        // as a thick curved sheet instead of a flat cut-out.
                        depthEffect = true,
                        // Dispersion is seven texture taps in the rim band; save it
                        // for large panes where the spectral edge actually shows.
                        chromaticAberration = minSide >= 120.dp.toPx(),
                    )
                }
            },
            highlight = { SurfaceGlassHighlight },
            shadow = { SurfaceGlassShadow },
            onDrawSurface = {
                drawRect(tint)
                // Specular wash from the top-left: a curved pane catches light
                // across its face, not just at one edge.
                drawRect(
                    brush =
                        Brush.linearGradient(
                            colorStops =
                                arrayOf(
                                    0.0f to Color.White.copy(alpha = 0.20f),
                                    0.38f to Color.White.copy(alpha = 0.05f),
                                    0.72f to Color.Transparent,
                                ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.85f, size.height),
                        ),
                    blendMode = BlendMode.Plus,
                )
                // A faint bounce along the bottom rim finishes the glass thickness
                // without drawing a hard border over the content.
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.08f),
                                ),
                            startY = size.height * 0.74f,
                            endY = size.height,
                        ),
                    blendMode = BlendMode.Plus,
                )
            },
        )
    }

@Composable
fun LiquidGlassIconButton(
    backdrop: Backdrop,
    painter: Painter,
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .liquidGlass(backdrop, shape, isInteractive = true)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, 
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(painter, contentDescription = null, tint = Color.White)
    }
}
