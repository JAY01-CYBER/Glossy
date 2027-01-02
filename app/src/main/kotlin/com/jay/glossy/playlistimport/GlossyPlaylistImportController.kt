/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.playlistimport

import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.db.entities.Playlist
import com.jay.glossy.db.entities.PlaylistEntity
import com.jay.glossy.db.entities.PlaylistSongMap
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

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
                    val searchSemaphore = Semaphore(4)

                    val resolved: List<Pair<Int, SongItem?>> = coroutineScope {
                        tracks.mapIndexed { index, track ->
                            async(Dispatchers.IO) {
                                val pre = bundle.preResolvedSongs[index]
                                val match = pre ?: searchSemaphore.withPermit {
                                    findBestYouTubeMatch(track)
                                }
                                val done = processedCounter.incrementAndGet()
                                val foundNow =
                                    if (match != null) matchedCounter.incrementAndGet() else matchedCounter.get()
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
                                index to match
                            }
                        }.awaitAll()
                    }

                    val dbMutex = Mutex()
                    var nextPos = startPosition
                    val seenSongIds = LinkedHashSet<String>()
                    if (targetPlaylistId != null) {
                        val allIds = resolved.mapNotNull { it.second?.id }.distinct()
                        if (allIds.isNotEmpty()) {
                            runCatching {
                                seenSongIds.addAll(database.playlistDuplicates(targetPlaylistId, allIds))
                            }
                        }
                    }

                    for ((idx, songItem) in resolved.sortedBy { it.first }) {
                        if (songItem == null) {
                            allUnmatched += tracks[idx]
                            continue
                        }
                        grandMatched++
                        dbMutex.withLock {
                            saveMatchedSong(
                                database = database,
                                songItem = songItem,
                                destination = destination,
                                targetPlaylistId = targetPlaylistId,
                                remoteBrowseId = remoteBrowseId,
                                nextPosition = nextPos,
                                seenSongIds = seenSongIds,
                                onPositionUsed = { nextPos++ },
                            )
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

    private suspend fun saveMatchedSong(
        database: MusicDatabase,
        songItem: SongItem,
        destination: ImportDestination,
        targetPlaylistId: String?,
        remoteBrowseId: String?,
        nextPosition: Int,
        seenSongIds: MutableSet<String>,
        onPositionUsed: () -> Unit,
    ) {
        try {
            val media = songItem.toMediaMetadata()
            val existing = database.getSongByIdBlocking(songItem.id)
            if (existing == null) {
                database.insert(media)
            }

            if (destination == ImportDestination.Favorites) {
                val current = database.getSongByIdBlocking(songItem.id)
                if (current != null && !current.song.liked) {
                    database.query { update(current.song.toggleLike()) }
                }
                return
            }

            if (targetPlaylistId == null) return
            if (!seenSongIds.add(songItem.id)) return

            val current = database.getSongByIdBlocking(songItem.id) ?: return
            if (current.song.inLibrary == null) {
                database.query { inLibrary(songItem.id, LocalDateTime.now()) }
            }
            database.query {
                insert(
                    PlaylistSongMap(
                        playlistId = targetPlaylistId,
                        songId = songItem.id,
                        position = nextPosition,
                    ),
                )
                updatePlaylistLastUpdated(targetPlaylistId)
            }
            onPositionUsed()

            if (!remoteBrowseId.isNullOrBlank()) {
                runCatching { YouTube.addToPlaylist(remoteBrowseId, songItem.id) }
            }
        } catch (e: Exception) {
            Timber.tag("GlossyImport").w(e, "Failed saving matched song ${songItem.id}")
        }
    }

    private suspend fun findBestYouTubeMatch(track: PlaylistImportManager.CsvTrack): SongItem? {
        val rawTitle = track.title.trim()
        if (rawTitle.isBlank()) return null
        val rawArtist = track.artist.trim()
        val firstArtist = rawArtist
            .split(",", ";", "&", " feat.", " ft.", " x ", ignoreCase = true)
            .firstOrNull()
            ?.trim()
            .orEmpty()
        val strippedTitle = stripDecorations(rawTitle)
        val expectedDurationSec: Int? = track.durationSeconds?.toInt()

        val queries = buildList {
            if (rawArtist.isNotBlank()) add("$rawTitle $rawArtist")
            if (strippedTitle.isNotBlank() && firstArtist.isNotBlank() &&
                "$strippedTitle $firstArtist" != "$rawTitle $rawArtist"
            ) {
                add("$strippedTitle $firstArtist")
            }
            add(strippedTitle.ifBlank { rawTitle })
        }.distinct()

        for (query in queries) {
            val candidates =
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
                    .orEmpty()
            if (candidates.isNotEmpty()) {
                return pickBestCandidate(rawTitle, rawArtist, expectedDurationSec, candidates)
            }
        }

        val videoFallback =
            YouTube.search(queries.first(), YouTube.SearchFilter.FILTER_VIDEO)
                .getOrNull()
                ?.items
                ?.filterIsInstance<SongItem>()
                .orEmpty()
        if (videoFallback.isNotEmpty()) {
            return pickBestCandidate(rawTitle, rawArtist, expectedDurationSec, videoFallback)
        }
        return null
    }

    private fun pickBestCandidate(
        targetTitle: String,
        targetArtist: String,
        targetDurationSec: Int?,
        candidates: List<SongItem>,
    ): SongItem {
        val normTitle = normalize(stripDecorations(targetTitle))
        val normArtists = targetArtist
            .split(",", ";", "&", "feat.", "ft.")
            .map { normalize(it) }
            .filter { it.length >= 2 }
        val unwantedTokens = listOf("karaoke", "instrumental", "slowed", "reverb", "nightcore", "8d", "cover", "live")
        val targetLower = targetTitle.lowercase()

        var best = candidates.first()
        var bestScore = Int.MIN_VALUE

        candidates.take(8).forEachIndexed { rank, item ->
            var score = (8 - rank) * 3
            val candTitle = normalize(stripDecorations(item.title))
            val candLower = item.title.lowercase()
            val candArtists = item.artists.joinToString(" ") { normalize(it.name) }

            when {
                candTitle == normTitle -> score += 70
                normTitle.isNotEmpty() && (candTitle.contains(normTitle) || normTitle.contains(candTitle)) -> score += 40
            }

            if (normArtists.isNotEmpty()) {
                val hits = normArtists.count { a -> candArtists.contains(a) || candTitle.contains(a) }
                score += hits * 28
            }

            val candDuration = item.duration
            if (targetDurationSec != null && targetDurationSec > 0 && candDuration != null && candDuration > 0) {
                val diff = abs(candDuration - targetDurationSec)
                score += when {
                    diff <= 4 -> 25
                    diff <= 10 -> 12
                    diff >= 35 -> -20
                    else -> 0
                }
            }

            for (bad in unwantedTokens) {
                if (bad in candLower && bad !in targetLower) {
                    score -= 35
                }
            }

            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        return best
    }

    private fun stripDecorations(text: String): String =
        text
            .replace(Regex("""\s*[\(\[](?:feat\.?|ft\.?|featuring|official|remaster(?:ed)?|deluxe|version|audio|video)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+(?:remaster(?:ed)?|single|radio|album).*$""", RegexOption.IGNORE_CASE), "")
            .trim()

    private fun normalize(text: String): String =
        text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
}
