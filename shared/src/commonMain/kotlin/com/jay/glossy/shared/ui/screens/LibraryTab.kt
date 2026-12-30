package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.ui.GlossyItem
import com.jay.glossy.shared.ui.GlossyItemKind
import com.jay.glossy.shared.ui.GlossyItemRow
import com.jay.glossy.shared.ui.GlossySectionHeader
import com.jay.glossy.shared.ui.GlossySongRow
import com.jay.glossy.shared.ui.GlossyTopBar
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.favorite
import glossy.shared.generated.resources.favorite_border
import glossy.shared.generated.resources.library_favorites
import glossy.shared.generated.resources.library_favorites_empty
import glossy.shared.generated.resources.library_recent
import glossy.shared.generated.resources.library_recent_empty
import glossy.shared.generated.resources.library_title
import glossy.shared.generated.resources.navigate_next
import org.jetbrains.compose.resources.stringResource

@Composable
fun LibraryTab(
    controller: SharedGlossyController,
    onOpenItem: (GlossyItem) -> Unit,
) {
    val favorites by controller.favorites.collectAsState()
    val recents by controller.recents.collectAsState()
    val snapshot by controller.playback.snapshot.collectAsState()
    val playingId = snapshot.current?.id
    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }
    val favoriteSongs = remember(favorites) { favorites.filter { it.kind == GlossyItemKind.SONG } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            GlossyTopBar(title = stringResource(Res.string.library_title))
        }
        item {
            GlossySectionHeader(title = stringResource(Res.string.library_favorites))
        }
        if (favorites.isEmpty()) {
            item {
                Text(
                    text = stringResource(Res.string.library_favorites_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlossyPalette.TextSecondary,
                    modifier = Modifier.padding(horizontal = GlossyDimens.ScreenPadding, vertical = 8.dp),
                )
            }
        } else {
            items(favorites) { item ->
                if (item.kind == GlossyItemKind.SONG) {
                    GlossySongRow(
                        item = item,
                        isActive = item.id == playingId,
                        favorite = true,
                        onClick = { controller.play(item, favoriteSongs) },
                        onToggleFavorite = { controller.toggleFavorite(item) },
                    )
                } else {
                    GlossyItemRow(
                        item = item,
                        onClick = { onOpenItem(item) },
                        trailingIcon = Res.drawable.favorite,
                        onTrailingClick = { controller.toggleFavorite(item) },
                        trailingTint = GlossyPalette.Accent,
                    )
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
        }
        item {
            GlossySectionHeader(title = stringResource(Res.string.library_recent))
        }
        if (recents.isEmpty()) {
            item {
                Text(
                    text = stringResource(Res.string.library_recent_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlossyPalette.TextSecondary,
                    modifier = Modifier.padding(horizontal = GlossyDimens.ScreenPadding, vertical = 8.dp),
                )
            }
        } else {
            items(recents) { item ->
                GlossySongRow(
                    item = item,
                    isActive = item.id == playingId,
                    favorite = item.id in favoriteIds,
                    onClick = { controller.play(item, recents) },
                    onToggleFavorite = { controller.toggleFavorite(item) },
                )
            }
        }
    }
}
