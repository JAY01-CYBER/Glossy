/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader.TileMode
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import com.valentinilk.shimmer.shimmer
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.defaultShimmerTheme
import com.valentinilk.shimmer.ShimmerBounds
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.model.AgentInfo
import com.jay.glossy.shared.model.AgentType
import com.jay.glossy.shared.model.LyricsEntry
import com.jay.glossy.shared.model.LyricsTimingKind
import com.jay.glossy.shared.model.MlxDocument
import com.jay.glossy.shared.model.WordTimestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.TimeSource

internal val WHITESPACE_REGEX = Regex("\\s+")
internal const val isDesktop: Boolean = false
internal const val pacesLyricsFrames: Boolean = false

internal val playbackAnimationOrigin = TimeSource.Monotonic.markNow()

internal fun playbackAnimationDelayMillis(
    nowMillis: Long,
    intervalMillis: Long,
): Long = if (intervalMillis > 0L) intervalMillis - nowMillis.mod(intervalMillis) else 0L

private val alwaysVisibleFlow: StateFlow<Boolean> = MutableStateFlow(true)
internal val LocalVisualWorkActive = compositionLocalOf { alwaysVisibleFlow }

internal val LyricsTextSizeRange = 10f..40f

internal fun zoomedLyricsTextSize(
    size: Float,
    zoom: Float,
): Float = if (zoom.isFinite() && zoom > 0f) (size * zoom).coerceIn(LyricsTextSizeRange) else size

@Stable
internal class MetrolistLyricsSettingsState {
    var playbackSpeed by mutableFloatStateOf(1f)
    var globalLyricsOffsetMs by mutableIntStateOf(0)
    var lyricsAnimationStyle by mutableStateOf("Apple")
    var lyricsTextSize by mutableFloatStateOf(36f)
    var lyricsLineSpacing by mutableFloatStateOf(1.3f)
    var lyricsPlusLighter by mutableStateOf(true)
    var lyricsNeutralColor by mutableStateOf(false)
    var lyricsAlwaysShowBackgroundLines by mutableStateOf(false)
    var lyricsClickToSeek by mutableStateOf(true)
    var lyricsAutoScroll by mutableStateOf(true)
    var lyricsActiveByRealTiming by mutableStateOf(false)
    var lyricsProgressiveBlur by mutableStateOf(false)
    var lyricsTextPosition by mutableStateOf("CENTER")
    var respectAgentPositioning by mutableStateOf(true)
    var lyricsShowTranslations by mutableStateOf(false)
    var lyricsAiTranslationEnabled by mutableStateOf(false)
    var isLyricsRomanizationActive by mutableStateOf(false)
    var lyricsRomanizeAsMain by mutableStateOf(false)
    var lyricsShowOriginalLyrics by mutableStateOf(true)
    var lyricsSyllableRomanizationEnabled by mutableStateOf(true)
    var isLiquidBackground by mutableStateOf(false)
}

internal object Settings {
    val shared = MetrolistLyricsSettingsState()
}

internal enum class PlaybackEventKind {
    PLAYER,
}

internal object PlaybackEventLog {
    fun debug(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        details: Map<String, String> = emptyMap(),
    ) = Unit

    fun info(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        details: Map<String, String> = emptyMap(),
    ) = Unit
}

data class PlaybackSeekSource(
    val name: String,
    val details: Map<String, String> = emptyMap(),
) {
    companion object {
        val Other = PlaybackSeekSource("other")
    }
}

data class LyricsTranslationProgress(
    val lines: Set<Int> = emptySet(),
    val backgroundLines: Set<Int> = emptySet(),
    val isTranslating: Boolean = false,
)

internal const val LYRICS_SHARE_LINE_LIMIT = 5

internal fun toggleLyricsShareLine(
    selected: Set<Int>,
    index: Int,
): Set<Int> =
    when {
        index in selected -> selected - index
        selected.size < LYRICS_SHARE_LINE_LIMIT -> selected + index
        else -> selected
    }

