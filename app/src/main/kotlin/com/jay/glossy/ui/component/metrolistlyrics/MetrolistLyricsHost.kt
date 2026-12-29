/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics


import com.jay.glossy.shared.ui.components.lyrics.*
import com.jay.glossy.shared.ui.components.lyrics.words.*
import android.content.Intent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.jay.glossy.LocalPlayerConnection
import com.jay.glossy.R
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.EnableLyricsTranslationKey
import com.jay.glossy.constants.TranslateModeKey
import com.jay.glossy.constants.OpenRouterApiKey
import com.jay.glossy.constants.DeeplApiKey
import com.jay.glossy.constants.AiProviderKey
import com.jay.glossy.constants.GlobalLyricsOffsetMsKey
import com.jay.glossy.constants.LyricsActiveByRealTimingKey
import com.jay.glossy.constants.LyricsAlwaysShowBackgroundLinesKey
import com.jay.glossy.constants.LyricsAnimationStyle as GlossyLyricsAnimationStyle
import com.jay.glossy.constants.LyricsAnimationStyleKey
import com.jay.glossy.constants.LyricsClickKey
import com.jay.glossy.constants.LyricsLineSpacingKey
import com.jay.glossy.constants.LyricsNeutralColorKey
import com.jay.glossy.constants.LyricsPlusLighterKey
import com.jay.glossy.constants.LyricsProgressiveBlurKey
import com.jay.glossy.constants.LyricsRomanizeAsMainKey
import com.jay.glossy.constants.LyricsRomanizeCyrillicByLineKey
import com.jay.glossy.lyrics.LyricsUtils as GlossyLyricsUtils
import com.jay.glossy.constants.LyricsRomanizeList
import com.jay.glossy.constants.LyricsScrollKey
import com.jay.glossy.constants.LyricsShowOriginalLyricsKey
import com.jay.glossy.constants.LyricsSyllableRomanizationEnabledKey
import com.jay.glossy.constants.LyricsTextPositionKey
import com.jay.glossy.constants.LyricsTextSizeDefault
import com.jay.glossy.constants.LyricsTextSizeKey
import com.jay.glossy.constants.PlayerBackgroundStyle
import com.jay.glossy.constants.PlayerBackgroundStyleKey
import com.jay.glossy.constants.RespectAgentPositioningKey
import com.jay.glossy.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.jay.glossy.db.entities.lyricsClockOffset
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.model.MlxDocument
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.ui.screens.settings.LyricsPosition
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private fun GlossyLyricsAnimationStyle.toMetrolistName(): String =
    when (this) {
        GlossyLyricsAnimationStyle.APPLE -> "Apple"
        GlossyLyricsAnimationStyle.BRACCATO -> "Braccato"
        GlossyLyricsAnimationStyle.EXPRESSIVE,
        GlossyLyricsAnimationStyle.GLOW,
        GlossyLyricsAnimationStyle.SLIDE,
        -> "Expressive"
        GlossyLyricsAnimationStyle.SIMPLE,
        GlossyLyricsAnimationStyle.FADE,
        GlossyLyricsAnimationStyle.KARAOKE,
        -> "Simple"
        GlossyLyricsAnimationStyle.NONE -> "None"
    }

