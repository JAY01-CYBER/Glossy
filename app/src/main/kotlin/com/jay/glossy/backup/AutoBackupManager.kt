/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.backup

import android.content.Context
import android.net.Uri
import com.jay.glossy.db.InternalDatabase
import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.extensions.div
import com.jay.glossy.extensions.zipOutputStream
import com.jay.glossy.shared.backup.AutoBackupFrequency
import com.jay.glossy.shared.backup.isAutoBackupDue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry

data class AutoBackupEntry(
    val file: File,
    val name: String,
    val createdAtMs: Long,
    val sizeBytes: Long,
)

data class AutoBackupState(
    val enabled: Boolean,
    val frequency: AutoBackupFrequency,
    val lastSuccessEpochMs: Long,
    val entries: List<AutoBackupEntry>,
)

object AutoBackupManager {
    private const val PREFS_NAME = "glossy_auto_backup_prefs"
    private const val KEY_ENABLED = "auto_backup_enabled"
    private const val KEY_FREQUENCY = "auto_backup_frequency"
    private const val KEY_LAST_SUCCESS = "auto_backup_last_success_ms"
    private const val AUTO_BACKUP_DIR = "auto_backups"
    private const val SETTINGS_FILENAME = "settings.preferences_pb"
    private const val MAX_KEEP_COUNT = 5

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun backupDirectory(context: Context): File =
        File(context.applicationContext.filesDir, AUTO_BACKUP_DIR).apply { mkdirs() }

    fun readState(context: Context): AutoBackupState {
        val p = prefs(context)
        val enabled = p.getBoolean(KEY_ENABLED, false)
        val freqName = p.getString(KEY_FREQUENCY, AutoBackupFrequency.WEEKLY.name).orEmpty()
        val frequency =
            runCatching { AutoBackupFrequency.fromSetting(freqName) }
                .getOrDefault(AutoBackupFrequency.WEEKLY)
        val lastSuccess = p.getLong(KEY_LAST_SUCCESS, 0L)
        return AutoBackupState(
            enabled = enabled,
            frequency = frequency,
            lastSuccessEpochMs = lastSuccess,
            entries = listBackups(context),
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setFrequency(context: Context, frequency: AutoBackupFrequency) {
        prefs(context).edit().putString(KEY_FREQUENCY, frequency.name).apply()
    }

    fun listBackups(context: Context): List<AutoBackupEntry> {
        val dir = backupDirectory(context)
        return dir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".backup", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                AutoBackupEntry(
                    file = file,
                    name = file.name,
                    createdAtMs = file.lastModified(),
                    sizeBytes = file.length(),
                )
            }
    }

    fun deleteBackup(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun uriFor(entry: AutoBackupEntry): Uri = Uri.fromFile(entry.file)

    suspend fun runIfDue(
        context: Context,
        database: MusicDatabase,
    ): Boolean {
        val state = readState(context)
        if (!state.enabled) return false
        val now = System.currentTimeMillis()
        if (!isAutoBackupDue(state.lastSuccessEpochMs, now, state.frequency)) return false
        return createAutoBackup(context, database).isSuccess
    }

    suspend fun createAutoBackup(
        context: Context,
        database: MusicDatabase,
    ): Result<AutoBackupEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val dir = backupDirectory(appContext)
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val targetFile = File(dir, "Glossy_Auto_$timestamp.backup")

                database.checkpoint()

                targetFile.outputStream().buffered().zipOutputStream().use { outputStream ->
                    val settingsFile = appContext.filesDir / "datastore" / SETTINGS_FILENAME
                    if (settingsFile.exists()) {
                        settingsFile.inputStream().buffered().use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(SETTINGS_FILENAME))
                            inputStream.copyTo(outputStream)
                        }
                    }

                    val dbPath = database.openHelper.writableDatabase.path
                    if (dbPath != null) {
                        FileInputStream(dbPath).use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                            inputStream.copyTo(outputStream)
                        }
                        val walFile = File("$dbPath-wal")
                        if (walFile.exists()) {
                            FileInputStream(walFile).use { inputStream ->
                                outputStream.putNextEntry(ZipEntry("${InternalDatabase.DB_NAME}-wal"))
                                inputStream.copyTo(outputStream)
                            }
                        }
                        val shmFile = File("$dbPath-shm")
                        if (shmFile.exists()) {
                            FileInputStream(shmFile).use { inputStream ->
                                outputStream.putNextEntry(ZipEntry("${InternalDatabase.DB_NAME}-shm"))
                                inputStream.copyTo(outputStream)
                            }
                        }
                    }
                }

                prefs(appContext).edit().putLong(KEY_LAST_SUCCESS, System.currentTimeMillis()).apply()

                val all = listBackups(appContext)
                if (all.size > MAX_KEEP_COUNT) {
                    all.drop(MAX_KEEP_COUNT).forEach { runCatching { it.file.delete() } }
                }

                AutoBackupEntry(
                    file = targetFile,
                    name = targetFile.name,
                    createdAtMs = targetFile.lastModified(),
                    sizeBytes = targetFile.length(),
                )
            }
        }

    fun formatTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Never"
        return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(epochMs))
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }
}
