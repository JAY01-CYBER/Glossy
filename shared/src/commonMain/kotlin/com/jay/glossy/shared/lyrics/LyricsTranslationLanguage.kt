package com.jay.glossy.shared.lyrics

object SharedLyricsConfig {
    var translationTargetLanguage: String = "device"
}

internal expect fun getSystemLanguage(): String

internal fun lyricsTranslationTargetLanguage(
    configuredLanguage: String = SharedLyricsConfig.translationTargetLanguage,
): String =
    if (configuredLanguage == "device" || configuredLanguage.isBlank()) {
        runCatching { getSystemLanguage() }.getOrNull().orEmpty()
    } else {
        configuredLanguage
    }

internal fun lyricsTranslationLanguageMatches(
    language: String,
    target: String,
): Boolean =
    language.isNotBlank() && target.isNotBlank() &&
        language.replace('_', '-').substringBefore('-')
            .equals(target.replace('_', '-').substringBefore('-'), ignoreCase = true)