@Composable
fun MetrolistLyricsHost(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    showLyrics: Boolean,
    onUserInteract: () -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current

    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val lyricsEntity by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
    val currentSong by playerConnection.currentSong.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val playbackState by playerConnection.playbackState.collectAsStateWithLifecycle()

    // Sync Glossy DataStore preferences into Metrolist's live Settings.shared state
    val (lyricsTextPosition, _) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.CENTER)
    val (respectAgentPositioning, _) = rememberPreference(RespectAgentPositioningKey, true)
    val (globalOffsetMs, _) = rememberPreference(GlobalLyricsOffsetMsKey, 0)
    val (clickToSeek, _) = rememberPreference(LyricsClickKey, true)
    val (autoScroll, _) = rememberPreference(LyricsScrollKey, true)
    val (neutralColor, _) = rememberPreference(LyricsNeutralColorKey, false)
    val (animationStyle, _) = rememberEnumPreference(LyricsAnimationStyleKey, GlossyLyricsAnimationStyle.APPLE)
    val (textSize, onTextSizeChange) = rememberPreference(LyricsTextSizeKey, LyricsTextSizeDefault)
    val (alwaysShowBackgroundLines, _) = rememberPreference(LyricsAlwaysShowBackgroundLinesKey, false)
    val (lineSpacing, _) = rememberPreference(LyricsLineSpacingKey, 1.3f)
    val (activeByRealTiming, _) = rememberPreference(LyricsActiveByRealTimingKey, false)
    val (progressiveBlur, _) = rememberPreference(LyricsProgressiveBlurKey, false)
    val (plusLighter, _) = rememberPreference(LyricsPlusLighterKey, true)
    val (enableTranslation, _) = rememberPreference(EnableLyricsTranslationKey, false)
    val (aiProvider, _) = rememberPreference(AiProviderKey, "OpenRouter")
    val (openRouterApiKey, _) = rememberPreference(OpenRouterApiKey, "")
    val (deeplApiKey, _) = rememberPreference(DeeplApiKey, "")
    val (translateMode, _) = rememberPreference(TranslateModeKey, "Literal")
    val (romanizeList, _) = rememberPreference(LyricsRomanizeList, "")
    val (romanizeAsMain, _) = rememberPreference(LyricsRomanizeAsMainKey, false)
    val (romanizeCyrillicByLine, _) = rememberPreference(LyricsRomanizeCyrillicByLineKey, false)
    val (showOriginalLyrics, _) = rememberPreference(LyricsShowOriginalLyricsKey, true)
    val (syllableRomanization, _) = rememberPreference(LyricsSyllableRomanizationEnabledKey, true)
    val (playerBackground, _) = rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val (darkMode, _) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)

    val isSystemDark = isSystemInDarkTheme()
    val useDarkTheme = remember(darkMode, isSystemDark) {
        if (darkMode == DarkMode.AUTO) isSystemDark else darkMode == DarkMode.ON
    }
    val isArtworkBackground = playerBackground != PlayerBackgroundStyle.DEFAULT
    val baseTextColor = when {
        isArtworkBackground -> Color.White
        useDarkTheme -> MaterialTheme.colorScheme.onBackground
        else -> MaterialTheme.colorScheme.onBackground
    }

    val playbackSpeed = playerConnection.player.playbackParameters.speed.takeIf { it.isFinite() && it > 0f } ?: 1f

    // Push DataStore changes into Metrolist settings singleton
    SideEffect {
        Settings.shared.playbackSpeed = playbackSpeed
        Settings.shared.globalLyricsOffsetMs = globalOffsetMs
        Settings.shared.lyricsAnimationStyle = animationStyle.toMetrolistName()
        Settings.shared.lyricsLineSpacing = lineSpacing
        Settings.shared.lyricsPlusLighter = plusLighter
        Settings.shared.lyricsNeutralColor = neutralColor
        Settings.shared.lyricsAlwaysShowBackgroundLines = alwaysShowBackgroundLines
        Settings.shared.lyricsClickToSeek = clickToSeek
        Settings.shared.lyricsAutoScroll = autoScroll
        Settings.shared.lyricsActiveByRealTiming = activeByRealTiming
        Settings.shared.lyricsProgressiveBlur = progressiveBlur
        Settings.shared.lyricsTextPosition = lyricsTextPosition.name
        Settings.shared.respectAgentPositioning = respectAgentPositioning
        Settings.shared.lyricsShowTranslations = enableTranslation
        Settings.shared.lyricsAiTranslationEnabled = enableTranslation
        Settings.shared.hasLyricsAiCredentials = if (aiProvider == "DeepL") deeplApiKey.isNotBlank() else openRouterApiKey.isNotBlank()
        Settings.shared.lyricsAiTranslationMode = translateMode
        Settings.shared.isLyricsRomanizationActive = romanizeList.isNotBlank() && (currentSong?.song?.romanizeLyrics ?: true)
        Settings.shared.lyricsRomanizeAsMain = romanizeAsMain
        Settings.shared.lyricsShowOriginalLyrics = showOriginalLyrics
        Settings.shared.lyricsSyllableRomanizationEnabled = syllableRomanization
        Settings.shared.isLiquidBackground = isArtworkBackground
    }

    // Two-way sync for pinch-to-zoom lyrics text size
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

    // Parse raw lyrics via :shared MlxParser (handles MLX, TTML, Enhanced LRC, LRC, plain)
    val matchesCurrentSong = mediaMetadata == null || lyricsEntity?.id == mediaMetadata?.id
    val rawLyrics = if (matchesCurrentSong) lyricsEntity?.lyrics else null
    val cachedTranslated = if (matchesCurrentSong) lyricsEntity?.translatedLyrics else null
    var parsedDoc by remember(mediaMetadata?.id) { mutableStateOf<MlxDocument?>(null) }

    val enabledRomanizeLanguages = remember(romanizeList) {
        romanizeList.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
    val romanizeEnabled = enabledRomanizeLanguages.isNotEmpty() && (currentSong?.song?.romanizeLyrics ?: true)

    LaunchedEffect(rawLyrics, cachedTranslated, enableTranslation, romanizeEnabled, enabledRomanizeLanguages, romanizeCyrillicByLine) {
        if (rawLyrics.isNullOrBlank() || rawLyrics == LYRICS_NOT_FOUND) {
            parsedDoc = null
            return@LaunchedEffect
        }
        parsedDoc = withContext(Dispatchers.Default) {
            val doc = runCatching { MlxParser.parse(rawLyrics) }.getOrNull() ?: return@withContext null
            var lines = doc.lines

            if (enableTranslation && !cachedTranslated.isNullOrBlank()) {
                val transLines = cachedTranslated.lines()
                if (transLines.size == lines.size) {
                    lines = lines.mapIndexed { idx, entry ->
                        val t = transLines[idx].trim().takeIf(String::isNotBlank)
                        if (t != null && entry.translatedText.isNullOrBlank()) {
                            entry.copy(translatedText = t, isAiTranslation = true)
                        } else {
                            entry
                        }
                    }
                }
            }

            if (romanizeEnabled && lines.isNotEmpty()) {
                val fullText = lines.joinToString("\n") { it.text }
                lines = lines.map { entry ->
                    if (!entry.romanizedText.isNullOrBlank() || entry.text.isBlank()) {
                        entry
                    } else {
                        val rom = runCatching {
                            GlossyLyricsUtils.romanize(
                                text = fullText,
                                line = entry.text,
                                enabledLanguages = enabledRomanizeLanguages,
                                romanizeCyrillicByLine = romanizeCyrillicByLine,
                            )
                        }.getOrNull()
                        if (!rom.isNullOrBlank()) entry.copy(romanizedText = rom) else entry
                    }
                }
            }

            doc.copy(lines = lines)
        }
    }

    // Stable 120Hz direct ExoPlayer clock reader (1:1 with Metrolist viewModel::currentPositionMs)
    val songId = mediaMetadata?.id ?: currentSong?.id
    val latestSliderProvider by rememberUpdatedState(sliderPositionProvider)
    val latestOnUserInteract by rememberUpdatedState(onUserInteract)
    val positionReader = remember(playerConnection) {
        { latestSliderProvider() ?: playerConnection.player.currentPosition }
    }
    val positionFlow = remember(songId) {
        MutableStateFlow(positionReader())
    }

    LaunchedEffect(songId, isPlaying, showLyrics) {
        if (!showLyrics) return@LaunchedEffect
        while (isActive) {
            positionFlow.value = positionReader()
            delay(if (isPlaying) 250L else 500L)
        }
    }

    val doc = if (matchesCurrentSong) parsedDoc else null
    val isLoading =
        mediaMetadata != null && (
            !matchesCurrentSong ||
                lyricsEntity == null ||
                (doc == null && !rawLyrics.isNullOrBlank() && rawLyrics != LYRICS_NOT_FOUND)
        )
    val songOffsetMs = currentSong?.song?.lyricsClockOffset ?: 0
    val providerLabel = lyricsEntity?.provider?.takeIf { it.isNotBlank() && it != "Unknown" }
    val noLyricsLabel = stringResource(R.string.lyrics_not_found)

    val onSeekAction = remember(playerConnection) {
        { targetMs: Long, _: PlaybackSeekSource ->
            playerConnection.seekTo(targetMs)
            latestOnUserInteract()
        }
    }
    val providedByFormatter = remember { { provider: String -> "Lyrics provided by $provider" } }
    val lines = remember(doc) { doc?.lines.orEmpty() }
    val songwriters = remember(doc) { doc?.song?.songwriters.orEmpty() }
    val agents = remember(doc) { doc?.agents.orEmpty() }

    var shareSelectionText by remember(songId) { mutableStateOf<String?>(null) }
    val artworkUrl = mediaMetadata?.thumbnailUrl

    Box(modifier = modifier) {
        if (isArtworkBackground) {
            LyricsContrastScrim(
                backgroundColors = listOf(Color.Black),
                artworkUrl = artworkUrl,
                artworkScrimAlpha = 0.3f,
                isLiquid = true,
                visible = showLyrics,
                foregroundColor = baseTextColor,
            )
        }

        LyricsView(
            noLyricsText = noLyricsLabel,
            autoScrollText = "Sync",
            lyricsProvidedBy = providedByFormatter,
            lyrics = lines,
            songwriters = songwriters,
            agents = agents,
            provider = providerLabel,
            lyricsMeta = doc?.meta,
            currentPositionFlow = positionFlow,
            positionReader = positionReader,
            playbackSpeed = playbackSpeed,
            timingOffsetMs = songOffsetMs,
            isPlaying = isPlaying,
            onSeek = onSeekAction,
            modifier = Modifier.fillMaxSize(),
            isLoading = isLoading,
            onShareSelection = { selectedText ->
                shareSelectionText = selectedText
            },
            textColor = baseTextColor,
            songId = songId,
            isBuffering = playbackState == Player.STATE_BUFFERING,
            isVisible = showLyrics,
            isLiquidBackground = isArtworkBackground,
        )
    }

    shareSelectionText?.let { selectedText ->
        val shareTitle = mediaMetadata?.title.orEmpty()
        val shareArtist = mediaMetadata?.artists?.joinToString(", ") { it.name }.orEmpty()
        val shareSongId = songId.orEmpty()
        LyricsShareDialog(
            text = selectedText,
            songId = shareSongId,
            title = shareTitle,
            artist = shareArtist,
            artworkUrl = artworkUrl,
            isLocal = shareSongId.startsWith("LOCAL_"),
            onExport = { image ->
                exportLyricsImageToShareSheet(context, image, shareTitle)
            },
            onShareText = { body ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                context.startActivity(Intent.createChooser(intent, "Share lyrics"))
            },
            onDismiss = { shareSelectionText = null },
        )
    }
}
