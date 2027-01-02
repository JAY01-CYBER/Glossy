/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.jay.glossy.playlistimport

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jay.glossy.R
import com.jay.glossy.db.entities.Playlist
import com.jay.glossy.shared.playlistimport.AccountPlaylistChoice
import com.jay.glossy.shared.playlistimport.PlaylistImportJobState
import com.jay.glossy.shared.playlistimport.PreparedPlaylistBundle
import com.jay.glossy.shared.ui.components.ExpressiveMotion
import com.jay.glossy.shared.ui.components.expressiveStaggerEntrance

private enum class ImportDestinationKind {
    LOCAL,
    FAVORITES,
    SYNCED,
}

@Composable
fun ProviderChoiceSheet(
    title: String,
    description: String,
    iconRes: Int,
    accountActionLabel: String?,
    linkLabel: String,
    linkHint: String,
    initialUrl: String,
    errorText: String?,
    onConnectAccount: (() -> Unit)?,
    onImportLink: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (accountActionLabel != null && onConnectAccount != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onConnectAccount()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(accountActionLabel)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f))
                    Text(
                        text = "or",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f))
                }
            }

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text(linkLabel) },
                placeholder = { Text(linkHint) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val pasted =
                                clipboard
                                    ?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                            if (!pasted.isNullOrBlank()) {
                                urlInput = pasted.trim()
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Paste")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            errorText?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            FilledTonalButton(
                enabled = urlInput.isNotBlank(),
                onClick = {
                    val link = urlInput.trim()
                    onDismiss()
                    onImportLink(link)
                },
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text("Start import")
            }
        }
    }
}

@Composable
fun MultiPlaylistPickerSheet(
    provider: AccountLoginProvider,
    playlists: List<AccountPlaylistChoice>,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val allSelected = playlists.isNotEmpty() && selectedIds.size == playlists.size
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Text(
                    text = "${provider.displayName} playlists",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Choose one or more playlists to import into Glossy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            onSelectionChange(
                                if (allSelected) emptySet() else playlists.mapTo(linkedSetOf()) { it.id },
                            )
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(if (allSelected) "Clear" else "Select all")
                    }
                }
            }

            HorizontalDivider()

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists were found on this account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(playlists, key = { _, p -> p.id }) { idx, playlist ->
                        val selected = playlist.id in selectedIds
                        val bg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            label = "picker_row_bg",
                        )
                        val rowShape = MaterialTheme.shapes.large
                        Surface(
                            shape = rowShape,
                            color = bg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .expressiveStaggerEntrance(idx, stepDelayMs = 20L, travelPx = 14f)
                                .clip(rowShape)
                                .toggleable(
                                    value = selected,
                                    role = Role.Checkbox,
                                    onValueChange = {
                                        onSelectionChange(
                                            if (selected) selectedIds - playlist.id else selectedIds + playlist.id,
                                        )
                                    },
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = selected, onCheckedChange = null)
                                Spacer(Modifier.width(10.dp))
                                if (!playlist.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = playlist.imageUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(provider.iconRes),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (playlist.trackCount > 0) {
                                        Text(
                                            text = "${playlist.trackCount} tracks",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Back")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = selectedIds.isNotEmpty(),
                    onClick = onContinue,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Review (${selectedIds.size})")
                }
            }
        }
    }
}

