/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.jay.glossy.constants.CustomGreetingAnimationNameKey
import com.jay.glossy.constants.CustomGreetingAnimationPathKey
import com.jay.glossy.constants.GreetingAnimation
import com.jay.glossy.constants.GreetingAnimationKey
import com.jay.glossy.extensions.toEnum
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

sealed interface GreetingAnimationImport {
    data class Imported(val path: String, val name: String) : GreetingAnimationImport
    data object Unsupported : GreetingAnimationImport
    data object TooLarge : GreetingAnimationImport
    data object Failed : GreetingAnimationImport
}

/**
 * Durable storage for the listener's imported greeting animation.
 *
 * The clip lives in its own directory under `filesDir` instead of the root
 * files directory so future file cleanups cannot touch it, and its metadata is
 * mirrored in a small sidecar file. The DataStore preference is only a pointer:
 * if the preferences file is lost or restored on another device, the sidecar
 * and the clip recover the path, name and selection on the next launch.
 */
object GreetingAnimationStorage {
    const val BACKUP_ENTRY_PREFIX = "greeting_animations/"

    private const val DIRECTORY_NAME = "greeting_animations"
    private const val RESTORE_DIRECTORY_NAME = "greeting_animations_restore"
    private const val FILE_STEM = "custom"
    private const val META_FILE_NAME = "custom.properties"
    private const val META_NAME = "name"
    private const val META_SELECTED = "selected"
    private const val MAX_IMPORT_BYTES = 10L * 1024L * 1024L
    private val SUPPORTED_EXTENSIONS = setOf("mp4", "gif", "mov", "webm")

    private data class Meta(val name: String = "", val selected: Boolean = false)

    private fun storageDirectory(context: Context): File =
        File(context.applicationContext.filesDir, DIRECTORY_NAME).apply {
            if (!isDirectory) mkdirs()
        }

    private fun metaFile(context: Context): File =
        File(storageDirectory(context), META_FILE_NAME)

    private fun isValidExtension(extension: String): Boolean =
        extension.lowercase() in SUPPORTED_EXTENSIONS

    fun isValidBackupFileName(name: String): Boolean =
        name == META_FILE_NAME ||
            (name.startsWith("$FILE_STEM.") &&
                !name.contains('/') &&
                !name.contains('\\') &&
                isValidExtension(name.substringAfterLast('.', "")))

    private fun legacyFiles(context: Context): List<File> =
        context.applicationContext.filesDir.listFiles()?.filter { file ->
            file.isFile &&
                file.name.startsWith("greeting_animation.") &&
                isValidExtension(file.extension) &&
                file.length() > 0L
        }.orEmpty()

    private fun findPersistentFile(context: Context): File? {
        val candidates = storageDirectory(context).listFiles()?.filter { file ->
            file.isFile &&
                file.name.startsWith("$FILE_STEM.") &&
                isValidExtension(file.extension) &&
                !file.name.endsWith(".part") &&
                file.length() > 0L
        }.orEmpty()
        if (candidates.isEmpty()) return null
        val newest = candidates.maxByOrNull { it.lastModified() } ?: return null
        candidates.filter { it != newest }.forEach { it.delete() }
        return newest
    }