internal fun selectedLyricsText(
    lyrics: List<LyricsEntry>,
    selected: Set<Int>,
): String =
    selected
        .sorted()
        .mapNotNull { index ->
            lyrics.getOrNull(index)?.let { entry ->
                val mainText = entry.text.takeIf { !entry.isBackground && it.isNotBlank() }
                val backgroundText =
                    listOfNotNull(
                        entry.text
                            .takeIf { entry.isBackground && it.isNotBlank() }
                            ?.trim()
                            ?.removeSurrounding("(", ")"),
                        entry.backgroundText
                            ?.takeIf(String::isNotBlank)
                            ?.trim()
                            ?.removeSurrounding("(", ")"),
                        entry.words?.backgroundText(),
                    ).distinctBy(::normalizeBackgroundText)
                        .joinToString(" ")
                        .takeIf(String::isNotBlank)
                listOfNotNull(mainText, backgroundText?.let { "($it)" }).joinToString(" ").takeIf(String::isNotBlank)
            }
        }.joinToString("\n")

internal fun lyricsPaletteTextColor(
    scheme: ColorScheme,
    lightText: Boolean,
): Color =
    if (lightText) {
        if (scheme.primaryFixed.luminance() >= scheme.onPrimaryFixed.luminance()) scheme.primaryFixed else scheme.onPrimaryFixed
    } else {
        scheme.onPrimaryFixedVariant
    }

