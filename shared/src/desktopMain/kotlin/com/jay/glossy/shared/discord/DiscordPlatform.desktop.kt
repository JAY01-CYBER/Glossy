/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.discord

import java.awt.Desktop
import java.net.URI

private val osName: String = System.getProperty("os.name").orEmpty()

actual val platformOs: String =
    when {
        osName.contains("win", ignoreCase = true) -> "Windows"
        osName.contains("mac", ignoreCase = true) -> "Mac OS X"
        else -> "Linux"
    }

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
    val opened =
        runCatching {
            check(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
            Desktop.getDesktop().browse(URI(url))
        }.isSuccess
    if (!opened) {
        val cmd =
            when {
                osName.contains("mac", ignoreCase = true) -> "open"
                osName.contains("win", ignoreCase = true) -> null
                else -> "xdg-open"
            }
        if (cmd != null) {
            runCatching { ProcessBuilder(cmd, url).start() }
        }
    }
}
