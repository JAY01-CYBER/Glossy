package com.jay.glossy.shared.ui

import androidx.datastore.preferences.core.stringPreferencesKey
import com.jay.glossy.constants.ContentCountryKey
import com.jay.glossy.constants.ContentLanguageKey
import com.jay.glossy.constants.DataSyncIdKey
import com.jay.glossy.constants.InnerTubeCookieKey
import com.jay.glossy.constants.VisitorDataKey
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.shared.model.LyricsEntry
import com.jay.glossy.shared.youtube.SharedInnerTubeEngine
import com.jay.glossy.settings.GlossyDataStore
import com.metrolist.innertubex.pages.AlbumPage
import com.metrolist.innertubex.pages.ArtistPage
import com.metrolist.innertubex.pages.BrowsePage
import com.metrolist.innertubex.pages.PlaylistPage
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.albumPage
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.browsePage
import com.metrolist.innertubex.pages.charts
import com.metrolist.innertubex.pages.home
import com.metrolist.innertubex.pages.moodsAndGenres
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import kotlinx.coroutines.flow.first
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Shared data source for the multiplatform UI. It talks to YouTube Music
 * through the multiplatform InnerTube engine and keeps local library data in
 * the shared DataStore, so desktop, iOS and Android read the same keys.
 */
object SharedMusicRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val favoritesKey = stringPreferencesKey("shared_favorites_v1")
    private val recentsKey = stringPreferencesKey("shared_recents_v1")
    private const val MAX_RECENTS = 30

    suspend fun syncSession() {
        val prefs = GlossyDataStore.dataStore.data.first()
        SharedInnerTubeEngine.syncSession(
            cookie = prefs[InnerTubeCookieKey],
            visitorData = prefs[VisitorDataKey],
            dataSyncId = prefs[DataSyncIdKey],
            gl = prefs[ContentCountryKey]?.takeIf { it.isNotBlank() } ?: "US",
            hl = prefs[ContentLanguageKey]?.takeIf { it.isNotBlank() } ?: "en",
        )
    }

    suspend fun saveContentLocale(language: String, country: String) {
        GlossyDataStore.edit { prefs ->
            prefs[ContentLanguageKey] = language
            prefs[ContentCountryKey] = country
        }
    }

    suspend fun loadHome(): BrowsePage = SharedInnerTubeEngine.innerTube.home()

    suspend fun loadCharts(): BrowsePage = SharedInnerTubeEngine.innerTube.charts()

    suspend fun loadMoodsAndGenres(): BrowsePage = SharedInnerTubeEngine.innerTube.moodsAndGenres()

    suspend fun search(query: String, filter: SearchFilter?): SearchPage =
        SharedInnerTubeEngine.innerTube.searchPage(query, filter)

    suspend fun loadAlbum(browseId: String): AlbumPage =
        checkNotNull(SharedInnerTubeEngine.innerTube.albumPage(browseId)) { "Album not found" }

    suspend fun loadPlaylist(playlistId: String): PlaylistPage =
        checkNotNull(SharedInnerTubeEngine.innerTube.playlistPage(playlistId, false)) { "Playlist not found" }

    suspend fun loadArtist(channelId: String): ArtistPage =
        checkNotNull(SharedInnerTubeEngine.innerTube.artistPage(channelId)) { "Artist not found" }

    suspend fun loadBrowse(browseId: String, params: String?): BrowsePage =
        SharedInnerTubeEngine.innerTube.browsePage(browseId, params)

    suspend fun loadLyrics(item: GlossyItem): List<LyricsEntry>? {
        val raw =
            runCatching { SharedLyricsEngine.youtube.getLyrics(item.id) }.getOrNull()
                ?: runCatching {
                    SharedLyricsEngine.lrcLib.getLyrics(
                        item.title,
                        item.subtitle.orEmpty(),
                        item.durationMs.takeIf { it > 0 },
                        null,
                    )
                }.getOrNull()
                ?: return null
        val document = MlxParser.parse(raw)
        return document.lines.filter { it.text.isNotBlank() }.ifEmpty { null }
    }

    suspend fun resolveStream(item: GlossyItem): String? =
        runCatching { SharedInnerTubeEngine.extractStream(item.id)?.audioUrl }.getOrNull()

    suspend fun loadFavorites(): List<GlossyItem> =
        decodeList(GlossyDataStore.dataStore.data.first()[favoritesKey])

    suspend fun saveFavorites(items: List<GlossyItem>) {
        GlossyDataStore.edit { it[favoritesKey] = json.encodeToString(items) }
    }

    suspend fun loadRecents(): List<GlossyItem> =
        decodeList(GlossyDataStore.dataStore.data.first()[recentsKey])

    suspend fun saveRecents(items: List<GlossyItem>) {
        GlossyDataStore.edit { it[recentsKey] = json.encodeToString(items.take(MAX_RECENTS)) }
    }

    private fun decodeList(raw: String?): List<GlossyItem> =
        raw?.let { runCatching { json.decodeFromString<List<GlossyItem>>(it) }.getOrNull() }.orEmpty()
}
