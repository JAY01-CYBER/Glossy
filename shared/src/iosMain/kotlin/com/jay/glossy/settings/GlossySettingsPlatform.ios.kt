package com.jay.glossy.settings

import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory

actual object GlossySettingsPlatform {
    actual fun settingsFilePath(): String {
        val directory = "${NSHomeDirectory()}/Library/Application Support/glossy"
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = directory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        return "$directory/settings.preferences_pb"
    }
}
