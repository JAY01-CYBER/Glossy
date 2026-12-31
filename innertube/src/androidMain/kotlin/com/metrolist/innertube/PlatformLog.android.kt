package com.metrolist.innertube

import timber.log.Timber

internal actual fun platformLog(level: InnerTubeLogLevel, throwable: Throwable?, message: String) {
    when (level) {
        InnerTubeLogLevel.DEBUG -> Timber.d(message)
        InnerTubeLogLevel.WARN -> if (throwable != null) Timber.w(throwable, message) else Timber.w(message)
        InnerTubeLogLevel.ERROR -> if (throwable != null) Timber.e(throwable, message) else Timber.e(message)
    }
}

internal actual fun newPipePlayer(videoId: String): List<Pair<Int, String>> =
    NewPipeExtractor.newPipePlayer(videoId)
