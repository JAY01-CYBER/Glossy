package com.jay.glossy.youlyplus

import com.jay.glossy.youlyplus.models.LyricsResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.selects.select
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile

object YouLyPlus {

    private val BASE_SERVERS = listOf(
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus-seven.vercel.app",
        "https://lyrics-plus-backend.vercel.app",
    )

    @Volatile
    private var lastWorkingServer: String? = null

    private val servers: List<String>
        get() {
            val lws = lastWorkingServer ?: return BASE_SERVERS
            return listOf(lws) + BASE_SERVERS.filter { it != lws }
        }

    private val client by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = 3_000
                requestTimeoutMillis = 8_000
            }
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                    }
                )
            }
            expectSuccess = true
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        id: String? = null,
        isrc: String? = null,
    ): Result<String> = runCatching {
        val scope = CoroutineScope(Dispatchers.Default)
        val jobs = servers.map { server ->
            server to scope.async {
                fetchFromServer(server, title, artist, duration, album, id, isrc)
            }
        }

        try {
            val remaining = jobs.toMutableList()
            while (remaining.isNotEmpty()) {
                val (winServer, winLyrics) = select {
                    remaining.forEach { (srv, deferred) ->
                        deferred.onAwait { response -> srv to response }
                    }
                }
                remaining.removeAll { it.first == winServer }

                // A server that answers with another song's lyrics is skipped
                // and the remaining servers are still asked — see matchesQuery.
                val lrc =
                    winLyrics
                        ?.takeIf { matchesQuery(it, title, artist, duration) }
                        ?.let { resp ->
                            resp.syncedLyrics?.takeIf { it.isNotBlank() }
                                ?: resp.lyrics?.convertToLrc()?.takeIf { it.isNotBlank() }
                                ?: resp.plainLyrics?.takeIf { it.isNotBlank() }
                        }
                if (!lrc.isNullOrBlank()) {
                    lastWorkingServer = winServer
                    return@runCatching lrc
                }
            }
            throw IllegalStateException("No lyrics found from any YouLyPlus server")
        } finally {
            scope.coroutineContext.cancelChildren()
        }
    }

    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        id: String? = null,
        isrc: String? = null,
        callback: (String) -> Unit,
    ) {
        val scope = CoroutineScope(Dispatchers.Default)
        val jobs = servers.map { server ->
            scope.async {
                runCatching {
                    val response = fetchFromServer(server, title, artist, duration, album, id, isrc)
                    if (response != null && matchesQuery(response, title, artist, duration)) {
                        response.syncedLyrics?.takeIf { it.isNotBlank() }
                            ?: response.lyrics?.convertToLrc()?.takeIf { it.isNotBlank() }
                            ?: response.plainLyrics?.takeIf { it.isNotBlank() }
                    } else null
                }.getOrNull()
            }
        }
        try {
            val remaining = jobs.toMutableList()
            while (remaining.isNotEmpty()) {
                val lrc = select {
                    remaining.forEach { deferred -> deferred.onAwait { it } }
                }
                remaining.removeAll { it.isCompleted }
                if (!lrc.isNullOrBlank()) callback(lrc)
            }
        } finally {
            scope.coroutineContext.cancelChildren()
        }
    }

    /**
     * Whether a server's answer is plausibly for the song that was asked for.
     *
     * The servers match loosely and the first one to answer used to win
     * outright, which is how the lyrics of a same-named song — or another
     * version of the track — ended up displayed under this song's title.
     * A response that names the track and disagrees is refused, and the other
     * servers are still asked. A response that carries no names cannot be
     * judged and is let through.
     */
    private fun matchesQuery(
        response: LyricsResponse,
        title: String,
        artist: String,
        duration: Int,
    ): Boolean {
        val wantedTitle = title.lowercase().trim()
        val answeredTitle = response.trackName?.lowercase()?.trim().orEmpty()
        if (wantedTitle.isNotBlank() && answeredTitle.isNotBlank() && wantedTitle != answeredTitle) {
            val contained = wantedTitle.contains(answeredTitle) || answeredTitle.contains(wantedTitle)
            val wantedTokens = wordTokens(wantedTitle)
            val shared = wordTokens(answeredTitle).count { it in wantedTokens }
            if (!contained && (wantedTokens.isEmpty() || shared * 2 < wantedTokens.size)) return false
        }

        // The query carries every credited artist joined, while the server
        // usually names only the lead — so either side naming the other counts.
        val wantedArtist = artist.lowercase().trim()
        val answeredArtist = response.artistName?.lowercase()?.trim().orEmpty()
        if (wantedArtist.isNotBlank() && answeredArtist.isNotBlank() &&
            !wantedArtist.contains(answeredArtist) && !answeredArtist.contains(wantedArtist)
        ) {
            val wantedTokens = wordTokens(wantedArtist)
            val answeredTokens = wordTokens(answeredArtist)
            val shared = wantedTokens.count { it in answeredTokens }
            if (wantedTokens.isNotEmpty() && answeredTokens.isNotEmpty() &&
                shared * 2 < minOf(wantedTokens.size, answeredTokens.size)
            ) {
                return false
            }
        }

        // Duration is part of how these servers pick a track, so a answer that
        // disagrees with the song's own length is almost always another song.
        // Some server reports milliseconds; either scale is accepted.
        val answeredSeconds = response.duration?.let { if (it > 3_600) it / 1000 else it }
        if (duration > 0 && answeredSeconds != null && answeredSeconds > 0 &&
            kotlin.math.abs(answeredSeconds - duration) > DurationToleranceSeconds
        ) {
            return false
        }
        return true
    }

    /** Two seconds apart is a different recording; ten is a different song. */
    private const val DurationToleranceSeconds = 10

    private fun wordTokens(raw: String): Set<String> =
        raw.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.isNotBlank() }
            .toSet()

    private fun List<com.jay.glossy.youlyplus.models.LyricsItem>.convertToLrc(): String? {
        if (isEmpty()) return null
        return joinToString("\n") { item ->
            val lineTime = item.time ?: 0L
            
            // APPLE MUSIC STYLE BACKGROUND VOCALS INJECTION
            val isBg = item.syllabus?.any { it.isBackground == true } == true
            val agentLabel = if (isBg) "v2: " else "v1: "
            val lineTimestamp = formatTime(lineTime)
            
            val syllabus = item.syllabus
            if (!syllabus.isNullOrEmpty()) {
                val sb = StringBuilder(lineTimestamp)
                sb.append(agentLabel) // Paxsenix format -> [00:00.000]v2: 
                syllabus.forEach { syl ->
                    val sylTime = syl.time ?: 0L
                    sb.append(formatTime(sylTime, isSyllable = true))
                    
                    var sylText = syl.text ?: ""
                    // Remove brackets if it's a background vocal to make it look clean
                    if (isBg) {
                        sylText = sylText.replace("(", "").replace(")", "")
                    }
                    sb.append(sylText)
                }
                sb.toString().trimEnd()
            } else {
                var itemText = item.text ?: ""
                if (isBg) {
                    itemText = itemText.replace("(", "").replace(")", "")
                }
                lineTimestamp + agentLabel + itemText
            }
        }
    }

    private fun formatTime(timeMs: Long, isSyllable: Boolean = false): String {
        val minutes = (timeMs / 1000) / 60
        val seconds = (timeMs / 1000) % 60
        val millis = timeMs % 1000
        val prefix = if (isSyllable) "<" else "["
        val suffix = if (isSyllable) ">" else "]"
        return buildString {
            append(prefix)
            append(minutes.toString().padStart(2, '0'))
            append(':')
            append(seconds.toString().padStart(2, '0'))
            append('.')
            append(millis.toString().padStart(3, '0'))
            append(suffix)
        }
    }

    private suspend fun fetchFromServer(
        baseUrl: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        id: String? = null,
        isrc: String? = null,
    ): LyricsResponse? = runCatching {
        client.get(baseUrl.let { if (it.endsWith("/")) it else "$it/" } + "v2/lyrics/get") {
            parameter("title", title)
            parameter("artist", artist)
            parameter("duration", duration)
            if (album != null) parameter("album", album)
            if (id != null) parameter("id", id)
            if (isrc != null) parameter("isrc", isrc)
        }.body<LyricsResponse>()
    }.getOrNull()
}
