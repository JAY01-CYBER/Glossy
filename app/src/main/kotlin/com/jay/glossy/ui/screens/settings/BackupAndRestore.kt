/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.backup.AutoBackupEntry
import com.jay.glossy.backup.AutoBackupManager
import com.jay.glossy.db.entities.ArtistEntity
import com.jay.glossy.db.entities.Song
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.playlistimport.AccountLoginProvider
import com.jay.glossy.playlistimport.AccountPlaylistChoice
import com.jay.glossy.playlistimport.AccountPlaylistPickerDialog
import com.jay.glossy.playlistimport.ProviderAccountLoginFlow
import com.jay.glossy.playlistimport.ProviderLoginCredentials
import com.jay.glossy.shared.amazonmusicimport.AmazonMusicImportManager
import com.jay.glossy.shared.backup.AutoBackupFrequency
import com.jay.glossy.shared.deezerimport.DeezerImportManager
import com.jay.glossy.shared.musiclink.PendingPlaylistImport
import com.jay.glossy.shared.playlistimport.AppleMusicPlaylistImporter
import com.jay.glossy.shared.playlistimport.ImportedPlaylistData
import com.jay.glossy.shared.playlistimport.KmpPlaylistImporter
import com.jay.glossy.shared.tidalimport.TidalImportManager
import com.jay.glossy.ui.component.DefaultDialog
import com.jay.glossy.ui.component.IconButton
import com.jay.glossy.ui.component.Material3SettingsGroup
import com.jay.glossy.ui.component.Material3SettingsItem
import com.jay.glossy.ui.menu.AddToPlaylistDialogOnline
import com.jay.glossy.ui.menu.CsvColumnMappingDialog
import com.jay.glossy.ui.menu.CsvImportProgressDialog
import com.jay.glossy.ui.menu.LoadingScreen
import com.jay.glossy.ui.utils.ExpressiveMotion
import com.jay.glossy.ui.utils.backToMain
import com.jay.glossy.ui.utils.expressiveStaggerEntrance
import com.jay.glossy.viewmodels.BackupPreviewInfo
import com.jay.glossy.viewmodels.BackupRestoreViewModel
import com.jay.glossy.viewmodels.ConvertedSongLog
import com.jay.glossy.viewmodels.CsvImportState
import com.metrolist.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestore(
    navController: NavController,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var importedTitle by remember { mutableStateOf("") }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable { mutableStateOf(false) }

    var currentImportSong by rememberSaveable { mutableStateOf("") }
    var isProgressStarted by rememberSaveable { mutableStateOf(false) }
    var progressPercentage by rememberSaveable { mutableIntStateOf(0) }

    var csvImportState by remember { mutableStateOf<CsvImportState?>(null) }
    var showCsvColumnMapping by rememberSaveable { mutableStateOf(false) }
    var showCsvImportProgress by rememberSaveable { mutableStateOf(false) }
    var csvImportProgress by rememberSaveable { mutableIntStateOf(0) }
    val csvRecentLogs = remember { mutableStateListOf<ConvertedSongLog>() }
    var pendingCsvUri by remember { mutableStateOf<android.net.Uri?>(null) }

    var showRestoreConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var backupPreviewInfo by remember { mutableStateOf<BackupPreviewInfo?>(null) }
    var isLoadingAccountInfo by remember { mutableStateOf(false) }
    var accountCheckFailed by remember { mutableStateOf(false) }

    var autoBackupState by remember { mutableStateOf(AutoBackupManager.readState(context)) }
    var isRunningAutoBackup by remember { mutableStateOf(false) }
    var showSavedAutoBackups by rememberSaveable { mutableStateOf(false) }

    var activeImportProviderName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeImportProvider = activeImportProviderName?.let { name ->
        PlaylistImportProvider.entries.firstOrNull { it.name == name }
    }
    var importUrlInput by rememberSaveable { mutableStateOf("") }
    var isFetchingUrlPlaylist by remember { mutableStateOf(false) }
    var urlImportError by remember { mutableStateOf<String?>(null) }

    var activeLoginProvider by remember { mutableStateOf<AccountLoginProvider?>(null) }
    var isAuthenticatingAccount by remember { mutableStateOf(false) }
    var accountAuthError by remember { mutableStateOf<String?>(null) }

    var pickerProvider by remember { mutableStateOf<AccountLoginProvider?>(null) }
    var pickerChoices by remember { mutableStateOf<List<AccountPlaylistChoice>>(emptyList()) }
    var isLoadingAccountTracks by remember { mutableStateOf(false) }
    var accountPickerError by remember { mutableStateOf<String?>(null) }

    var appleUserToken by remember { mutableStateOf<String?>(null) }
    var deezerManager by remember { mutableStateOf<DeezerImportManager?>(null) }
    var deezerRawPlaylists by remember { mutableStateOf(emptyList<DeezerImportManager.LoadedPlaylist>()) }
    var tidalManager by remember { mutableStateOf<TidalImportManager?>(null) }
    var tidalRawPlaylists by remember { mutableStateOf(emptyList<TidalImportManager.LoadedPlaylist>()) }
    var amazonManager by remember { mutableStateOf<AmazonMusicImportManager?>(null) }
    var amazonRawPlaylists by remember { mutableStateOf(emptyList<AmazonMusicImportManager.LoadedPlaylist>()) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { deezerManager?.close() }
            runCatching { tidalManager?.close() }
            runCatching { amazonManager?.close() }
        }
    }

    fun openProviderDialog(provider: PlaylistImportProvider, prefillUrl: String = "") {
        importUrlInput = prefillUrl
        urlImportError = null
        activeImportProviderName = provider.name
    }

    fun deliverImportedData(data: ImportedPlaylistData): Boolean {
        val mapped =
            data.tracks.mapNotNull { track ->
                val title = track.title.trim()
                if (title.isEmpty()) return@mapNotNull null
                val artistList =
                    track.artist
                        .split(";", ",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { ArtistEntity(id = "", name = it) }
                Song(
                    song = SongEntity(
                        id = track.videoId.orEmpty(),
                        title = title,
                    ),
                    artists = artistList,
                )
            }
        if (mapped.isEmpty()) return false
        importedTitle = data.title
        importedSongs.clear()
        importedSongs.addAll(mapped)
        showChoosePlaylistDialogOnline = true
        return true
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

    LaunchedEffect(Unit) {
        PendingPlaylistImport.take()?.let { pendingUrl ->
            openProviderDialog(detectPlaylistImportProvider(pendingUrl), prefillUrl = pendingUrl)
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
    val importPlaylistFromCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            pendingCsvUri = uri
            val previewState = viewModel.previewCsvFile(context, uri)
            csvImportState = previewState
            showCsvColumnMapping = true
        }
    val importM3uLauncherOnline =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val result = viewModel.loadM3UOnline(context, uri)
            importedSongs.clear()
            importedSongs.addAll(result)
            if (importedSongs.isNotEmpty()) {
                showChoosePlaylistDialogOnline = true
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

        Column(modifier = Modifier.expressiveStaggerEntrance(0)) {
            Text(
                text = "Automatic backup",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = ExpressiveMotion.sizeSpring),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_auto_backup),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatic backup",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (autoBackupState.enabled) {
                                    "Last backup: ${AutoBackupManager.formatTimestamp(autoBackupState.lastSuccessEpochMs)}"
                                } else {
                                    "Keep local snapshots of your library & settings"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = autoBackupState.enabled,
                            onCheckedChange = { enabled ->
                                AutoBackupManager.setEnabled(context, enabled)
                                autoBackupState = AutoBackupManager.readState(context)
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = autoBackupState.enabled,
                        enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.sizeSpring),
                        exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.sizeSpring),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        val appName = stringResource(R.string.app_name)
        Column(modifier = Modifier.expressiveStaggerEntrance(1)) {
            Text(
                text = stringResource(R.string.backup_restore),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            )
            Material3SettingsGroup(

                items =
                    listOf(
                        Material3SettingsItem(
                            title = { Text(stringResource(R.string.action_backup)) },
                            description = { Text("Export your library, playlists, and settings to a backup file") },
                            icon = painterResource(R.drawable.backup),
                            onClick = {
                                val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                                backupLauncher.launch(
                                    "${appName}_${
                                        LocalDateTime.now().format(formatter)
                                    }.backup",
                                )
                            },
                        ),
                        Material3SettingsItem(
                            title = { Text(stringResource(R.string.action_restore)) },
                            description = { Text("Restore your library and settings from a backup file") },
                            icon = painterResource(R.drawable.restore),
                            onClick = {
                                restoreLauncher.launch(arrayOf("application/octet-stream"))
                            },
                        ),
                    ),
            )
        }

        Spacer(Modifier.height(16.dp))

        Column(modifier = Modifier.expressiveStaggerEntrance(2)) {
            Text(
                text = "Playlist imports",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp),
            )
            Material3SettingsGroup(

                items =
                    listOf(
                        Material3SettingsItem(
                            title = { Text("Spotify") },
                            description = { Text("Connect your account or paste a Spotify link") },
                            icon = painterResource(R.drawable.ic_brand_spotify),
                            onClick = { openProviderDialog(PlaylistImportProvider.SPOTIFY) },
                        ),
                        Material3SettingsItem(
                            title = { Text("Apple Music") },
                            description = { Text("Connect your account or paste an Apple Music link") },
                            icon = painterResource(R.drawable.ic_brand_apple_music),
                            onClick = { openProviderDialog(PlaylistImportProvider.APPLE_MUSIC) },
                        ),
                        Material3SettingsItem(
                            title = { Text("YouTube Music") },
                            description = { Text("Import public playlists from YouTube or YouTube Music links") },
                            icon = painterResource(R.drawable.ic_brand_youtube_music),
                            onClick = { openProviderDialog(PlaylistImportProvider.YOUTUBE_MUSIC) },
                        ),
                        Material3SettingsItem(
                            title = { Text("Deezer") },
                            description = { Text("Connect your account or paste a Deezer link") },
                            icon = painterResource(R.drawable.ic_brand_deezer),
                            onClick = { openProviderDialog(PlaylistImportProvider.DEEZER) },
                        ),
                        Material3SettingsItem(
                            title = { Text("Tidal") },
                            description = { Text("Connect your account or paste a Tidal link") },
                            icon = painterResource(R.drawable.ic_brand_tidal),
                            onClick = { openProviderDialog(PlaylistImportProvider.TIDAL) },
                        ),
                        Material3SettingsItem(
                            title = { Text("Amazon Music") },
                            description = { Text("Connect your account or paste an Amazon Music link") },
                            icon = painterResource(R.drawable.ic_brand_amazon_music),
                            onClick = { openProviderDialog(PlaylistImportProvider.AMAZON_MUSIC) },
                        ),
                        Material3SettingsItem(
                            title = { Text(stringResource(R.string.import_online)) },
                            description = { Text("Import tracks from an .m3u or .m3u8 playlist file") },
                            icon = painterResource(R.drawable.playlist_add),
                            onClick = {
                                importM3uLauncherOnline.launch(arrayOf("audio/*"))
                            },
                        ),
                        Material3SettingsItem(
                            title = { Text(stringResource(R.string.import_csv)) },
                            description = { Text("Import tracks from a CSV file with column mapping") },
                            icon = painterResource(R.drawable.playlist_add),
                            onClick = {
                                importPlaylistFromCsv.launch(
                                    arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"),
                                )
                            },
                        ),
                    ),
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.backup_restore)) },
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

    activeImportProvider?.let { provider ->
        AlertDialog(
            onDismissRequest = {
                if (!isFetchingUrlPlaylist) {
                    activeImportProviderName = null
                }
            },
            icon = {
                Icon(
                    painter = painterResource(provider.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            title = { Text(provider.displayName) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = provider.prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (provider.supportsAccountLogin) {
                        OutlinedButton(
                            onClick = {
                                activeImportProviderName = null
                                when (provider) {
                                    PlaylistImportProvider.SPOTIFY -> navController.navigate("settings/integrations/spotify")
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
                            },
                            enabled = !isFetchingUrlPlaylist,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Connect ${provider.displayName} account")
                        }
                    }
                    OutlinedTextField(
                        value = importUrlInput,
                        onValueChange = {
                            importUrlInput = it
                            urlImportError = null
                        },
                        label = { Text(provider.fieldLabel) },
                        placeholder = { Text(provider.urlHint) },
                        singleLine = true,
                        enabled = !isFetchingUrlPlaylist,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isFetchingUrlPlaylist) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(10.dp))
                            Text("Fetching ${provider.displayName} tracks...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    urlImportError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isFetchingUrlPlaylist && importUrlInput.isNotBlank(),
                    onClick = {
                        val trimmedUrl = importUrlInput.trim()
                        isFetchingUrlPlaylist = true
                        urlImportError = null
                        coroutineScope.launch(Dispatchers.IO) {
                            val ytListId = extractYouTubePlaylistId(trimmedUrl)
                            val importedResult: Result<Pair<String, List<Song>>> =
                                if (ytListId != null) {
                                    YouTube.queue(null, ytListId).map { queue ->
                                        val songs = queue.map { item ->
                                            Song(
                                                song = SongEntity(
                                                    id = item.id,
                                                    title = item.title,
                                                ),
                                                artists = item.artists.map { artist ->
                                                    ArtistEntity(id = artist.id.orEmpty(), name = artist.name)
                                                },
                                            )
                                        }
                                        "YouTube Music Playlist" to songs
                                    }
                                } else {
                                    KmpPlaylistImporter.loadFromUrl(trimmedUrl).map { data ->
                                        val mapped =
                                            data.tracks.mapNotNull { track ->
                                                val title = track.title.trim()
                                                if (title.isEmpty()) return@mapNotNull null
                                                val artistList =
                                                    track.artist
                                                        .split(";", ",")
                                                        .map { it.trim() }
                                                        .filter { it.isNotEmpty() }
                                                        .map { ArtistEntity(id = "", name = it) }
                                                Song(
                                                    song = SongEntity(
                                                        id = track.videoId.orEmpty(),
                                                        title = title,
                                                    ),
                                                    artists = artistList,
                                                )
                                            }
                                        data.title to mapped
                                    }
                                }
                            withContext(Dispatchers.Main) {
                                isFetchingUrlPlaylist = false
                                importedResult.onSuccess { (title, mapped) ->
                                    if (mapped.isEmpty()) {
                                        urlImportError = "No tracks found in this playlist."
                                    } else {
                                        importedTitle = title
                                        importedSongs.clear()
                                        importedSongs.addAll(mapped)
                                        importUrlInput = ""
                                        activeImportProviderName = null
                                        showChoosePlaylistDialogOnline = true
                                    }
                                }.onFailure { err ->
                                    urlImportError = err.message ?: "Failed to load playlist from ${provider.displayName}"
                                }
                            }
                        }
                    },
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isFetchingUrlPlaylist,
                    onClick = { activeImportProviderName = null },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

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
                            accountPickerError = null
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

    pickerProvider?.let { pProvider ->
        AccountPlaylistPickerDialog(
            provider = pProvider,
            playlists = pickerChoices,
            isLoadingTracks = isLoadingAccountTracks,
            errorText = accountPickerError,
            onSelectPlaylist = { choice ->
                isLoadingAccountTracks = true
                accountPickerError = null
                coroutineScope.launch(Dispatchers.IO) {
                    val trackResult: Result<ImportedPlaylistData> =
                        runCatching {
                            when (pProvider) {
                                AccountLoginProvider.APPLE_MUSIC -> {
                                    val token = appleUserToken ?: error("Apple Music session expired")
                                    AppleMusicPlaylistImporter
                                        .loadUserPlaylistTracks(token, choice.id, choice.name)
                                        .getOrThrow()
                                }

                                AccountLoginProvider.DEEZER -> {
                                    val mgr = deezerManager ?: error("Deezer session expired")
                                    val raw = deezerRawPlaylists.firstOrNull { it.id == choice.id } ?: error("Playlist not found")
                                    mgr.loadPlaylist(raw, "Liked Songs")
                                }

                                AccountLoginProvider.TIDAL -> {
                                    val mgr = tidalManager ?: error("Tidal session expired")
                                    val raw = tidalRawPlaylists.firstOrNull { it.id == choice.id } ?: error("Playlist not found")
                                    mgr.loadPlaylist(raw, "Liked Songs")
                                }

                                AccountLoginProvider.AMAZON_MUSIC -> {
                                    val mgr = amazonManager ?: error("Amazon Music session expired")
                                    val raw = amazonRawPlaylists.firstOrNull { it.id == choice.id } ?: error("Playlist not found")
                                    mgr.loadPlaylist(raw, "Liked Songs")
                                }
                            }
                        }
                    withContext(Dispatchers.Main) {
                        isLoadingAccountTracks = false
                        trackResult.onSuccess { data ->
                            if (deliverImportedData(data)) {
                                pickerProvider = null
                            } else {
                                accountPickerError = "No tracks found in ${choice.name}."
                            }
                        }.onFailure { err ->
                            accountPickerError = err.message ?: "Failed to load tracks from ${choice.name}"
                        }
                    }
                }
            },
            onDismiss = {
                pickerProvider = null
                accountPickerError = null
            },
        )
    }

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialogOnline,
        allowSyncing = false,
        initialTextFieldValue = importedTitle,
        songs = importedSongs,
        onDismiss = { showChoosePlaylistDialogOnline = false },
        onProgressStart = { newVal -> isProgressStarted = newVal },
        onPercentageChange = { newPercentage -> progressPercentage = newPercentage },
        onSongChange = { currentImportSong = it },
    )

    LoadingScreen(
        isVisible = isProgressStarted,
        value = progressPercentage,
        songTitle = currentImportSong,
    )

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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onRestore),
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
        prompt = "Connect your Spotify account or paste a public Spotify playlist or album link.",
        fieldLabel = "Spotify link",
        urlHint = "https://open.spotify.com/playlist/...",
        iconRes = R.drawable.ic_brand_spotify,
        supportsAccountLogin = true,
    ),
    APPLE_MUSIC(
        displayName = "Apple Music",
        prompt = "Connect your Apple Music account for private libraries or paste a public link.",
        fieldLabel = "Apple Music link",
        urlHint = "https://music.apple.com/.../playlist/...",
        iconRes = R.drawable.ic_brand_apple_music,
        supportsAccountLogin = true,
    ),
    YOUTUBE_MUSIC(
        displayName = "YouTube Music",
        prompt = "Paste a public YouTube or YouTube Music playlist link.",
        fieldLabel = "YouTube Music link",
        urlHint = "https://music.youtube.com/playlist?list=...",
        iconRes = R.drawable.ic_brand_youtube_music,
        supportsAccountLogin = false,
    ),
    DEEZER(
        displayName = "Deezer",
        prompt = "Connect your Deezer account for private libraries or paste a public link.",
        fieldLabel = "Deezer link",
        urlHint = "https://www.deezer.com/playlist/...",
        iconRes = R.drawable.ic_brand_deezer,
        supportsAccountLogin = true,
    ),
    TIDAL(
        displayName = "Tidal",
        prompt = "Connect your Tidal account for private libraries or paste a public link.",
        fieldLabel = "Tidal link",
        urlHint = "https://tidal.com/playlist/...",
        iconRes = R.drawable.ic_brand_tidal,
        supportsAccountLogin = true,
    ),
    AMAZON_MUSIC(
        displayName = "Amazon Music",
        prompt = "Connect your Amazon Music account for private libraries or paste a public link.",
        fieldLabel = "Amazon Music link",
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
