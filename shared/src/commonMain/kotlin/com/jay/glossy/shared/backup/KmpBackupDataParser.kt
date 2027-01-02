/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.backup

import com.jay.glossy.shared.playlistimport.PlaylistImportManager
import com.jay.glossy.shared.playlistimport.importJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ForeignSongRecord(
    val id: String,
    val title: String,
    val artist: String = "",
    val durationSec: Int = -1,
    val thumbnailUrl: String? = null,
    val liked: Boolean = false,
)

data class ForeignPlaylistRecord(
    val name: String,
    val songIds: List<String>,
)

data class ForeignHistoryEvent(
    val songId: String,
    val timestampEpochMs: Long,
    val playTimeMs: Long,
)

data class ForeignBackupPayload(
    val sourceName: String,
    val songs: List<ForeignSongRecord> = emptyList(),
    val playlists: List<ForeignPlaylistRecord> = emptyList(),
    val events: List<ForeignHistoryEvent> = emptyList(),
    val unresolvedTracks: List<PlaylistImportManager.CsvTrack> = emptyList(),
)

/**
 * Pure KMP JSON backup parser for BitChord, Replay JSON, Prism, and compatible music apps.
 */
object KmpBackupDataParser {
    private val youtubeIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

    fun parseJsonBackup(text: String, fileName: String = ""): ForeignBackupPayload? {
        val rootElem = runCatching { importJson.parseToJsonElement(text.removePrefix("\uFEFF")) }.getOrNull()
            ?: return null
        val songs = LinkedHashMap<String, ForeignSongRecord>()
        val playlists = mutableListOf<ForeignPlaylistRecord>()
        val events = mutableListOf<ForeignHistoryEvent>()
        val unresolved = mutableListOf<PlaylistImportManager.CsvTrack>()
        var detectedSource = fileName.substringBeforeLast('.').ifBlank { "JSON Backup" }

        fun registerSong(obj: JsonObject, forceLiked: Boolean = false): String? {
            val rawId = firstString(obj, "videoId", "songId", "id", "mediaId", "youtubeId")
            val id = rawId?.takeIf { youtubeIdRegex.matches(it) }
            val title = firstString(obj, "title", "name", "trackName", "songTitle").orEmpty()
            val artist = extractArtist(obj)
            val durationSec =
                obj["duration"]?.jsonPrimitive?.intOrNull
                    ?: obj["durationSeconds"]?.jsonPrimitive?.intOrNull
                    ?: obj["durationMs"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }
                    ?: -1
            val thumb = firstString(obj, "thumbnailUrl", "thumbnail", "artwork", "coverUrl")
            val liked = forceLiked || obj["liked"]?.jsonPrimitive?.contentOrNull == "true" ||
                obj["isLiked"]?.jsonPrimitive?.contentOrNull == "true"

            if (id != null) {
                val prev = songs[id]
                songs[id] = ForeignSongRecord(
                    id = id,
                    title = title.ifBlank { prev?.title ?: id },
                    artist = artist.ifBlank { prev?.artist.orEmpty() },
                    durationSec = if (durationSec > 0) durationSec else (prev?.durationSec ?: -1),
                    thumbnailUrl = thumb ?: prev?.thumbnailUrl,
                    liked = liked || (prev?.liked == true),
                )
                return id
            } else if (title.isNotBlank()) {
                unresolved += PlaylistImportManager.CsvTrack(
                    title = title,
                    artist = artist,
                    videoId = null,
                    durationSeconds = durationSec.takeIf { it > 0 }?.toLong(),
                )
            }
            return null
        }

        fun registerEventArray(arr: JsonArray?) {
            if (arr == null) return
            for (elem in arr) {
                val obj = elem as? JsonObject ?: continue
                val nested = obj["song"] as? JsonObject ?: obj["track"] as? JsonObject
                val sid = if (nested != null) registerSong(nested) else registerSong(obj)
                if (sid != null) {
                    val ts =
                        obj["timestamp"]?.jsonPrimitive?.longOrNull
                            ?: obj["playedAt"]?.jsonPrimitive?.longOrNull
                            ?: obj["time"]?.jsonPrimitive?.longOrNull
                            ?: obj["date"]?.jsonPrimitive?.longOrNull
                            ?: 0L
                    val playTime =
                        obj["playTime"]?.jsonPrimitive?.longOrNull
                            ?: obj["playTimeMs"]?.jsonPrimitive?.longOrNull
                            ?: obj["durationPlayedMs"]?.jsonPrimitive?.longOrNull
                            ?: 30_000L
                    if (ts > 0L) {
                        events += ForeignHistoryEvent(sid, normalizeEpochMs(ts), playTime.coerceAtLeast(1_000L))
                    }
                }
            }
        }

        when (rootElem) {
            is JsonArray -> {
                detectedSource = "Replay JSON"
                registerEventArray(rootElem)
            }

            is JsonObject -> {
                val appHint = firstString(rootElem, "app", "source", "exporter", "appName")
                if (!appHint.isNullOrBlank()) detectedSource = appHint

                // Songs / library arrays
                for (key in listOf("songs", "tracks", "library")) {
                    (rootElem[key] as? JsonArray)?.forEach { elem ->
                        (elem as? JsonObject)?.let { registerSong(it) }
                    }
                }
                // Liked songs arrays
                for (key in listOf("likedSongs", "favorites", "likes")) {
                    (rootElem[key] as? JsonArray)?.forEach { elem ->
                        when (elem) {
                            is JsonObject -> registerSong(elem, forceLiked = true)
                            else -> {
                                val id = elem.jsonPrimitive.contentOrNull
                                if (id != null && youtubeIdRegex.matches(id)) {
                                    val prev = songs[id]
                                    songs[id] = (prev ?: ForeignSongRecord(id = id, title = id)).copy(liked = true)
                                }
                            }
                        }
                    }
                }
                // Playlists
                (rootElem["playlists"] as? JsonArray)?.forEach { elem ->
                    val plObj = elem as? JsonObject ?: return@forEach
                    val plName = firstString(plObj, "name", "title").orEmpty().ifBlank { "Imported Playlist" }
                    val itemsArr = (plObj["songs"] ?: plObj["tracks"] ?: plObj["items"] ?: plObj["songIds"]) as? JsonArray
                    val plSongIds = mutableListOf<String>()
                    itemsArr?.forEach { item ->
                        when (item) {
                            is JsonObject -> registerSong(item)?.let(plSongIds::add)
                            else -> {
                                val id = item.jsonPrimitive.contentOrNull
                                if (id != null && youtubeIdRegex.matches(id)) {
                                    if (id !in songs) songs[id] = ForeignSongRecord(id = id, title = id)
                                    plSongIds += id
                                }
                            }
                        }
                    }
                    if (plSongIds.isNotEmpty()) {
                        playlists += ForeignPlaylistRecord(plName, plSongIds.distinct())
                    }
                }
                // Listening history / BitChord / Replay events
                for (key in listOf("events", "history", "listeningHistory", "plays", "scrobbles", "replay")) {
                    registerEventArray(rootElem[key] as? JsonArray)
                }
            }

            else -> return null
        }

        if (songs.isEmpty() && playlists.isEmpty() && events.isEmpty() && unresolved.isEmpty()) return null
        return ForeignBackupPayload(
            sourceName = detectedSource,
            songs = songs.values.toList(),
            playlists = playlists,
            events = events,
            unresolvedTracks = unresolved,
        )
    }

    private fun firstString(obj: JsonObject, vararg keys: String): String? {
        for (k in keys) {
            val v = obj[k]?.jsonPrimitive?.contentOrNull?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun extractArtist(obj: JsonObject): String {
        firstString(obj, "artist", "artistName", "artistsText", "author")?.let { return it }
        val arr = obj["artists"] as? JsonArray ?: return ""
        return arr.mapNotNull { elem ->
            when (elem) {
                is JsonObject -> firstString(elem, "name", "title")
                else -> elem.jsonPrimitive.contentOrNull?.trim()
            }
        }.filter { it.isNotBlank() }.joinToString(", ")
    }

    private fun normalizeEpochMs(raw: Long): Long = if (raw in 1_000_000_000L..9_999_999_999L) raw * 1000L else raw
}