internal object LyricsUtils {
    const val FINAL_DYNAMIC_LINE_DURATION_MS = 5_000L

    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        if (lyrics.isBlank()) return emptyList()
        return runCatching { MlxParser.parse(lyrics).lines }.getOrDefault(emptyList())
    }

    fun parseMlxDocument(lyrics: String): MlxDocument? {
        if (lyrics.isBlank()) return null
        return runCatching { MlxParser.parse(lyrics) }.getOrNull()
    }

    fun combinedLyricsOffsetMs(
        songOffsetMs: Int,
        globalOffsetMs: Int,
    ): Int = (songOffsetMs.toLong() + globalOffsetMs).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()

    fun lyricsPositionForOffset(
        playbackPositionMs: Long,
        offsetMs: Int,
    ): Long = playbackPositionMs + offsetMs

    fun lyricsSeekPositionForOffset(
        lyricPositionMs: Long,
        offsetMs: Int,
    ): Long = (lyricPositionMs - offsetMs).coerceAtLeast(0L)

    fun hasPlaybackTiming(lines: List<LyricsEntry>): Boolean = lyricsTimingKind(lines) != LyricsTimingKind.UNSYNCED

    internal const val LINE_SELECTION_LOOK_AHEAD_MS = 100L

    fun findCurrentLineIndex(
        lines: List<LyricsEntry>,
        position: Long,
    ): Int {
        for (index in lines.indices) {
            if (lines[index].time >= position + LINE_SELECTION_LOOK_AHEAD_MS) return index - 1
        }
        return lines.lastIndex
    }

    fun getLineEndTime(
        line: LyricsEntry,
        nextLine: LyricsEntry?,
        finalLineDurationMs: Long? = null,
    ): Long {
        val words = line.words
        val wordsEnd = words?.maxOfOrNull { (it.endTime * 1000).toLong() }
        return when {
            line.endTime != null || wordsEnd != null -> {
                maxOf(line.endTime ?: Long.MIN_VALUE, wordsEnd ?: Long.MIN_VALUE)
            }

            nextLine != null -> {
                nextLine.time
            }

            finalLineDurationMs != null -> {
                if (line.time > Long.MAX_VALUE - finalLineDurationMs.coerceAtLeast(0L)) {
                    Long.MAX_VALUE - 2_000L
                } else {
                    (line.time + finalLineDurationMs.coerceAtLeast(0L)).coerceAtMost(Long.MAX_VALUE - 2_000L)
                }
            }

            else -> {
                Long.MAX_VALUE
            }
        }.coerceAtMost(Long.MAX_VALUE - 2_000L)
    }

    fun textAlignment(lyricsTextPosition: String): TextAlign =
        when (lyricsTextPosition.uppercase()) {
            "LEFT" -> TextAlign.Left
            "RIGHT" -> TextAlign.Right
            else -> TextAlign.Center
        }

    fun assignLineAlignments(
        lyrics: List<LyricsEntry>,
        agents: Map<String, AgentInfo> = emptyMap(),
        respectAgentPositioning: Boolean = true,
        lyricsTextPosition: String = "CENTER",
    ): Map<Int, TextAlign> {
        val base = textAlignment(lyricsTextPosition)
        val assignments = mutableMapOf<Int, TextAlign>()
        var currentSideIsLeft = true
        var lastPersonId: String? = null
        var multipleSingers = false
        var rightCount = 0
        var totalCount = 0

        lyrics.forEachIndexed { index, line ->
            val singerId = line.agent
            var textAlign: TextAlign

            if (singerId != null) {
                val agentInfo = agents[singerId]
                val type =
                    when {
                        agentInfo?.type == AgentType.GROUP -> "group"
                        agentInfo?.type == AgentType.OTHER -> "other"
                        agentInfo != null -> "person"
                        singerId == "v1000" || singerId.startsWith("g") -> "group"
                        singerId == "v2000" || singerId.startsWith("o") -> "other"
                        else -> "person"
                    }

                textAlign =
                    when {
                        type == "group" -> TextAlign.Center
                        !respectAgentPositioning -> base
                        else -> {
                            if (lastPersonId == null) {
                                currentSideIsLeft = type != "other"
                            } else if (singerId != lastPersonId) {
                                multipleSingers = true
                                currentSideIsLeft = !currentSideIsLeft
                            }
                            lastPersonId = singerId
                            if (currentSideIsLeft) TextAlign.Start else TextAlign.End
                        }
                    }
            } else {
                textAlign = base
            }

            if (singerId != null && textAlign != TextAlign.Center) {
                totalCount++
                if (textAlign == TextAlign.End) rightCount++
            }
            assignments[index] = textAlign
        }

        if (respectAgentPositioning && totalCount > 0 && (!multipleSingers || rightCount.toFloat() / totalCount >= 0.85f)) {
            assignments.keys.forEach { idx ->
                if (lyrics[idx].agent == null) return@forEach
                assignments[idx] =
                    when (assignments[idx]) {
                        TextAlign.Start -> if (multipleSingers) TextAlign.End else base
                        TextAlign.End -> if (multipleSingers) TextAlign.Start else base
                        else -> assignments[idx]!!
                    }
            }
        }

        return assignments
    }
}

internal fun lyricsTimingKind(entries: List<LyricsEntry>): LyricsTimingKind {
    if (entries.any { entry -> entry.words.orEmpty().any { !it.isLineTimed && it.endTime > it.startTime } }) {
        return LyricsTimingKind.WORD_SYNCED
    }
    val lines = entries.filter { it.text.isNotBlank() || !it.backgroundText.isNullOrBlank() || !it.words.isNullOrEmpty() }
    val hasLineTiming =
        if (lines.size == 1) {
            lines.single().let { it.time > 0L || (it.endTime ?: 0L) > 0L }
        } else {
            lines.any { it.time != lines.first().time }
        }
    return if (hasLineTiming) LyricsTimingKind.LINE_SYNCED else LyricsTimingKind.UNSYNCED
}

internal fun ImageBitmap.finalizeMaskPixels(): ImageBitmap {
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

internal fun ImageBitmap.filteredImageShader(): Shader? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> null

        else -> BitmapShader(asAndroidBitmap(), TileMode.CLAMP, TileMode.CLAMP)
    }

