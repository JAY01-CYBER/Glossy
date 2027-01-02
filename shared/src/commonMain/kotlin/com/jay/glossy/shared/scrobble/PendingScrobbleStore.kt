/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.scrobble

import com.jay.glossy.constants.PendingScrobblesJsonKey
import com.jay.glossy.settings.GlossyDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Clock

@Serializable
enum class ScrobbleProvider {
    LAST_FM,
    LISTEN_BRAINZ,
}

@Serializable
data class PendingScrobble(
    val id: String,
    val provider: ScrobbleProvider,
    val account: String,
    val track: String,
    val artist: String,
    val album: String? = null,
    val durationSec: Int? = null,
    val timestamp: Long,
    val attemptCount: Int = 0,
    val nextAttemptAtMs: Long = 0L,
)

/**
 * KMP persistent offline scrobble queue backed by [GlossyDataStore].
 * Stores failed retryable scrobbles with exponential backoff until delivery succeeds.
 */
object PendingScrobbleStore {
    private const val MAX_ENTRIES = 500
    private const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
    private const val MAX_ATTEMPTS = 12

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    private val mutex = Mutex()
    private var loaded = false
    private val entries = LinkedHashMap<String, PendingScrobble>()

    private val _pending = MutableStateFlow<List<PendingScrobble>>(emptyList())
    val pending: StateFlow<List<PendingScrobble>> = _pending.asStateFlow()

    suspend fun all(): List<PendingScrobble> =
        mutex.withLock {
            ensureLoadedLocked()
            entries.values.toList()
        }

    suspend fun enqueue(scrobble: PendingScrobble) {
        mutex.withLock {
            ensureLoadedLocked()
            entries[scrobble.id] = scrobble
            pruneLocked()
            persistLocked()
        }
    }

    suspend fun remove(id: String) {
        mutex.withLock {
            ensureLoadedLocked()
            if (entries.remove(id) != null) {
                persistLocked()
            }
        }
    }

    suspend fun markAttemptFailed(
        id: String,
        retryAfterMs: Long? = null,
    ) {
        mutex.withLock {
            ensureLoadedLocked()
            val current = entries[id] ?: return
            val nextAttempt = current.attemptCount + 1
            if (nextAttempt >= MAX_ATTEMPTS) {
                entries.remove(id)
            } else {
                val nowMs = Clock.System.now().toEpochMilliseconds()
                val delayMs = retryAfterMs?.coerceAtLeast(1_000L) ?: backoffMs(nextAttempt)
                entries[id] =
                    current.copy(
                        attemptCount = nextAttempt,
                        nextAttemptAtMs = nowMs + delayMs,
                    )
            }
            pruneLocked()
            persistLocked()
        }
    }

    suspend fun clear(provider: ScrobbleProvider? = null) {
        mutex.withLock {
            ensureLoadedLocked()
            if (provider == null) {
                entries.clear()
            } else {
                entries.entries.removeAll { it.value.provider == provider }
            }
            persistLocked()
        }
    }

    suspend fun resetBackoff(provider: ScrobbleProvider? = null) {
        mutex.withLock {
            ensureLoadedLocked()
            var changed = false
            for (key in entries.keys.toList()) {
                val item = entries[key] ?: continue
                if (provider == null || item.provider == provider) {
                    entries[key] = item.copy(nextAttemptAtMs = 0L)
                    changed = true
                }
            }
            if (changed) persistLocked()
        }
    }

    private fun backoffMs(attempt: Int): Long =
        when (attempt) {
            1 -> 30_000L
            2 -> 60_000L
            3 -> 120_000L
            4 -> 300_000L
            5 -> 900_000L
            6 -> 1_800_000L
            else -> 3_600_000L
        }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val raw =
            runCatching { GlossyDataStore.dataStore.data.first()[PendingScrobblesJsonKey] }
                .getOrNull()
                .orEmpty()
        if (raw.isNotBlank() && raw != "[]") {
            val decoded = runCatching { json.decodeFromString<List<PendingScrobble>>(raw) }.getOrDefault(emptyList())
            decoded.forEach { entries[it.id] = it }
            pruneLocked()
        }
        _pending.value = entries.values.toList()
    }

    private fun pruneLocked() {
        val cutoffSec = (Clock.System.now().toEpochMilliseconds() - MAX_AGE_MS) / 1000L
        entries.entries.removeAll { it.value.timestamp < cutoffSec }
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
    }

    private suspend fun persistLocked() {
        val list = entries.values.toList()
        _pending.value = list
        runCatching {
            val encoded = json.encodeToString(list)
            GlossyDataStore.edit { it[PendingScrobblesJsonKey] = encoded }
        }
    }
}
