/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.lyrics

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal actual fun lyprioHmacSha256(
    key: ByteArray,
    data: ByteArray,
): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(key, "HmacSHA256"))
    return mac.doFinal(data)
}

internal actual fun lyprioCurrentEpochMillis(): Long = System.currentTimeMillis()