internal fun supportsNativeBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

internal const val PROGRESSIVE_BLUR_VERTICAL_H_SKSL = """
uniform shader content;
uniform float blurRadius;
uniform float4 crop;
uniform float topStartY;
uniform float topEndY;
uniform float bottomStartY;
uniform float bottomEndY;

float getIntensity(float y) {
    float top = 0.0;
    if (topEndY > topStartY) {
        float f = clamp((topEndY - y) / max(topEndY - topStartY, 1.0), 0.0, 1.0);
        top = f * f * (3.0 - 2.0 * f);
    }
    float bottom = 0.0;
    if (bottomEndY > bottomStartY) {
        float f = clamp((y - bottomStartY) / max(bottomEndY - bottomStartY, 1.0), 0.0, 1.0);
        bottom = f * f * (3.0 - 2.0 * f);
    }
    return max(top, bottom);
}

float4 tapH(float2 coord, float dx, float weight) {
    return (content.eval(clamp(coord - float2(dx, 0.0), crop.xy, crop.zw)) +
        content.eval(clamp(coord + float2(dx, 0.0), crop.xy, crop.zw))) * weight;
}

float4 blurH(float2 coord, float radius) {
    if (radius <= 0.001) {
        return content.eval(coord);
    }

    float4 result = content.eval(coord);
    float s = radius * 0.1;
    result += tapH(coord, s * 1.0, 0.9659666);
    result += tapH(coord, s * 2.0, 0.8706600);
    result += tapH(coord, s * 3.0, 0.7322481);
    result += tapH(coord, s * 4.0, 0.5746368);
    result += tapH(coord, s * 5.0, 0.4207764);
    result += tapH(coord, s * 6.0, 0.2874969);
    result += tapH(coord, s * 7.0, 0.1832919);
    result += tapH(coord, s * 8.0, 0.1090364);
    result += tapH(coord, s * 9.0, 0.0605249);
    result += tapH(coord, s * 10.0, 0.0313479);

    return result * 0.10557455;
}

half4 main(float2 coord) {
    float radius = blurRadius * getIntensity(coord.y);
    return half4(blurH(coord, radius));
}
"""

internal const val PROGRESSIVE_BLUR_VERTICAL_V_SKSL = """
uniform shader content;
uniform float blurRadius;
uniform float4 crop;
uniform float topStartY;
uniform float topEndY;
uniform float bottomStartY;
uniform float bottomEndY;

float getIntensity(float y) {
    float top = 0.0;
    if (topEndY > topStartY) {
        float f = clamp((topEndY - y) / max(topEndY - topStartY, 1.0), 0.0, 1.0);
        top = f * f * (3.0 - 2.0 * f);
    }
    float bottom = 0.0;
    if (bottomEndY > bottomStartY) {
        float f = clamp((y - bottomStartY) / max(bottomEndY - bottomStartY, 1.0), 0.0, 1.0);
        bottom = f * f * (3.0 - 2.0 * f);
    }
    return max(top, bottom);
}

float4 tapV(float2 coord, float dy, float weight) {
    return (content.eval(clamp(coord - float2(0.0, dy), crop.xy, crop.zw)) +
        content.eval(clamp(coord + float2(0.0, dy), crop.xy, crop.zw))) * weight;
}

float4 blurV(float2 coord, float radius) {
    if (radius <= 0.001) {
        return content.eval(coord);
    }

    float4 result = content.eval(coord);
    float s = radius * 0.1;
    result += tapV(coord, s * 1.0, 0.9659666);
    result += tapV(coord, s * 2.0, 0.8706600);
    result += tapV(coord, s * 3.0, 0.7322481);
    result += tapV(coord, s * 4.0, 0.5746368);
    result += tapV(coord, s * 5.0, 0.4207764);
    result += tapV(coord, s * 6.0, 0.2874969);
    result += tapV(coord, s * 7.0, 0.1832919);
    result += tapV(coord, s * 8.0, 0.1090364);
    result += tapV(coord, s * 9.0, 0.0605249);
    result += tapV(coord, s * 10.0, 0.0313479);

    return result * 0.10557455;
}

half4 main(float2 coord) {
    float radius = blurRadius * getIntensity(coord.y);
    return half4(blurV(coord, radius));
}
"""

