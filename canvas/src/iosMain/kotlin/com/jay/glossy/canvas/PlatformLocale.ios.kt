package com.jay.glossy.canvas

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode

internal actual fun currentCountryCode(): String =
    (NSLocale.currentLocale.objectForKey(NSLocaleCountryCode) as? String) ?: ""
