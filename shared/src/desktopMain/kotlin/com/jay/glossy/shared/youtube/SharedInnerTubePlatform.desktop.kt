package com.jay.glossy.shared.youtube

import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.extraction.TokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun createInnerTubeHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        configureInnerTubeClient()
    }

internal actual fun createPlatformTokenProvider(logger: InnerTubeLogger): TokenProvider? = null

internal actual fun logInnerTubeEvent(event: InnerTubeLogEvent) {
    if (event.level == InnerTubeLogLevel.WARN || event.level == InnerTubeLogLevel.ERROR) {
        println("[InnerTubeX:${event.tag}] ${event.message}")
    }
}
