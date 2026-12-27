package com.jay.glossy.shared.youtube

import android.content.Context
import android.util.Log
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.potoken.WebViewTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

@Volatile
private var sharedApplicationContext: Context? = null

fun initSharedAndroid(context: Context) {
    sharedApplicationContext = context.applicationContext
}

internal actual fun createInnerTubeHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        configureInnerTubeClient()
    }

internal actual fun createPlatformTokenProvider(logger: InnerTubeLogger): TokenProvider? =
    sharedApplicationContext?.let { ctx ->
        WebViewTokenProvider(
            context = ctx,
            logger = logger,
        )
    }

internal actual fun logInnerTubeEvent(event: InnerTubeLogEvent) {
    val tag = "InnerTubeX:${event.tag}"
    val msg = if (event.mediaId != null) "[${event.mediaId}] ${event.message}" else event.message
    when (event.level) {
        InnerTubeLogLevel.DEBUG -> Log.d(tag, msg)
        InnerTubeLogLevel.INFO -> Log.i(tag, msg)
        InnerTubeLogLevel.WARN -> Log.w(tag, msg)
        InnerTubeLogLevel.ERROR -> Log.e(tag, msg)
    }
}
