/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.jay.glossy.R
import com.jay.glossy.constants.LyricsShareImageStyleKey
import com.jay.glossy.shared.ui.components.lyrics.LyricsShareDialogContent
import com.jay.glossy.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

internal suspend fun exportLyricsImageToShareSheet(
    context: Context,
    image: ImageBitmap,
    title: String,
): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "lyrics_share").apply { mkdirs() }
            val safeName =
                title
                    .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
                    .trim('_')
                    .take(40)
                    .ifBlank { "lyrics" }
            val outFile = File(dir, "${safeName}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", outFile)
            val sendIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, "Lyrics", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            val chooser = Intent.createChooser(sendIntent, "Share lyrics image").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            true
        }.getOrDefault(false)
    }

@Composable
fun LyricsShareDialog(
    text: String,
    songId: String,
    title: String,
    artist: String,
    artworkUrl: String?,
    exportLabel: String = "Share",
    storyMode: Boolean = false,
    isLocal: Boolean = false,
    onExport: suspend (ImageBitmap) -> Boolean,
    onShareText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val (storedStyle, setStoredStyle) = rememberPreference(LyricsShareImageStyleKey, "")
    val logo = painterResource(R.drawable.app_logo)
    val appName = stringResource(R.string.app_name)

    LyricsShareDialogContent(
        text = text,
        songId = songId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        storedStyle = storedStyle,
        onSaveStyle = setStoredStyle,
        loadArtwork = { url ->
            val result =
                SingletonImageLoader.get(context).execute(
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(1024)
                        .allowHardware(false)
                        .build(),
                )
            result.image?.toBitmap()?.asImageBitmap()
        },
        logo = logo,
        appName = appName,
        exportLabel = exportLabel,
        storyMode = storyMode,
        isLocal = isLocal,
        onExport = onExport,
        onShareText = onShareText,
        onDismiss = onDismiss,
    )
}