    private fun readMeta(context: Context): Meta {
        val file = metaFile(context)
        if (!file.isFile) return Meta()
        return runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            Meta(
                name = props.getProperty(META_NAME).orEmpty(),
                selected = props.getProperty(META_SELECTED)?.toBooleanStrictOrNull() ?: false,
            )
        }.getOrDefault(Meta())
    }

    @Synchronized
    private fun writeMeta(context: Context, meta: Meta) {
        val target = metaFile(context)
        val partial = File(target.parentFile, "${target.name}.part")
        runCatching {
            val props = Properties().apply {
                setProperty(META_NAME, meta.name)
                setProperty(META_SELECTED, meta.selected.toString())
            }
            FileOutputStream(partial).use { output ->
                props.store(output, null)
                output.fd.sync()
            }
            if (!moveAtomically(partial, target)) error("Could not replace greeting animation metadata")
        }.onFailure {
            partial.delete()
        }
    }

    private fun moveAtomically(source: File, target: File): Boolean {
        if (source == target) return true
        target.parentFile?.mkdirs()
        return runCatching {
            try {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            true
        }.getOrElse {
            source.delete()
            false
        }
    }

    private fun copyAtomically(source: File, target: File): Boolean {
        if (!source.isFile || source.length() <= 0L) return false
        val partial = File(target.parentFile, "${target.name}.part")
        return runCatching {
            source.inputStream().use { input ->
                FileOutputStream(partial).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            if (!moveAtomically(partial, target)) error("Atomic copy failed")
            true
        }.getOrElse {
            partial.delete()
            false
        }
    }

    @Synchronized
    private fun migrateLegacy(context: Context) {
        val legacy = legacyFiles(context)
        if (legacy.isEmpty()) return
        val persistent = findPersistentFile(context)
        val newestLegacy = legacy.maxByOrNull { it.lastModified() } ?: return
        if (persistent == null || newestLegacy.lastModified() > persistent.lastModified()) {
            val target = File(storageDirectory(context), "$FILE_STEM.${newestLegacy.extension.lowercase()}")
            if (copyAtomically(newestLegacy, target)) {
                storageDirectory(context).listFiles()?.filter {
                    it.isFile &&
                        it.name.startsWith("$FILE_STEM.") &&
                        isValidExtension(it.extension) &&
                        it != target
                }?.forEach { it.delete() }
            }
        }
        if (findPersistentFile(context) != null) {
            legacy.forEach { it.delete() }
        }
    }

    /**
     * Returns the usable clip file, falling back to the durable directory when
     * the saved path points at a stale location (another user, restored backup,
     * legacy files directory).
     */
    @Synchronized
    fun resolveFile(context: Context, storedPath: String): File? {
        fileFromStoredPath(storedPath)?.let { return it }
        findPersistentFile(context)?.let { return it }
        return legacyFiles(context).maxByOrNull { it.lastModified() }
    }

    private fun fileFromStoredPath(storedPath: String): File? {
        val path = storedPath.trim()
        if (path.isEmpty()) return null
        val direct =
            runCatching {
                when {
                    path.startsWith("file://") -> Uri.parse(path).path?.let(::File)
                    else -> File(path)
                }
            }.getOrNull() ?: return null
        return direct.takeIf { it.isFile && it.length() > 0L }
    }

    @Synchronized
    fun importFromUri(context: Context, uri: Uri): GreetingAnimationImport {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val displayName = queryDisplayName(appContext, uri)
        val extension =
            displayName
                ?.substringAfterLast('.', "")
                ?.lowercase()
                ?.takeIf(::isValidExtension)
                ?: extensionForMimeType(resolver.getType(uri))
                ?: uri.lastPathSegment
                    ?.substringAfterLast('.', "")
                    ?.lowercase()
                    ?.takeIf(::isValidExtension)
                ?: return GreetingAnimationImport.Unsupported
        val directory = storageDirectory(appContext)
        val target = File(directory, "$FILE_STEM.$extension")
        val partial = File(directory, "$FILE_STEM.$extension.part")
        return try {
            var total = 0L
            var tooLarge = false
            val source =
                resolver.openInputStream(uri)
                    ?: return GreetingAnimationImport.Failed
            source.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) {
                            tooLarge = true
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                    if (!tooLarge) output.fd.sync()
                }
            }
            if (tooLarge) {
                partial.delete()
                return GreetingAnimationImport.TooLarge
            }
            if (total == 0L) {
                partial.delete()
                return GreetingAnimationImport.Failed
            }
            if (!moveAtomically(partial, target)) return GreetingAnimationImport.Failed
            directory.listFiles()?.filter {
                it.isFile &&
                    it.name.startsWith("$FILE_STEM.") &&
                    isValidExtension(it.extension) &&
                    it != target
            }?.forEach { it.delete() }
            legacyFiles(appContext).forEach { it.delete() }
            val name = displayName?.takeIf { it.isNotBlank() } ?: target.name
            writeMeta(appContext, Meta(name = name, selected = true))
            GreetingAnimationImport.Imported(target.absolutePath, name)
        } catch (_: Exception) {
            partial.delete()
            GreetingAnimationImport.Failed
        }
    }

    /**
     * Records whether the listener currently wants the custom clip. The
     * DataStore flag is still the live choice; this sidecar lets a fresh or
     * restored preferences file recover the selection along with the clip.
     */
    @Synchronized
    fun recordSelection(context: Context, animation: GreetingAnimation, name: String = "") {
        val current = readMeta(context)
        val nextName = name.takeIf { it.isNotBlank() } ?: current.name
        writeMeta(
            context,
            Meta(
                name = nextName,
                selected = animation == GreetingAnimation.CUSTOM,
            ),
        )
    }

    /**
     * Runs once at app start: moves legacy clips into the durable directory,
     * repairs a stale/blank path preference, restores the original filename,
     * and falls back to the plain card if a custom selection has no file left.
     */
    suspend fun reconcile(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.dataStore.data.first()
        val storedPath = prefs[CustomGreetingAnimationPathKey].orEmpty()
        val storedName = prefs[CustomGreetingAnimationNameKey].orEmpty()
        val storedSelection = prefs[GreetingAnimationKey]

        val outcome =
            synchronized(this) {
                migrateLegacy(appContext)
                val directory = storageDirectory(appContext)
                val storedFile = fileFromStoredPath(storedPath)
                if (storedFile != null && storedFile.parentFile?.absolutePath != directory.absolutePath) {
                    val target = File(directory, "$FILE_STEM.${storedFile.extension.lowercase()}")
                    if (isValidExtension(storedFile.extension) && copyAtomically(storedFile, target)) {
                        if (storedFile.parentFile?.absolutePath == appContext.filesDir.absolutePath) {
                            storedFile.delete()
                        }
                    }
                }
                val file = findPersistentFile(appContext) ?: storedFile
                val meta = readMeta(appContext)
                val metaExists = metaFile(appContext).isFile
                val finalName = storedName.ifBlank { meta.name }.ifBlank { file?.name.orEmpty() }
                val selectionValue = storedSelection.toEnum<GreetingAnimation>(GreetingAnimation.OFF)
                val shouldSelectCustom =
                    storedSelection == null &&
                        file != null &&
                        (meta.selected || !metaExists)
                val effectiveSelection =
                    if (shouldSelectCustom) GreetingAnimation.CUSTOM else selectionValue
                val metaSelected = effectiveSelection == GreetingAnimation.CUSTOM && file != null
                if (meta.name != finalName || meta.selected != metaSelected) {
                    writeMeta(appContext, Meta(finalName, metaSelected))
                }
                ReconcileOutcome(file, finalName, shouldSelectCustom, selectionValue)
            }

        val file = outcome.file
        if (file != null) {
            val resolvedPath = file.absolutePath
            val needsUpdate =
                storedPath != resolvedPath ||
                    (outcome.finalName.isNotBlank() && storedName != outcome.finalName) ||
                    outcome.shouldSelectCustom
            if (needsUpdate) {
                appContext.safeDataStoreEdit { editable ->
                    editable[CustomGreetingAnimationPathKey] = resolvedPath
                    if (outcome.finalName.isNotBlank()) {
                        editable[CustomGreetingAnimationNameKey] = outcome.finalName
                    }
                    if (outcome.shouldSelectCustom) {
                        editable[GreetingAnimationKey] = GreetingAnimation.CUSTOM.name
                    }
                }
            }
        } else if (outcome.selectionValue == GreetingAnimation.CUSTOM) {
            // The custom selection has no clip left on disk; show the plain
            // card instead of a blank selected option with nothing to play.
            appContext.safeDataStoreEdit { editable ->
                editable[GreetingAnimationKey] = GreetingAnimation.OFF.name
                editable.remove(CustomGreetingAnimationPathKey)
                editable.remove(CustomGreetingAnimationNameKey)
            }
        }
    }

    private data class ReconcileOutcome(
        val file: File?,
        val finalName: String,
        val shouldSelectCustom: Boolean,
        val selectionValue: GreetingAnimation,
    )

    /** Files to add to the settings backup archive, keyed by zip entry name. */
    @Synchronized
    fun backupEntries(context: Context): List<Pair<String, File>> {
        migrateLegacy(context)
        val clip = findPersistentFile(context) ?: return emptyList()
        return buildList {
            add("$BACKUP_ENTRY_PREFIX${clip.name}" to clip)
            val meta = metaFile(context)
            if (meta.isFile && meta.length() > 0L) {
                add("$BACKUP_ENTRY_PREFIX${meta.name}" to meta)
            }
        }
    }

    /**
     * Promotes a clip extracted from a settings backup. The source directory is
     * a staging area, so a failed restore never overwrites the current clip.
     */
    @Synchronized
    fun restoreFromDirectory(context: Context, sourceDirectory: File): Boolean {
        val files = sourceDirectory.listFiles()?.filter {
            it.isFile && isValidBackupFileName(it.name) && it.length() > 0L
        }.orEmpty()
        val clip = files.firstOrNull { it.name != META_FILE_NAME } ?: return false
        val directory = storageDirectory(context)
        val target = File(directory, clip.name)
        if (!copyAtomically(clip, target)) return false
        directory.listFiles()?.filter {
            it.isFile &&
                it.name.startsWith("$FILE_STEM.") &&
                isValidExtension(it.extension) &&
                it != target
        }?.forEach { it.delete() }
        legacyFiles(context).forEach { it.delete() }
        files.firstOrNull { it.name == META_FILE_NAME }?.let {
            val metaTarget = metaFile(context)
            val partial = File(metaTarget.parentFile, "${metaTarget.name}.part")
            runCatching {
                it.copyTo(partial, overwrite = true)
                if (!moveAtomically(partial, metaTarget)) error("Could not restore greeting animation metadata")
            }.onFailure { partial.delete() }
        }
        return true
    }

    fun restoreStagingDirectory(context: Context): File =
        File(context.applicationContext.filesDir, RESTORE_DIRECTORY_NAME)

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
        }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

    private fun extensionForMimeType(mimeType: String?): String? =
        when (mimeType?.lowercase()) {
            "video/mp4", "video/m4v" -> "mp4"
            "image/gif" -> "gif"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            else -> null
        }
}
