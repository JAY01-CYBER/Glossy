package com.jay.glossy.playback

import com.jay.glossy.db.entities.Song

object VoiceSearchMatcher {
    const val STRONG_MATCH_THRESHOLD = VoiceSearchMatcherCore.STRONG_MATCH_THRESHOLD
    const val FUZZY_THRESHOLD = VoiceSearchMatcherCore.FUZZY_THRESHOLD

    data class ScoredSong(
        val song: Song,
        val score: Double,
    )

    fun rankAll(query: String, candidates: List<Song>): List<ScoredSong> =
        VoiceSearchMatcherCore
            .scoreAll(
                query = query,
                candidates = candidates,
                title = { it.title },
                artistNames = { song -> song.artists.map { it.name } },
            ).map { (song, score) -> ScoredSong(song, score) }
            .sortedByDescending { it.score }

    fun findBest(query: String, candidates: List<Song>): Song? {
        val ranks = rankAll(query, candidates)
        return ranks.firstOrNull { it.score >= STRONG_MATCH_THRESHOLD }?.song
    }

    internal fun tokenize(text: String): Set<String> = VoiceSearchMatcherCore.tokenize(text)

    internal fun jaroWinkler(s1: String, s2: String): Double = VoiceSearchMatcherCore.jaroWinkler(s1, s2)
}
