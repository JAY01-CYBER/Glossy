package com.jay.glossy.shared.lyrics

import kotlinx.coroutines.CancellationException

internal inline fun <R> runCatchingCancellable(block: () -> R): Result<R> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

internal object MusicVideoMatcher {
    private val BRACKETED_DECORATOR_PATTERN =
        Regex(
            """[\(\[\{]\s*(?:official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|audio|video|mv|m/v|hd|hq|4k|1080p)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
    private val DECORATOR_PATTERN =
        Regex(
            """\b(official\s+music\s+video|official\s+video|official\s+lyric\s+video|official\s+audio|official\s+4k\s+video|official\s+hd\s+video|official\s+visualizer|official\s+visualiser|music\s+video|lyric\s+video|lyrics\s+video|full\s+video|clip\s+officiel|video\s+oficial|video\s+clip|videoclip|visualizer|visualiser|sing[- ]?along|singalong|audio\s+only|official|mv|m/v|hd|hq|4k|1080p)\b""",
            RegexOption.IGNORE_CASE,
        )

    internal fun cleanCoreTitle(title: String): String {
        val withoutBracketDecorators = title.replace(BRACKETED_DECORATOR_PATTERN, " ").trim()
        val withoutDecorators = withoutBracketDecorators.replace(DECORATOR_PATTERN, " ").trim()
        val cleaned = withoutDecorators.ifBlank { withoutBracketDecorators.ifBlank { title } }
        return normalizeTitle(cleaned)
    }

    internal fun isDisqualifiedVariant(
        trackTitle: String,
        candidateTitle: String,
    ): Boolean {
        val normTrack = normalizeTitle(trackTitle)
        val normCandidate = normalizeTitle(candidateTitle)
        for (pattern in DISQUALIFYING_VARIANT_PATTERNS) {
            if (!pattern.containsMatchIn(normTrack) && pattern.containsMatchIn(normCandidate)) return true
        }
        return false
    }

    internal fun normalizeTitle(title: String): String = title.lowercase().replace(NON_WORD_PATTERN, " ").trim()

    internal fun normalizeName(name: String): String = normalizeTitle(name)

    private val NON_WORD_PATTERN = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private val DISQUALIFYING_VARIANTS =
        listOf(
            "cover",
            "remix",
            "mashup",
            "medley",
            "karaoke",
            "instrumental",
            "tribute",
            "parody",
            "reaction",
            "tutorial",
            "piano tutorial",
            "guitar tutorial",
            "how to play",
            "lesson",
            "ai cover",
            "fan made",
            "fan-made",
            "fanmade",
            "slowed",
            "sped up",
            "sped-up",
            "speed up",
            "nightcore",
            "8d audio",
            "8d",
            "gameplay",
            "walkthrough",
            "teaser",
            "trailer",
            "behind the scenes",
            "synthesia",
        )

    private val DISQUALIFYING_VARIANT_PATTERNS =
        DISQUALIFYING_VARIANTS.map { variant ->
            val word = normalizeTitle(variant)
            Regex("""(?:\b|\s|^)${Regex.escape(word)}(?:\b|\s|$)""", RegexOption.IGNORE_CASE)
        }
}
