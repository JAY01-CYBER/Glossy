package com.chikku.glossy.listentogether

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.max

@OptIn(ExperimentalAtomicApi::class)
class ServerClock(
    private val elapsedRealtime: () -> Long,
) {
    private data class State(
        val serverOffsetMs: Double? = null,
        val bestRoundTripMs: Long = Long.MAX_VALUE,
    )

    private val state = AtomicReference(State())

    fun reset() {
        state.store(State())
    }

    fun recordPong(
        clientTime: Long,
        serverReceiveTime: Long,
        serverSendTime: Long,
    ): Boolean {
        val receivedAt = elapsedRealtime()
        if (clientTime <= 0L || clientTime > receivedAt || receivedAt - clientTime > MAX_SAMPLE_AGE_MS) return false
        if (serverReceiveTime <= 0L || serverSendTime < serverReceiveTime) return false

        val roundTrip = receivedAt - clientTime
        val serverProcessing = serverSendTime - serverReceiveTime
        val networkRoundTrip = max(0L, roundTrip - serverProcessing)
        val sampleOffset = serverSendTime + networkRoundTrip / 2.0 - receivedAt

        while (true) {
            val current = state.load()
            val previousOffset = current.serverOffsetMs
            val bestRoundTripMs = minOf(current.bestRoundTripMs, networkRoundTrip)
            val weight = if (networkRoundTrip <= bestRoundTripMs + GOOD_SAMPLE_MARGIN_MS) 0.25 else 0.05
            val nextOffset = previousOffset?.let { it + weight * (sampleOffset - it) } ?: sampleOffset
            val next = State(serverOffsetMs = nextOffset, bestRoundTripMs = bestRoundTripMs)
            if (state.compareAndSet(current, next)) return previousOffset == null
        }
    }

    fun now(): Long? = state.load().serverOffsetMs?.let { (elapsedRealtime() + it).toLong() }

    fun positionAt(
        position: Long,
        effectiveAtServerTime: Long?,
        isPlaying: Boolean,
    ): Long {
        if (!isPlaying || effectiveAtServerTime == null || effectiveAtServerTime <= 0L) return position
        val serverNow = now() ?: return position
        return position + max(0L, serverNow - effectiveAtServerTime)
    }

    private companion object {
        const val MAX_SAMPLE_AGE_MS = 60_000L
        const val GOOD_SAMPLE_MARGIN_MS = 50L
    }
}