@Composable
fun PlaylistTrackReviewSheet(
    bundles: List<PreparedPlaylistBundle>,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    if (bundles.isEmpty()) return
    var selectedBundleId by remember(bundles) { mutableStateOf(bundles.first().id) }
    val activeBundle = bundles.firstOrNull { it.id == selectedBundleId } ?: bundles.first()
    val totalTracks = remember(bundles) { bundles.sumOf { it.tracks.size } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onBack,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (bundles.size == 1) activeBundle.title else "Review ${bundles.size} playlists",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$totalTracks tracks ready from ${activeBundle.source}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (bundles.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(bundles, key = { it.id }) { b ->
                        FilterChip(
                            selected = b.id == activeBundle.id,
                            onClick = { selectedBundleId = b.id },
                            label = { Text("${b.title} (${b.tracks.size})") },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(activeBundle.tracks) { idx, track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(30.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (track.artist.isNotBlank()) {
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onBack,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Back")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onContinue,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Continue")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportDestinationSheet(
    bundles: List<PreparedPlaylistBundle>,
    editablePlaylists: List<Playlist>,
    canSyncToYouTube: Boolean,
    onBack: () -> Unit,
    onStartSingleImport: (PreparedPlaylistBundle, ImportDestination) -> Unit,
    onStartBatchImport: (List<PreparedPlaylistBundle>, (PreparedPlaylistBundle) -> ImportDestination) -> Unit,
) {
    if (bundles.isEmpty()) return
    val isSingle = bundles.size == 1
    val singleBundle = bundles.first()
    val totalSongs = remember(bundles) { bundles.sumOf { it.tracks.size } }

    var playlistName by remember(singleBundle.id) { mutableStateOf(singleBundle.title) }
    var destinationKind by remember { mutableStateOf(ImportDestinationKind.LOCAL) }
    var selectedExisting by remember { mutableStateOf<Playlist?>(null) }
    var pendingDuplicateConfirm by remember { mutableStateOf<Pair<Playlist, ImportDestination>?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun launchWithDuplicateCheck(destination: ImportDestination) {
        val requestedName = when (destination) {
            is ImportDestination.NewLocal -> destination.title.trim()
            is ImportDestination.NewSynced -> destination.title.trim()
            else -> null
        }
        if (requestedName != null) {
            val dup = editablePlaylists.firstOrNull {
                it.playlist.name.equals(requestedName, ignoreCase = true)
            }
            if (dup != null) {
                pendingDuplicateConfirm = dup to destination
                return
            }
        }
        onStartSingleImport(singleBundle, destination)
    }

    ModalBottomSheet(
        onDismissRequest = onBack,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (isSingle) "Import playlist" else "Import ${bundles.size} playlists",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$totalSongs songs from ${singleBundle.source} will be matched on YouTube Music.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isSingle) {
                    item {
                        OutlinedTextField(
                            value = if (destinationKind == ImportDestinationKind.FAVORITES && selectedExisting == null) {
                                "Liked Songs"
                            } else {
                                playlistName
                            },
                            onValueChange = { playlistName = it },
                            label = { Text("Playlist name") },
                            enabled = selectedExisting == null && destinationKind != ImportDestinationKind.FAVORITES,
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedExisting == null && destinationKind == ImportDestinationKind.LOCAL,
                            onClick = {
                                selectedExisting = null
                                destinationKind = ImportDestinationKind.LOCAL
                            },
                            label = { Text(if (isSingle) "Local playlist" else "Local playlists") },
                        )
                        FilterChip(
                            selected = selectedExisting == null && destinationKind == ImportDestinationKind.FAVORITES,
                            onClick = {
                                selectedExisting = null
                                destinationKind = ImportDestinationKind.FAVORITES
                            },
                            label = { Text("Favorites") },
                        )
                        if (canSyncToYouTube) {
                            FilterChip(
                                selected = selectedExisting == null && destinationKind == ImportDestinationKind.SYNCED,
                                onClick = {
                                    selectedExisting = null
                                    destinationKind = ImportDestinationKind.SYNCED
                                },
                                label = { Text("YouTube Music") },
                            )
                        }
                    }
                }

                if (isSingle && editablePlaylists.isNotEmpty()) {
                    item {
                        Text(
                            text = "Or choose an existing playlist",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(editablePlaylists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = selectedExisting?.id == pl.id,
                                    onClick = { selectedExisting = pl },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selectedExisting?.id == pl.id,
                                onClick = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${pl.songCount} songs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onBack,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Back")
                }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = !isSingle || selectedExisting != null ||
                        destinationKind == ImportDestinationKind.FAVORITES ||
                        playlistName.isNotBlank(),
                    onClick = {
                        if (isSingle) {
                            val destination = when {
                                selectedExisting != null -> ImportDestination.Existing(selectedExisting!!)
                                destinationKind == ImportDestinationKind.FAVORITES -> ImportDestination.Favorites
                                destinationKind == ImportDestinationKind.SYNCED -> ImportDestination.NewSynced(playlistName)
                                else -> ImportDestination.NewLocal(playlistName)
                            }
                            launchWithDuplicateCheck(destination)
                        } else {
                            onStartBatchImport(bundles) { b ->
                                when (destinationKind) {
                                    ImportDestinationKind.FAVORITES -> ImportDestination.Favorites
                                    ImportDestinationKind.SYNCED -> ImportDestination.NewSynced(b.title)
                                    ImportDestinationKind.LOCAL -> ImportDestination.NewLocal(b.title)
                                }
                            }
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Start import")
                }
            }
        }
    }

    pendingDuplicateConfirm?.let { (existingDup, pendingDest) ->
        AlertDialog(
            onDismissRequest = { pendingDuplicateConfirm = null },
            title = { Text("Playlist already exists") },
            text = {
                Text(
                    "\"${existingDup.playlist.name}\" already exists with ${existingDup.songCount} songs. Create a new copy anyway or add directly into the existing playlist?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDuplicateConfirm = null
                        onStartSingleImport(singleBundle, ImportDestination.Existing(existingDup))
                    },
                ) {
                    Text("Add to existing")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDuplicateConfirm = null
                        onStartSingleImport(singleBundle, pendingDest)
                    },
                ) {
                    Text("Create new")
                }
            },
        )
    }
}

@Composable
fun PlaylistImportProgressCard(
    state: PlaylistImportJobState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showUnmatchedDialog by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state !is PlaylistImportJobState.Idle,
        enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.sizeSpring),
        exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.sizeSpring),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .animateContentSize(animationSpec = ExpressiveMotion.sizeSpring),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (state) {
                    PlaylistImportJobState.Idle -> Unit

                    is PlaylistImportJobState.Fetching -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Preparing ${state.source} import",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = state.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    is PlaylistImportJobState.Importing -> {
                        val fraction =
                            if (state.total > 0) (state.processed.toFloat() / state.total.toFloat()).coerceIn(0f, 1f) else 0f
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                val batchPrefix =
                                    if (state.playlistTotal > 1) "(${state.playlistIndex}/${state.playlistTotal}) " else ""
                                Text(
                                    text = "${batchPrefix}Importing to ${state.targetName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${state.processed}/${state.total} checked • ${state.matched} matched • ${state.currentTrack}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) {
                                Text("Cancel")
                            }
                        }
                        LinearWavyProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is PlaylistImportJobState.Completed -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Imported ${state.matched} of ${state.total} songs",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Saved to ${state.targetName} (${state.source})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.unmatched.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { showUnmatchedDialog = true },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text("Unmatched (${state.unmatched.size})")
                                }
                            }
                            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                                Text("Dismiss")
                            }
                        }
                    }

                    is PlaylistImportJobState.Failed -> {
                        Text(
                            text = "${state.source} import failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }
    }

    if (showUnmatchedDialog && state is PlaylistImportJobState.Completed) {
        AlertDialog(
            onDismissRequest = { showUnmatchedDialog = false },
            title = { Text("Unmatched tracks (${state.unmatched.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.unmatched) { track ->
                        Column {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (track.artist.isNotBlank()) {
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUnmatchedDialog = false }) {
                    Text("Close")
                }
            },
        )
    }
}


@Composable
fun FileOrTextImportSheet(
    onPickFile: () -> Unit,
    onImportText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    var rawText by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_import_file_text),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "File or text",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Import CSV, TSV, M3U, M3U8, JSON files or paste a track list.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onPickFile()
                },
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text("Choose playlist file")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f))
                Text(
                    text = "or paste text",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.weight(1f))
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("Paste songs, CSV, M3U, or JSON") },
                placeholder = { Text("Artist - Song Title\nArtist 2 - Song 2") },
                minLines = 3,
                maxLines = 6,
                shape = MaterialTheme.shapes.large,
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val pasted =
                                clipboard
                                    ?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                            if (!pasted.isNullOrBlank()) {
                                rawText = pasted
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Paste")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            FilledTonalButton(
                enabled = rawText.isNotBlank(),
                onClick = {
                    val content = rawText.trim()
                    onDismiss()
                    onImportText(content)
                },
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text("Parse & review")
            }
        }
    }
}
