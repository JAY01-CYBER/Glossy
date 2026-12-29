/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.model.AgentInfo
import com.jay.glossy.shared.model.AgentType
import com.jay.glossy.shared.model.LyricsEntry
import com.jay.glossy.shared.model.MlxDocument
import com.jay.glossy.shared.model.WordTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

private const val PREVIEW_SONG_ID = "glossy_lyrics_settings_preview"
private const val PREVIEW_DURATION_MS = 17_500L
private const val WORD_TIME_DIVISOR = 1000.0

private fun previewWord(
    text: String,
    startMs: Long,
    endMs: Long,
    hasTrailingSpace: Boolean = true,
    isBackground: Boolean = false,
): WordTimestamp =
    WordTimestamp(
        text = text,
        startTime = startMs / WORD_TIME_DIVISOR,
        endTime = endMs / WORD_TIME_DIVISOR,
        hasTrailingSpace = hasTrailingSpace,
        isBackground = isBackground,
    )

private fun buildPreviewAgents(): Map<String, AgentInfo> =
    mapOf(
        "v1" to AgentInfo(id = "v1", type = AgentType.PERSON, name = "Lead"),
        "v2" to AgentInfo(id = "v2", type = AgentType.PERSON, name = "Duet"),
    )

private fun buildPreviewLyrics(): List<LyricsEntry> =
    listOf(
        LyricsEntry(
            time = 300L,
            endTime = 3_300L,
            agent = "v1",
            text = "Feel the rhythm come alive",
            words = listOf(
                previewWord("Feel", 300L, 850L),
                previewWord("the", 850L, 1_150L),
                previewWord("rhythm", 1_150L, 1_850L),
                previewWord("come", 1_850L, 2_350L),
                previewWord("alive", 2_350L, 3_300L, hasTrailingSpace = false),
            ),
        ),
        LyricsEntry(
            time = 3_500L,
            endTime = 6_600L,
            agent = "v1",
            text = "Dancing through the neon light",
            words = listOf(
                previewWord("Dancing", 3_500L, 4_250L),
                previewWord("through", 4_250L, 4_750L),
                previewWord("the", 4_750L, 5_050L),
                previewWord("neon", 5_050L, 5_750L),
                previewWord("light", 5_750L, 6_600L, hasTrailingSpace = false),
            ),
        ),
        LyricsEntry(
            time = 5_200L,
            endTime = 6_900L,
            agent = "v2",
            isBackground = true,
            text = "(come alive, come alive)",
            words = listOf(
                previewWord("(come", 5_200L, 5_650L, isBackground = true),
                previewWord("alive,", 5_650L, 6_100L, isBackground = true),
                previewWord("come", 6_100L, 6_450L, isBackground = true),
                previewWord("alive)", 6_450L, 6_900L, hasTrailingSpace = false, isBackground = true),
            ),
        ),
        LyricsEntry(
            time = 7_100L,
            endTime = 10_300L,
            agent = "v2",
            text = "Every beat pulls us closer",
            words = listOf(
                previewWord("Every", 7_100L, 7_700L),
                previewWord("beat", 7_700L, 8_250L),
                previewWord("pulls", 8_250L, 8_850L),
                previewWord("us", 8_850L, 9_250L),
                previewWord("closer", 9_250L, 10_300L, hasTrailingSpace = false),
            ),
        ),
        LyricsEntry(
            time = 10_500L,
            endTime = 13_800L,
            agent = "v1",
            text = "Hold on to this melody tonight",
            words = listOf(
                previewWord("Hold", 10_500L, 11_000L),
                previewWord("on", 11_000L, 11_350L),
                previewWord("to", 11_350L, 11_650L),
                previewWord("this", 11_650L, 12_050L),
                previewWord("melody", 12_050L, 12_850L),
                previewWord("tonight", 12_850L, 13_800L, hasTrailingSpace = false),
            ),
        ),
        LyricsEntry(
            time = 14_000L,
            endTime = 17_100L,
            agent = "v2",
            text = "Let the music carry us away",
            words = listOf(
                previewWord("Let", 14_000L, 14_450L),
                previewWord("the", 14_450L, 14_750L),
                previewWord("music", 14_750L, 15_400L),
                previewWord("carry", 15_400L, 16_000L),
                previewWord("us", 16_000L, 16_350L),
                previewWord("away", 16_350L, 17_100L, hasTrailingSpace = false),
            ),
        ),
    )

private fun useCurrentLyricsForPreview(
    songId: String?,
    isPlaying: Boolean,
    lyrics: List<LyricsEntry>,
): Boolean = isPlaying && !songId.isNullOrBlank() && lyrics.any { it.text.isNotBlank() }


