package com.jay.glossy.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class LyricsProvider {
    AUTO,
    USER,
    LYPRIO,
    BETTERLYRICS,
    UNISON,
    LIMUSIC,
    LRCRED,
    PAXSENIX,
    SIMPMUSIC,
    LRCLIB,
    KUGOU,
    YOUTUBESUBTITLE,
    YOUTUBE,
}
