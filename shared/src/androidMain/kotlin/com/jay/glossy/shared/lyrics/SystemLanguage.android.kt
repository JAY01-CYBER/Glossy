package com.jay.glossy.shared.lyrics

import java.util.Locale

internal actual fun getSystemLanguage(): String = Locale.getDefault().toLanguageTag()
