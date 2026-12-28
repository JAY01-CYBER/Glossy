/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.lyrics.LyricsTranslationFailure
import com.jay.glossy.shared.model.LyricsEntry

sealed interface LyricsTranslationOutcome {
    data object None : LyricsTranslationOutcome
    data object Succeeded : LyricsTranslationOutcome
    data object NothingToTranslate : LyricsTranslationOutcome
    data class Failed(val failure: LyricsTranslationFailure) : LyricsTranslationOutcome
}

class LyricsTranslationControl(
    lyrics: List<LyricsEntry>,
    isTranslating: Boolean,
    outcome: LyricsTranslationOutcome = LyricsTranslationOutcome.None,
    private val settings: MetrolistLyricsSettingsState = Settings.shared,
    private val onTranslate: (enabled: Boolean, retranslate: Boolean) -> Unit,
) {
    private val hasTranslation = lyrics.any { !it.translatedTextFlow.value.isNullOrBlank() }
    private val aiReady = settings.lyricsAiTranslationEnabled && settings.hasLyricsAiCredentials
    private val shown = settings.lyricsShowTranslations
    private val failureMessage =
        (outcome as? LyricsTranslationOutcome.Failed)?.failure?.toUserMessage().takeUnless { isTranslating }

    val translating: Boolean = isTranslating
    val checked: Boolean = shown && (hasTranslation || isTranslating)
    val needsSetup: Boolean = !aiReady && !hasTranslation && !isTranslating

    private val hasAiRomanization =
        settings.lyricsAiTranslationMode == "Romanized" && lyrics.any { !it.romanizedTextFlow.value.isNullOrBlank() }
    val offersRetranslation: Boolean = aiReady && ((shown && hasTranslation) || hasAiRomanization)
    val failed: Boolean = failureMessage != null && !hasTranslation
    val retranslationFailed: Boolean = failureMessage != null && hasTranslation
    val retranslationStatus: String =
        failureMessage.takeIf { hasTranslation } ?: "Translate lyrics again with AI"

    val status: String =
        when {
            isTranslating -> "Translating lyrics with AI…"
            needsSetup -> "Set up AI translation"
            failureMessage != null && !hasTranslation -> failureMessage
            !hasTranslation && outcome is LyricsTranslationOutcome.NothingToTranslate -> "Nothing to translate"
            !hasTranslation -> "Translate with AI"
            !shown -> "Translations hidden"
            else -> "Showing translations"
        }

    fun setChecked(checked: Boolean) {
        settings.lyricsShowTranslations = checked
        when {
            !checked && translating -> onTranslate(false, false)
            checked && !hasTranslation && aiReady -> onTranslate(true, false)
        }
    }

    fun retranslate() = onTranslate(true, true)
}

@Composable
fun LyricsTranslationIcon(
    isTranslating: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    Crossfade(isTranslating, modifier, label = "lyricsTranslationIcon") { translating ->
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (translating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(size * 0.85f),
                    strokeWidth = 2.dp,
                    color = tint,
                )
            } else {
                Icon(
                    imageVector = SharedLyricsIcons.Translate,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(size),
                )
            }
        }
    }
}
