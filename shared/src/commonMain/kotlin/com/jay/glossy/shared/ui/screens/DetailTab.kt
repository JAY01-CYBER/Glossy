package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.ui.GlossyCover
import com.jay.glossy.shared.ui.GlossyEmptyState
import com.jay.glossy.shared.ui.GlossyErrorState
import com.jay.glossy.shared.ui.GlossyItem
import com.jay.glossy.shared.ui.GlossyItemKind
import com.jay.glossy.shared.ui.GlossyLoading
import com.jay.glossy.shared.ui.GlossyPage
import com.jay.glossy.shared.ui.GlossySectionHeader
import com.jay.glossy.shared.ui.GlossyShelf
import com.jay.glossy.shared.ui.GlossySongRow
import com.jay.glossy.shared.ui.GlossyTopBar
import com.jay.glossy.shared.ui.LoadState
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.action_back
import glossy.shared.generated.resources.detail_no_content
import glossy.shared.generated.resources.detail_songs
import glossy.shared.generated.resources.error_generic
import glossy.shared.generated.resources.play
import glossy.shared.generated.resources.play_all
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun GlossyDetailScreen(
    controller: SharedGlossyController,
    onBack: () -> Unit,
    onOpenItem: (GlossyItem) -> Unit,
) {
    val detail by controller.detail.collectAsState()
    val snapshot by controller.playback.snapshot.collectAsState()
    val favorites by controller.favorites.collectAsState()
    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }

    Column(modifier = Modifier.fillMaxSize()) {
        when (val state = detail) {
            LoadState.Idle, LoadState.Loading -> {
                GlossyTopBar(
                    title = "",
                    onBack = onBack,
                    backDescription = stringResource(Res.string.action_back),
                )
                GlossyLoading()
            }

            is LoadState.Failed -> {
                GlossyTopBar(
                    title = "",
                    onBack = onBack,
                    backDescription = stringResource(Res.string.action_back),
                )
                GlossyErrorState(
                    message = state.message.ifBlank { stringResource(Res.string.error_generic) },
                    onRetry = controller::retryDetail,
                )
            }

            is LoadState.Ready ->
                DetailContent(
                    page = state.value,
                    playingId = snapshot.current?.id,
                    favoriteIds = favoriteIds,
                    controller = controller,
                    onBack = onBack,
                    onOpenItem = onOpenItem,
                )
        }
    }
}

@Composable
private fun DetailContent(
    page: GlossyPage,
    playingId: String?,
    favoriteIds: Set<String>,
    controller: SharedGlossyController,
    onBack: () -> Unit,
    onOpenItem: (GlossyItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            GlossyTopBar(
                title = page.title,
                onBack = onBack,
                backDescription = stringResource(Res.string.action_back),
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GlossyDimens.ScreenPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlossyCover(
                    artworkUrl = page.artworkUrl,
                    seed = page.title,
                    modifier = Modifier.size(120.dp),
                    corner = 20.dp,
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = GlossyPalette.TextPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!page.subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = page.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlossyPalette.TextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (page.songs.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { controller.playAll(page.songs) },
                            shape = RoundedCornerShape(GlossyDimens.CornerPill),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GlossyPalette.Accent,
                                contentColor = GlossyPalette.OnAccent,
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.play),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(Res.string.play_all),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        if (page.songs.isNotEmpty()) {
            item {
                GlossySectionHeader(
                    title = stringResource(Res.string.detail_songs),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(page.songs) { song ->
                GlossySongRow(
                    item = song,
                    isActive = song.id == playingId,
                    favorite = song.id in favoriteIds,
                    onClick = { controller.play(song, page.songs) },
                    onToggleFavorite = { controller.toggleFavorite(song) },
                )
            }
        }
        items(page.sections) { section ->
            GlossyShelf(
                section = section,
                playingId = playingId,
                onItemClick = { item, context ->
                    if (item.kind == GlossyItemKind.SONG) {
                        controller.play(item, context)
                    } else {
                        onOpenItem(item)
                    }
                },
            )
        }
        if (page.songs.isEmpty() && page.sections.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                ) {
                    GlossyEmptyState(text = stringResource(Res.string.detail_no_content))
                }
            }
        }
    }
}
