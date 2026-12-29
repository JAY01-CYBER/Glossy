package com.jay.glossy.shared.ui.components.lyrics.words

import com.jay.glossy.shared.model.WordTimestamp

const val MIN_WORD_ANIMATION_DURATION_MS = 100L

fun lyricsWordAnimationDurationMs(durationMs: Long): Long = durationMs.coerceAtLeast(MIN_WORD_ANIMATION_DURATION_MS)

fun lyricsWordAnimationRangeMs(words: List<WordTimestamp>): LongRange? {
    if (words.isEmpty()) return null
    val startMs = words.minOf { (it.startTime * 1000).toLong() }
    val endMs =
        words.maxOf {
            val wordStartMs = (it.startTime * 1000).toLong()
            wordStartMs + lyricsWordAnimationDurationMs((it.endTime * 1000).toLong() - wordStartMs)
        }
    return startMs..endMs
}

fun lyricsWordAnimationProgress(
    positionMs: Long,
    startMs: Long,
    endMs: Long,
): Float {
    val durationMs = lyricsWordAnimationDurationMs(endMs - startMs)
    return ((positionMs - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
