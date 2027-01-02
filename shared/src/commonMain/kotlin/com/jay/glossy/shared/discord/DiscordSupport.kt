/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.discord

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.http.Url
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

expect class DiscordLock()

expect fun <T> discordSynchronized(
    lock: DiscordLock,
    block: () -> T,
): T

internal class AtomicLongBox(
    initial: Long = 0L,
) {
    private val lock = DiscordLock()
    private var current: Long = initial

    var value: Long
        get() = discordSynchronized(lock) { current }
        set(v) {
            discordSynchronized(lock) { current = v }
        }

    fun getAndIncrement(): Long =
        discordSynchronized(lock) {
            val prev = current
            current = prev + 1L
            prev
        }

    fun incrementAndGet(): Long =
        discordSynchronized(lock) {
            current += 1L
            current
        }
}

internal fun atomicLong(initial: Long = 0L): AtomicLongBox = AtomicLongBox(initial)

data class QueuePlaylist(
    val id: String,
    val title: String,
)

internal object DiscordBuildConfig {
    const val APP_VERSION: String = "0.0.5"
}

internal object DiscordClock {
    fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()
}

internal object DiscordLogger {
    fun d(tag: String, message: String) = Unit
    fun i(tag: String, message: String) = Unit
    fun w(tag: String, message: String, throwable: Throwable? = null) = Unit
    fun e(tag: String, message: String, throwable: Throwable? = null) = Unit
}

internal enum class DiscordEventKind {
    SYNC,
    NETWORK,
}

internal object DiscordEventLog {
    fun info(kind: DiscordEventKind, message: String) = Unit
    fun info(kind: DiscordEventKind, tag: String, message: String) = Unit
    fun warn(kind: DiscordEventKind, message: String) = Unit
    fun warn(kind: DiscordEventKind, tag: String, message: String) = Unit
    fun error(kind: DiscordEventKind, tag: String, message: String, throwable: Throwable? = null) = Unit
    fun error(kind: DiscordEventKind, message: String, throwable: Throwable? = null) = Unit
}

internal data class DiscordNetworkSnapshot(
    val connected: Boolean = true,
)

internal object DiscordNetworkStateStore {
    private val _state = MutableStateFlow(DiscordNetworkSnapshot(connected = true))
    val state: StateFlow<DiscordNetworkSnapshot> = _state.asStateFlow()
    val current: DiscordNetworkSnapshot get() = _state.value

    fun updateConnected(connected: Boolean) {
        _state.value = DiscordNetworkSnapshot(connected = connected)
    }
}

class DiscordSettings {
    var enableDiscordIntegration by mutableStateOf(false)
    var discordPendingAuthSession by mutableStateOf("")
    var discordUsername by mutableStateOf("")
    var discordName by mutableStateOf("")
    var discordAvatar by mutableStateOf("")
    var discordAccessToken by mutableStateOf("")
    var discordRefreshToken by mutableStateOf("")
    var discordExpiresAt by mutableLongStateOf(0L)
    var discordDeviceVendorId by mutableStateOf("")
    var discordClientUuid by mutableStateOf("")

    companion object {
        val shared: DiscordSettings = DiscordSettings()
    }
}

internal object DiscordShareUrls {
    fun album(browseId: String): String = "https://music.youtube.com/browse/$browseId"
}

private val youtubeVideoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")

internal fun isYouTubeVideoId(id: String): Boolean = youtubeVideoIdRegex.matches(id)

internal fun String.isAlbumBrowseId(): Boolean = startsWith("MPREb_")

internal fun isAllowedRemoteArtworkUrl(url: String): Boolean {
    val parsed = runCatching { Url(url) }.getOrNull() ?: return false
    val host = parsed.host.lowercase()
    if (host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1") return false
    return true
}

internal fun hasHttpTransportFailureInCauseChain(throwable: Throwable?): Boolean {
    var current = throwable
    var depth = 0
    while (current != null && depth < 12) {
        val name = current::class.simpleName.orEmpty()
        if (
            name.contains("IOException", ignoreCase = true) ||
            name.contains("Timeout", ignoreCase = true) ||
            name.contains("Connect", ignoreCase = true) ||
            name.contains("UnresolvedAddress", ignoreCase = true) ||
            name.contains("Closed", ignoreCase = true)
        ) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}

internal fun Throwable.hasHttpTransportFailureInCauseChain(): Boolean =
    hasHttpTransportFailureInCauseChain(this)
