package com.metrolist.innertube

internal actual fun platformLog(level: InnerTubeLogLevel, throwable: Throwable?, message: String) {
    if (level == InnerTubeLogLevel.DEBUG) return
    val suffix = if (throwable != null) ": $throwable" else ""
    println("[InnerTube:${level.name}] $message$suffix")
}

internal actual fun newPipePlayer(videoId: String): List<Pair<Int, String>> = emptyList()
