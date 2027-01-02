/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.musicvideo

import com.metrolist.innertube.models.AlbumItem as InnertubeAlbumItem
import com.metrolist.innertube.models.ArtistItem as InnertubeArtistItem

import com.jay.glossy.constants.ContentCountryKey
import com.jay.glossy.constants.ContentLanguageKey
import com.jay.glossy.constants.MusicVideoCacheJsonKey
import com.jay.glossy.constants.MusicVideoQualityKey
import com.jay.glossy.constants.YouTubeCanvasQualityKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.model.MusicVideoType
import com.jay.glossy.shared.model.isLiveType
import com.jay.glossy.shared.model.isOfficialVideoType
import com.jay.glossy.shared.model.isUploadedType
import com.jay.glossy.shared.model.isVideoType
import com.jay.glossy.shared.model.parseMusicVideoType
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem as InnertubeSongItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.concurrent.Volatile

enum class MusicVideoQuality {
    AUTO,
    P2160,
    P1440,
    P1080,
    P720,
    P480,
    ;

    companion object {
        fun fromStored(
            value: String?,
            default: MusicVideoQuality = AUTO,
        ): MusicVideoQuality =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: default
    }
}

val MusicVideoQuality.targetHeight: Int?
    get() =
        when (this) {
            MusicVideoQuality.AUTO -> null
            MusicVideoQuality.P2160 -> 2160
            MusicVideoQuality.P1440 -> 1440
            MusicVideoQuality.P1080 -> 1080
            MusicVideoQuality.P720 -> 720
            MusicVideoQuality.P480 -> 480
        }

sealed interface YTItem {
    val id: String
    val title: String
    val thumbnail: String?
}

@Serializable
data class ArtistTiny(
    val id: String?,
    val name: String,
    val thumbnail: String? = null,
)

@Serializable
data class AlbumTiny(
    val id: String?,
    val name: String,
)

@Serializable
data class SongItem(
    override val id: String,
    override val title: String = "",
    override val thumbnail: String? = null,
    val artists: List<ArtistTiny> = emptyList(),
    val album: AlbumTiny? = null,
    val duration: Long? = null,
    val isExplicit: Boolean = false,
    val endpointParams: String? = null,
    val musicVideoType: String? = null,
    val isUploaded: Boolean = isUploadedType(musicVideoType),
    val isLocal: Boolean = false,
    val podcastId: String? = null,
    val canonicalTitle: String? = null,
    val canonicalArtists: List<ArtistTiny>? = null,
    val isUnavailable: Boolean = false,
    val explicitness: Boolean? = null,
    val trackNumber: Int? = null,
) : YTItem {
    val isPodcast: Boolean
        get() = podcastId != null || parseMusicVideoType(musicVideoType) == MusicVideoType.PODCAST_EPISODE
}

val SongItem.isVideoSong: Boolean
    get() = !isUploaded && isVideoType(musicVideoType)

val SongItem.isLive: Boolean
    get() = isLiveType(musicVideoType) && duration?.let { it > 0L } != true

@Serializable
data class AlbumItem(
    override val id: String,
    val playlistId: String = "",
    override val title: String = "",
    val artists: List<ArtistTiny> = emptyList(),
    val year: Int? = null,
    override val thumbnail: String? = null,
    val isExplicit: Boolean = false,
) : YTItem

@Serializable
data class ArtistItem(
    override val id: String,
    override val title: String = "",
    override val thumbnail: String? = null,
) : YTItem

fun InnertubeAlbumItem.toMusicVideoAlbumItem(): AlbumItem =
    AlbumItem(
        id = browseId,
        playlistId = playlistId,
        title = title,
        artists = artists?.map { ArtistTiny(id = it.id, name = it.name) }.orEmpty(),
        year = year,
        thumbnail = thumbnail,
        isExplicit = explicit,
    )

fun InnertubeArtistItem.toMusicVideoArtistItem(): ArtistItem =
    ArtistItem(
        id = id,
        title = title,
        thumbnail = thumbnail,
    )

val SongItem.artworkExplicitness: Boolean?
    get() = if (isExplicit) true else explicitness

val SongItem.isOfficialMusicVideo: Boolean
    get() = isOfficialVideoType(musicVideoType)

val SongItem.canSwitchToMusicVideo: Boolean
    get() =
        !isVideoSong &&
            !isUploaded &&
            !isUploadedType(musicVideoType) &&
            !isLocal &&
            !id.startsWith("local_") &&
            !isPodcast

val SongItem.canSwitchToAudioTrack: Boolean
    get() =
        isVideoSong &&
            !isLive &&
            !isLocal &&
            !id.startsWith("local_") &&
            !isPodcast

enum class SearchFilter {
    SONG,
    VIDEO,
}

data class SearchResultPage(
    val items: List<YTItem>,
    val onlineSearchFailed: Boolean = false,
)

data class AlbumPage(
    val songs: List<SongItem>,
)

object MusicVideoBlockedContent {
    val version: MutableStateFlow<Int> = MutableStateFlow(0)
}

internal object MusicVideoLogger {
    var onLog: ((level: Char, tag: String, message: String) -> Unit)? = null

