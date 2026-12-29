package com.jay.glossy.playback

import platform.Foundation.NSDate

internal actual fun currentEpochMillis(): Long =
    (NSDate().timeIntervalSince1970 * 1000.0).toLong()
