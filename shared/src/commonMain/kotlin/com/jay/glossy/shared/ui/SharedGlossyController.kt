package com.jay.glossy.shared.ui

import com.jay.glossy.playback.PlaybackController
import com.jay.glossy.shared.model.LyricsEntry
import com.metrolist.innertubex.pages.AlbumPage
import com.metrolist.innertubex.pages.ArtistPage
import com.metrolist.innertubex.pages.BrowsePage
import com.metrolist.innertubex.pages.PlaylistPage
import com.metrolist.innertubex.pages.SearchFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LoadState<out T> {
    data object Idle : LoadState<Nothing>

    data object Loading : LoadState<Nothing>

    data class Ready<T>(val value: T) : LoadState<T>

    data class Failed(val message: String) : LoadState<Nothing>
}

data class LyricsUiState(
    val videoId: String? = null,
    val loading: Boolean = false,
    val lines: List<LyricsEntry> = emptyList(),
    val unavailable: Boolean = false,
)

/**
 * State holder for the shared Glossy UI. It owns the network loads, the local
 * library lists and the lyrics request for the track that is playing. All
 * state is exposed as [StateFlow] so every platform composes the same way.
 */
class SharedGlossyController(
    val playback: PlaybackController,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _home = MutableStateFlow<LoadState<GlossyPage>>(LoadState.Idle)
    val home: StateFlow<LoadState<GlossyPage>> = _home.asStateFlow()

    private val _detail = MutableStateFlow<LoadState<GlossyPage>>(LoadState.Idle)
    val detail: StateFlow<LoadState<GlossyPage>> = _detail.asStateFlow()

    private val _search = MutableStateFlow<LoadState<List<GlossyItem>>>(LoadState.Idle)
    val search: StateFlow<LoadState<List<GlossyItem>>> = _search.asStateFlow()

    private val _favorites = MutableStateFlow<List<GlossyItem>>(emptyList())
    val favorites: StateFlow<List<GlossyItem>> = _favorites.asStateFlow()

    private val _recents = MutableStateFlow<List<GlossyItem>>(emptyList())
    val recents: StateFlow<List<GlossyItem>> = _recents.asStateFlow()

    private val _lyrics = MutableStateFlow(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()

    private var homeJob: Job? = null
    private var detailJob: Job? = null
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var started = false
    private var lastDetailRequest: DetailRequest? = null
    private val detailCache = mutableMapOf<DetailRequest, GlossyPage>()

    fun start() {
        if (started) return
        started = true
        scope.launch {
            loadLibrary()
            refreshHome()
        }
    }

    fun refreshHome() {
        homeJob?.cancel()
        homeJob = scope.launch {
            _home.value = LoadState.Loading
            _home.value =
                load {
                    SharedMusicRepository.syncSession()
                    SharedMusicRepository.loadHome().toGlossyPage("Glossy")
                }
        }
    }

    fun openDetail(request: DetailRequest) {
        lastDetailRequest = request
        detailCache[request]?.let {
            _detail.value = LoadState.Ready(it)
            return
        }
        detailJob?.cancel()
        _detail.value = LoadState.Loading
        detailJob = scope.launch {
            val result =
                load {
                    when (request) {
                        is DetailRequest.Album -> SharedMusicRepository.loadAlbum(request.browseId).toGlossyPage()
                        is DetailRequest.Playlist -> SharedMusicRepository.loadPlaylist(request.playlistId).toGlossyPage()
                        is DetailRequest.Artist -> SharedMusicRepository.loadArtist(request.channelId).toGlossyPage()
                        is DetailRequest.Browse ->
                            SharedMusicRepository.loadBrowse(request.browseId, request.params)
                                .toGlossyPage(request.title)

                        is DetailRequest.Charts ->
                            SharedMusicRepository.loadCharts().toGlossyPage(request.title)

                        DetailRequest.Moods ->
                            SharedMusicRepository.loadMoodsAndGenres().toGlossyPage("Moods & genres")
                    }
                }
            if (result is LoadState.Ready) {
                detailCache[request] = result.value
            }
            _detail.value = result
        }
    }

    fun retryDetail() {
        val request = lastDetailRequest ?: return
        detailCache.remove(request)
        openDetail(request)
    }

    fun applyContentLocale(language: String, country: String) {
        scope.launch {
            val _ = runCatching { SharedMusicRepository.saveContentLocale(language, country) }
            refreshHome()
        }
    }

    fun search(query: String, filter: SearchFilter?) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _search.value = LoadState.Idle
            return
        }
        _search.value = LoadState.Loading
        searchJob = scope.launch {
            _search.value =
                load {
                    SharedMusicRepository.search(trimmed, filter)
                        .items
                        .mapNotNull { it.toGlossyItem() }
                }
        }
    }

    private fun loadLibrary() {
        scope.launch {
            _favorites.value = runCatching { SharedMusicRepository.loadFavorites() }.getOrDefault(emptyList())
            _recents.value = runCatching { SharedMusicRepository.loadRecents() }.getOrDefault(emptyList())
        }
    }

    fun toggleFavorite(item: GlossyItem) {
        val current = _favorites.value
        val exists = current.any { it.id == item.id && it.kind == item.kind }
        val updated =
            if (exists) {
                current.filterNot { it.id == item.id && it.kind == item.kind }
            } else {
                listOf(item) + current
            }
        _favorites.value = updated
        scope.launch {
            val _ = runCatching { SharedMusicRepository.saveFavorites(updated) }
        }
    }

    fun isFavorite(item: GlossyItem): Boolean =
        _favorites.value.any { it.id == item.id && it.kind == item.kind }

    fun play(item: GlossyItem, context: List<GlossyItem> = emptyList()) {
        if (item.kind != GlossyItemKind.SONG) return
        val songs = (if (context.isEmpty()) listOf(item) else context).filter { it.kind == GlossyItemKind.SONG }
        val queue = if (songs.any { it.id == item.id }) songs else listOf(item) + songs
        val startIndex = queue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        playback.setQueue(queue.map { it.toPlaybackItem() }, startIndex, autoPlay = true)
        onTrackStarted(item)
    }

    fun playAll(items: List<GlossyItem>) {
        val songs = items.filter { it.kind == GlossyItemKind.SONG }
        if (songs.isEmpty()) return
        playback.setQueue(songs.map { it.toPlaybackItem() }, 0, autoPlay = true)
        onTrackStarted(songs.first())
    }

    private fun onTrackStarted(item: GlossyItem) {
        scope.launch {
            val updated = (listOf(item) + _recents.value.filterNot { it.id == item.id }).take(30)
            _recents.value = updated
            val _ = runCatching { SharedMusicRepository.saveRecents(updated) }
        }
        loadLyrics(item)
    }

    fun ensureLyrics(item: GlossyItem) {
        if (_lyrics.value.videoId != item.id) {
            loadLyrics(item)
        }
    }

    fun retryLyrics() {
        val current = playback.snapshot.value.current ?: return
        loadLyrics(
            GlossyItem(
                id = current.id,
                kind = GlossyItemKind.SONG,
                title = current.title,
                subtitle = current.artist,
                artworkUrl = current.artworkUrl,
                durationMs = current.durationMs,
            ),
        )
    }

    private fun loadLyrics(item: GlossyItem) {
        lyricsJob?.cancel()
        _lyrics.value = LyricsUiState(videoId = item.id, loading = true)
        lyricsJob = scope.launch {
            val lines = runCatching { SharedMusicRepository.loadLyrics(item) }.getOrNull()
            _lyrics.value =
                LyricsUiState(
                    videoId = item.id,
                    loading = false,
                    lines = lines.orEmpty(),
                    unavailable = lines.isNullOrEmpty(),
                )
        }
    }

    fun close() {
        scope.cancel()
    }

    private suspend fun <T> load(block: suspend () -> T): LoadState<T> =
        try {
            LoadState.Ready(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            LoadState.Failed(t.message?.takeIf { it.isNotBlank() } ?: t.toString())
        }
}

