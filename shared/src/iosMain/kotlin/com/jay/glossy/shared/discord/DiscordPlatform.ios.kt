/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.discord

import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

actual val platformOs: String = "iOS"

actual class DiscordLock actual constructor() {
    internal val native = NSRecursiveLock()
}

actual inline fun <T> discordSynchronized(
    lock: DiscordLock,
    block: () -> T,
): T {
    lock.native.lock()
    return try {
        block()
    } finally {
        lock.native.unlock()
    }
}

actual object DiscordTokenStore {
    private val s: DiscordSettings get() = DiscordSettings.shared

    actual fun storeFull(
        accessToken: String,
        refreshToken: String,
        expiresInSec: Long,
    ) {
        s.discordAccessToken = accessToken
        s.discordRefreshToken = refreshToken
        s.discordExpiresAt = (DiscordClock.nowMs() / 1000L) + expiresInSec
    }

    actual fun retrieve(): String? = s.discordAccessToken.takeIf { it.isNotEmpty() }

    actual fun getRefreshToken(): String? = s.discordRefreshToken.takeIf { it.isNotEmpty() }

    actual fun getExpiresAt(): Long = s.discordExpiresAt

    actual fun clear() {
        s.discordAccessToken = ""
        s.discordRefreshToken = ""
        s.discordExpiresAt = 0L
        s.discordDeviceVendorId = ""
        s.discordClientUuid = ""
    }
}

actual fun openDiscordUrl(
    url: String,
    context: Any?,
) {
    val nsUrl = NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any?>(), completionHandler = null)
}