@Composable
fun LyricsSettingsPreviewContent(
    lyricsTextPosition: String,
    respectAgentPositioning: Boolean,
    globalOffsetMs: Int,
    clickToSeek: Boolean,
    autoScroll: Boolean,
    neutralColor: Boolean,
    metrolistStyleName: String,
    textSize: Float,
    onTextSizeChange: (Float) -> Unit,
    alwaysShowBackgroundLines: Boolean,
    lineSpacing: Float,
    activeByRealTiming: Boolean,
    progressiveBlur: Boolean,
    plusLighter: Boolean,
    songId: String?,
    rawLyrics: String?,
    providerName: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playbackSpeed: Float,
    songOffsetMs: Int,
    positionReader: () -> Long,
    onSeek: (Long) -> Unit,
    noLyricsLabel: String = "Lyrics not found",
    modifier: Modifier = Modifier,
) {
    SideEffect {
        Settings.shared.playbackSpeed = playbackSpeed
        Settings.shared.globalLyricsOffsetMs = globalOffsetMs
        Settings.shared.lyricsAnimationStyle = metrolistStyleName
        Settings.shared.lyricsLineSpacing = lineSpacing
        Settings.shared.lyricsPlusLighter = plusLighter
        Settings.shared.lyricsNeutralColor = neutralColor
        Settings.shared.lyricsAlwaysShowBackgroundLines = alwaysShowBackgroundLines
        Settings.shared.lyricsClickToSeek = clickToSeek
        Settings.shared.lyricsAutoScroll = autoScroll
        Settings.shared.lyricsActiveByRealTiming = activeByRealTiming
        Settings.shared.lyricsProgressiveBlur = progressiveBlur
        Settings.shared.lyricsTextPosition = lyricsTextPosition
        Settings.shared.respectAgentPositioning = respectAgentPositioning
        Settings.shared.isLiquidBackground = false
    }

    LaunchedEffect(textSize) {
        if (Settings.shared.lyricsTextSize != textSize) {
            Settings.shared.lyricsTextSize = textSize
        }
    }
    val liveTextSize = Settings.shared.lyricsTextSize
    LaunchedEffect(liveTextSize) {
        if (liveTextSize != textSize) {
            onTextSizeChange(liveTextSize)
        }
    }

    var parsedDoc by remember(songId) { mutableStateOf<MlxDocument?>(null) }

    LaunchedEffect(rawLyrics) {
        if (rawLyrics.isNullOrBlank()) {
            parsedDoc = null
            return@LaunchedEffect
        }
        parsedDoc = withContext(Dispatchers.Default) {
            runCatching { MlxParser.parse(rawLyrics) }.getOrNull()
        }
    }

    val liveLines = remember(parsedDoc) { parsedDoc?.lines.orEmpty() }
    val useCurrentLyrics = useCurrentLyricsForPreview(songId, isPlaying, liveLines)
    val positionFlow = remember(songId) { MutableStateFlow(positionReader()) }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isVisible = lifecycleState == Lifecycle.State.RESUMED

    LaunchedEffect(songId, useCurrentLyrics, isVisible) {
        if (!useCurrentLyrics || !isVisible) return@LaunchedEffect
        while (isActive) {
            positionFlow.value = positionReader()
            delay(250L)
        }
    }

    val sampleLyrics = remember { buildPreviewLyrics() }
    val sampleAgents = remember { buildPreviewAgents() }

    var previewSeekOriginMs by remember { mutableLongStateOf(sampleLyrics.first().time) }
    var previewSeekNonce by remember { mutableIntStateOf(0) }
    var previewPosition by remember { mutableLongStateOf(previewSeekOriginMs) }
    var previewPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(useCurrentLyrics, previewSeekNonce, isVisible) {
        if (useCurrentLyrics || !isVisible) {
            previewPlaying = false
            return@LaunchedEffect
        }
        var originMs = previewSeekOriginMs
        var started = TimeSource.Monotonic.markNow()
        previewPlaying = true
        try {
            while (isActive) {
                withFrameMillis {
                    val next = originMs + started.elapsedNow().inWholeMilliseconds
                    if (next >= PREVIEW_DURATION_MS) {
                        originMs = 0L
                        started = TimeSource.Monotonic.markNow()
                        previewPosition = 0L
                    } else {
                        previewPosition = next
                    }
                }
            }
        } finally {
            previewPlaying = false
        }
    }

    val providerLabel = if (useCurrentLyrics) {
        providerName?.takeIf { it.isNotBlank() && it != "Unknown" }
    } else {
        "Glossy Preview"
    }
    val providedByFormatter = remember { { provider: String -> "Lyrics provided by $provider" } }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(276.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (useCurrentLyrics) "Now Playing • $metrolistStyleName" else "Sample • $metrolistStyleName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                key(
                    autoScroll,
                    neutralColor,
                    metrolistStyleName,
                    if (useCurrentLyrics) songId else PREVIEW_SONG_ID,
                ) {
                    LyricsView(
                        noLyricsText = noLyricsLabel,
                        autoScrollText = "Sync",
                        lyricsProvidedBy = providedByFormatter,
                        lyrics = if (useCurrentLyrics) liveLines else sampleLyrics,
                        songwriters = if (useCurrentLyrics) parsedDoc?.song?.songwriters.orEmpty() else emptyList(),
                        agents = if (useCurrentLyrics) parsedDoc?.agents.orEmpty() else sampleAgents,
                        provider = providerLabel,
                        lyricsMeta = if (useCurrentLyrics) parsedDoc?.meta else null,
                        currentPosition = previewPosition,
                        currentPositionFlow = if (useCurrentLyrics) positionFlow else null,
                        positionReader = if (useCurrentLyrics) positionReader else null,
                        playbackSpeed = if (useCurrentLyrics) playbackSpeed else 1f,
                        timingOffsetMs = if (useCurrentLyrics) songOffsetMs else 0,
                        isPlaying = if (useCurrentLyrics) isPlaying else previewPlaying,
                        onSeek = { targetMs, _ ->
                            if (useCurrentLyrics) {
                                if (clickToSeek) onSeek(targetMs)
                            } else {
                                previewSeekOriginMs = targetMs.coerceIn(0L, PREVIEW_DURATION_MS)
                                previewPosition = previewSeekOriginMs
                                previewSeekNonce++
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        isLoading = false,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        songId = if (useCurrentLyrics) songId else PREVIEW_SONG_ID,
                        isBuffering = useCurrentLyrics && isBuffering,
                        isVisible = isVisible,
                        isLiquidBackground = false,
                    )
                }
            }
        }
    }
}
