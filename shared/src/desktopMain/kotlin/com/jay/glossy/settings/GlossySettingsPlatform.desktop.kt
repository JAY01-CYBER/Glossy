package com.jay.glossy.settings

import java.io.File

actual object GlossySettingsPlatform {
    actual fun settingsFilePath(): String {
        val override = System.getenv("GLOSSY_SETTINGS_PATH")?.takeIf { it.isNotBlank() }
        val file =
            if (override != null) {
                File(override)
            } else {
                val configDir =
                    System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".config").absolutePath
                File(File(configDir, "glossy"), "settings.preferences_pb")
            }
        file.parentFile?.mkdirs()
        return file.absolutePath
    }
}