@Composable
internal fun Modifier.artworkVerticalProgressiveBlur(
    topStartFraction: () -> Float = { 0f },
    topEndFraction: () -> Float = { 0f },
    bottomStartFraction: () -> Float = { 0.55f },
    bottomEndFraction: () -> Float = { 0.70f },
    maxRadius: Dp = 56.dp,
    enabled: Boolean = true,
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

private val transparentToBlack = listOf(Color.Transparent, Color.Black)
private val blackToTransparent = listOf(Color.Black, Color.Transparent)

fun Modifier.fadingEdge(
    left: Dp? = null,
    top: Dp? = null,
    right: Dp? = null,
    bottom: Dp? = null,
    blendMode: BlendMode = BlendMode.SrcOver,
) = graphicsLayer {
    alpha = 0.99f
    this.blendMode = blendMode
}.drawWithCache {
    val topPx = top?.toPx()?.coerceAtLeast(0f)
    val topBrush =
        topPx?.takeIf { it > 0f }?.let {
            Brush.verticalGradient(colors = transparentToBlack, startY = 0f, endY = it)
        }
    val bottomPx = bottom?.toPx()?.coerceAtLeast(0f)
    val bottomBrush =
        bottomPx?.takeIf { it > 0f }?.let {
            Brush.verticalGradient(colors = blackToTransparent, startY = size.height - it, endY = size.height)
        }
    val leftBrush =
        left?.let {
            Brush.horizontalGradient(colors = blackToTransparent, startX = 0f, endX = it.toPx())
        }
    val rightBrush =
        right?.let {
            Brush.horizontalGradient(colors = transparentToBlack, startX = size.width - it.toPx(), endX = size.width)
        }
    onDrawWithContent {
        drawContent()
        if (topBrush != null && topPx != null) {
            drawRect(
                brush = topBrush,
                topLeft = Offset.Zero,
                size = Size(size.width, topPx.coerceAtMost(size.height)),
                blendMode = BlendMode.DstIn,
            )
        }
        if (bottomBrush != null && bottomPx != null) {
            val stripHeight = bottomPx.coerceAtMost(size.height)
            drawRect(
                brush = bottomBrush,
                topLeft = Offset(0f, (size.height - stripHeight).coerceAtLeast(0f)),
                size = Size(size.width, stripHeight),
                blendMode = BlendMode.DstIn,
            )
        }
        if (leftBrush != null) {
            drawRect(brush = leftBrush, blendMode = BlendMode.DstIn)
        }
        if (rightBrush != null) {
            drawRect(brush = rightBrush, blendMode = BlendMode.DstIn)
        }
    }
}

fun Modifier.fadingEdge(
    horizontal: Dp? = null,
    vertical: Dp? = null,
    blendMode: BlendMode = BlendMode.SrcOver,
) = fadingEdge(
    left = horizontal,
    right = horizontal,
    top = vertical,
    bottom = vertical,
    blendMode = blendMode,
)

@Composable
internal fun NavigationBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
internal fun ContainedLoadingIndicator(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier = modifier, strokeWidth = 3.dp)
}

@Composable
internal fun WavyCircularProgressIndicator(
    progress: () -> Float,
    animate: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    trackColor: Color = color.copy(alpha = 0.4f),
) {
    CircularProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = trackColor,
        strokeWidth = 3.5.dp,
    )
}

@Composable
internal fun DragScrollableColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        state = state,
        flingBehavior = ScrollableDefaults.flingBehavior(),
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
        horizontalAlignment = horizontalAlignment,
        userScrollEnabled = userScrollEnabled,
        content = content,
    )
}

