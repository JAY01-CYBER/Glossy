package com.jay.glossy.shared.lyrics

import platform.Foundation.NSLocale

internal actual fun getSystemLanguage(): String =
    (NSLocale.preferredLanguages.firstOrNull() as? String) ?: "en"
