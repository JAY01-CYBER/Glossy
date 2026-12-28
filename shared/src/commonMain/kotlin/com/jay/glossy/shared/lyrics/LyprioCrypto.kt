/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.lyrics

import com.jay.glossy.shared.model.LyricsEntry
import com.jay.glossy.shared.model.LyricsTimingKind

internal expect fun lyprioHmacSha256(
    key: ByteArray,
    data: ByteArray,
): ByteArray

internal expect fun lyprioCurrentEpochMillis(): Long

private val HTTP_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|/|;|\bx\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
private val NON_WORD_REGEX = Regex("""[^\p{L}\p{N}]+""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")

internal fun parseRetryAfter(value: String?): Long? {
    val text = value?.trim().orEmpty()
    text.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1_000L }
    val parts = text.split(' ')
    if (parts.size != 6 || parts[5] != "GMT") return null
    val month = HTTP_MONTHS.indexOf(parts[2]).takeIf { it >= 0 }?.plus(1) ?: return null
    val day = parts[1].toIntOrNull() ?: return null
    val year = parts[3].toIntOrNull() ?: return null
    val time = parts[4].split(':').map { it.toIntOrNull() ?: return null }
    if (time.size != 3) return null
    val epochDays = civilToEpochDays(year, month, day)
    val targetMs = (((epochDays * 24L + time[0]) * 60L + time[1]) * 60L + time[2]) * 1_000L
    return (targetMs - lyprioCurrentEpochMillis()).coerceAtLeast(0L)
}

private fun civilToEpochDays(
    year: Int,
    month: Int,
    day: Int,
): Long {
    val y = (year - if (month <= 2) 1 else 0).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val m = month.toLong()
    val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}

internal fun lyprioTimingKind(entries: List<LyricsEntry>): LyricsTimingKind =
    when {
        entries.any { !it.words.isNullOrEmpty() } -> LyricsTimingKind.WORD_SYNCED
        entries.any { it.time > 0L || (it.endTime != null && it.endTime > 0L) } -> LyricsTimingKind.LINE_SYNCED
        else -> LyricsTimingKind.UNSYNCED
    }

private fun normalizeArtistName(name: String): String =
    name
        .lowercase()
        .replace(NON_WORD_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

internal fun lyprioArtistsMatch(
    expected: String,
    actual: String,
): Boolean {
    val expNorm = normalizeArtistName(expected)
    val actNorm = normalizeArtistName(actual)
    if (expNorm.isBlank() || actNorm.isBlank()) return true
    if (expNorm == actNorm || expNorm in actNorm || actNorm in expNorm) return true
    val expTokens = expected.split(ARTIST_SPLIT_REGEX).map(::normalizeArtistName).filter { it.isNotBlank() }.toSet()
    val actTokens = actual.split(ARTIST_SPLIT_REGEX).map(::normalizeArtistName).filter { it.isNotBlank() }.toSet()
    if (expTokens.isEmpty() || actTokens.isEmpty()) return true
    return expTokens.any { e -> actTokens.any { a -> e == a || e in a || a in e } }
}
