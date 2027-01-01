/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import com.jay.glossy.R

import android.content.Context
import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.db.entities.LyricsEntity
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.api.DeepLService
import com.jay.glossy.api.MistralService
import com.jay.glossy.api.OpenRouterService
import com.jay.glossy.api.OpenRouterStreamingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * A helper class that provides AI-powered translation for lyrics.
 */
import com.jay.glossy.shared.lyrics.LyricsTranslationClient

import com.jay.glossy.shared.lyrics.LyricsTranslationFailure
import com.jay.glossy.shared.ui.components.lyrics.toUserMessage

import com.jay.glossy.shared.lyrics.lyricsTranslationFailure

import kotlinx.coroutines.CancellationException

import kotlinx.coroutines.flow.firstOrNull

object LyricsTranslationHelper {
    private val _failures = MutableSharedFlow<LyricsTranslationFailure>(extraBufferCapacity = 8)
    val failures: SharedFlow<LyricsTranslationFailure> = _failures.asSharedFlow()

    private fun LyricsTranslationFailure.reportAndMessage(): String {
        _failures.tryEmit(this)
        return toUserMessage()
    }

    private val _status = MutableStateFlow<TranslationStatus>(TranslationStatus.Idle)
    val status: StateFlow<TranslationStatus> = _status.asStateFlow()
    private val kmpClient = LyricsTranslationClient()
    private val _lastFailure = MutableStateFlow<LyricsTranslationFailure?>(null)
    val lastFailure: StateFlow<LyricsTranslationFailure?> = _lastFailure.asStateFlow()

    private val _hasActiveTranslations = MutableStateFlow(false)
    val hasActiveTranslations: StateFlow<Boolean> = _hasActiveTranslations.asStateFlow()

    private val _translationSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val translationSaved: SharedFlow<Unit> = _translationSaved.asSharedFlow()

    private val _manualTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val manualTrigger: SharedFlow<Unit> = _manualTrigger.asSharedFlow()

    private val _clearTranslationsTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val clearTranslationsTrigger: SharedFlow<Unit> = _clearTranslationsTrigger.asSharedFlow()

    private var translationJob: kotlinx.coroutines.Job? = null
    private var isCompositionActive = true

    // Cache translations in memory to avoid redundant API calls during a session
    private val translationCache = ConcurrentHashMap<String, List<String>>()

    // Map of language codes to full names for better AI understanding
    private val LanguageCodeToName = mapOf(
        "en" to "English",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "ru" to "Russian",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "ar" to "Arabic",
        "hi" to "Hindi",
        "bn" to "Bengali",
        "pa" to "Punjabi",
        "tr" to "Turkish",
        "vi" to "Vietnamese",
        "th" to "Thai",
        "id" to "Indonesian",
        "pl" to "Polish",
        "nl" to "Dutch",
        "sv" to "Swedish",
        "uk" to "Ukrainian",
        "tl" to "Tagalog",
        "ms" to "Malay",
        "ta" to "Tamil",
        "te" to "Telugu",
        "kn" to "Kannada",
        "ml" to "Malayalam",
        "gu" to "Gujarati",
        "ur" to "Urdu",
        "fa" to "Persian",
        "am" to "Amharic",
        "sw" to "Swahili"
    )

    // Map of language codes to script types for romanisation
    private val LanguageToScript = mapOf(
        "zh" to "Chinese",
        "ja" to "Japanese",
        "ko" to "Korean",
        "ar" to "Arabic",
        "hi" to "Devanagari",
        "bn" to "Bengali",
        "pa" to "Gurmukhi",
        "ur" to "Arabic",
        "fa" to "Persian",
        "te" to "Telugu",
        "ta" to "Tamil",
        "kn" to "Kannada",
        "ml" to "Malayalam",
        "gu" to "Gujarati"
    )

    fun setCompositionActive(active: Boolean) {
        isCompositionActive = active
    }

    fun triggerManualTranslation() {
        _manualTrigger.tryEmit(Unit)
    }

    fun triggerClearTranslations() {
        _clearTranslationsTrigger.tryEmit(Unit)
        _hasActiveTranslations.value = false
    }

    fun clearTranslations(lyrics: LyricsEntity): LyricsEntity {
        return lyrics.copy(
            translatedLyrics = "",
            translationLanguage = "",
            translationMode = ""
        )
    }

    fun cancelTranslation() {
        translationJob?.cancel()
        if (_status.value is TranslationStatus.Translating) {
            _status.value = TranslationStatus.Idle
        }
    }

