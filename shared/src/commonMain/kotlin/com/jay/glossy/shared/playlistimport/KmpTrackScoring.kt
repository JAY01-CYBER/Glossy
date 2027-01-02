/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.playlistimport

import kotlin.math.abs

/**
 * Pure KMP track search query builder, cache key generator, and candidate scorer.
 */
object KmpTrackScoring {
    private val decorationRegex =
        Regex(
            """\s*[\(\[](?:feat\.?|ft\.?|featuring|official|remaster(?:ed)?|deluxe|version|audio|video|explicit|clean)[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE,
        )
    private val trailingDashRegex =
        Regex("""\s+-\s+(?:remaster(?:ed)?|single|radio|album|deluxe|bonus).*$""", RegexOption.IGNORE_CASE)
    private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
    private val artistSplitRegex = Regex("""\s*(?:,|;|&|\bfeat\.?\b|\bft\.?\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
    private val unwantedTokens = listOf("karaoke", "instrumental", "slowed", "reverb", "nightcore", "8d", "cover", "live")

    data class CandidateInfo(
        val title: String,
        val artists: List<String>,
        val durationSeconds: Int?,
    )

    fun cacheKey(track: PlaylistImportManager.CsvTrack): String {
        val t = normalize(stripDecorations(track.title))
        val a = normalize(primaryArtist(track.artist))
        return "$t||$a"
    }

    fun buildQueries(track: PlaylistImportManager.CsvTrack): List<String> {
        val rawTitle = track.title.trim()
        if (rawTitle.isBlank()) return emptyList()
        val rawArtist = track.artist.trim()
        val firstArtist = primaryArtist(rawArtist)
        val stripped = stripDecorations(rawTitle).ifBlank { rawTitle }

        return buildList {
            if (firstArtist.isNotBlank()) add("$stripped $firstArtist")
            if (rawArtist.isNotBlank() && "$rawTitle $rawArtist" != "$stripped $firstArtist") {
                add("$rawTitle $rawArtist")
            }
            add(stripped)
        }.distinct()
    }

    fun <T> pickBest(
        track: PlaylistImportManager.CsvTrack,
        candidates: List<T>,
        infoOf: (T) -> CandidateInfo,
    ): T {
        val normTitle = normalize(stripDecorations(track.title))
        val normArtists = track.artist
            .split(artistSplitRegex)
            .map { normalize(it) }
            .filter { it.length >= 2 }
        val targetDuration = track.durationSeconds?.toInt()
        val targetLower = track.title.lowercase()

        var best = candidates.first()
        var bestScore = Int.MIN_VALUE

        candidates.take(8).forEachIndexed { rank, item ->
            val info = infoOf(item)
            var score = (8 - rank) * 3
            val candTitle = normalize(stripDecorations(info.title))
            val candLower = info.title.lowercase()
            val candArtists = info.artists.joinToString(" ") { normalize(it) }

            when {
                candTitle == normTitle -> score += 72
                normTitle.isNotEmpty() && (candTitle.contains(normTitle) || normTitle.contains(candTitle)) -> score += 42
            }

            if (normArtists.isNotEmpty()) {
                val hits = normArtists.count { a -> candArtists.contains(a) || candTitle.contains(a) }
                score += hits * 30
            }

            val candDuration = info.durationSeconds
            if (targetDuration != null && targetDuration > 0 && candDuration != null && candDuration > 0) {
                val diff = abs(candDuration - targetDuration)
                score += when {
                    diff <= 4 -> 26
                    diff <= 10 -> 12
                    diff >= 35 -> -22
                    else -> 0
                }
            }

            for (bad in unwantedTokens) {
                if (bad in candLower && bad !in targetLower) {
                    score -= 36
                }
            }

            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        return best
    }

    fun stripDecorations(text: String): String =
        text.replace(decorationRegex, "").replace(trailingDashRegex, "").trim()

    fun primaryArtist(artist: String): String =
        artist.split(artistSplitRegex).firstOrNull()?.trim().orEmpty()

    fun normalize(text: String): String =
        text.lowercase().replace(nonWordRegex, " ").trim()
}
