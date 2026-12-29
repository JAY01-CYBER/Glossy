package com.jay.glossy.canvas

internal actual fun currentCountryCode(): String = java.util.Locale.getDefault().country
