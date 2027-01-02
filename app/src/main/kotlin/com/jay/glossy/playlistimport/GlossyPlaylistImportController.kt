/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.playlistimport

import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.db.entities.Playlist
import com.jay.glossy.db.entities.PlaylistEntity
import com.jay.glossy.db.entities.PlaylistSongMap
import com.jay.glossy.shared.playlistimport.KmpTrackScoring
import com.jay.glossy.shared.playlistimport.PlaylistImportManager
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.models.toMediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class PreparedPlaylistBundle(
    val id: String,
    val title: String,
    val source: String,
    val tracks: List<PlaylistImportManager.CsvTrack>,
    val preResolvedSongs: Map<Int, SongItem> = emptyMap(),
)

sealed interface ImportDestination {
    data class NewLocal(val title: String) : ImportDestination
    data class NewSynced(val title: String) : ImportDestination
    data object Favorites : ImportDestination
    data class Existing(val playlist: Playlist) : ImportDestination
}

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

object GlossyPlaylistImportController {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<PlaylistImportJobState>(PlaylistImportJobState.Idle)
    val state: StateFlow<PlaylistImportJobState> = _state.asStateFlow()

    // Cross-playlist match cache so duplicate songs across playlists resolve instantaneously
    private val matchCache = ConcurrentHashMap<String, SongItem>()

    @Volatile
    private var activeJob: Job? = null

    fun setFetching(source: String, detail: String) {
        _state.value = PlaylistImportJobState.Fetching(source = source, detail = detail)
    }

    fun clearFetchingIfActive() {
        if (_state.value is PlaylistImportJobState.Fetching) {
            _state.value = PlaylistImportJobState.Idle
        }
    }

    fun setFailed(source: String, message: String) {
        _state.value = PlaylistImportJobState.Failed(source = source, message = message)
    }