    private fun getCacheKey(text: String, mode: String, targetLanguage: String): String {
        return "${text.hashCode()}_${mode}_${targetLanguage}"
    }

    /**
     * Attempts to parse partial translation content from the AI.
     * This allows updating the UI progressively during streaming.
     */
    private fun tryParsePartialTranslation(content: String, expectedLines: Int): List<String> {
        // AI usually returns lines separated by newlines or numbered lists
        val lines = content.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            // Remove common AI formatting like "1. ", "Line 1: ", etc.
            .map { line ->
                line.replace(Regex("^\\d+\\.\\s*"), "")
                    .replace(Regex("^Line\\s+\\d+:\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("^-\\s*"), "")
            }
        
        return lines
    }

    fun loadTranslationsFromDatabase(
        lyrics: List<LyricsEntry>,
        lyricsEntity: LyricsEntity?,
        targetLanguage: String,
        mode: String
    ) {
        if (lyricsEntity == null || lyricsEntity.translatedLyrics.isNullOrBlank()) {
            _hasActiveTranslations.value = false
            lyrics.forEach { it.translatedTextFlow.value = null }
            return
        }
        
        // Only load if language and mode match
        if (lyricsEntity.translationLanguage != targetLanguage || lyricsEntity.translationMode != mode) {
            _hasActiveTranslations.value = false
            lyrics.forEach { it.translatedTextFlow.value = null }
            return
        }
        
        val translatedLines = lyricsEntity.translatedLyrics.split("\n")
        val nonEmptyEntries = lyrics.filter { it.text.isNotBlank() }
        
        if (translatedLines.size >= nonEmptyEntries.size) {
            var transIndex = 0
            lyrics.forEach { entry ->
                if (entry.text.isNotBlank() && transIndex < translatedLines.size) {
                    entry.translatedTextFlow.value = translatedLines[transIndex]
                    transIndex++
                }
            }
            
            // Also cache them
            val fullText = nonEmptyEntries.joinToString("\n") { it.text }
            val cacheKey = getCacheKey(fullText, mode, targetLanguage)
            translationCache[cacheKey] = translatedLines
            _hasActiveTranslations.value = true
        }
    }

    fun translateLyrics(
        lyrics: List<LyricsEntry>,
        targetLanguage: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: String,
        scope: CoroutineScope,
        context: Context,
        provider: String = "OpenRouter",
        deeplApiKey: String = "",
        deeplFormality: String = "default",
        useStreaming: Boolean = true,
        songId: String = "",
        database: MusicDatabase? = null,
        systemPrompt: String = "",
        translationMode: String = "translate",
    ) {
        translationJob?.cancel()
        _lastFailure.value = null
        _status.value = TranslationStatus.Translating

        lyrics.forEach { it.translatedTextFlow.value = null }

        translationJob =
            scope.launch(Dispatchers.IO) {
                try {
                    val effectiveMode =
                        when (translationMode) {
                            "romanise_only" -> "Romanized"
                            else -> mode
                        }
                    val lines = lyrics.map { it.text }
                    val result =
                        kmpClient.translateLyricsLines(
                            lines = lines,
                            provider = provider,
                            targetLanguage = targetLanguage,
                            mode = effectiveMode,
                            apiKey = apiKey,
                            baseUrl = baseUrl,
                            model = model,
                            systemPrompt = systemPrompt,
                            deepLApiKey = deeplApiKey,
                            deepLFormality = deeplFormality,
                        ).getOrThrow()

                    val outputLines = result.translatedLines ?: result.romanizedLines ?: emptyList()
                    lyrics.forEachIndexed { index, entry ->
                        val translated = outputLines.getOrNull(index)?.takeIf { it.isNotBlank() }
                        entry.translatedTextFlow.value = translated
                    }

                    val hasAny = outputLines.any { it.isNotBlank() }
                    _hasActiveTranslations.value = hasAny

                    if (hasAny && songId.isNotBlank() && database != null) {
                        val existing = database.lyrics(songId).firstOrNull()
                        if (existing != null) {
                            database.query {
                                upsert(existing.copy(translatedLyrics = outputLines.joinToString("\n")))
                            }
                        }
                    }

                    _lastFailure.value = null
                    _status.value = TranslationStatus.Success
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val failure = e.lyricsTranslationFailure()
                    _lastFailure.value = failure
                    _status.value = TranslationStatus.Error(failure.reportAndMessage())
                }
            }
    }

    /**
     * Applies the translation mode to the translated lines.
     * Modes: "translate", "translate_and_romanise", "romanise_only"
     */
    private fun applyTranslationMode(
        translatedLines: List<String>,
        targetLanguage: String,
        mode: String,
        originalLines: List<String>
    ): List<String> {
        return when (mode) {
            "translate_and_romanise" -> {
                // First translate, then romanise non-Latin scripts
                var result = translatedLines
                if (LanguageToScript.containsKey(targetLanguage) && targetLanguage !in listOf("en", "fr", "de", "es", "it", "pt", "ru")) {
                    // Apply romanisation to non-Latin script languages
                    result = result.map { line ->
                        romaniseLine(line, targetLanguage)
                    }
                }
                result
            }
            "romanise_only" -> {
                // Only romanise, no translation
                originalLines.map { line ->
                    romaniseLine(line, targetLanguage)
                }
            }
            else -> {
                // "translate" mode - just use translated lines as-is
                translatedLines
            }
        }
    }

    /**
     * Romanises a single line of lyrics from the target language to Latin script.
     * Handles common non-Latin scripts: Chinese, Japanese, Korean, Arabic, Indian scripts, etc.
     */
    private fun romaniseLine(line: String, targetLanguage: String): String {
        if (line.isBlank()) return line

        return when (targetLanguage) {
            "zh", "zh-CN", "zh-TW" -> {
                // Chinese pinyin romanisation
                // Simplified approach: extract characters and provide pinyin approximation
                // In production, would use a proper pinyin library
                latiniseChinese(line)
            }
            "ja" -> {
                // Japanese to Romaji
                latiniseJapanese(line)
            }
            "ko" -> {
                // Korean to Romaja
                latiniseKorean(line)
            }
            "ar" -> {
                // Arabic to Latin transliteration
                arabicToLatin(line)
            }
            "hi", "bn", "pa", "te", "ta", "kn", "ml", "gu" -> {
                // Indian scripts to Latin transliteration
                indianScriptToLatin(line, targetLanguage)
            }
            "fa" -> {
                // Persian to Latin
                persianToLatin(line)
            }
            "tl" -> {
                // Tagalog to Latin
                tagalogToLatin(line)
            }
            "ms" -> {
                // Malay to Latin (already mostly Latin, but handle special chars)
                malayToLatin(line)
            }
            else -> {
                // Default: return as-is if no romanisation rule
                line
            }
        }
    }

    /**
     * Simple Latinisation for Chinese characters - extracts pinyin approximation.
     */
    private fun latiniseChinese(text: String): String {
        // Placeholder: in a real implementation, use a pinyin library
        // This would convert Chinese characters to pinyin with tone marks
        return text.replace(Regex("\\[.*?\\]"), "").replace(Regex("\\{.*?\\}"), "")
    }

    /**
     * Latinisation for Japanese - converts kana to romaji.
     */
    private fun latiniseJapanese(text: String): String {
        // Placeholder: convert kana to romaji
        return text
    }

    /**
     * Latinisation for Korean - converts hangul to romaja.
     */
    private fun latiniseKorean(text: String): String {
        // Placeholder: convert hangul to romaja
        return text
    }

    /**
     * Arabic to Latin transliteration.
     */
    private fun arabicToLatin(text: String): String {
        // Placeholder: basic transliteration
        return text
    }

    /**
     * Indian scripts (Devanagari, Bengali, Gurmukhi, etc.) to Latin transliteration.
     */
    private fun indianScriptToLatin(text: String, script: String): String {
        // Placeholder: basic transliteration
        return when (script) {
            "hi" -> text
            "bn" -> text
            "pa" -> text
            "te" -> text
            "ta" -> text
            "kn" -> text
            "ml" -> text
            "gu" -> text
            else -> text
        }
    }

    /**
     * Persian (Farsi) to Latin transliteration.
     */
    private fun persianToLatin(text: String): String {
        // Placeholder: basic transliteration
        return text
    }

    /**
     * Tagalog to Latin transliteration.
     */
    private fun tagalogToLatin(text: String): String {
        // Placeholder: basic transliteration
        return text
    }

    /**
     * Malay to Latin transliteration.
     */
    private fun malayToLatin(text: String): String {
        // Placeholder: basic transliteration
        return text
    }

    sealed class TranslationStatus {
        data object Idle : TranslationStatus()
        data object Translating : TranslationStatus()
        data object Success : TranslationStatus()
        data class Error(val message: String) : TranslationStatus()
    }
}
