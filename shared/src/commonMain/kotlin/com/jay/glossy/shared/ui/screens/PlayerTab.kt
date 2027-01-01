package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jay.glossy.playback.PlaybackItem
import com.jay.glossy.shared.ui.GlossyCover
import com.jay.glossy.shared.ui.GlossyEmptyState
import com.jay.glossy.shared.ui.GlossyIconButton
import com.jay.glossy.shared.ui.GlossyItem
import com.jay.glossy.shared.ui.GlossyItemKind
import com.jay.glossy.shared.ui.GlossySectionHeader
import com.jay.glossy.shared.ui.GlossySlider
import com.jay.glossy.shared.ui.GlossySongRow
import com.jay.glossy.shared.ui.GlossyTopBar
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.shared.ui.formatDuration
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.glossySwatchFor
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.action_back
import glossy.shared.generated.resources.action_favorite
import glossy.shared.generated.resources.action_retry
import glossy.shared.generated.resources.action_unfavorite
import glossy.shared.generated.resources.favorite
import glossy.shared.generated.resources.favorite_border
import glossy.shared.generated.resources.pause
import glossy.shared.generated.resources.play
import glossy.shared.generated.resources.player_loading_lyrics
import glossy.shared.generated.resources.player_lyrics
import glossy.shared.generated.resources.player_next
import glossy.shared.generated.resources.player_empty
import glossy.shared.generated.resources.player_no_lyrics
import glossy.shared.generated.resources.player_pause
import glossy.shared.generated.resources.player_play
import glossy.shared.generated.resources.player_previous
import glossy.shared.generated.resources.player_queue
import glossy.shared.generated.resources.player_title
import glossy.shared.generated.resources.skip_next
import glossy.shared.generated.resources.skip_previous
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlayerTab(
    controller: SharedGlossyController,
    onBack: () -> Unit,
) {
    val snapshot by controller.playback.snapshot.collectAsState()
    val lyrics by controller.lyrics.collectAsState()
    val favorites by controller.favorites.collectAsState()
    val current = snapshot.current

    if (current == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlossyTopBar(
                title = stringResource(Res.string.player_title),
                onBack = onBack,
                backDescription = stringResource(Res.string.action_back),
            )
            GlossyEmptyState(text = stringResource(Res.string.player_empty))
        }
        return
    }

    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }
    val currentItem =
        remember(current.id, current.title, current.artist, current.artworkUrl, current.durationMs) {
            GlossyItem(
                id = current.id,
                kind = GlossyItemKind.SONG,
                title = current.title,
                subtitle = current.artist,
                artworkUrl = current.artworkUrl,
                durationMs = current.durationMs,
            )
        }
    LaunchedEffect(current.id) {
        controller.ensureLyrics(currentItem)
    }

    var dragPosition by remember(current.id) { mutableStateOf<Float?>(null) }
    val durationMs = snapshot.durationMs.takeIf { it > 0L } ?: current.durationMs
    val sliderMax = maxOf(durationMs.toFloat(), 1f)
    val displayedPosition = dragPosition ?: snapshot.positionMs.toFloat()
    val synced = remember(lyrics.lines) { lyrics.lines.any { it.time > 0L } }
    val activeLyricIndex =
        if (synced) {
            lyrics.lines.indexOfLast { it.time <= snapshot.positionMs }
        } else {
            -1
        }
    val isFavorite = currentItem.id in favoriteIds

    // Artwork-tinted wash behind the player, the flat stand-in for Android's
    // blurred cover backdrop.
    val tint = remember(current.id) { glossySwatchFor(current.id) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(tint.copy(alpha = 0.38f), GlossyPalette.Player, GlossyPalette.Player),
                    startY = 0f,
                    endY = 760f,
                ),
            ),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item {
            GlossyTopBar(
                title = stringResource(Res.string.player_title),
                onBack = onBack,
                backDescription = stringResource(Res.string.action_back),
                actions = {
                    GlossyIconButton(
                        icon = if (isFavorite) Res.drawable.favorite else Res.drawable.favorite_border,
                        contentDescription = stringResource(
                            if (isFavorite) Res.string.action_unfavorite else Res.string.action_favorite,
                        ),
                        onClick = { controller.toggleFavorite(currentItem) },
                        tint = if (isFavorite) GlossyPalette.Accent else GlossyPalette.TextSecondary,
                    )
                },
            )
        }
        item {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                val coverSize = minOf(maxWidth, 340.dp)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlossyCover(
                        artworkUrl = current.artworkUrl,
                        seed = current.id,
                        modifier = Modifier.size(coverSize),
                        corner = 24.dp,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = GlossyPalette.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (current.artist.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = current.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlossyPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    GlossySlider(
                        value = displayedPosition.coerceIn(0f, sliderMax),
                        onValueChange = { dragPosition = it },
                        valueRange = 0f..sliderMax,
                        onValueChangeFinished = {
                            dragPosition?.let { controller.playback.seekTo(it.toLong()) }
                            dragPosition = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatDuration(displayedPosition.toLong()),
                            style = MaterialTheme.typography.labelSmall,
                            color = GlossyPalette.TextMuted,
                        )
                        Text(
                            text = formatDuration(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = GlossyPalette.TextMuted,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlossyIconButton(
                            icon = Res.drawable.skip_previous,
                            contentDescription = stringResource(Res.string.player_previous),
                            onClick = { controller.playback.skipToPrevious() },
                            iconSize = 32.dp,
                        )
                        Spacer(Modifier.size(16.dp))
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(GlossyPalette.Accent)
                                .clickable { controller.playback.togglePlayPause() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (snapshot.isPlaying) Res.drawable.pause else Res.drawable.play,
                                ),
                                contentDescription = stringResource(
                                    if (snapshot.isPlaying) Res.string.player_pause else Res.string.player_play,
                                ),
                                tint = GlossyPalette.OnAccent,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.size(16.dp))
                        GlossyIconButton(
                            icon = Res.drawable.skip_next,
                            contentDescription = stringResource(Res.string.player_next),
                            onClick = { controller.playback.skipToNext() },
                            iconSize = 32.dp,
                        )
                    }
                }
            }
        }
        item {
            GlossySectionHeader(
                title = stringResource(Res.string.player_lyrics),
                modifier = Modifier.padding(top = 20.dp),
            )
        }
        when {
            lyrics.loading || (lyrics.videoId != current.id && lyrics.lines.isEmpty()) -> {
                item {
                    Text(
                        text = stringResource(Res.string.player_loading_lyrics),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlossyPalette.TextSecondary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }

            lyrics.unavailable || lyrics.lines.isEmpty() -> {
                item {
                    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) {
                        Text(
                            text = stringResource(Res.string.player_no_lyrics),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlossyPalette.TextSecondary,
                        )
                        TextButton(onClick = controller::retryLyrics) {
                            Text(
                                text = stringResource(Res.string.action_retry),
                                color = GlossyPalette.Accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            else -> {
                itemsIndexed(lyrics.lines) { index, line ->
                    val active = index == activeLyricIndex
                    Text(
                        text = line.text,
                        style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) GlossyPalette.Accent else GlossyPalette.TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 5.dp),
                    )
                }
            }
        }
        item {
            GlossySectionHeader(
                title = stringResource(Res.string.player_queue),
                modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
            )
        }
        itemsIndexed(snapshot.queue) { index, queueItem ->
            val item = queueItem.toGlossyItem()
            GlossySongRow(
                item = item,
                isActive = index == snapshot.currentIndex,
                favorite = item.id in favoriteIds,
                onClick = { controller.playback.playAt(index) },
                onToggleFavorite = { controller.toggleFavorite(item) },
                showFavorite = false,
            )
        }
    }
    }
}

private fun PlaybackItem.toGlossyItem(): GlossyItem =
    GlossyItem(
        id = id,
        kind = GlossyItemKind.SONG,
        title = title,
        subtitle = artist,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
    )
