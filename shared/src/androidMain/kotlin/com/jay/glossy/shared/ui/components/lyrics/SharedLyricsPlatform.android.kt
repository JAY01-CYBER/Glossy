/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader.TileMode
import android.os.Build
import android.view.Choreographer
import android.view.Display
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToLong

actual val isDesktop: Boolean = false
actual val pacesLyricsFrames: Boolean = false

actual fun ImageBitmap.finalizeMaskPixels(): ImageBitmap {
    val source = asAndroidBitmap()
    if (!source.isMutable || source.isRecycled) return this
    val config = source.config ?: return this
    val immutable =
        try {
            source.copy(config, false)
        } catch (_: OutOfMemoryError) {
            return this
        }
    if (immutable == null || immutable === source || immutable.isMutable) return this
    return immutable.asImageBitmap()
}

actual fun ImageBitmap.filteredImageShader(): Shader? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> null
        else -> BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP)
    }

actual fun supportsNativeBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun Modifier.artworkVerticalProgressiveBlur(
    topStartFraction: () -> Float,
    topEndFraction: () -> Float,
    bottomStartFraction: () -> Float,
    bottomEndFraction: () -> Float,
    maxRadius: Dp,
    enabled: Boolean,
): Modifier {
    if (!enabled) return this
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return artworkVerticalProgressiveBlurTiramisu(
            topStartFraction,
            topEndFraction,
            bottomStartFraction,
            bottomEndFraction,
            maxRadius,
        )
    }
    return this
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.artworkVerticalProgressiveBlurTiramisu(
    topStartFraction: () -> Float,
    topEndFraction: () -> Float,
    bottomStartFraction: () -> Float,
    bottomEndFraction: () -> Float,
    maxRadius: Dp,
): Modifier {
    val density = LocalDensity.current
    val shaderH = remember { runCatching { RuntimeShader(PROGRESSIVE_BLUR_VERTICAL_H_SKSL) }.getOrNull() }
    val shaderV = remember { runCatching { RuntimeShader(PROGRESSIVE_BLUR_VERTICAL_V_SKSL) }.getOrNull() }
    if (shaderH == null || shaderV == null) return this
    val effect =
        remember(shaderH, shaderV) {
            ProgressiveBlurEffect(shaderH, shaderV, "topStartY", "topEndY", "bottomStartY", "bottomEndY")
        }
    return this.graphicsLayer {
        val w = size.width
        val h = size.height
        if (w > 0f && h > 0f) {
            renderEffect =
                effect.get(
                    with(density) { maxRadius.toPx() },
                    w,
                    h,
                    h * topStartFraction(),
                    h * topEndFraction(),
                    h * bottomStartFraction(),
                    h * bottomEndFraction(),
                )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class ProgressiveBlurEffect(
    private val shaderH: RuntimeShader,
    private val shaderV: RuntimeShader,
    private vararg val edgeUniforms: String,
) {
    private val uniforms = FloatArray(3 + edgeUniforms.size) { Float.NaN }
    private var effect: ComposeRenderEffect? = null

    fun get(
        radiusPx: Float,
        width: Float,
        height: Float,
        vararg edges: Float,
    ): ComposeRenderEffect {
        val values = floatArrayOf(radiusPx, width, height, *edges)
        effect?.let { if (values.contentEquals(uniforms)) return it }
        values.copyInto(uniforms)
        for (shader in arrayOf(shaderH, shaderV)) {
            shader.setFloatUniform("blurRadius", radiusPx)
            shader.setFloatUniform("crop", 0f, 0f, width, height)
            edgeUniforms.forEachIndexed { index, name -> shader.setFloatUniform(name, edges[index]) }
        }
        return RenderEffect
            .createChainEffect(
                RenderEffect.createRuntimeShaderEffect(shaderV, "content"),
                RenderEffect.createRuntimeShaderEffect(shaderH, "content"),
            ).asComposeRenderEffect()
            .also { effect = it }
    }
}

@Composable
actual fun rememberLyricsPresentationLeadProvider(
    active: Boolean,
    continuous: Boolean,
): LyricsPresentationLeadProvider {
    val view = LocalView.current
    val visibility = LocalVisualWorkActive.current
    val provider = remember(view) { AndroidLyricsPresentationLeadProvider(view) }
    LaunchedEffect(provider, active, continuous, visibility) {
        if (!active) {
            provider.stop()
            return@LaunchedEffect
        }
        try {
            visibility.collect { shown ->
                if (shown) provider.start(continuous) else provider.stop()
            }
        } finally {
            provider.stop()
        }
    }
    return if (active) provider else ZeroLyricsPresentationLeadProvider
}

private class AndroidLyricsPresentationLeadProvider(
    private val view: View,
) : LyricsPresentationLeadProvider {
    private var smoothedFrameSpanNs = Long.MIN_VALUE
    private var sampledRefreshPeriodNs = 0L
    private var active = false
    private var continuous = false
    private val vsyncTracker =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Api33VsyncTracker() else null

    fun start(continuous: Boolean) {
        this.active = true
        this.continuous = continuous
        vsyncTracker?.start()
    }

    fun stop() {
        this.active = false
        this.continuous = false
        vsyncTracker?.stop()
    }

    override fun leadMs(frameTimeNanos: Long): Long {
        val display = view.display
        val refreshPeriodNs = refreshPeriodNanos(display)
        val halfRefreshNs = refreshPeriodNs / 2L
        if (smoothedFrameSpanNs > 0L && sampledRefreshPeriodNs != refreshPeriodNs) {
            smoothedFrameSpanNs = Long.MIN_VALUE
            if (active) vsyncTracker?.start()
        }
        val spanNs =
            if (smoothedFrameSpanNs > 0L) smoothedFrameSpanNs else fallbackPipelineNanos(display, refreshPeriodNs)
        val leadNs =
            if (frameTimeNanos > 0L) {
                val nowNs = System.nanoTime()
                var targetPresentNs = frameTimeNanos + spanNs
                if (targetPresentNs - nowNs < halfRefreshNs) {
                    val missedFrames = ((nowNs + halfRefreshNs - targetPresentNs) / refreshPeriodNs) + 1L
                    targetPresentNs += missedFrames * refreshPeriodNs
                }
                targetPresentNs - nowNs + halfRefreshNs
            } else {
                spanNs + halfRefreshNs
            }
        return (leadNs / 1_000_000L).coerceIn(0L, MAX_DISPLAY_PRESENTATION_LEAD_MS)
    }

    private fun refreshPeriodNanos(display: Display?): Long {
        val rate = display?.refreshRate?.takeIf { it.isFinite() && it >= 1f } ?: DEFAULT_REFRESH_RATE_HZ
        return (1_000_000_000.0 / rate.toDouble()).roundToLong()
    }

    private fun fallbackPipelineNanos(display: Display?, refreshPeriodNs: Long): Long {
        if (display == null) return refreshPeriodNs * 2L
        val deadlineNs = display.presentationDeadlineNanos.coerceAtLeast(0L)
        val appOffsetNs = display.appVsyncOffsetNanos.coerceIn(0L, refreshPeriodNs)
        val appFrameNs = (refreshPeriodNs - appOffsetNs).coerceAtLeast(0L)
        return (appFrameNs + deadlineNs).coerceAtLeast(refreshPeriodNs)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private inner class Api33VsyncTracker : Choreographer.VsyncCallback {
        private val choreographer = Choreographer.getInstance()

        fun start() {
            choreographer.removeVsyncCallback(this)
            choreographer.postVsyncCallback(this)
        }

        fun stop() {
            choreographer.removeVsyncCallback(this)
        }

        override fun onVsync(data: Choreographer.FrameData) {
            val frameTimeNs = data.frameTimeNanos
            val expectedPresentNs = data.preferredFrameTimeline.expectedPresentationTimeNanos
            if (expectedPresentNs > frameTimeNs) {
                val spanNs = expectedPresentNs - frameTimeNs
                val refreshPeriodNs = refreshPeriodNanos(view.display)
                smoothedFrameSpanNs =
                    if (smoothedFrameSpanNs == Long.MIN_VALUE || sampledRefreshPeriodNs != refreshPeriodNs) {
                        spanNs
                    } else {
                        smoothedFrameSpanNs + (spanNs - smoothedFrameSpanNs) / FRAME_SPAN_SMOOTHING_DIVISOR
                    }
                sampledRefreshPeriodNs = refreshPeriodNs
            }
            if (active && continuous) {
                choreographer.postVsyncCallback(this)
            }
        }
    }

    companion object {
        private const val DEFAULT_REFRESH_RATE_HZ = 60f
        private const val FRAME_SPAN_SMOOTHING_DIVISOR = 8L
    }
}

actual class LyricsLock actual constructor()

actual fun <T> withLyricsLock(
    lock: LyricsLock,
    block: () -> T,
): T = kotlin.synchronized(lock, block)
