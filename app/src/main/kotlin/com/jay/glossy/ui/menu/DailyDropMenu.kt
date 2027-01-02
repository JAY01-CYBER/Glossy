/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * The Daily Drop card's menu: the small sheet the card's round button opens,
 * so the pick can be liked, queued or shared without leaving Home. Four of
 * the actions are the ones every song menu has; "Not for me" is the one that
 * is specific to the daily set — it hands the pick back to the caller, which
 * swaps the card for another from today's picks.
 */

package com.jay.glossy.ui.menu

import android.content.Intent
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jay.glossy.LocalDatabase
import com.jay.glossy.LocalPlayerConnection
import com.jay.glossy.LocalSyncUtils
import com.jay.glossy.R
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.extensions.toMediaItem
import com.jay.glossy.ui.component.Material3MenuGroup
import com.jay.glossy.ui.component.Material3MenuItemData
import com.jay.glossy.ui.utils.resize
import com.jay.glossy.utils.joinByBullet
import com.jay.glossy.utils.makeTimeString
import com.metrolist.innertube.models.SongItem
import com.metrolist.models.toMediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun DailyDropMenu(
    song: SongItem,
    onDismiss: () -> Unit,
    onNotForMe: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val syncUtils = LocalSyncUtils.current
    val coroutineScope = rememberCoroutineScope()

    val librarySong by database.song(song.id).collectAsStateWithLifecycle(initialValue = null)
    val isLiked = librarySong?.song?.liked == true

    var showChoosePlaylistDialog by rememberSaveable { mutableStateOf(false) }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            database.withTransaction {
                insert(song.toMediaMetadata())
            }
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { browseId ->
                    com.metrolist.innertube.YouTube.addToPlaylist(browseId, song.id)
                }
            }
            listOf(song.id)
        },
        onGetSongIds = { listOf(song.id) },
        onDismiss = { showChoosePlaylistDialog = false },
    )

    ListItem(
        headlineContent = {
            Text(
                text = song.title,
                modifier = Modifier.basicMarquee(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = joinByBullet(
                    song.artists.joinToString { it.name },
                    song.duration?.let { makeTimeString(it * 1000L) },
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(46.dp),
            ) {
                AsyncImage(
                    model = song.thumbnail.resize(200, 200),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
        },
        trailingContent = {
            androidx.compose.material3.IconButton(
                onClick = {
                    database.transaction {
                        librarySong.let { current ->
                            val updated: SongEntity
                            if (current == null) {
                                insert(song.toMediaMetadata(), SongEntity::toggleLike)
                                updated = song.toMediaMetadata().toSongEntity().let(SongEntity::toggleLike)
                            } else {
                                updated = current.song.toggleLike()
                                update(updated)
                            }
                            syncUtils.likeSong(updated)
                        }
                    }
                },
            ) {
                Icon(
                    painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                    tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    contentDescription = null,
                )
            }
        },
    )

    HorizontalDivider()

    Spacer(modifier = Modifier.height(12.dp))

    androidx.compose.foundation.lazy.LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp),
    ) {
        item {
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.play_next)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.playlist_play),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            playerConnection.playNext(song.copy(thumbnail = song.thumbnail.resize(544, 544)).toMediaItem())
                            onDismiss()
                        },
                    ),
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.add_to_queue)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.queue_music),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            playerConnection.addToQueue(song.toMediaItem())
                            onDismiss()
                        },
                    ),
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.add_to_playlist)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.playlist_add),
                                contentDescription = null,
                            )
                        },
                        onClick = { showChoosePlaylistDialog = true },
                    ),
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.share)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            val intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, song.shareLink)
                            }
                            context.startActivity(Intent.createChooser(intent, null))
                            onDismiss()
                        },
                    ),
                ),
            )
        }

        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            // "Not for me" sits on its own, in the accent, as the one action
            // here that is about the daily set rather than the song.
            val accent = MaterialTheme.colorScheme.primary
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = {
                            Text(
                                text = stringResource(R.string.daily_drop_not_for_me),
                                color = accent,
                            )
                        },
                        description = { Text(text = stringResource(R.string.daily_drop_not_for_me_desc)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                                tint = accent,
                            )
                        },
                        onClick = {
                            onNotForMe()
                            onDismiss()
                        },
                    ),
                ),
            )
        }
    }
}
