/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.jay.glossy.db.InternalDatabase
import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.db.entities.Event
import com.jay.glossy.db.entities.PlaylistEntity
import com.jay.glossy.db.entities.PlaylistSongMap
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.extensions.div
import com.jay.glossy.extensions.zipOutputStream
import com.jay.glossy.shared.backup.ForeignBackupPayload
import com.jay.glossy.shared.backup.ForeignHistoryEvent
import com.jay.glossy.shared.backup.ForeignPlaylistRecord
import com.jay.glossy.shared.backup.ForeignSongRecord
import com.jay.glossy.shared.backup.KmpBackupDataParser
import com.jay.glossy.shared.playlistimport.PlaylistImportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class BackupMergeSummary(
    val sourceName: String,
    val songsAdded: Int,
    val likesAdded: Int,
    val playlistsAdded: Int,
    val historyAdded: Int,
    val unresolvedTracks: List<PlaylistImportManager.CsvTrack> = emptyList(),
)

object AndroidBackupMergeManager {
    private const val SETTINGS_FILENAME = "settings.preferences_pb"

    suspend fun createShareableBackupIntent(
        context: Context,
        database: MusicDatabase,
    ): Result<Intent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val shareDir = File(appContext.cacheDir, "shared_backups").apply { mkdirs() }
                shareDir.listFiles().orEmpty().forEach { runCatching { it.delete() } }

                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val outFile = File(shareDir, "Glossy_$timestamp.backup")

                database.checkpoint()
                outFile.outputStream().buffered().zipOutputStream().use { zip ->
                    val settingsFile = appContext.filesDir / "datastore" / SETTINGS_FILENAME
                    if (settingsFile.exists()) {
                        settingsFile.inputStream().buffered().use { input ->
                            zip.putNextEntry(ZipEntry(SETTINGS_FILENAME))
                            input.copyTo(zip)
                        }
                    }
                    val dbPath = database.openHelper.writableDatabase.path
                    if (dbPath != null) {
                        FileInputStream(dbPath).use { input ->
                            zip.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                            input.copyTo(zip)
                        }
                        listOf("-wal", "-shm").forEach { suffix ->
                            val f = File("$dbPath$suffix")
                            if (f.exists()) {
                                FileInputStream(f).use { input ->
                                    zip.putNextEntry(ZipEntry("${InternalDatabase.DB_NAME}$suffix"))
                                    input.copyTo(zip)
                                }
                            }
                        }
                    }
                }

