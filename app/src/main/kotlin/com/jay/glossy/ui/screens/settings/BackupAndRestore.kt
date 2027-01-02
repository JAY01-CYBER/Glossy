/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import android.content.Intent
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.jay.glossy.LocalDatabase
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.backup.AndroidBackupMergeManager
import com.jay.glossy.backup.AutoBackupEntry
import com.jay.glossy.backup.AutoBackupManager
import com.jay.glossy.backup.BackupMergeSummary
import com.jay.glossy.constants.InnerTubeCookieKey
import com.jay.glossy.db.entities.Song
import com.jay.glossy.playlistimport.AccountLoginProvider
import com.jay.glossy.playlistimport.AccountPlaylistChoice
import com.jay.glossy.playlistimport.FileOrTextImportSheet
import com.jay.glossy.playlistimport.GlossyPlaylistImportController
import com.jay.glossy.playlistimport.ImportDestinationSheet
import com.jay.glossy.playlistimport.MultiPlaylistPickerSheet
import com.jay.glossy.playlistimport.PlaylistImportProgressCard
import com.jay.glossy.playlistimport.PlaylistTrackReviewSheet
import com.jay.glossy.playlistimport.PreparedPlaylistBundle
import com.jay.glossy.playlistimport.ProviderAccountLoginFlow
import com.jay.glossy.playlistimport.ProviderChoiceSheet
import com.jay.glossy.playlistimport.ProviderLoginCredentials
import com.jay.glossy.shared.amazonmusicimport.AmazonMusicImportManager
import com.jay.glossy.shared.backup.AutoBackupFrequency
import com.jay.glossy.shared.deezerimport.DeezerImportManager
import com.jay.glossy.shared.musiclink.PendingPlaylistImport
import com.jay.glossy.shared.playlistimport.AppleMusicPlaylistImporter
import com.jay.glossy.shared.playlistimport.KmpPlaylistImporter
import com.jay.glossy.shared.playlistimport.PlaylistImportManager
import com.jay.glossy.shared.playlistimport.UniversalPlaylistParser
import com.jay.glossy.shared.spotifyimport.KmpSpotifyAccountImporter
import com.jay.glossy.shared.tidalimport.TidalImportManager
import com.jay.glossy.shared.ui.components.ExpressiveExpandableToggleCard
import com.jay.glossy.shared.ui.components.ExpressiveMotion
import com.jay.glossy.shared.ui.components.ExpressiveSettingsCardGroup
import com.jay.glossy.shared.ui.components.ExpressiveSettingsEntry
import com.jay.glossy.shared.ui.components.expressiveStaggerEntrance
import com.jay.glossy.spotify.SpotifySession
import com.jay.glossy.ui.component.DefaultDialog
import com.jay.glossy.ui.component.IconButton
import com.jay.glossy.ui.menu.CsvColumnMappingDialog
import com.jay.glossy.ui.menu.CsvImportProgressDialog
import com.jay.glossy.ui.utils.backToMain
import com.jay.glossy.utils.rememberPreference
import com.jay.glossy.viewmodels.BackupPreviewInfo
import com.jay.glossy.viewmodels.BackupRestoreViewModel
import com.jay.glossy.viewmodels.ConvertedSongLog
import com.jay.glossy.viewmodels.CsvImportState
import com.metrolist.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestore(
    navController: NavController,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()

    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val canSyncToYouTube = innerTubeCookie.isNotEmpty()
    val allPlaylists by remember(database) { database.playlistsByNameAsc() }.collectAsState(initial = emptyList())
    val editablePlaylists = remember(allPlaylists) { allPlaylists.filter { it.playlist.isEditable } }
    val importJobState by GlossyPlaylistImportController.state.collectAsState()

    // CSV column mapping bridge
    var importedTitle by remember { mutableStateOf("") }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable { mutableStateOf(false) }

    var csvImportState by remember { mutableStateOf<CsvImportState?>(null) }
    var showCsvColumnMapping by rememberSaveable { mutableStateOf(false) }
    var showCsvImportProgress by rememberSaveable { mutableStateOf(false) }
    var csvImportProgress by rememberSaveable { mutableIntStateOf(0) }
    val csvRecentLogs = remember { mutableStateListOf<ConvertedSongLog>() }
    var pendingCsvUri by remember { mutableStateOf<android.net.Uri?>(null) }

    // Restore confirmation dialog state
    var showRestoreConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var backupPreviewInfo by remember { mutableStateOf<BackupPreviewInfo?>(null) }
    var isLoadingAccountInfo by remember { mutableStateOf(false) }
    var accountCheckFailed by remember { mutableStateOf(false) }

    // Merge / Import from another app summary dialog
    var mergeSummaryDialog by remember { mutableStateOf<BackupMergeSummary?>(null) }

    // Auto Backup state
    var autoBackupState by remember { mutableStateOf(AutoBackupManager.readState(context)) }
    var isRunningAutoBackup by remember { mutableStateOf(false) }
    var showSavedAutoBackups by rememberSaveable { mutableStateOf(false) }

    // Metrolist sheet flow state
    var activeChoiceProviderName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeChoiceProvider = activeChoiceProviderName?.let { name ->
        PlaylistImportProvider.entries.firstOrNull { it.name == name }
    }
    var prefillUrl by rememberSaveable { mutableStateOf("") }
    var choiceError by remember { mutableStateOf<String?>(null) }
    var showFileOrTextSheet by rememberSaveable { mutableStateOf(false) }

    var activeLoginProvider by remember { mutableStateOf<AccountLoginProvider?>(null) }
    var isAuthenticatingAccount by remember { mutableStateOf(false) }
    var accountAuthError by remember { mutableStateOf<String?>(null) }

    var pickerProvider by remember { mutableStateOf<AccountLoginProvider?>(null) }
    var pickerChoices by remember { mutableStateOf<List<AccountPlaylistChoice>>(emptyList()) }
    var selectedPickerIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var reviewBundles by remember { mutableStateOf<List<PreparedPlaylistBundle>>(emptyList()) }
    var destinationBundles by remember { mutableStateOf<List<PreparedPlaylistBundle>>(emptyList()) }

    // Active account session holders
    var spotifyAccessToken by remember { mutableStateOf<String?>(null) }
    var spotifyImporter by remember { mutableStateOf<KmpSpotifyAccountImporter?>(null) }
    var spotifyRawPlaylists by remember { mutableStateOf(emptyList<KmpSpotifyAccountImporter.LoadedPlaylist>()) }
    var appleUserToken by remember { mutableStateOf<String?>(null) }
    var deezerManager by remember { mutableStateOf<DeezerImportManager?>(null) }
    var deezerRawPlaylists by remember { mutableStateOf(emptyList<DeezerImportManager.LoadedPlaylist>()) }
    var tidalManager by remember { mutableStateOf<TidalImportManager?>(null) }
    var tidalRawPlaylists by remember { mutableStateOf(emptyList<TidalImportManager.LoadedPlaylist>()) }
    var amazonManager by remember { mutableStateOf<AmazonMusicImportManager?>(null) }
    var amazonRawPlaylists by remember { mutableStateOf(emptyList<AmazonMusicImportManager.LoadedPlaylist>()) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { spotifyImporter?.close() }
            runCatching { deezerManager?.close() }
            runCatching { tidalManager?.close() }
            runCatching { amazonManager?.close() }
        }
    }

    LaunchedEffect(showChoosePlaylistDialogOnline) {
        if (showChoosePlaylistDialogOnline && importedSongs.isNotEmpty()) {
            val csvTracks = importedSongs.map { song ->
                PlaylistImportManager.CsvTrack(
                    title = song.song.title,
                    artist = song.artists.joinToString(", ") { it.name },
                    videoId = song.song.id.takeIf { it.isNotBlank() },
                )
            }
            reviewBundles = listOf(
                PreparedPlaylistBundle(
                    id = "csv_${System.currentTimeMillis()}",
                    title = importedTitle.ifBlank { "Imported CSV Playlist" },
                    source = "CSV",
                    tracks = csvTracks,
                ),
            )
            showChoosePlaylistDialogOnline = false
        }
    }

    fun openProviderSheet(provider: PlaylistImportProvider, initialUrl: String = "") {
        prefillUrl = initialUrl
        choiceError = null
        activeChoiceProviderName = provider.name
    }

    fun openSpotifyAccountPicker() {
        GlossyPlaylistImportController.setFetching("Spotify", "Checking saved Spotify session...")
        coroutineScope.launch(Dispatchers.IO) {
            val token = runCatching { SpotifySession.freshAccessToken(context) }.getOrNull()
            if (!token.isNullOrBlank()) {
                val loaded = runCatching {
                    runCatching { spotifyImporter?.close() }
                    val mgr = KmpSpotifyAccountImporter()
                    val pls = mgr.loadPlaylists(token, "Liked Songs")
                    Triple(mgr, token, pls)
                }
                withContext(Dispatchers.Main) {
                    GlossyPlaylistImportController.clearFetchingIfActive()
                    loaded.onSuccess { (mgr, tok, pls) ->
                        spotifyImporter = mgr
                        spotifyAccessToken = tok
                        spotifyRawPlaylists = pls
                        pickerChoices = pls.map {
                            AccountPlaylistChoice(
                                id = it.id,
                                name = it.name,
                                trackCount = it.trackCount,
                                imageUrl = it.image,
                                isLikedSongs = it.isLikedSongs,
                            )
                        }
                        selectedPickerIds = emptySet()
                        pickerProvider = AccountLoginProvider.SPOTIFY
                    }.onFailure {
                        accountAuthError = null
                        activeLoginProvider = AccountLoginProvider.SPOTIFY
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    GlossyPlaylistImportController.clearFetchingIfActive()
                    accountAuthError = null
                    activeLoginProvider = AccountLoginProvider.SPOTIFY
                }
            }
        }
    }

    fun handleUrlSubmitted(provider: PlaylistImportProvider, rawUrl: String) {
        val trimmedUrl = rawUrl.trim()
        if (trimmedUrl.isBlank()) return
        GlossyPlaylistImportController.setFetching(
            source = provider.displayName,
            detail = "Loading tracks from link...",
        )
        coroutineScope.launch(Dispatchers.IO) {
            val ytListId = extractYouTubePlaylistId(trimmedUrl)
            val result: Result<PreparedPlaylistBundle> =
                if (ytListId != null) {
                    YouTube.queue(null, ytListId).map { queue ->
                        val tracks = queue.map { item ->
                            PlaylistImportManager.CsvTrack(
                                title = item.title,
                                artist = item.artists.joinToString(", ") { it.name },
                                videoId = item.id,
                            )
                        }
                        val preResolved = queue.mapIndexed { idx, item -> idx to item }.toMap()
                        PreparedPlaylistBundle(
                            id = "yt_$ytListId",
                            title = "YouTube Music Playlist",
                            source = "YouTube Music",
                            tracks = tracks,
                            preResolvedSongs = preResolved,
                        )
                    }
                } else {
                    KmpPlaylistImporter.loadFromUrl(trimmedUrl).map { data ->
                        PreparedPlaylistBundle(
                            id = "url_${System.currentTimeMillis()}",
                            title = data.title.ifBlank { "${provider.displayName} Playlist" },
                            source = provider.displayName,
                            tracks = data.tracks,
                        )
                    }
                }

            withContext(Dispatchers.Main) {
                result.onSuccess { bundle ->
                    GlossyPlaylistImportController.clearFetchingIfActive()
                    if (bundle.tracks.isEmpty()) {
                        GlossyPlaylistImportController.setFailed(
                            source = provider.displayName,
                            message = "No tracks were found at that link.",
                        )
                    } else {
                        reviewBundles = listOf(bundle)
                    }
                }.onFailure { err ->
                    GlossyPlaylistImportController.setFailed(
                        source = provider.displayName,
                        message = err.message ?: "Failed to load playlist from ${provider.displayName}",
                    )
                }
            }
        }
    }

    fun triggerRestorePreview(uri: android.net.Uri) {
        pendingRestoreUri = uri
        val preview = viewModel.previewBackup(context, uri)
        backupPreviewInfo = preview
        showRestoreConfirmDialog = true
        accountCheckFailed = false
        if (preview.hasAuthData && preview.cookie != null) {
            isLoadingAccountInfo = true
            coroutineScope.launch(Dispatchers.IO) {
                val accountInfo = viewModel.fetchAccountInfoFromBackup(preview.cookie)
                if (accountInfo != null) {
                    backupPreviewInfo = accountInfo
                } else {
                    accountCheckFailed = true
                }
                isLoadingAccountInfo = false
            }
        }
    }

    fun handleMergeUri(uri: android.net.Uri, sourceHint: String) {
        GlossyPlaylistImportController.setFetching(sourceHint, "Merging library, playlists, and history...")
        coroutineScope.launch {
            val result = AndroidBackupMergeManager.mergeBackupUri(context, uri, database, sourceHint)
            GlossyPlaylistImportController.clearFetchingIfActive()
            result.onSuccess { summary ->
                mergeSummaryDialog = summary
            }.onFailure { err ->
                GlossyPlaylistImportController.setFailed(
                    source = sourceHint,
                    message = err.message ?: "Could not merge selected backup file.",
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        PendingPlaylistImport.take()?.let { pendingUrl ->
            openProviderSheet(detectPlaylistImportProvider(pendingUrl), initialUrl = pendingUrl)
        }
        val ran = AutoBackupManager.runIfDue(context, viewModel.database)
        if (ran) {
            autoBackupState = AutoBackupManager.readState(context)
        }
    }

    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) {
                viewModel.backup(context, uri)
            }
        }
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                triggerRestorePreview(uri)
            }
        }
    val mergeBackupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                handleMergeUri(uri, "Backup merge")
            }
        }
    val importForeignAppLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                handleMergeUri(uri, "External app import")
            }
        }
    val unifiedFileImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val fileName = resolveDocumentDisplayName(context, uri)
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext == "csv" || ext == "tsv") {
                pendingCsvUri = uri
                csvImportState = viewModel.previewCsvFile(context, uri)
                showCsvColumnMapping = true
                return@rememberLauncherForActivityResult
            }
            GlossyPlaylistImportController.setFetching("File import", "Reading $fileName...")
            coroutineScope.launch(Dispatchers.IO) {
                val parsed = runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read file")
                    val title = fileName.substringBeforeLast('.').ifBlank { "Imported Playlist" }
                    val prepared = UniversalPlaylistParser.prepareFile(text, fileName, title, "File")
                    val tracks = if (prepared.tracks.isNotEmpty()) {
                        prepared.tracks
                    } else if (prepared.csv != null) {
                        val csv = prepared.csv!!
                        csv.tracks(csv.guessMapping())
                    } else {
                        UniversalPlaylistParser.parse(text)
                    }
                    PreparedPlaylistBundle(
                        id = "file_${System.currentTimeMillis()}",
                        title = prepared.title.ifBlank { title },
                        source = "File",
                        tracks = tracks,
                    )
                }
                withContext(Dispatchers.Main) {
                    GlossyPlaylistImportController.clearFetchingIfActive()
                    parsed.onSuccess { bundle ->
                        if (bundle.tracks.isEmpty()) {
                            GlossyPlaylistImportController.setFailed("File import", "No tracks recognized in $fileName.")
                        } else {
                            reviewBundles = listOf(bundle)
                        }
                    }.onFailure { err ->
                        GlossyPlaylistImportController.setFailed("File import", err.message ?: "Failed to read file")
                    }
                }
            }
        }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top),
            ),
        )

        // Live Expressive Wavy Progress & Result Card
        PlaylistImportProgressCard(
            state = importJobState,
            onCancel = { GlossyPlaylistImportController.cancel() },
            onDismiss = { GlossyPlaylistImportController.dismiss() },
        )

        // Section 1: Automatic Backup (KMP Expressive Toggle Card with Ripple + Corner Morph)
        ExpressiveExpandableToggleCard(
            sectionTitle = "Automatic backup",
            title = "Automatic backup",
            subtitle = if (autoBackupState.enabled) {
                "Last backup: ${AutoBackupManager.formatTimestamp(autoBackupState.lastSuccessEpochMs)}"
            } else {
                "Keep local snapshots of your library & settings"
            },
            icon = painterResource(R.drawable.ic_auto_backup),
            checked = autoBackupState.enabled,
            onCheckedChange = { enabled ->
                AutoBackupManager.setEnabled(context, enabled)
                autoBackupState = AutoBackupManager.readState(context)
            },
            modifier = Modifier.expressiveStaggerEntrance(0),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AutoBackupFrequency.entries.forEach { freq ->
                    val label = when (freq) {
                        AutoBackupFrequency.DAILY -> "Daily"
                        AutoBackupFrequency.WEEKLY -> "Weekly"
                        AutoBackupFrequency.MONTHLY -> "Monthly"
                    }
                    FilterChip(
                        selected = autoBackupState.frequency == freq,
                        onClick = {
                            AutoBackupManager.setFrequency(context, freq)
                            autoBackupState = AutoBackupManager.readState(context)
                        },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    enabled = !isRunningAutoBackup,
                    onClick = {
                        isRunningAutoBackup = true
                        coroutineScope.launch {
                            val result = AutoBackupManager.createAutoBackup(context, viewModel.database)
                            autoBackupState = AutoBackupManager.readState(context)
                            isRunningAutoBackup = false
                            if (result.isSuccess) {
                                Toast.makeText(context, "Automatic backup saved", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, R.string.backup_create_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) {
                    if (isRunningAutoBackup) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Saving...")
                    } else {
                        Text("Back up now")
                    }
                }

                if (autoBackupState.entries.isNotEmpty()) {
                    TextButton(onClick = { showSavedAutoBackups = !showSavedAutoBackups }) {
                        Text(
                            if (showSavedAutoBackups) {
                                "Hide snapshots (${autoBackupState.entries.size})"
                            } else {
                                "Saved snapshots (${autoBackupState.entries.size})"
                            },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showSavedAutoBackups && autoBackupState.entries.isNotEmpty(),
                enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.sizeSpring),
                exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.sizeSpring),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    autoBackupState.entries.forEach { entry ->
                        AutoBackupSnapshotRow(
                            entry = entry,
                            onRestore = { triggerRestorePreview(AutoBackupManager.uriFor(entry)) },
                            onDelete = {
                                AutoBackupManager.deleteBackup(entry.file)
                                autoBackupState = AutoBackupManager.readState(context)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Section 2: Backup, Share, Restore, Merge & Import from another app
        val appName = stringResource(R.string.app_name)
        ExpressiveSettingsCardGroup(
            title = "Backup & restore",
            modifier = Modifier.expressiveStaggerEntrance(1),
            items = listOf(
                ExpressiveSettingsEntry(
                    title = stringResource(R.string.action_backup),
                    description = "Export your library, playlists, and settings to a backup file",
                    icon = painterResource(R.drawable.backup),
                    onClick = {
                        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                        backupLauncher.launch(
                            "${appName}_${LocalDateTime.now().format(formatter)}.backup",
                        )
                    },
                ),
                ExpressiveSettingsEntry(
                    title = "Share backup",
                    description = "Create a backup and send it straight to another app",
                    icon = painterResource(R.drawable.ic_backup_share),
                    onClick = {
                        GlossyPlaylistImportController.setFetching("Share backup", "Creating backup archive...")
                        coroutineScope.launch {
                            val res = AndroidBackupMergeManager.createShareableBackupIntent(context, database)
                            GlossyPlaylistImportController.clearFetchingIfActive()
                            res.onSuccess { shareIntent ->
                                context.startActivity(Intent.createChooser(shareIntent, "Share backup"))
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Failed to create shareable backup",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                ),
                ExpressiveSettingsEntry(
                    title = stringResource(R.string.action_restore),
                    description = "Restore a Glossy or Metrolist backup. The app will restart after restore.",
                    icon = painterResource(R.drawable.restore),
                    onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                ),
                ExpressiveSettingsEntry(
                    title = "Merge a backup",
                    description = "Add likes, playlists, and listening history from another device. Your current library and settings stay.",
                    icon = painterResource(R.drawable.ic_backup_merge),
                    onClick = { mergeBackupLauncher.launch(arrayOf("*/*")) },
                ),
                ExpressiveSettingsEntry(
                    title = "Import from another app",
                    description = "Merge likes, playlists and history from ArchiveTune, VIVI Music, InnerTune, OuterTune, ViMusic, RiMusic, Kreate, SimpMusic, Prism, BitChord and Replay JSON backups.",
                    icon = painterResource(R.drawable.ic_import_other_app),
                    onClick = { importForeignAppLauncher.launch(arrayOf("*/*")) },
                ),
            ),
        )

        Spacer(Modifier.height(18.dp))

        // Section 3: Playlist Imports (Exact Metrolist list + KMP Expressive Cards)
        ExpressiveSettingsCardGroup(
            title = "Playlist imports",
            modifier = Modifier.expressiveStaggerEntrance(2),
            items = listOf(
                ExpressiveSettingsEntry(
                    title = "Spotify",
                    description = "Connect your account (including Liked Songs) or paste a Spotify link",
                    icon = painterResource(R.drawable.ic_brand_spotify),
                    onClick = { openProviderSheet(PlaylistImportProvider.SPOTIFY) },
                ),
                ExpressiveSettingsEntry(
                    title = "Apple Music",
                    description = "Connect your account or paste an Apple Music link",
                    icon = painterResource(R.drawable.ic_brand_apple_music),
                    onClick = { openProviderSheet(PlaylistImportProvider.APPLE_MUSIC) },
                ),
                ExpressiveSettingsEntry(
                    title = "YouTube Music",
                    description = "Import public playlists from YouTube or YouTube Music links",
                    icon = painterResource(R.drawable.ic_brand_youtube_music),
                    onClick = { openProviderSheet(PlaylistImportProvider.YOUTUBE_MUSIC) },
                ),
                ExpressiveSettingsEntry(
                    title = "Deezer",
                    description = "Connect your account or paste a Deezer link",
                    icon = painterResource(R.drawable.ic_brand_deezer),
                    onClick = { openProviderSheet(PlaylistImportProvider.DEEZER) },
                ),
                ExpressiveSettingsEntry(
                    title = "Tidal",
                    description = "Connect your account or paste a Tidal link",
                    icon = painterResource(R.drawable.ic_brand_tidal),
                    onClick = { openProviderSheet(PlaylistImportProvider.TIDAL) },
                ),
                ExpressiveSettingsEntry(
                    title = "Amazon Music",
                    description = "Connect your account or paste an Amazon Music link",
                    icon = painterResource(R.drawable.ic_brand_amazon_music),
                    onClick = { openProviderSheet(PlaylistImportProvider.AMAZON_MUSIC) },
                ),
                ExpressiveSettingsEntry(
                    title = "File or text",
                    description = "Import playlist files (CSV, TSV, M3U, M3U8, JSON) or paste track text",
                    icon = painterResource(R.drawable.ic_import_file_text),
                    onClick = { showFileOrTextSheet = true },
                ),
            ),
        )

        Spacer(Modifier.height(28.dp))
    }

    TopAppBar(
        title = { Text("Backup & import") },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )

    // Unified File or Text sheet
    if (showFileOrTextSheet) {
        FileOrTextImportSheet(
            onPickFile = { unifiedFileImportLauncher.launch(arrayOf("*/*")) },
            onImportText = { rawText ->
                val parsed = runCatching { UniversalPlaylistParser.parse(rawText) }.getOrDefault(emptyList())
                if (parsed.isEmpty()) {
                    GlossyPlaylistImportController.setFailed("Text import", "No tracks recognized in pasted text.")
                } else {
                    reviewBundles = listOf(
                        PreparedPlaylistBundle(
                            id = "text_${System.currentTimeMillis()}",
                            title = "Imported Text Playlist",
                            source = "Text",
                            tracks = parsed,
                        ),
                    )
                }
            },
            onDismiss = { showFileOrTextSheet = false },
        )
    }

    // Step 1: Metrolist ProviderChoiceSheet
    activeChoiceProvider?.let { provider ->
        ProviderChoiceSheet(
            title = provider.displayName,
            description = provider.prompt,
            iconRes = provider.iconRes,
            accountActionLabel = if (provider.supportsAccountLogin) "Connect ${provider.displayName} account" else null,
            linkLabel = provider.fieldLabel,
            linkHint = provider.urlHint,
            initialUrl = prefillUrl,
            errorText = choiceError,
            onConnectAccount = if (provider.supportsAccountLogin) {
                {
                    when (provider) {
                        PlaylistImportProvider.SPOTIFY -> openSpotifyAccountPicker()
                        PlaylistImportProvider.APPLE_MUSIC -> {
                            accountAuthError = null
                            activeLoginProvider = AccountLoginProvider.APPLE_MUSIC
                        }
                        PlaylistImportProvider.DEEZER -> {
                            accountAuthError = null
                            activeLoginProvider = AccountLoginProvider.DEEZER
                        }
                        PlaylistImportProvider.TIDAL -> {
                            accountAuthError = null
                            activeLoginProvider = AccountLoginProvider.TIDAL
                        }
                        PlaylistImportProvider.AMAZON_MUSIC -> {
                            accountAuthError = null
                            activeLoginProvider = AccountLoginProvider.AMAZON_MUSIC
                        }
                        else -> Unit
                    }
                }
            } else {
                null
            },
            onImportLink = { link -> handleUrlSubmitted(provider, link) },
            onDismiss = { activeChoiceProviderName = null },
        )
    }

    // Step 2a: Material 3 Expressive WebView Account Login (Spotify, Apple Music, Deezer, Tidal, Amazon)
    activeLoginProvider?.let { loginProvider ->
        ProviderAccountLoginFlow(
            provider = loginProvider,
            isAuthenticating = isAuthenticatingAccount,
            authenticationError = accountAuthError,
            onClearAuthenticationError = { accountAuthError = null },
            onCredentialsCaptured = { creds ->
                isAuthenticatingAccount = true
                accountAuthError = null
                coroutineScope.launch(Dispatchers.IO) {
                    val loadedResult: Result<List<AccountPlaylistChoice>> =
                        runCatching {
                            when (creds) {
                                is ProviderLoginCredentials.Spotify -> {
                                    SpotifySession.saveCookie(context, creds.spDc)
                                    val minted = SpotifySession.token(context)?.accessToken
                                        ?: SpotifySession.freshAccessToken(context)
                                        ?: error("Signed in, but could not obtain Spotify access token. Please retry.")
                                    runCatching { spotifyImporter?.close() }
                                    val mgr = KmpSpotifyAccountImporter()
                                    val pls = mgr.loadPlaylists(minted, "Liked Songs")
                                    spotifyImporter = mgr
                                    spotifyAccessToken = minted
                                    spotifyRawPlaylists = pls
                                    pls.map {
                                        AccountPlaylistChoice(
                                            id = it.id,
                                            name = it.name,
                                            trackCount = it.trackCount,
                                            imageUrl = it.image,
                                            isLikedSongs = it.isLikedSongs,
                                        )
                                    }
                                }

                                is ProviderLoginCredentials.AppleMusic -> {
                                    appleUserToken = creds.userToken
                                    val metas = AppleMusicPlaylistImporter.loadUserPlaylists(creds.userToken).getOrThrow()
                                    metas.map {
                                        AccountPlaylistChoice(
                                            id = it.uri,
                                            name = it.name,
                                            trackCount = it.trackCount,
                                            imageUrl = it.image,
                                        )
                                    }
                                }

                                is ProviderLoginCredentials.Deezer -> {
                                    runCatching { deezerManager?.close() }
                                    val mgr = DeezerImportManager().also { it.authenticate(creds.arl) }
                                    deezerManager = mgr
                                    val pls = mgr.loadPlaylists("Liked Songs")
                                    deezerRawPlaylists = pls
                                    pls.map {
                                        AccountPlaylistChoice(
                                            id = it.id,
                                            name = it.name,
                                            trackCount = it.trackCount,
                                            imageUrl = it.image,
                                            isLikedSongs = it.id == "liked",
                                        )
                                    }
                                }

                                is ProviderLoginCredentials.Tidal -> {
                                    runCatching { tidalManager?.close() }
                                    val mgr = TidalImportManager().also { it.authenticate(creds.sessionId, creds.userId) }
                                    tidalManager = mgr
                                    val pls = mgr.loadPlaylists("Liked Songs")
                                    tidalRawPlaylists = pls
                                    pls.map {
                                        AccountPlaylistChoice(
                                            id = it.id,
                                            name = it.name,
                                            trackCount = it.trackCount,
                                            imageUrl = it.image,
                                            isLikedSongs = it.type == TidalImportManager.PlaylistType.FAVORITES,
                                        )
                                    }
                                }

                                is ProviderLoginCredentials.AmazonMusic -> {
                                    runCatching { amazonManager?.close() }
                                    val mgr = AmazonMusicImportManager().also { it.authenticate(creds.cookie, creds.marketplaceHost) }
                                    amazonManager = mgr
                                    val pls = mgr.loadPlaylists("Liked Songs")
                                    amazonRawPlaylists = pls
                                    pls.map {
                                        AccountPlaylistChoice(
                                            id = it.id,
                                            name = it.name,
                                            trackCount = it.trackCount,
                                            imageUrl = it.image,
                                            isLikedSongs = it.type == AmazonMusicImportManager.PlaylistType.LIKED_SONGS,
                                        )
                                    }
                                }
                            }
                        }
                    withContext(Dispatchers.Main) {
                        isAuthenticatingAccount = false
                        loadedResult.onSuccess { choices ->
                            activeLoginProvider = null
                            pickerChoices = choices
                            selectedPickerIds = emptySet()
                            pickerProvider = loginProvider
                        }.onFailure { err ->
                            accountAuthError = err.message ?: "Failed to sign in to ${loginProvider.displayName}"
                        }
                    }
                }
            },
            onDismiss = {
                isAuthenticatingAccount = false
                accountAuthError = null
                activeLoginProvider = null
            },
        )
    }

    // Step 2b: Multi-Playlist Picker Sheet with PARALLEL playlist track loading (4x faster!)
    pickerProvider?.let { pProvider ->
        MultiPlaylistPickerSheet(
            provider = pProvider,
            playlists = pickerChoices,
            selectedIds = selectedPickerIds,
            onSelectionChange = { selectedPickerIds = it },
            onContinue = {
                val chosen = pickerChoices.filter { it.id in selectedPickerIds }
                pickerProvider = null
                if (chosen.isEmpty()) return@MultiPlaylistPickerSheet
                GlossyPlaylistImportController.setFetching(
                    source = pProvider.displayName,
                    detail = "Loading ${chosen.size} playlist(s) in parallel...",
                )
                coroutineScope.launch(Dispatchers.IO) {
                    val doneCounter = AtomicInteger(0)
                    val fetchSemaphore = Semaphore(4)
                    var firstError: Throwable? = null

                    val results: List<Pair<Int, PreparedPlaylistBundle?>> = coroutineScope {
                        chosen.mapIndexed { idx, choice ->
                            async(Dispatchers.IO) {
                                fetchSemaphore.withPermit {
                                    val bundle = runCatching {
                                        val data = when (pProvider) {
                                            AccountLoginProvider.SPOTIFY -> {
                                                val mgr = spotifyImporter ?: error("Spotify session expired")
                                                val tok = spotifyAccessToken ?: error("Spotify session expired")
                                                val raw = spotifyRawPlaylists.firstOrNull { it.id == choice.id }
                                                    ?: error("Playlist not found")
                                                mgr.loadPlaylist(tok, raw, "Liked Songs")
                                            }

                                            AccountLoginProvider.APPLE_MUSIC -> {
                                                val token = appleUserToken ?: error("Apple Music session expired")
                                                AppleMusicPlaylistImporter
                                                    .loadUserPlaylistTracks(token, choice.id, choice.name)
                                                    .getOrThrow()
                                            }

                                            AccountLoginProvider.DEEZER -> {
                                                val mgr = deezerManager ?: error("Deezer session expired")
                                                val raw = deezerRawPlaylists.firstOrNull { it.id == choice.id }
                                                    ?: error("Playlist not found")
                                                mgr.loadPlaylist(raw, "Liked Songs")
                                            }

                                            AccountLoginProvider.TIDAL -> {
                                                val mgr = tidalManager ?: error("Tidal session expired")
                                                val raw = tidalRawPlaylists.firstOrNull { it.id == choice.id }
                                                    ?: error("Playlist not found")
                                                mgr.loadPlaylist(raw, "Liked Songs")
                                            }

                                            AccountLoginProvider.AMAZON_MUSIC -> {
                                                val mgr = amazonManager ?: error("Amazon Music session expired")
                                                val raw = amazonRawPlaylists.firstOrNull { it.id == choice.id }
                                                    ?: error("Playlist not found")
                                                mgr.loadPlaylist(raw, "Liked Songs")
                                            }
                                        }
                                        if (data.tracks.isNotEmpty()) {
                                            PreparedPlaylistBundle(
                                                id = choice.id,
                                                title = data.title.ifBlank { choice.name },
                                                source = pProvider.displayName,
                                                tracks = data.tracks,
                                            )
                                        } else {
                                            null
                                        }
                                    }.onFailure { err ->
                                        if (firstError == null) firstError = err
                                    }.getOrNull()

                                    val done = doneCounter.incrementAndGet()
                                    GlossyPlaylistImportController.setFetching(
                                        source = pProvider.displayName,
                                        detail = "Loaded $done/${chosen.size}: ${choice.name}",
                                    )
                                    idx to bundle
                                }
                            }
                        }.awaitAll()
                    }

                    val loaded = results.sortedBy { it.first }.mapNotNull { it.second }
                    withContext(Dispatchers.Main) {
                        if (loaded.isNotEmpty()) {
                            GlossyPlaylistImportController.clearFetchingIfActive()
                            reviewBundles = loaded
                        } else {
                            GlossyPlaylistImportController.setFailed(
                                source = pProvider.displayName,
                                message = firstError?.message ?: "No tracks found in selected playlists.",
                            )
                        }
                    }
                }
            },
            onDismiss = { pickerProvider = null },
        )
    }

    // Step 3: Track Review Sheet
    if (reviewBundles.isNotEmpty()) {
        PlaylistTrackReviewSheet(
            bundles = reviewBundles,
            onBack = { reviewBundles = emptyList() },
            onContinue = {
                destinationBundles = reviewBundles
                reviewBundles = emptyList()
            },
        )
    }

    // Step 4: Destination Bottom Sheet
    if (destinationBundles.isNotEmpty()) {
        ImportDestinationSheet(
            bundles = destinationBundles,
            editablePlaylists = editablePlaylists,
            canSyncToYouTube = canSyncToYouTube,
            onBack = {
                reviewBundles = destinationBundles
                destinationBundles = emptyList()
            },
            onStartSingleImport = { bundle, destination ->
                destinationBundles = emptyList()
                GlossyPlaylistImportController.startSingleImport(
                    database = database,
                    bundle = bundle,
                    destination = destination,
                )
            },
            onStartBatchImport = { bundles, resolver ->
                destinationBundles = emptyList()
                GlossyPlaylistImportController.startBatchImport(
                    database = database,
                    bundles = bundles,
                    destinationResolver = resolver,
                )
            },
        )
    }

    // Merge / External App Import Result Dialog
    mergeSummaryDialog?.let { summary ->
        AlertDialog(
            onDismissRequest = { mergeSummaryDialog = null },
            title = { Text("${summary.sourceName} complete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Songs added: ${summary.songsAdded}")
                    Text("Liked songs merged: ${summary.likesAdded}")
                    Text("Playlists merged: ${summary.playlistsAdded}")
                    Text("History events merged: ${summary.historyAdded}")
                    if (summary.unresolvedTracks.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${summary.unresolvedTracks.size} tracks had no YouTube ID and can be matched via playlist import.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                if (summary.unresolvedTracks.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            val tracks = summary.unresolvedTracks
                            mergeSummaryDialog = null
                            reviewBundles = listOf(
                                PreparedPlaylistBundle(
                                    id = "foreign_${System.currentTimeMillis()}",
                                    title = summary.sourceName,
                                    source = summary.sourceName,
                                    tracks = tracks,
                                ),
                            )
                        },
                    ) {
                        Text("Match ${summary.unresolvedTracks.size} tracks")
                    }
                } else {
                    TextButton(onClick = { mergeSummaryDialog = null }) {
                        Text("Done")
                    }
                }
            },
            dismissButton = {
                if (summary.unresolvedTracks.isNotEmpty()) {
                    TextButton(onClick = { mergeSummaryDialog = null }) {
                        Text("Close")
                    }
                }
            },
        )
    }

    // CSV column mapping dialog
    csvImportState?.let { state ->
        CsvColumnMappingDialog(
            isVisible = showCsvColumnMapping,
            csvState = state,
            onDismiss = {
                showCsvColumnMapping = false
                csvImportState = null
            },
            onConfirm = { mappingState ->
                showCsvColumnMapping = false
                csvImportState = mappingState
                pendingCsvUri?.let { uri ->
                    showCsvImportProgress = true
                    coroutineScope.launch(Dispatchers.Default) {
                        val result =
                            viewModel.importPlaylistFromCsv(
                                context,
                                uri,
                                mappingState,
                                onProgress = { progress ->
                                    csvImportProgress = progress
                                },
                                onLogUpdate = { logs ->
                                    csvRecentLogs.clear()
                                    csvRecentLogs.addAll(logs)
                                },
                            )
                        importedSongs.clear()
                        importedSongs.addAll(result)
                        if (result.isNotEmpty()) {
                            showCsvImportProgress = false
                            csvImportProgress = 0
                            csvRecentLogs.clear()
                            showChoosePlaylistDialogOnline = true
                        }
                    }
                }
            },
        )
    }

    // CSV import progress dialog
    CsvImportProgressDialog(
        isVisible = showCsvImportProgress,
        progress = csvImportProgress,
        recentLogs = csvRecentLogs.toList(),
        onDismiss = {
            // Cannot dismiss while importing
        },
    )

    // Restore confirmation dialog
    if (showRestoreConfirmDialog) {
        DefaultDialog(
            onDismiss = {
                showRestoreConfirmDialog = false
                pendingRestoreUri = null
                backupPreviewInfo = null
                accountCheckFailed = false
            },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.restore),
                    contentDescription = null,
                )
            },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            buttons = {
                TextButton(
                    onClick = {
                        showRestoreConfirmDialog = false
                        pendingRestoreUri = null
                        backupPreviewInfo = null
                        accountCheckFailed = false
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showRestoreConfirmDialog = false
                        pendingRestoreUri?.let { uri ->
                            viewModel.restore(context, uri, clearAuthData = false)
                        }
                        pendingRestoreUri = null
                        backupPreviewInfo = null
                        accountCheckFailed = false
                    },
                ) {
                    Text(stringResource(R.string.restore))
                }
            },
        ) {
            // Supporting text
            Text(
                text = stringResource(R.string.restore_confirm_message),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )

            // Show warning about account sign out if account found
            if (backupPreviewInfo?.accountName != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.restore_account_warning),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            // Show loading or account info
            if (isLoadingAccountInfo) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.checking_previous_account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Show "No account found" if check failed OR backup has no auth data
            val hasNoAccount =
                backupPreviewInfo?.let {
                    !it.hasAuthData || (it.hasAuthData && it.accountName == null && !isLoadingAccountInfo)
                } ?: false
            if (!isLoadingAccountInfo && (accountCheckFailed || hasNoAccount)) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.no_account_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Show account info if backup contains auth data and we have account details
            backupPreviewInfo?.let { preview ->
                if (!isLoadingAccountInfo && preview.hasAuthData && preview.accountName != null) {
                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (preview.accountImageUrl != null) {
                            AsyncImage(
                                model = preview.accountImageUrl,
                                contentDescription = null,
                                modifier =
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                modifier =
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.person),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.size(16.dp))

                        Text(
                            text = preview.accountEmail ?: preview.accountName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoBackupSnapshotRow(
    entry: AutoBackupEntry,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onRestore,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.restore),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AutoBackupManager.formatTimestamp(entry.createdAtMs),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${AutoBackupManager.formatSize(entry.sizeBytes)} • Tap to restore",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            M3IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_backup_delete),
                    contentDescription = "Delete snapshot",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private enum class PlaylistImportProvider(
    val displayName: String,
    val prompt: String,
    val fieldLabel: String,
    val urlHint: String,
    val iconRes: Int,
    val supportsAccountLogin: Boolean,
) {
    SPOTIFY(
        displayName = "Spotify",
        prompt = "Connect your Spotify account (includes Liked Songs & private playlists) or paste a public link.",
        fieldLabel = "Paste Spotify playlist link",
        urlHint = "https://open.spotify.com/playlist/...",
        iconRes = R.drawable.ic_brand_spotify,
        supportsAccountLogin = true,
    ),
    APPLE_MUSIC(
        displayName = "Apple Music",
        prompt = "Connect your Apple Music account for private libraries or paste a public link.",
        fieldLabel = "Paste Apple Music link",
        urlHint = "https://music.apple.com/.../playlist/...",
        iconRes = R.drawable.ic_brand_apple_music,
        supportsAccountLogin = true,
    ),
    YOUTUBE_MUSIC(
        displayName = "YouTube Music",
        prompt = "Import public playlists from YouTube or YouTube Music links.",
        fieldLabel = "Paste YouTube Music link",
        urlHint = "https://music.youtube.com/playlist?list=...",
        iconRes = R.drawable.ic_brand_youtube_music,
        supportsAccountLogin = false,
    ),
    DEEZER(
        displayName = "Deezer",
        prompt = "Connect your Deezer account for private libraries or paste a public link.",
        fieldLabel = "Paste Deezer link",
        urlHint = "https://www.deezer.com/playlist/...",
        iconRes = R.drawable.ic_brand_deezer,
        supportsAccountLogin = true,
    ),
    TIDAL(
        displayName = "Tidal",
        prompt = "Connect your Tidal account for private libraries or paste a public link.",
        fieldLabel = "Paste a Tidal link",
        urlHint = "https://tidal.com/playlist/...",
        iconRes = R.drawable.ic_brand_tidal,
        supportsAccountLogin = true,
    ),
    AMAZON_MUSIC(
        displayName = "Amazon Music",
        prompt = "Connect your Amazon Music account for private libraries or paste a public link.",
        fieldLabel = "Paste an Amazon Music link",
        urlHint = "https://music.amazon.com/playlists/...",
        iconRes = R.drawable.ic_brand_amazon_music,
        supportsAccountLogin = true,
    ),
}

private fun detectPlaylistImportProvider(url: String): PlaylistImportProvider {
    val lower = url.lowercase()
    return when {
        "apple.com" in lower -> PlaylistImportProvider.APPLE_MUSIC
        "youtube.com" in lower || "youtu.be" in lower -> PlaylistImportProvider.YOUTUBE_MUSIC
        "deezer." in lower -> PlaylistImportProvider.DEEZER
        "tidal.com" in lower -> PlaylistImportProvider.TIDAL
        "amazon." in lower -> PlaylistImportProvider.AMAZON_MUSIC
        else -> PlaylistImportProvider.SPOTIFY
    }
}

private fun extractYouTubePlaylistId(rawUrl: String): String? {
    val lower = rawUrl.lowercase()
    if ("youtube.com" !in lower && "youtu.be" !in lower) return null
    val uri = runCatching { android.net.Uri.parse(rawUrl) }.getOrNull() ?: return null
    return uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }
}

private fun resolveDocumentDisplayName(context: android.content.Context, uri: android.net.Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val name = c.getString(0)
            if (!name.isNullOrBlank()) return name
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "playlist.txt"
}
