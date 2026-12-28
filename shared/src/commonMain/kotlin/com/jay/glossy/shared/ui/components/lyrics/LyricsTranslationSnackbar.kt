/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.jay.glossy.shared.lyrics.LyricsTranslationFailure
import kotlinx.coroutines.flow.Flow

fun LyricsTranslationFailure.toUserMessage(): String =
    when (this) {
        LyricsTranslationFailure.DATA_POLICY -> "Blocked by provider privacy or data policy settings"
        LyricsTranslationFailure.AUTHENTICATION -> "Invalid AI API key or authentication failed"
        LyricsTranslationFailure.CREDIT_LIMIT -> "AI provider credit limit reached"
        LyricsTranslationFailure.RATE_LIMIT -> "Rate limit reached — please try again shortly"
        LyricsTranslationFailure.FREE_DAILY_LIMIT -> "Daily free model limit reached"
        LyricsTranslationFailure.FREE_MINUTE_LIMIT -> "Per-minute free model limit reached"
        LyricsTranslationFailure.MODEL_BUSY -> "Selected AI model is busy — try again soon"
        LyricsTranslationFailure.MODEL_UNAVAILABLE -> "Selected AI model is currently unavailable"
        LyricsTranslationFailure.NETWORK, LyricsTranslationFailure.TIMEOUT -> "Network error or request timed out"
        LyricsTranslationFailure.EMPTY_RESPONSE -> "AI returned an empty response"
        LyricsTranslationFailure.INVALID_RESPONSE -> "AI returned an invalid translation format"
        LyricsTranslationFailure.INCOMPLETE_RESPONSE -> "AI returned an incomplete translation"
        LyricsTranslationFailure.REQUEST_FAILED -> "AI translation failed"
    }

@Composable
fun LyricsTranslationSnackbar(
    snackbarHostState: SnackbarHostState,
    failures: Flow<LyricsTranslationFailure>,
) {
    LaunchedEffect(snackbarHostState, failures) {
        failures.collect {
            snackbarHostState.showSnackbar(it.toUserMessage(), duration = SnackbarDuration.Short)
        }
    }
}
