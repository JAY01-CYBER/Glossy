/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.menu

import com.jay.glossy.R

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.jay.glossy.LocalDatabase
import com.jay.glossy.LocalPlayerConnection
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.jay.glossy.LocalNavController
import coil3.compose.AsyncImage
import com.jay.glossy.db.entities.LyricsEntity
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.ui.components.lyrics.LyricsSearchDialog
import com.jay.glossy.shared.ui.components.lyrics.LyricsEditorScreen
import com.jay.glossy.shared.ui.components.lyrics.Settings as SharedLyricsSettings
import com.jay.glossy.shared.ui.components.lyrics.LyricsTranslationOutcome
import com.jay.glossy.shared.ui.components.lyrics.LyricsTranslationIcon
import com.jay.glossy.shared.ui.components.lyrics.LyricsTranslationControl
import com.jay.glossy.shared.model.LyricsEntry
import com.jay.glossy.shared.lyrics.LyricsTranslationFailure
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.SideEffect
import com.jay.glossy.shared.ui.components.lyrics.LyricsProviderDialog
import com.jay.glossy.shared.ui.components.lyrics.SharedLyricsSearchResult
import com.jay.glossy.db.entities.lyricsClockOffset
import com.jay.glossy.lyrics.LyricsTranslationHelper
import com.jay.glossy.lyrics.LyricsUtils
import com.jay.glossy.lyrics.lyricsTextLooksSynced
import com.metrolist.models.MediaMetadata
import com.jay.glossy.ui.component.DefaultDialog
import com.jay.glossy.ui.component.ListDialog
import com.jay.glossy.ui.component.Material3MenuGroup
import com.jay.glossy.ui.component.Material3MenuItemData
import com.jay.glossy.ui.component.NewAction
import com.jay.glossy.ui.component.NewActionGrid
import com.jay.glossy.ui.component.TextFieldDialog
import com.jay.glossy.viewmodels.LyricsMenuViewModel
import com.jay.glossy.constants.OpenRouterApiKey
import com.jay.glossy.constants.DeeplApiKey
import com.jay.glossy.constants.AiProviderKey
import com.jay.glossy.constants.TranslateLanguageKey
import com.jay.glossy.constants.TranslateModeKey
import com.jay.glossy.constants.RespectAgentPositioningKey
import com.jay.glossy.constants.ShowIntervalIndicatorKey
import com.jay.glossy.constants.OpenRouterBaseUrlKey
import com.jay.glossy.constants.OpenRouterDefaultBaseUrl
import com.jay.glossy.constants.OpenRouterDefaultModel
import com.jay.glossy.constants.OpenRouterModelKey
import com.jay.glossy.constants.DeeplFormalityKey
import com.jay.glossy.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsMenu(
    lyricsProvider: () -> LyricsEntity?,
    songProvider: () -> SongEntity?,
    mediaMetadataProvider: () -> MediaMetadata,
    onDismiss: () -> Unit,
    onShowOffsetDialog: () -> Unit = {},
    viewModel: LyricsMenuViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val navController = LocalNavController.current
    
    val openRouterApiKey by rememberPreference(OpenRouterApiKey, "")
    val deeplApiKey by rememberPreference(DeeplApiKey, "")
    val aiProvider by rememberPreference(AiProviderKey, "OpenRouter")
    val translateLanguage by rememberPreference(TranslateLanguageKey, "en")
    val translateMode by rememberPreference(TranslateModeKey, "Literal")
    val openRouterBaseUrl by rememberPreference(OpenRouterBaseUrlKey, OpenRouterDefaultBaseUrl)
    val openRouterModel by rememberPreference(OpenRouterModelKey, OpenRouterDefaultModel)
    val deeplFormality by rememberPreference(DeeplFormalityKey, "default")
    var respectAgentPositioning by rememberPreference(RespectAgentPositioningKey, true)
    var showIntervalIndicator by rememberPreference(ShowIntervalIndicatorKey, true)

    val hasApiKey = if (aiProvider == "DeepL") deeplApiKey.isNotBlank() else openRouterApiKey.isNotBlank()
    
    // Observe the authoritative translation-active state from the singleton; this persists
    // correctly across menu open/close cycles and avoids the lyricsProvider() race condition.
    val hasTranslations by LyricsTranslationHelper.hasActiveTranslations.collectAsStateWithLifecycle()
    val translationStatus by LyricsTranslationHelper.status.collectAsStateWithLifecycle()
    val lastFailure by LyricsTranslationHelper.lastFailure.collectAsStateWithLifecycle()
    val isTranslating = translationStatus is LyricsTranslationHelper.TranslationStatus.Translating
    val translationOutcome = when (translationStatus) {
        is LyricsTranslationHelper.TranslationStatus.Success -> LyricsTranslationOutcome.Succeeded
        is LyricsTranslationHelper.TranslationStatus.Error -> LyricsTranslationOutcome.Failed(lastFailure ?: LyricsTranslationFailure.REQUEST_FAILED)
        else -> LyricsTranslationOutcome.None
    }
    SideEffect {
        SharedLyricsSettings.shared.hasLyricsAiCredentials = hasApiKey
        SharedLyricsSettings.shared.lyricsAiTranslationEnabled = hasApiKey
        SharedLyricsSettings.shared.lyricsShowTranslations = hasTranslations || isTranslating
        SharedLyricsSettings.shared.lyricsAiTranslationMode = translateMode
    }
    val translationEntries = remember(hasTranslations) {
        if (hasTranslations) listOf(LyricsEntry(time = 0L, text = " ", translatedText = " ")) else emptyList()
    }
    val translation = LyricsTranslationControl(
        lyrics = translationEntries,
        isTranslating = isTranslating,
        outcome = translationOutcome,
        onTranslate = { enabled, retranslate ->
            if (retranslate) {
                lyricsProvider()?.let { lyrics ->
                    val clearedLyrics = LyricsTranslationHelper.clearTranslations(lyrics)
                    database.query { upsert(clearedLyrics) }
                }
                LyricsTranslationHelper.triggerManualTranslation()
            } else if (enabled) {
                LyricsTranslationHelper.triggerManualTranslation()
            } else {
                lyricsProvider()?.let { lyrics ->
                    val clearedLyrics = LyricsTranslationHelper.clearTranslations(lyrics)
                    database.query { upsert(clearedLyrics) }
                    LyricsTranslationHelper.triggerClearTranslations()
                }
            }
        },
    )

    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showEditDialog) {
        val currentMeta = mediaMetadataProvider()
        LyricsEditorScreen(
            songId = currentMeta.id,
            songTitle = currentMeta.title,
            rawLyrics = lyricsProvider()?.lyrics.orEmpty(),
            currentPositionMs = { playerConnection?.player?.currentPosition ?: 0L },
            onCopyToClipboard = { json ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("MLX Lyrics", json))
                Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
            },
            onSave = { editedJson ->
                database.query {
                    upsert(
                        LyricsEntity(
                            id = currentMeta.id,
                            lyrics = editedJson,
                            provider = "Manual",
                        ),
                    )
                }
            },
            onRevert = {
                showEditDialog = false
                onDismiss()
                viewModel.refetchLyrics(currentMeta, lyricsProvider())
            },
            onDismiss = { showEditDialog = false },
        )
    }

    var showSearchDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showSearchResultDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val searchMediaMetadata =
        remember(showSearchDialog) {
            mediaMetadataProvider()
        }
    var lastSearchTitle by rememberSaveable(showSearchDialog) {
        mutableStateOf(mediaMetadataProvider().title)
    }
    var lastSearchArtist by rememberSaveable(showSearchDialog) {
        mutableStateOf(mediaMetadataProvider().artists.joinToString { it.name })
    }

    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsStateWithLifecycle()

    if (showSearchDialog) {
        LyricsSearchDialog(
            initialTitle = lastSearchTitle,
            initialArtist = lastSearchArtist,
            onDismiss = { showSearchDialog = false },
            onSearch = { title, artist ->
                lastSearchTitle = title
                lastSearchArtist = artist
                viewModel.search(
                    searchMediaMetadata.id,
                    title,
                    artist,
                    searchMediaMetadata.duration,
                    searchMediaMetadata.album?.title,
                )
                showSearchDialog = false
                showSearchResultDialog = true
                if (!isNetworkAvailable) {
                    Toast.makeText(context, context.getString(R.string.error_no_internet), Toast.LENGTH_SHORT).show()
                }
            },
            onSearchOnline = { query ->
                showSearchDialog = false
                onDismiss()
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(SearchManager.QUERY, query)
                        },
                    )
                } catch (_: Exception) {
                }
            },
        )
    }

    if (showSearchResultDialog) {
        val results by viewModel.results.collectAsStateWithLifecycle()
        val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

        LyricsProviderDialog(
            results = results.map { SharedLyricsSearchResult(it.providerName, it.lyrics) },
            isLoading = isLoading,
            fallbackTitle = lastSearchTitle,
            fallbackArtist = lastSearchArtist,
            noResultsText = stringResource(R.string.lyrics_not_found),
            onCancel = viewModel::cancelSearch,
            onDismiss = { showSearchResultDialog = false },
            onSelect = { result ->
                showSearchResultDialog = false
                onDismiss()
                database.query {
                    upsert(
                        LyricsEntity(
                            id = searchMediaMetadata.id,
                            lyrics = result.lyrics,
                            provider = result.providerName,
                        ),
                    )
                }
            },
        )
    }

    var showRomanizationDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showRomanization by rememberSaveable { mutableStateOf(false) }
    var isChecked by remember { mutableStateOf(songProvider()?.romanizeLyrics ?: true) }

    var lyricsOffset by rememberSaveable { mutableIntStateOf(songProvider()?.lyricsClockOffset ?: 0) }

    // Sync isChecked with song changes
    LaunchedEffect(songProvider()) {
        isChecked = songProvider()?.romanizeLyrics ?: true
    }

    LaunchedEffect(songProvider()) {
        lyricsOffset = songProvider()?.lyricsClockOffset ?: 0
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LazyColumn(
        contentPadding = PaddingValues(
            start = 0.dp,
            top = 0.dp,
            end = 0.dp,
            bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            val meta = mediaMetadataProvider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                AsyncImage(
                    model = meta.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val artistsText = meta.artists.joinToString { it.name }
                    if (artistsText.isNotBlank()) {
                        Text(
                            text = artistsText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        item {
            NewActionGrid(
                actions =
                    listOf(
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.edit),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = stringResource(R.string.edit),
                            onClick = {
                                showEditDialog = true
                            },
                        ),
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.cached),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = stringResource(R.string.refetch),
                            onClick = {
                                onDismiss()
                                viewModel.refetchLyrics(mediaMetadataProvider(), lyricsProvider())
                            },
                        ),
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.search),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = stringResource(R.string.search),
                            onClick = {
                                showSearchDialog = true
                            },
                        ),
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.content_copy),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = stringResource(R.string.copy),
                            onClick = {
                                lyricsProvider()?.lyrics?.let { lyrics ->
                                    val parsed =
                                        runCatching { MlxParser.parse(lyrics).lines }
                                            .getOrNull()
                                            ?.mapNotNull { it.text.trim().takeIf(String::isNotBlank) }
                                            .orEmpty()
                                    val plainLyrics =
                                        if (parsed.isNotEmpty()) {
                                            parsed.joinToString("\n")
                                        } else if (lyricsTextLooksSynced(lyrics)) {
                                            LyricsUtils.parseLyrics(lyrics)
                                                .joinToString("\n") { it.text }
                                        } else {
                                            lyrics
                                        }

                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Lyrics", plainLyrics)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                                }
                            },
                        ),
                    ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                columns = 4,
            )
        }

        item {
            Material3MenuGroup(
                items = buildList {
                    // Add translation toggle option if API key is configured
                    if (hasApiKey) {
                        add(
                            Material3MenuItemData(
                                title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                                description = {
                                    Text(
                                        text = translation.status,
                                        color = if (translation.failed) MaterialTheme.colorScheme.error else Color.Unspecified,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    )
                                },
                                icon = { LyricsTranslationIcon(translation.translating) },
                                onClick = {
                                    if (!translation.needsSetup) {
                                        translation.setChecked(!translation.checked)
                                    }
                                },
                                trailingContent = {
                                    if (!translation.needsSetup) {
                                        Switch(
                                            checked = translation.checked,
                                            onCheckedChange = { translation.setChecked(it) },
                                            thumbContent = {
                                                Icon(
                                                    painter = painterResource(
                                                        id = if (translation.checked) R.drawable.check else R.drawable.close
                                                    ),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                                )
                                            }
                                        )
                                    }
                                }
                            )
                            )
                            if (translation.offersRetranslation) {
                                val rowAlpha = if (translation.translating) Modifier.alpha(0.38f) else Modifier
                                add(
                                    Material3MenuItemData(
                                    title = { Text("Retranslate lyrics", modifier = rowAlpha) },
                                    description = {
                                        Text(
                                            text = translation.retranslationStatus,
                                            color = if (translation.retranslationFailed) MaterialTheme.colorScheme.error else Color.Unspecified,
                                            modifier = rowAlpha,
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.cached),
                                            contentDescription = null,
                                            modifier = rowAlpha,
                                        )
                                    },
                                    onClick = { if (!translation.translating) translation.retranslate() },
                                )
                                )
                            }
                    }
                    
                    add(
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.respect_agent_positioning)) },
                            description = { Text(stringResource(R.string.respect_agent_positioning_desc)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.lyrics),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                respectAgentPositioning = !respectAgentPositioning
                            },
                            trailingContent = {
                                Switch(
                                    checked = respectAgentPositioning,
                                    onCheckedChange = { newCheckedState ->
                                        respectAgentPositioning = newCheckedState
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (respectAgentPositioning) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        uncheckedThumbColor = MaterialTheme.colorScheme.primaryContainer,
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        )
                    )
                    
                    add(
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.show_interval_indicator)) },
                            description = { Text(stringResource(R.string.show_interval_indicator_desc)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.lyrics),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showIntervalIndicator = !showIntervalIndicator
                            },
                            trailingContent = {
                                Switch(
                                    checked = showIntervalIndicator,
                                    onCheckedChange = { newCheckedState ->
                                        showIntervalIndicator = newCheckedState
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (showIntervalIndicator) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        uncheckedThumbColor = MaterialTheme.colorScheme.primaryContainer,
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        )
                    )
                    
                    add(
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.lyrics_offset)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.fast_forward),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                onDismiss()
                                onShowOffsetDialog()
                            },
                            trailingContent = {
                                Text(
                                    text = "${if (lyricsOffset >= 0) "+" else ""}${lyricsOffset}ms",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    )
                    
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.romanize_current_track)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.language_korean_latin),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                isChecked = !isChecked
                                songProvider()?.let { song ->
                                    database.query {
                                        upsert(song.copy(romanizeLyrics = isChecked))
                                    }
                                }
                            },
                            trailingContent = {
                                Switch(
                                    checked = isChecked,
                                    onCheckedChange = { newCheckedState ->
                                        isChecked = newCheckedState
                                        songProvider()?.let { song ->
                                            database.query {
                                                upsert(song.copy(romanizeLyrics = newCheckedState))
                                            }
                                        }
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (isChecked) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        uncheckedThumbColor = MaterialTheme.colorScheme.primaryContainer,
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = { Text("Lyrics settings") },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.settings),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                onDismiss()
                                navController.navigate("settings/lyrics")
                            },
                        )
                    )
                }
            )
        }
    }
}