                val shareUri = FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.FileProvider",
                    outFile,
                )
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_SUBJECT, outFile.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }

    suspend fun mergeBackupUri(
        context: Context,
        uri: Uri,
        database: MusicDatabase,
        sourceHint: String = "Backup",
    ): Result<BackupMergeSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val displayName = resolveFileName(appContext, uri)
                val tempDir = File(appContext.cacheDir, "merge_${System.currentTimeMillis()}").apply { mkdirs() }
                try {
                    val copiedFile = File(tempDir, displayName.ifBlank { "import.bin" })
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        copiedFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not read selected file")

                    val payload = extractPayloadFromFile(copiedFile, tempDir, displayName, sourceHint)
                        ?: error("Unsupported or empty backup file")

                    applyPayloadToDatabase(database, payload)
                } finally {
                    tempDir.deleteRecursively()
                }
            }
        }

    private fun extractPayloadFromFile(
        file: File,
        tempDir: File,
        fileName: String,
        sourceHint: String,
    ): ForeignBackupPayload? {
        val header = ByteArray(16)
        val readCount = file.inputStream().use { it.read(header) }
        if (readCount <= 0) return null

        // 1. SQLite header: "SQLite format 3\u0000"
        if (readCount >= 15 && String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
            return readSqliteBackup(file, sourceHint)
        }

        // 2. ZIP / .backup archive: "PK\u0003\u0004"
        if (readCount >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
            var extractedDb: File? = null
            var extractedJson: File? = null
            ZipInputStream(file.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = entry.name.substringAfterLast('/')
                        val out = File(tempDir, safeName)
                        out.outputStream().buffered().use { zis.copyTo(it) }
                        val lower = safeName.lowercase()
                        when {
                            lower.endsWith(".db") || lower.endsWith(".sqlite") -> {
                                if (extractedDb == null || lower == InternalDatabase.DB_NAME.lowercase()) {
                                    extractedDb = out
                                }
                            }
                            lower.endsWith(".json") && extractedJson == null -> {
                                extractedJson = out
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            extractedDb?.let { dbFile ->
                return readSqliteBackup(dbFile, sourceHint)
            }
            extractedJson?.let { jsonFile ->
                return KmpBackupDataParser.parseJsonBackup(jsonFile.readText(Charsets.UTF_8), jsonFile.name)
            }
            return null
        }

        // 3. Plain JSON (BitChord / Replay / Prism)
        val text = file.readText(Charsets.UTF_8)
        return KmpBackupDataParser.parseJsonBackup(text, fileName)
    }

    private fun readSqliteBackup(dbFile: File, sourceHint: String): ForeignBackupPayload {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        val songs = LinkedHashMap<String, ForeignSongRecord>()
        val playlists = mutableListOf<ForeignPlaylistRecord>()
        val events = mutableListOf<ForeignHistoryEvent>()

        db.use { sqlite ->
            val tables = HashSet<String>()
            sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }

            // Detect InnerTune/Metrolist/Glossy/ArchiveTune/VIVI/OuterTune ("song") vs ViMusic/RiMusic/Kreate ("Song")
            val songTable = when {
                "song" in tables -> "song"
                "Song" in tables -> "Song"
                else -> null
            }
            if (songTable != null) {
                sqlite.rawQuery("SELECT * FROM `$songTable`", null).use { c ->
                    val idIdx = c.getColumnIndex("id")
                    val titleIdx = c.getColumnIndex("title")
                    val durIdx = c.getColumnIndex("duration").takeIf { it >= 0 } ?: c.getColumnIndex("durationText")
                    val thumbIdx = c.getColumnIndex("thumbnailUrl")
                    val likedIdx = c.getColumnIndex("liked")
                    val likedAtIdx = c.getColumnIndex("likedAt")
                    val likedDateIdx = c.getColumnIndex("likedDate")
                    while (c.moveToNext()) {
                        if (idIdx < 0) break
                        val id = c.getString(idIdx)?.trim().orEmpty()
                        if (id.isBlank()) continue
                        val title = if (titleIdx >= 0) c.getString(titleIdx).orEmpty() else id
                        val dur = if (durIdx >= 0) runCatching { c.getInt(durIdx) }.getOrDefault(-1) else -1
                        val thumb = if (thumbIdx >= 0) c.getString(thumbIdx) else null
                        val isLiked =
                            (likedIdx >= 0 && runCatching { c.getInt(likedIdx) == 1 }.getOrDefault(false)) ||
                                (likedAtIdx >= 0 && !c.isNull(likedAtIdx) && runCatching { c.getLong(likedAtIdx) > 0L }.getOrDefault(false)) ||
                                (likedDateIdx >= 0 && !c.isNull(likedDateIdx))
                        songs[id] = ForeignSongRecord(
                            id = id,
                            title = title.ifBlank { id },
                            durationSec = dur,
                            thumbnailUrl = thumb,
                            liked = isLiked,
                        )
                    }
                }
            }

            val playlistTable = when {
                "playlist" in tables -> "playlist"
                "Playlist" in tables -> "Playlist"
                else -> null
            }
            val mapTable = when {
                "playlist_song_map" in tables -> "playlist_song_map"
                "SongPlaylistMap" in tables -> "SongPlaylistMap"
                else -> null
            }

            if (playlistTable != null && mapTable != null) {
                val plNames = LinkedHashMap<String, String>()
                sqlite.rawQuery("SELECT * FROM `$playlistTable`", null).use { c ->
                    val idIdx = c.getColumnIndex("id")
                    val nameIdx = c.getColumnIndex("name")
                    while (c.moveToNext()) {
                        if (idIdx < 0 || nameIdx < 0) break
                        val pid = c.getString(idIdx)?.trim().orEmpty()
                        val pname = c.getString(nameIdx)?.trim().orEmpty()
                        if (pid.isNotBlank() && pname.isNotBlank()) plNames[pid] = pname
                    }
                }
                val plSongs = LinkedHashMap<String, MutableList<Pair<Int, String>>>()
                sqlite.rawQuery("SELECT * FROM `$mapTable`", null).use { c ->
                    val pidIdx = c.getColumnIndex("playlistId")
                    val sidIdx = c.getColumnIndex("songId")
                    val posIdx = c.getColumnIndex("position")
                    while (c.moveToNext()) {
                        if (pidIdx < 0 || sidIdx < 0) break
                        val pid = c.getString(pidIdx)?.trim().orEmpty()
                        val sid = c.getString(sidIdx)?.trim().orEmpty()
                        val pos = if (posIdx >= 0) runCatching { c.getInt(posIdx) }.getOrDefault(0) else 0
                        if (pid.isNotBlank() && sid.isNotBlank()) {
                            plSongs.getOrPut(pid) { mutableListOf() }.add(pos to sid)
                        }
                    }
                }
                plNames.forEach { (pid, name) ->
                    val ids = plSongs[pid].orEmpty().sortedBy { it.first }.map { it.second }.distinct()
                    if (ids.isNotEmpty()) {
                        playlists += ForeignPlaylistRecord(name = name, songIds = ids)
                    }
                }
            }

            val eventTable = when {
                "event" in tables -> "event"
                "Event" in tables -> "Event"
                else -> null
            }
            if (eventTable != null) {
                sqlite.rawQuery("SELECT * FROM `$eventTable`", null).use { c ->
                    val sidIdx = c.getColumnIndex("songId")
                    val tsIdx = c.getColumnIndex("timestamp")
                    val ptIdx = c.getColumnIndex("playTime")
                    while (c.moveToNext()) {
                        if (sidIdx < 0 || tsIdx < 0) break
                        val sid = c.getString(sidIdx)?.trim().orEmpty()
                        val ts = runCatching { c.getLong(tsIdx) }.getOrDefault(0L)
                        val pt = if (ptIdx >= 0) runCatching { c.getLong(ptIdx) }.getOrDefault(30_000L) else 30_000L
                        if (sid.isNotBlank() && ts > 0L) {
                            events += ForeignHistoryEvent(sid, ts, pt.coerceAtLeast(1_000L))
                        }
                    }
                }
            }
        }

        return ForeignBackupPayload(
            sourceName = sourceHint,
            songs = songs.values.toList(),
            playlists = playlists,
            events = events,
        )
    }

    private fun applyPayloadToDatabase(
        database: MusicDatabase,
        payload: ForeignBackupPayload,
    ): BackupMergeSummary {
        var songsAdded = 0
        var likesAdded = 0
        var playlistsAdded = 0
        var historyAdded = 0
        val now = LocalDateTime.now()

        database.transaction {
            for (record in payload.songs) {
                val existing = getSongByIdBlocking(record.id)
                if (existing == null) {
                    insert(
                        SongEntity(
                            id = record.id,
                            title = record.title.ifBlank { record.id },
                            duration = record.durationSec,
                            thumbnailUrl = record.thumbnailUrl,
                            liked = record.liked,
                            likedDate = if (record.liked) now else null,
                            inLibrary = now,
                        ),
                    )
                    songsAdded++
                    if (record.liked) likesAdded++
                } else if (record.liked && !existing.song.liked) {
                    update(existing.song.copy(liked = true, likedDate = existing.song.likedDate ?: now))
                    likesAdded++
                }
            }

            for (pl in payload.playlists) {
                val validIds = pl.songIds.filter { getSongByIdBlocking(it) != null }.distinct()
                if (validIds.isEmpty()) continue
                val entity = PlaylistEntity(
                    name = pl.name,
                    browseId = null,
                    bookmarkedAt = now,
                    isEditable = true,
                )
                insert(entity)
                validIds.forEachIndexed { pos, songId ->
                    insert(
                        PlaylistSongMap(
                            playlistId = entity.id,
                            songId = songId,
                            position = pos,
                        ),
                    )
                }
                playlistsAdded++
            }

            for (ev in payload.events) {
                if (getSongByIdBlocking(ev.songId) == null) {
                    insert(
                        SongEntity(
                            id = ev.songId,
                            title = ev.songId,
                            inLibrary = now,
                        ),
                    )
                    songsAdded++
                }
                val ldt = runCatching {
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(ev.timestampEpochMs), ZoneId.systemDefault())
                }.getOrDefault(now)
                insert(Event(songId = ev.songId, timestamp = ldt, playTime = ev.playTimeMs))
                historyAdded++
            }
        }

        return BackupMergeSummary(
            sourceName = payload.sourceName,
            songsAdded = songsAdded,
            likesAdded = likesAdded,
            playlistsAdded = playlistsAdded,
            historyAdded = historyAdded,
            unresolvedTracks = payload.unresolvedTracks,
        )
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "backup"
    }
}
