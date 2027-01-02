/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.scrobble

import com.jay.glossy.constants.LastFmSessionExpiredKey
import com.jay.glossy.settings.GlossyDataStore
import com.metrolist.lastfm.LastFM
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.min
import kotlin.time.Clock

data class ScrobbleTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSec: Int = 0,
)

/**
 * Unified KMP scrobble timer, multi-provider dispatcher, and offline retry manager.
 * Shared across Android, Desktop, and iOS.
 */
class SharedScrobbleEngine(
    private val scope: CoroutineScope,
    var minSongDuration: Int = LastFM.DEFAULT_SCROBBLE_MIN_SONG_DURATION,
    var scrobbleDelayPercent: Float = LastFM.DEFAULT_SCROBBLE_DELAY_PERCENT,
    var scrobbleDelaySeconds: Int = LastFM.DEFAULT_SCROBBLE_DELAY_SECONDS,
    private val onError: (Throwable) -> Unit = {},
) {
    private var scrobbleJob: Job? = null
    private var retryJob: Job? = null
    private var scrobbleRemainingMillis: Long = 0L
    private var scrobbleTimerStartedAt: Long = 0L
    private var songStartedAtSec: Long = 0L
    private var songStarted = false
    private val flushMutex = Mutex()

    var lastFmEnabled: Boolean = false
    var lastFmUsername: String = ""
    var useNowPlaying: Boolean = true
    var listenBrainzToken: String? = null
    var listenBrainzUsername: String = ""

    init {
        scope.launch {
            PendingScrobbleStore.all()
            flushPending(force = false)
        }
    }

    fun destroy() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        retryJob?.cancel()
        retryJob = null
        scrobbleRemainingMillis = 0L
        scrobbleTimerStartedAt = 0L
        songStartedAtSec = 0L
        songStarted = false
    }

    fun onSongStart(
        track: ScrobbleTrack?,
        durationMs: Long? = null,
    ) {
        if (track == null || track.title.isBlank() || track.artist.isBlank()) return
        songStartedAtSec = nowMs() / 1000L
        songStarted = true
        startScrobbleTimer(track, durationMs)
        if (useNowPlaying) {
            updateNowPlaying(track)
        }
        scope.launch { flushPending(force = false) }
    }

    fun onSongResume(track: ScrobbleTrack) {
        resumeScrobbleTimer(track)
    }

    fun onSongPause() {
        pauseScrobbleTimer()
    }

    fun onSongStop() {
        stopScrobbleTimer()
        songStarted = false
    }

    fun onPlayerStateChanged(
        isPlaying: Boolean,
        track: ScrobbleTrack?,
        durationMs: Long? = null,
    ) {
        if (track == null) return
        if (isPlaying) {
            if (!songStarted) {
                onSongStart(track, durationMs)
            } else {
                onSongResume(track)
            }
        } else {
            onSongPause()
        }
    }

    fun triggerFlush(force: Boolean = true) {
        scope.launch { flushPending(force = force) }
    }

    private fun startScrobbleTimer(
        track: ScrobbleTrack,
        durationMs: Long? = null,
    ) {
        scrobbleJob?.cancel()
        val effectiveDurationSec =
            durationMs?.takeIf { it > 0L }?.div(1000L)?.toInt() ?: track.durationSec

        if (effectiveDurationSec <= minSongDuration) return

        val thresholdMs = (effectiveDurationSec * 1000L * scrobbleDelayPercent).toLong()
        scrobbleRemainingMillis = min(thresholdMs, scrobbleDelaySeconds * 1000L)

        if (scrobbleRemainingMillis <= 0L) {
            scrobbleSong(track, effectiveDurationSec)
            return
        }
        scrobbleTimerStartedAt = nowMs()
        scrobbleJob =
            scope.launch {
                delay(scrobbleRemainingMillis)
                scrobbleSong(track, effectiveDurationSec)
                scrobbleJob = null
            }
    }

    private fun pauseScrobbleTimer() {
        scrobbleJob?.cancel()
        if (scrobbleTimerStartedAt != 0L) {
            val elapsed = nowMs() - scrobbleTimerStartedAt
            scrobbleRemainingMillis = (scrobbleRemainingMillis - elapsed).coerceAtLeast(0L)
            scrobbleTimerStartedAt = 0L
        }
    }

    private fun resumeScrobbleTimer(track: ScrobbleTrack) {
        if (scrobbleRemainingMillis <= 0L) return
        scrobbleJob?.cancel()
        scrobbleTimerStartedAt = nowMs()
        scrobbleJob =
            scope.launch {
                delay(scrobbleRemainingMillis)
                scrobbleSong(track, track.durationSec)
                scrobbleJob = null
            }
    }

    private fun stopScrobbleTimer() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        scrobbleRemainingMillis = 0L
        scrobbleTimerStartedAt = 0L
    }

    private fun canScrobbleLastFm(): Boolean =
        lastFmEnabled && LastFM.isInitialized() && !LastFM.sessionKey.isNullOrBlank()

    private fun updateNowPlaying(track: ScrobbleTrack) {
        val lbToken = listenBrainzToken?.takeIf { it.isNotBlank() }
        val durationSec = track.durationSec.takeIf { it > 0 }
        scope.launch {
            if (canScrobbleLastFm()) {
                LastFM.updateNowPlaying(
                    artist = track.artist,
                    track = track.title,
                    album = track.album,
                    duration = durationSec,
                ).onFailure { err ->
                    if (classifyScrobbleFailure(err) == ScrobbleFailureDisposition.AUTHENTICATION) {
                        markLastFmSessionExpired(true)
                    }
                }
            }
            if (lbToken != null) {
                ListenBrainz.submitNowPlaying(
                    token = lbToken,
                    artist = track.artist,
                    track = track.title,
                    album = track.album,
                    durationMs = durationSec?.toLong()?.times(1000L),
                ).onFailure(onError)
            }
        }
    }

    private fun scrobbleSong(
        track: ScrobbleTrack,
        effectiveDurationSec: Int,
    ) {
        val startedAt = songStartedAtSec.takeIf { it > 0L } ?: (nowMs() / 1000L)
        val durationSec = effectiveDurationSec.takeIf { it > 0 } ?: track.durationSec.takeIf { it > 0 }
        val lbToken = listenBrainzToken?.takeIf { it.isNotBlank() }

        scope.launch {
            if (canScrobbleLastFm()) {
                val entry =
                    PendingScrobble(
                        id = "lfm:${track.id}:$startedAt",
                        provider = ScrobbleProvider.LAST_FM,
                        account = lastFmUsername,
                        track = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationSec = durationSec,
                        timestamp = startedAt,
                    )
                deliverOrQueue(entry)
            }
            if (lbToken != null) {
                val entry =
                    PendingScrobble(
                        id = "lb:${track.id}:$startedAt",
                        provider = ScrobbleProvider.LISTEN_BRAINZ,
                        account = listenBrainzUsername,
                        track = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationSec = durationSec,
                        timestamp = startedAt,
                    )
                deliverOrQueue(entry)
            }
            flushPending(force = false)
        }
    }

    private suspend fun deliverOrQueue(entry: PendingScrobble) {
        val result = sendEntry(entry)
        result.onSuccess {
            if (entry.provider == ScrobbleProvider.LAST_FM) {
                markLastFmSessionExpired(false)
            }
            PendingScrobbleStore.remove(entry.id)
        }.onFailure { err ->
            if (err is CancellationException) throw err
            when (classifyScrobbleFailure(err)) {
                ScrobbleFailureDisposition.RETRY -> {
                    val retryAfter = (err as? ScrobbleApiException)?.retryAfterMs
                    PendingScrobbleStore.enqueue(
                        entry.copy(
                            attemptCount = 1,
                            nextAttemptAtMs = nowMs() + (retryAfter ?: 30_000L),
                        ),
                    )
                    scheduleNextRetry()
                }
                ScrobbleFailureDisposition.AUTHENTICATION -> {
                    if (entry.provider == ScrobbleProvider.LAST_FM) {
                        markLastFmSessionExpired(true)
                        PendingScrobbleStore.enqueue(
                            entry.copy(
                                attemptCount = entry.attemptCount + 1,
                                nextAttemptAtMs = nowMs() + 300_000L,
                            ),
                        )
                    }
                    onError(err)
                }
                ScrobbleFailureDisposition.PERMANENT -> {
                    onError(err)
                }
            }
        }
    }

    suspend fun flushPending(force: Boolean) {
        flushMutex.withLock {
            if (force) {
                PendingScrobbleStore.resetBackoff()
            }
            val now = nowMs()
            val queue = PendingScrobbleStore.all()
            if (queue.isEmpty()) return

            var earliestNextMs = Long.MAX_VALUE
            for (item in queue) {
                if (!force && item.nextAttemptAtMs > now) {
                    earliestNextMs = min(earliestNextMs, item.nextAttemptAtMs)
                    continue
                }
                val canRun =
                    when (item.provider) {
                        ScrobbleProvider.LAST_FM -> canScrobbleLastFm()
                        ScrobbleProvider.LISTEN_BRAINZ -> !listenBrainzToken.isNullOrBlank()
                    }
                if (!canRun) continue

                val res = sendEntry(item)
                res.onSuccess {
                    if (item.provider == ScrobbleProvider.LAST_FM) {
                        markLastFmSessionExpired(false)
                    }
                    PendingScrobbleStore.remove(item.id)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    when (classifyScrobbleFailure(err)) {
                        ScrobbleFailureDisposition.RETRY -> {
                            val retryAfter = (err as? ScrobbleApiException)?.retryAfterMs
                            PendingScrobbleStore.markAttemptFailed(item.id, retryAfter)
                        }
                        ScrobbleFailureDisposition.AUTHENTICATION -> {
                            if (item.provider == ScrobbleProvider.LAST_FM) {
                                markLastFmSessionExpired(true)
                            }
                            PendingScrobbleStore.markAttemptFailed(item.id, retryAfterMs = 300_000L)
                        }
                        ScrobbleFailureDisposition.PERMANENT -> {
                            PendingScrobbleStore.remove(item.id)
                        }
                    }
                }
            }
            scheduleNextRetry()
        }
    }

    private fun scheduleNextRetry() {
        val nextDue =
            PendingScrobbleStore.pending.value
                .minOfOrNull { it.nextAttemptAtMs }
                ?: return
        val waitMs = (nextDue - nowMs()).coerceIn(5_000L, 3_600_000L)
        retryJob?.cancel()
        retryJob =
            scope.launch {
                delay(waitMs)
                flushPending(force = false)
            }
    }

    private suspend fun sendEntry(entry: PendingScrobble): Result<Unit> =
        when (entry.provider) {
            ScrobbleProvider.LAST_FM -> {
                LastFM.scrobble(
                    artist = entry.artist,
                    track = entry.track,
                    timestamp = entry.timestamp,
                    album = entry.album,
                    duration = entry.durationSec,
                ).map { Unit }
            }
            ScrobbleProvider.LISTEN_BRAINZ -> {
                val token =
                    listenBrainzToken?.takeIf { it.isNotBlank() }
                        ?: return Result.failure(
                            ScrobbleApiException("ListenBrainz token missing", ScrobbleFailureDisposition.AUTHENTICATION),
                        )
                ListenBrainz.scrobble(
                    token = token,
                    artist = entry.artist,
                    track = entry.track,
                    album = entry.album,
                    durationMs = entry.durationSec?.toLong()?.times(1000L),
                    listenedAt = entry.timestamp,
                )
            }
        }

    private fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

    companion object {
        private val _lastFmSessionExpired = MutableStateFlow(false)
        val lastFmSessionExpired: StateFlow<Boolean> = _lastFmSessionExpired.asStateFlow()

        suspend fun markLastFmSessionExpired(expired: Boolean) {
            _lastFmSessionExpired.value = expired
            runCatching {
                GlossyDataStore.edit { it[LastFmSessionExpiredKey] = expired }
            }
        }

        /** Flushes pending offline scrobbles directly from Settings UI using active credentials. */
        suspend fun flushPendingDirectly(
            lastFmEnabled: Boolean,
            listenBrainzToken: String?,
        ) {
            PendingScrobbleStore.resetBackoff()
            for (item in PendingScrobbleStore.all()) {
                val res =
                    when (item.provider) {
                        ScrobbleProvider.LAST_FM -> {
                            if (!lastFmEnabled || !LastFM.isInitialized() || LastFM.sessionKey.isNullOrBlank()) {
                                continue
                            }
                            LastFM.scrobble(
                                artist = item.artist,
                                track = item.track,
                                timestamp = item.timestamp,
                                album = item.album,
                                duration = item.durationSec,
                            ).map { Unit }
                        }
                        ScrobbleProvider.LISTEN_BRAINZ -> {
                            val token = listenBrainzToken?.takeIf { it.isNotBlank() } ?: continue
                            ListenBrainz.scrobble(
                                token = token,
                                artist = item.artist,
                                track = item.track,
                                album = item.album,
                                durationMs = item.durationSec?.toLong()?.times(1000L),
                                listenedAt = item.timestamp,
                            )
                        }
                    }
                res.onSuccess {
                    if (item.provider == ScrobbleProvider.LAST_FM) {
                        markLastFmSessionExpired(false)
                    }
                    PendingScrobbleStore.remove(item.id)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    when (classifyScrobbleFailure(err)) {
                        ScrobbleFailureDisposition.RETRY ->
                            PendingScrobbleStore.markAttemptFailed(item.id, (err as? ScrobbleApiException)?.retryAfterMs)
                        ScrobbleFailureDisposition.AUTHENTICATION -> {
                            if (item.provider == ScrobbleProvider.LAST_FM) markLastFmSessionExpired(true)
                            PendingScrobbleStore.markAttemptFailed(item.id, 300_000L)
                        }
                        ScrobbleFailureDisposition.PERMANENT ->
                            PendingScrobbleStore.remove(item.id)
                    }
                }
            }
        }
    }
}
