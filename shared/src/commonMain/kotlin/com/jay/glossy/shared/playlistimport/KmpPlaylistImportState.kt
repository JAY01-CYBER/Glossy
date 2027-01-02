/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.playlistimport

data class PreparedPlaylistBundle(
    val id: String,
    val title: String,
    val source: String,
    val tracks: List<PlaylistImportManager.CsvTrack>,
)

data class AccountPlaylistChoice(
    val id: String,
    val name: String,
    val trackCount: Int,
    val imageUrl: String?,
    val isLikedSongs: Boolean = false,
)

sealed interface PlaylistImportJobState {
    data object Idle : PlaylistImportJobState

    data class Fetching(
        val source: String,
        val detail: String,
    ) : PlaylistImportJobState

    data class Importing(
        val source: String,
        val targetName: String,
        val processed: Int,
        val total: Int,
        val matched: Int,
        val currentTrack: String,
        val playlistIndex: Int = 1,
        val playlistTotal: Int = 1,
    ) : PlaylistImportJobState

    data class Completed(
        val source: String,
        val targetName: String,
        val matched: Int,
        val total: Int,
        val unmatched: List<PlaylistImportManager.CsvTrack>,
    ) : PlaylistImportJobState

    data class Failed(
        val source: String,
        val message: String,
    ) : PlaylistImportJobState
}

enum class KmpImportProvider(
    val displayName: String,
    val prompt: String,
    val fieldLabel: String,
    val urlHint: String,
    val supportsAccountLogin: Boolean,
) {
    SPOTIFY(
        displayName = "Spotify",
        prompt = "Connect your Spotify account (includes Liked Songs & private playlists) or paste a public link.",
        fieldLabel = "Paste Spotify playlist link",
        urlHint = "https://open.spotify.com/playlist/...",
        supportsAccountLogin = true,
    ),
    APPLE_MUSIC(
        displayName = "Apple Music",
        prompt = "Connect your Apple Music account for private libraries or paste a public link.",
        fieldLabel = "Paste Apple Music link",
        urlHint = "https://music.apple.com/.../playlist/...",
        supportsAccountLogin = true,
    ),
    YOUTUBE_MUSIC(
        displayName = "YouTube Music",
        prompt = "Import public playlists from YouTube or YouTube Music links.",
        fieldLabel = "Paste YouTube Music link",
        urlHint = "https://music.youtube.com/playlist?list=...",
        supportsAccountLogin = false,
    ),
    DEEZER(
        displayName = "Deezer",
        prompt = "Connect your Deezer account for private libraries or paste a public link.",
        fieldLabel = "Paste Deezer link",
        urlHint = "https://www.deezer.com/playlist/...",
        supportsAccountLogin = true,
    ),
    TIDAL(
        displayName = "Tidal",
        prompt = "Connect your Tidal account for private libraries or paste a public link.",
        fieldLabel = "Paste a Tidal link",
        urlHint = "https://tidal.com/playlist/...",
        supportsAccountLogin = true,
    ),
    AMAZON_MUSIC(
        displayName = "Amazon Music",
        prompt = "Connect your Amazon Music account for private libraries or paste a public link.",
        fieldLabel = "Paste an Amazon Music link",
        urlHint = "https://music.amazon.com/playlists/...",
        supportsAccountLogin = true,
    ),
}

fun detectKmpImportProvider(url: String): KmpImportProvider {
    val lower = url.lowercase()
    return when {
        "apple.com" in lower -> KmpImportProvider.APPLE_MUSIC
        "youtube.com" in lower || "youtu.be" in lower -> KmpImportProvider.YOUTUBE_MUSIC
        "deezer." in lower -> KmpImportProvider.DEEZER
        "tidal.com" in lower -> KmpImportProvider.TIDAL
        "amazon." in lower -> KmpImportProvider.AMAZON_MUSIC
        else -> KmpImportProvider.SPOTIFY
    }
}

private val ytListParamRegex = Regex("""[?&]list=([^&#\s]+)""")

fun extractYouTubePlaylistId(rawUrl: String): String? {
    val lower = rawUrl.lowercase()
    if ("youtube.com" !in lower && "youtu.be" !in lower) return null
    return ytListParamRegex.find(rawUrl)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
}
