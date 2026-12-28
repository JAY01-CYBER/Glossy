/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.ui.components.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
fun LyricsSearchDialog(
    initialTitle: String,
    initialArtist: String,
    onDismiss: () -> Unit,
    onSearch: (title: String, artist: String) -> Unit,
    onSearchOnline: ((query: String) -> Unit)? = null,
    dialogTitle: String = "Search lyrics",
    songTitleLabel: String = "Song title",
    songArtistLabel: String = "Artist",
    cancelLabel: String = "Cancel",
    onlineLabel: String = "Online",
    searchLabel: String = "Search",
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var artist by remember(initialArtist) { mutableStateOf(initialArtist) }
    val keyboardController = LocalSoftwareKeyboardController.current

    val submitSearch = {
        if (title.isNotBlank()) {
            keyboardController?.hide()
            onSearch(title.trim(), artist.trim())
        }
    }

    val onlineQuery =
        onSearchOnline?.let {
            listOf(artist.trim(), title.trim(), "lyrics")
                .filter(String::isNotBlank)
                .joinToString(" ")
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = SharedLyricsIcons.Search,
                contentDescription = null,
            )
        },
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(songTitleLabel) },
                    singleLine = true,
                    trailingIcon = {
                        if (title.isNotEmpty()) {
                            IconButton(onClick = { title = "" }) {
                                Icon(
                                    imageVector = SharedLyricsIcons.Close,
                                    contentDescription = "Clear",
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(songArtistLabel) },
                    singleLine = true,
                    trailingIcon = {
                        if (artist.isNotEmpty()) {
                            IconButton(onClick = { artist = "" }) {
                                Icon(
                                    imageVector = SharedLyricsIcons.Close,
                                    contentDescription = "Clear",
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text(cancelLabel, maxLines = 1)
                }
                if (onSearchOnline != null && !onlineQuery.isNullOrBlank()) {
                    OutlinedButton(
                        enabled = title.isNotBlank(),
                        onClick = {
                            keyboardController?.hide()
                            onSearchOnline(onlineQuery)
                        },
                    ) {
                        Text(onlineLabel, maxLines = 1)
                    }
                }
                Button(
                    enabled = title.isNotBlank(),
                    onClick = submitSearch,
                ) {
                    Text(searchLabel, maxLines = 1)
                }
            }
        },
    )
}