private fun BrowsePage.toGlossyPage(titleFallback: String): GlossyPage =
    GlossyPage(
        title = title.orNullIfBlank() ?: titleFallback,
        chips = chips.mapNotNull { it.toGlossyItem() },
        sections = sections.mapNotNull { it.toGlossySection() },
    )

private fun AlbumPage.toGlossyPage(): GlossyPage =
    GlossyPage(
        title = album.title,
        subtitle = album.toGlossyItem()?.subtitle,
        artworkUrl = album.thumbnail.orNullIfBlank(),
        songs = songs.mapNotNull { it.toGlossyItem() },
        sections = sections.mapNotNull { it.toGlossySection() },
    )

private fun PlaylistPage.toGlossyPage(): GlossyPage =
    GlossyPage(
        title = playlist.title,
        subtitle = playlist.author?.name?.takeIf { it.isNotBlank() }
            ?: playlist.subtitle.orNullIfBlank(),
        artworkUrl = playlist.thumbnail.orNullIfBlank(),
        songs = items.items.mapNotNull { it.toGlossyItem() },
        sections = sections.mapNotNull { it.toGlossySection() },
    )

private fun ArtistPage.toGlossyPage(): GlossyPage =
    GlossyPage(
        title = artist.title,
        subtitle = subscriberCountText.orNullIfBlank()
            ?: description.orNullIfBlank(),
        artworkUrl = artist.thumbnail.orNullIfBlank(),
        sections = sections.mapNotNull { it.toGlossySection() },
    )