    fun dismiss() {
        if (activeJob?.isActive != true) {
            _state.value = PlaylistImportJobState.Idle
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        _state.value = PlaylistImportJobState.Idle
    }

    fun startSingleImport(
        database: MusicDatabase,
        bundle: PreparedPlaylistBundle,
        destination: ImportDestination,
    ) {
        startBatchImport(
            database = database,
            bundles = listOf(bundle),
            destinationResolver = { destination },
        )
    }

    fun startBatchImport(
        database: MusicDatabase,
        bundles: List<PreparedPlaylistBundle>,
        destinationResolver: (PreparedPlaylistBundle) -> ImportDestination,
    ) {
        if (bundles.isEmpty()) return
        activeJob?.cancel()
        activeJob = appScope.launch {
            val sourceLabel = bundles.first().source
            var grandTotal = 0
            var grandMatched = 0
            val allUnmatched = mutableListOf<PlaylistImportManager.CsvTrack>()
            val lastTargetName =
                if (bundles.size == 1) {
                    destinationDisplayName(destinationResolver(bundles.first()))
                } else {
                    "${bundles.size} playlists"
                }

            try {
                bundles.forEachIndexed { batchIdx, bundle ->
                    val destination = destinationResolver(bundle)
                    val targetName = destinationDisplayName(destination)
                    val tracks = bundle.tracks
                    if (tracks.isEmpty()) return@forEachIndexed
                    grandTotal += tracks.size

                    _state.value = PlaylistImportJobState.Importing(
                        source = bundle.source,
                        targetName = targetName,
                        processed = 0,
                        total = tracks.size,
                        matched = 0,
                        currentTrack = tracks.first().title,
                        playlistIndex = batchIdx + 1,
                        playlistTotal = bundles.size,
                    )

                    val (targetPlaylistId, remoteBrowseId, startPosition) =
                        prepareDestination(database, destination)

                    val processedCounter = AtomicInteger(0)
                    val matchedCounter = AtomicInteger(0)
                    // High concurrency (10) + matchCache for 3x-5x faster imports
                    val searchSemaphore = Semaphore(10)

                    val resolved: List<Pair<Int, SongItem?>> = coroutineScope {
                        tracks.mapIndexed { index, track ->
                            async(Dispatchers.IO) {
                                val pre = bundle.preResolvedSongs[index]
                                val key = KmpTrackScoring.cacheKey(track)
                                val match = pre ?: matchCache[key] ?: searchSemaphore.withPermit {
                                    findBestYouTubeMatch(track)?.also { found ->
                                        if (key.length > 2) matchCache[key] = found
                                    }
                                }
                                val done = processedCounter.incrementAndGet()
                                val foundNow =
                                    if (match != null) matchedCounter.incrementAndGet() else matchedCounter.get()
                                // Throttle state emission slightly on huge playlists while keeping UI smooth
                                if (done == tracks.size || done % 2 == 0 || tracks.size <= 30) {
                                    _state.value = PlaylistImportJobState.Importing(
                                        source = bundle.source,
                                        targetName = targetName,
                                        processed = done,
                                        total = tracks.size,
                                        matched = foundNow,
                                        currentTrack = track.title,
                                        playlistIndex = batchIdx + 1,
                                        playlistTotal = bundles.size,
                                    )
                                }
                                index to match
                            }
                        }.awaitAll()
                    }

                    val ordered = resolved.sortedBy { it.first }
                    val matchedItems = mutableListOf<SongItem>()
                    for ((idx, songItem) in ordered) {
                        if (songItem == null) {
                            allUnmatched += tracks[idx]
                        } else {
                            matchedItems += songItem
                            grandMatched++
                        }
                    }

                    // Single atomic Room transaction instead of hundreds of individual fsyncs
                    val syncedVideoIds = mutableListOf<String>()
                    val now = LocalDateTime.now()
                    database.transaction {
                        val seenSongIds = LinkedHashSet<String>()
                        if (targetPlaylistId != null && matchedItems.isNotEmpty()) {
                            runCatching {
                                seenSongIds.addAll(
                                    playlistDuplicates(targetPlaylistId, matchedItems.map { it.id }.distinct()),
                                )
                            }
                        }
                        var nextPos = startPosition
                        for (songItem in matchedItems) {
                            val existing = getSongByIdBlocking(songItem.id)
                            if (existing == null) {
                                insert(songItem.toMediaMetadata())
                            }
                            if (destination == ImportDestination.Favorites) {
                                val current = getSongByIdBlocking(songItem.id)
                                if (current != null && !current.song.liked) {
                                    update(current.song.copy(liked = true, likedDate = now, inLibrary = current.song.inLibrary ?: now))
                                }
                                continue
                            }
                            if (targetPlaylistId == null || !seenSongIds.add(songItem.id)) continue
                            val current = getSongByIdBlocking(songItem.id) ?: continue
                            if (current.song.inLibrary == null) {
                                inLibrary(songItem.id, now)
                            }
                            insert(
                                PlaylistSongMap(
                                    playlistId = targetPlaylistId,
                                    songId = songItem.id,
                                    position = nextPos++,
                                ),
                            )
                            syncedVideoIds += songItem.id
                        }
                        if (targetPlaylistId != null) {
                            updatePlaylistLastUpdated(targetPlaylistId)
                        }
                    }

                    // Optional YouTube Music remote sync (batched with Semaphore(4))
                    if (!remoteBrowseId.isNullOrBlank() && syncedVideoIds.isNotEmpty()) {
                        val syncSem = Semaphore(4)
                        coroutineScope {
                            syncedVideoIds.map { vid ->
                                async(Dispatchers.IO) {
                                    syncSem.withPermit {
                                        runCatching { YouTube.addToPlaylist(remoteBrowseId, vid) }
                                    }
                                }
                            }.awaitAll()
                        }
                    }
                }

                _state.value = PlaylistImportJobState.Completed(
                    source = sourceLabel,
                    targetName = lastTargetName,
                    matched = grandMatched,
                    total = grandTotal,
                    unmatched = allUnmatched,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Timber.tag("GlossyImport").e(e, "Playlist import failed")
                _state.value = PlaylistImportJobState.Failed(
                    source = sourceLabel,
                    message = e.message ?: "Import failed unexpectedly",
                )
            }
        }
    }

    private fun destinationDisplayName(destination: ImportDestination): String =
        when (destination) {
            is ImportDestination.NewLocal -> destination.title
            is ImportDestination.NewSynced -> destination.title
            ImportDestination.Favorites -> "Liked Songs"
            is ImportDestination.Existing -> destination.playlist.playlist.name
        }

    private suspend fun prepareDestination(
        database: MusicDatabase,
        destination: ImportDestination,
    ): Triple<String?, String?, Int> =
        when (destination) {
            ImportDestination.Favorites -> Triple(null, null, 0)

            is ImportDestination.Existing -> {
                val existing = destination.playlist
                Triple(existing.id, existing.playlist.browseId, existing.songCount)
            }

            is ImportDestination.NewLocal -> {
                val entity = PlaylistEntity(
                    name = destination.title.trim().ifBlank { "Imported Playlist" },
                    browseId = null,
                    bookmarkedAt = LocalDateTime.now(),
                    isEditable = true,
                )
                database.query { insert(entity) }
                Triple(entity.id, null, 0)
            }

            is ImportDestination.NewSynced -> {
                val cleanTitle = destination.title.trim().ifBlank { "Imported Playlist" }
                val browseId = runCatching { YouTube.createPlaylist(cleanTitle) }.getOrNull()
                val entity = PlaylistEntity(
                    name = cleanTitle,
                    browseId = browseId,
                    bookmarkedAt = LocalDateTime.now(),
                    isEditable = true,
                )
                database.query { insert(entity) }
                Triple(entity.id, browseId, 0)
            }
        }

    private suspend fun findBestYouTubeMatch(track: PlaylistImportManager.CsvTrack): SongItem? {
        val queries = KmpTrackScoring.buildQueries(track)
        if (queries.isEmpty()) return null

        for (query in queries) {
            val candidates =
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
                    .orEmpty()
            if (candidates.isNotEmpty()) {
                return KmpTrackScoring.pickBest(track, candidates) { item ->
                    KmpTrackScoring.CandidateInfo(
                        title = item.title,
                        artists = item.artists.map { it.name },
                        durationSeconds = item.duration,
                    )
                }
            }
        }

        val videoFallback =
            YouTube.search(queries.first(), YouTube.SearchFilter.FILTER_VIDEO)
                .getOrNull()
                ?.items
                ?.filterIsInstance<SongItem>()
                .orEmpty()
        if (videoFallback.isNotEmpty()) {
            return KmpTrackScoring.pickBest(track, videoFallback) { item ->
                KmpTrackScoring.CandidateInfo(
                    title = item.title,
                    artists = item.artists.map { it.name },
                    durationSeconds = item.duration,
                )
            }
        }
        return null
    }
}
