/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.discord

import android.content.Context
import android.content.Intent
import android.net.Uri

actual val platformOs: String = "Android"

actual class DiscordLock actual constructor()

actual inline fun <T> discordSynchronized(
    lock: DiscordLock,
    block: () -> T,
): T = kotlin.synchronized(lock, block)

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
    val androidContext = context as? Context ?: return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        androidContext.startActivity(intent)
    }
}