    fun d(tag: String, message: String) {
        onLog?.invoke('D', tag, message)
    }

    fun w(tag: String, message: String) {
        onLog?.invoke('W', tag, message)
    }

    fun e(tag: String, message: String) {
        onLog?.invoke('E', tag, message)
    }
}

/**
 * KMP settings & cache store for [MusicVideoResolver] and video/canvas quality caps.
 */
class MusicVideoSettings private constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var _musicVideoCacheJson: String = "{}"

    @Volatile
    var musicVideoQuality: MusicVideoQuality = MusicVideoQuality.AUTO

    @Volatile
    var youtubeCanvasQuality: MusicVideoQuality = MusicVideoQuality.P480

    @Volatile
    var contentLanguage: String = "en"

    @Volatile
    var contentCountry: String = "US"

    @Volatile
    var lastResolvedContentLanguage: String = "en"

    @Volatile
    var lastResolvedContentCountry: String = "US"

    val innerTubeCookie: String
        get() = YouTube.cookie.orEmpty()

    val dataSyncId: String
        get() = YouTube.dataSyncId.orEmpty()

    val innerTubeAuthUser: String
        get() = ""

    init {
        scope.launch {
            runCatching {
                GlossyDataStore.dataStore.data.collect { prefs ->
                    prefs[MusicVideoCacheJsonKey]?.let { _musicVideoCacheJson = it }
                    musicVideoQuality = MusicVideoQuality.fromStored(prefs[MusicVideoQualityKey], MusicVideoQuality.AUTO)
                    youtubeCanvasQuality = MusicVideoQuality.fromStored(prefs[YouTubeCanvasQualityKey], MusicVideoQuality.P480)
                    prefs[ContentLanguageKey]?.takeIf { it.isNotBlank() && it != "SYSTEM_DEFAULT" }?.let {
                        contentLanguage = it
                        lastResolvedContentLanguage = it
                    }
                    prefs[ContentCountryKey]?.takeIf { it.isNotBlank() && it != "SYSTEM_DEFAULT" }?.let {
                        contentCountry = it
                        lastResolvedContentCountry = it
                    }
                }
            }
        }
    }

    suspend fun awaitInitialLoad() {
        runCatching {
            val prefs = GlossyDataStore.dataStore.data.first()
            prefs[MusicVideoCacheJsonKey]?.let { _musicVideoCacheJson = it }
            musicVideoQuality = MusicVideoQuality.fromStored(prefs[MusicVideoQualityKey], MusicVideoQuality.AUTO)
            youtubeCanvasQuality = MusicVideoQuality.fromStored(prefs[YouTubeCanvasQualityKey], MusicVideoQuality.P480)
        }
    }

    var musicVideoCacheJson: String
        get() = _musicVideoCacheJson
        set(value) {
            _musicVideoCacheJson = value
            scope.launch {
                GlossyDataStore.edit { it[MusicVideoCacheJsonKey] = value }
            }
        }

    companion object {
        val shared: MusicVideoSettings by lazy { MusicVideoSettings() }
    }
}

fun InnertubeSongItem.toMusicVideoSongItem(): SongItem =
    SongItem(
        id = id,
        title = title,
        thumbnail = thumbnail,
        artists = artists.map { ArtistTiny(id = it.id, name = it.name) },
        album = album?.let { AlbumTiny(id = it.id, name = it.name) },
        duration = duration?.toLong(),
        isExplicit = explicit,
        endpointParams = endpoint?.params,
        musicVideoType = musicVideoType,
        isUploaded = uploadEntityId != null || isUploadedType(musicVideoType),
        podcastId = if (isEpisode) id else null,
    )

internal object MusicVideoInnertubeBridge {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    suspend fun searchFiltered(
        query: String,
        filter: SearchFilter,
    ): SearchResultPage {
        val ytFilter =
            when (filter) {
                SearchFilter.SONG -> YouTube.SearchFilter.FILTER_SONG
                SearchFilter.VIDEO -> YouTube.SearchFilter.FILTER_VIDEO
            }
        val result = YouTube.search(query, ytFilter)
        val page = result.getOrNull() ?: return SearchResultPage(items = emptyList(), onlineSearchFailed = true)
        val songs = page.items.filterIsInstance<InnertubeSongItem>().map { it.toMusicVideoSongItem() }
        return SearchResultPage(items = songs, onlineSearchFailed = false)
    }

    suspend fun getMusicVideoCounterpart(item: SongItem): MusicVideoCounterpart? {
        val raw = YouTube.nextRawJson(item.id, item.endpointParams).getOrNull() ?: return null
        val element = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        return parseMusicVideoCounterpart(element, item.id)
    }

    suspend fun getAlbum(albumId: String): AlbumPage? {
        val page = YouTube.album(albumId).getOrNull() ?: return null
        return AlbumPage(songs = page.songs.map { it.toMusicVideoSongItem() })
    }

    suspend fun getSongMetadata(videoId: String): SongItem? =
        YouTube.queue(videoIds = listOf(videoId)).getOrNull()?.firstOrNull()?.toMusicVideoSongItem()
}
