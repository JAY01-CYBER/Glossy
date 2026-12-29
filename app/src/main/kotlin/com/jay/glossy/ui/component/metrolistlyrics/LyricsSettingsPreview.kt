/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.jay.glossy.LocalPlayerConnection
import com.jay.glossy.R
import com.jay.glossy.constants.LyricsAnimationStyle as GlossyLyricsAnimationStyle
import com.jay.glossy.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.jay.glossy.db.entities.lyricsClockOffset
import com.jay.glossy.shared.ui.components.lyrics.LyricsSettingsPreviewContent
import com.jay.glossy.ui.screens.settings.LyricsPosition

private fun GlossyLyricsAnimationStyle.toPreviewMetrolistName(): String =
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
fun LyricsSettingsPreview(
    lyricsPosition: LyricsPosition,
    respectAgentPositioning: Boolean,
    globalOffsetMs: Int,
    clickToSeek: Boolean,
    autoScroll: Boolean,
    neutralColor: Boolean,
    animationStyle: GlossyLyricsAnimationStyle,
    textSize: Float,
    onTextSizeChange: (Float) -> Unit,
    alwaysShowBackgroundLines: Boolean,
    lineSpacing: Float,
    activeByRealTiming: Boolean,
    progressiveBlur: Boolean,
    plusLighter: Boolean,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()?.value
    val lyricsEntity = playerConnection?.currentLyrics?.collectAsStateWithLifecycle(initialValue = null)?.value
    val currentSong = playerConnection?.currentSong?.collectAsStateWithLifecycle(initialValue = null)?.value
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false
    val playbackState = playerConnection?.playbackState?.collectAsStateWithLifecycle()?.value ?: Player.STATE_IDLE
    val playbackSpeed = playerConnection?.player?.playbackParameters?.speed?.takeIf { it.isFinite() && it > 0f } ?: 1f

    val songId = mediaMetadata?.id ?: currentSong?.id
    val matchesCurrentSong = mediaMetadata == null || lyricsEntity?.id == mediaMetadata?.id
    val rawLyrics = if (matchesCurrentSong) lyricsEntity?.lyrics?.takeUnless { it == LYRICS_NOT_FOUND } else null
    val positionReader = remember(playerConnection) { { playerConnection?.player?.currentPosition ?: 0L } }

    LyricsSettingsPreviewContent(
        lyricsTextPosition = lyricsPosition.name,
        respectAgentPositioning = respectAgentPositioning,
        globalOffsetMs = globalOffsetMs,
        clickToSeek = clickToSeek,
        autoScroll = autoScroll,
        neutralColor = neutralColor,
        metrolistStyleName = animationStyle.toPreviewMetrolistName(),
        textSize = textSize,
        onTextSizeChange = onTextSizeChange,
        alwaysShowBackgroundLines = alwaysShowBackgroundLines,
        lineSpacing = lineSpacing,
        activeByRealTiming = activeByRealTiming,
        progressiveBlur = progressiveBlur,
        plusLighter = plusLighter,
        songId = songId,
        rawLyrics = rawLyrics,
        providerName = lyricsEntity?.provider,
        isPlaying = isPlaying,
        isBuffering = playbackState == Player.STATE_BUFFERING,
        playbackSpeed = playbackSpeed,
        songOffsetMs = currentSong?.song?.lyricsClockOffset ?: 0,
        positionReader = positionReader,
        onSeek = { targetMs -> playerConnection?.seekTo(targetMs) },
        noLyricsLabel = stringResource(R.string.lyrics_not_found),
        modifier = modifier,
    )
}