@Composable
internal fun rememberTranslationShimmer(enabled: Boolean): State<Float>? {
    if (!enabled) return null
    val transition = rememberInfiniteTransition(label = "lyricsTranslationShimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerPhase",
    )
}

internal fun Modifier.lyricsTranslationShimmer(
    phase: State<Float>?,
    color: Color,
): Modifier =
    if (phase == null) {
        this
    } else {
        graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
            val radius = (size.width * 0.45f).coerceAtLeast(1f)
            val shimmerBrush =
                Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, color.copy(alpha = 0.18f), Color.Transparent),
                    startX = -radius,
                    endX = radius,
                )
            onDrawWithContent {
                drawContent()
                val progress = -0.5f + phase.value * 2f
                val center = size.width * progress
                translate(left = center) {
                    drawRect(
                        brush = shimmerBrush,
                        topLeft = Offset(-center, 0f),
                        size = size,
                        blendMode = BlendMode.SrcAtop,
                    )
                }
            }
        }
    }

private const val ENTRANCE_STAGGER_MS = 70L
private const val RESTING_ALPHA = 0.6f

private val LoadingShimmerTheme =
    defaultShimmerTheme.copy(
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_600, easing = LinearEasing)),
        shaderColors =
            listOf(0f, 0.16f, 0.5f, 0.84f, 1f, 0.84f, 0.5f, 0.16f, 0f).map { strength ->
                Color.White.copy(alpha = RESTING_ALPHA + (1f - RESTING_ALPHA) * strength)
            },
        shaderColorStops = null,
        shimmerWidth = 480.dp,
    )

@Composable
internal fun Modifier.loadingShimmer(): Modifier {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animate = lifecycleState == Lifecycle.State.RESUMED
    return if (animate) shimmer(rememberShimmer(ShimmerBounds.View, LoadingShimmerTheme)) else alpha(RESTING_ALPHA)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Modifier.expressiveEntrance(index: Int = 0): Modifier {
    val progress = remember { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        delay((index * ENTRANCE_STAGGER_MS).milliseconds)
        progress.animateTo(1f, spatial)
    }
    val rise = 24.dp
    return graphicsLayer {
        val value = progress.value
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * rise.toPx()
        val scale = 0.96f + 0.04f * value
        scaleX = scale
        scaleY = scale
    }
}

private val PlaceholderLineWidths = listOf(0.72f, 0.54f, 0.86f, 0.62f, 0.78f, 0.46f, 0.68f, 0.58f)

@Composable
internal fun LyricsLoadingPlaceholder(
    textColor: Color,
    textAlign: TextAlign,
    lineHeight: Dp,
    anchorTop: Dp,
    modifier: Modifier = Modifier,
) {
    val alignment =
        when (textAlign) {
            TextAlign.Left -> AbsoluteAlignment.Left
            TextAlign.Right -> AbsoluteAlignment.Right
            TextAlign.Start -> Alignment.Start
            TextAlign.End -> Alignment.End
            else -> Alignment.CenterHorizontally
        }
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) {
                    contentDescription = "Loading"
                    liveRegion = LiveRegionMode.Polite
                }.padding(top = anchorTop, start = 12.dp, end = 12.dp)
                .loadingShimmer(),
        verticalArrangement = Arrangement.spacedBy(lineHeight * 0.55f),
    ) {
        PlaceholderLineWidths.forEachIndexed { index, width ->
            Spacer(
                Modifier
                    .expressiveEntrance(index)
                    .fillMaxWidth()
                    .wrapContentWidth(alignment)
                    .fillMaxWidth(width)
                    .height(lineHeight * 0.62f)
                    .clip(CircleShape)
                    .background(textColor.copy(alpha = if (index == 0) 0.34f else 0.16f)),
            )
        }
    }
}
