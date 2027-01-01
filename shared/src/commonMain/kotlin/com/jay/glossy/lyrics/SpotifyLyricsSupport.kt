/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import androidx.datastore.preferences.core.stringPreferencesKey

/** The DataStore key the Spotify sp_dc cookie is kept under. */
val SpotifyLyricsCookieKey = stringPreferencesKey("spotify_sp_dc")

/** Bearer token and client token needed by Spotify's lyrics endpoints. */
data class SpotifyLyricsCredentials(
    val accessToken: String,
    val clientToken: String? = null,
)

/**
 * Platform bridge for the parts of Spotify lyrics that need platform services:
 * minting the web-player token and storing synced lyrics on disk.
 */
interface SpotifyLyricsSupport {
    fun warmUp()

    suspend fun credentials(): SpotifyLyricsCredentials?

    fun readCachedLyrics(cacheKey: String): String?

    fun writeCachedLyrics(cacheKey: String, lyrics: String)
}

/**
 * Holder the platform layer installs at startup. Until it is set, Spotify
 * lyrics report that they are unavailable rather than crashing.
 */
object SpotifyLyricsBridge {
    var support: SpotifyLyricsSupport? = null
}
