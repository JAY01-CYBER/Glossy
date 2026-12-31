/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.playback

import com.jay.glossy.R

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.proxy
import com.metrolist.innertube.strategy.ContentHints
import com.jay.glossy.constants.AudioQuality
import com.jay.glossy.constants.AudioQualityKey
import com.jay.glossy.constants.DefaultAudioQuality
import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.db.entities.FormatEntity
import com.jay.glossy.db.entities.LyricsEntity
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.di.DownloadCache
import com.jay.glossy.di.PlayerCache
import com.jay.glossy.extensions.isLosslessMaster
import com.jay.glossy.lyrics.LyricsHelper
import com.jay.glossy.utils.YTPlayerUtils
import com.jay.glossy.utils.enumPreference
import com.metrolist.models.toMediaMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.time.LocalDateTime
import java.util.Collections
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: Cache,
    @PlayerCache val playerCache: Cache,
    private val lyricsHelper: LyricsHelper,
) {
    private val TAG = "DownloadUtil"
    private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
    private val audioQuality by enumPreference(context, AudioQualityKey, DefaultAudioQuality)
    private val songUrlCache = HashMap<String, Triple<String, Long, Map<String, String>>>()

    /**
     * Songs whose download already resolved a stream in this process.
     *
     * The download's upstream is the player cache, so a lossy stream left over
     * from earlier playback would otherwise be copied into the downloaded file
     * even when Lossless is selected. The first spec for a song drops that
     * entry and resolves again; later chunks reuse what the fetch just wrote.
     */
    private val losslessResolvedIds = Collections.synchronizedSet(mutableSetOf<String>())

    private fun markLosslessResolved(mediaId: String) {
        synchronized(losslessResolvedIds) {
            if (losslessResolvedIds.size >= 256) {
                losslessResolvedIds.firstOrNull()?.let(losslessResolvedIds::remove)
            }
            losslessResolvedIds.add(mediaId)
        }
    }

    private fun needsFreshLosslessDownload(mediaId: String): Boolean {
        if (audioQuality != AudioQuality.LOSSLESS) return false
        if (mediaId in losslessResolvedIds) return false

        val format =
            runBlocking(Dispatchers.IO) {
                database.getSongByIdBlocking(mediaId)?.format
            }
        if (format?.isLosslessMaster() == true) {
            markLosslessResolved(mediaId)
            return false
        }
        return true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val probeClient by lazy {
        OkHttpClient.Builder()
            .proxy(YouTube.proxy)
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { auth ->
                    response.request.newBuilder()
                        .header("Proxy-Authorization", auth)
                        .build()
                } ?: response.request
            }
            .build()
    }

    /**
     * Reads the stream's true byte length: HEAD's Content-Length, or the total
     * in a one-byte range response for hosts that refuse HEAD.
     */
    private fun probeContentLength(url: String): Long? {
        val head = Request.Builder().head().url(url).build()
        val fromHead =
            runCatching {
                probeClient.newCall(head).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                }
            }.getOrNull()
        if (fromHead != null) return fromHead

        val range = Request.Builder().url(url).header("Range", "bytes=0-0").build()
        return runCatching {
            probeClient.newCall(range).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val total =
                    response.header("Content-Range")
                        ?.substringAfterLast('/', "")
                        ?.trim()
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                if (total != null) return@use total
                // A server that ignored the Range header answers 200 with the
                // whole body, so Content-Length is then the full size.
                if (response.code == 200) {
                    response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            CacheDataSource
                .Factory()
                .setCache(playerCache)
                .setUpstreamDataSourceFactory(
                    OkHttpDataSource.Factory(
                        OkHttpClient.Builder()
                            .proxy(YouTube.proxy)
                            .proxyAuthenticator { _, response ->
                                YouTube.proxyAuth?.let { auth ->
                                    response.request.newBuilder()
                                        .header("Proxy-Authorization", auth)
                                        .build()
                                } ?: response.request
                            }
                            .build(),
                    ),
                ),
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            val length = if (dataSpec.length >= 0) dataSpec.length else 1

            val fetchMaster = needsFreshLosslessDownload(mediaId)
            if (fetchMaster) {
                // Drop a lossy stream cached by an earlier play so the
                // download's upstream cannot substitute it for the master.
                playerCache.removeResource(mediaId)
                songUrlCache.remove(mediaId)
            } else if (playerCache.isCached(mediaId, dataSpec.position, length)) {
                return@Factory dataSpec
            }

            songUrlCache[mediaId]?.takeIf { it.second > System.currentTimeMillis() }?.let {
                return@Factory dataSpec.buildUpon().setUri(it.first.toUri()).apply {
                    if (it.third.isNotEmpty()) setHttpRequestHeaders(it.third)
                }.build()
            }

            val playbackData = runBlocking(Dispatchers.IO) {
                val song = database.getSongByIdBlocking(mediaId)
                YTPlayerUtils.playerResponseForPlayback(
                    mediaId,
                    audioQuality = audioQuality,
                    connectivityManager = connectivityManager,
                    contentHints = ContentHints(
                        isExplicit = song?.song?.explicit,
                        isUploaded = song?.song?.isUploaded,
                    ),
                    title = song?.song?.title,
                    artist = song?.artists?.joinToString(", ") { it.name },
                    durationSeconds = song?.song?.duration?.takeIf { it > 0 } ?: 0,
                )
            }.getOrThrow()
            if (audioQuality == AudioQuality.LOSSLESS) {
                markLosslessResolved(mediaId)
            }
            val format = playbackData.format
            // A master from the lossless source is what will be written to disk,
            // so it is what the download's format row describes.
            val lossless = playbackData.lossless

            val actualContentLength =
                (
                    if (lossless != null) {
                        lossless.contentLength.takeIf { it > 0L }
                    } else {
                        format.contentLength?.takeIf { it > 0L }
                    }
                ) ?: probeContentLength(playbackData.streamUrl)
                    ?: error("Failed to retrieve content length")

            database.query {
                upsert(
                    FormatEntity(
                        id = mediaId,
                        itag = format.itag,
                        mimeType = lossless?.mimeType ?: format.mimeType.split(";")[0],
                        codecs = lossless?.codec
                            ?: format.mimeType.split("codecs=")[1].removeSurrounding("\""),
                        bitrate = lossless?.bitrate?.takeIf { it > 0 } ?: format.bitrate,
                        sampleRate = lossless?.sampleRateHz?.takeIf { it > 0 } ?: format.audioSampleRate,
                        contentLength = actualContentLength,
                        loudnessDb = playbackData.audioConfig?.loudnessDb,
                        perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ),
                )

                // Metadata registration only — dateDownload is intentionally NOT set here.
                // It belongs solely to onDownloadChanged()'s STATE_COMPLETED branch below,
                // which only fires once the download has actually finished. Setting it here
                // (at URL-resolve time, i.e. the moment the download merely *starts*) would
                // mark the song as "cached" before a single byte is written.
                val existing = getSongByIdBlocking(mediaId)?.song
                val updatedSong = existing ?: SongEntity(
                    id = mediaId,
                    title = playbackData.videoDetails?.title ?: "Unknown",
                    duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                    thumbnailUrl = playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url,
                    dateDownload = null,
                    isDownloaded = false
                )

                upsert(updatedSong)
            }

            val streamUrl = playbackData.streamUrl.let {
                // A lossless module may hand over a URL with no query string at
                // all, so the range parameter takes whichever separator fits.
                val separator = if ("?" in it) "&" else "?"
                "$it${separator}range=0-${actualContentLength}"
            }

            val streamHeaders = playbackData.streamHeaders
            songUrlCache[mediaId] = Triple(
                streamUrl,
                System.currentTimeMillis() + playbackData.streamExpiresInSeconds * 1000L,
                streamHeaders,
            )
            dataSpec.buildUpon().setUri(streamUrl.toUri()).apply {
                if (streamHeaders.isNotEmpty()) setHttpRequestHeaders(streamHeaders)
            }.build()
        }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    @OptIn(DelicateCoroutinesApi::class)
    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            Executor(Runnable::run)
        ).apply {
            maxParallelDownloads = 3
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }

                        scope.launch {
                            when (download.state) {
                                Download.STATE_COMPLETED -> {
                                    database.updateDownloadedInfo(download.request.id, true, LocalDateTime.now())
                                    storeLyricsForOffline(download.request.id)
                                }
                                Download.STATE_FAILED,
                                Download.STATE_STOPPED,
                                Download.STATE_REMOVING -> {
                                    database.updateDownloadedInfo(download.request.id, false, null)
                                }
                                else -> {
                                }
                            }
                        }
                    }

                    override fun onDownloadRemoved(
                        downloadManager: DownloadManager,
                        download: Download,
                    ) {
                        val downloadId = download.request.id

                        runCatching {
                            database.updateDownloadedInfo(downloadId, false, null)
                        }.onSuccess {
                            downloads.update { map ->
                                map.toMutableMap().apply {
                                    remove(downloadId)
                                }
                            }
                            Timber.tag(TAG).d("Successfully removed download $downloadId from in-memory map")
                        }.onFailure { error ->
                            Timber.tag(TAG).e(error, "Failed to update database for removed download $downloadId, keeping in-memory entry")
                        }
                    }
                }
            )
        }

    init {
        val result = mutableMapOf<String, Download>()
        val cursor = downloadManager.downloadIndex.getDownloads()
        while (cursor.moveToNext()) {
            result[cursor.download.request.id] = cursor.download
        }
        downloads.value = result

        // Backfill lyrics for songs that were downloaded before download-time
        // lyric caching existed (or before it ran, e.g. the app was killed while
        // DownloadManager finished the file). Without this, those downloads have
        // no lyrics row and show nothing offline. Existing rows are skipped and
        // an offline pass returns immediately, so this is cheap on every start
        // after the first.
        scope.launch {
            result.values
                .filter { it.state == Download.STATE_COMPLETED }
                .forEach { download ->
                    runCatching { storeLyricsForOffline(download.request.id) }
                }
        }
    }

    /**
     * Fetches lyrics when a download finishes and stores them in the same
     * `lyrics` table the player already reads, so the offline copy can show
     * them without a network.
     *
     * The device is online when this runs — it has just finished a download —
     * which is the one moment a lyric lookup is guaranteed to be possible.
     * Existing lyrics are never replaced: this is a safety net for a download
     * that has none, not a reason to overwrite a translation or a synced
     * version the listener already has. A miss is not written back either, so a
     * later playback can still try again once a provider is reachable.
     */
    private suspend fun storeLyricsForOffline(songId: String) {
        val stored = database.lyrics(songId).first()
        if (stored != null && stored.lyrics != LyricsEntity.LYRICS_NOT_FOUND) return
        val metadata = database.getSongByIdBlocking(songId)?.toMediaMetadata() ?: return
        // Podcast episodes are spoken word; racing the lyric providers for one
        // costs a round trip per provider and can only return a miss.
        if (metadata.isEpisode) return
        val fetched =
            lyricsHelper.getLyrics(
                metadata,
                forceRefresh = stored?.lyrics == LyricsEntity.LYRICS_NOT_FOUND,
            )
        if (fetched.lyrics == LyricsEntity.LYRICS_NOT_FOUND) return
        database.query {
            upsert(
                LyricsEntity(
                    id = songId,
                    lyrics = fetched.lyrics,
                    provider = fetched.provider,
                ),
            )
        }
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    fun release() {
        scope.cancel()
    }
}
