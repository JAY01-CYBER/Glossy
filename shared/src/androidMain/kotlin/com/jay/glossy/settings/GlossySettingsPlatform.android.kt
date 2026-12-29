package com.jay.glossy.settings

import com.jay.glossy.shared.youtube.sharedAndroidContext
import java.io.File

actual object GlossySettingsPlatform {
    actual fun settingsFilePath(): String {
        val context = checkNotNull(sharedAndroidContext) {
            "initSharedAndroid(context) must run before GlossyDataStore is used on Android"
        }
        val directory = File(context.filesDir, "datastore")
        if (!directory.isDirectory) {
            directory.mkdirs()
        }
        return File(directory, "settings.preferences_pb").absolutePath
    }
}
