package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.ui.GlossyChip
import com.jay.glossy.shared.ui.GlossyEmptyState
import com.jay.glossy.shared.ui.GlossyErrorState
import com.jay.glossy.shared.ui.GlossyItem
import com.jay.glossy.shared.ui.GlossyItemKind
import com.jay.glossy.shared.ui.GlossyItemRow
import com.jay.glossy.shared.ui.GlossyLoading
import com.jay.glossy.shared.ui.GlossySongRow
import com.jay.glossy.shared.ui.GlossyTopBar
import com.jay.glossy.shared.ui.LoadState
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.metrolist.innertubex.pages.SearchFilter
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.close
import glossy.shared.generated.resources.error_generic
import glossy.shared.generated.resources.nav_search
import glossy.shared.generated.resources.navigate_next
import glossy.shared.generated.resources.search
import glossy.shared.generated.resources.search_clear
import glossy.shared.generated.resources.search_empty
import glossy.shared.generated.resources.search_filter_albums
import glossy.shared.generated.resources.search_filter_all
import glossy.shared.generated.resources.search_filter_artists
import glossy.shared.generated.resources.search_filter_playlists
import glossy.shared.generated.resources.search_filter_podcasts
import glossy.shared.generated.resources.search_filter_songs
import glossy.shared.generated.resources.search_filter_videos
import glossy.shared.generated.resources.search_hint
import glossy.shared.generated.resources.search_no_results
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private data class SearchFilterChoice(
    val filter: SearchFilter?,
    val label: StringResource,
)

@Composable
fun SearchTab(
    controller: SharedGlossyController,
    onOpenItem: (GlossyItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<SearchFilter?>(null) }
    val search by controller.search.collectAsState()
    val snapshot by controller.playback.snapshot.collectAsState()
    val favorites by controller.favorites.collectAsState()
    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }

    val choices =
        remember {
            listOf(
                SearchFilterChoice(null, Res.string.search_filter_all),
                SearchFilterChoice(SearchFilter.SONGS, Res.string.search_filter_songs),
                SearchFilterChoice(SearchFilter.VIDEOS, Res.string.search_filter_videos),
                SearchFilterChoice(SearchFilter.ALBUMS, Res.string.search_filter_albums),
                SearchFilterChoice(SearchFilter.ARTISTS, Res.string.search_filter_artists),
                SearchFilterChoice(SearchFilter.FEATURED_PLAYLISTS, Res.string.search_filter_playlists),
                SearchFilterChoice(SearchFilter.PODCASTS, Res.string.search_filter_podcasts),
            )
        }

    LaunchedEffect(query, filter) {
        delay(350L)
        controller.search(query, filter)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlossyTopBar(title = stringResource(Res.string.nav_search))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GlossyDimens.ScreenPadding),
            placeholder = { Text(text = stringResource(Res.string.search_hint)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(Res.drawable.search),
                    contentDescription = null,
                    tint = GlossyPalette.TextSecondary,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            painter = painterResource(Res.drawable.close),
                            contentDescription = stringResource(Res.string.search_clear),
                            tint = GlossyPalette.TextSecondary,
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(GlossyDimens.CornerPill),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = GlossyDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(choices) { choice ->
                GlossyChip(
                    text = stringResource(choice.label),
                    selected = filter == choice.filter,
                    onClick = { filter = choice.filter },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (val state = search) {
                LoadState.Idle ->
                    GlossyEmptyState(text = stringResource(Res.string.search_empty))

                LoadState.Loading -> GlossyLoading()
                is LoadState.Failed ->
                    GlossyErrorState(
                        message = state.message.ifBlank { stringResource(Res.string.error_generic) },
                        onRetry = { controller.search(query, filter) },
                    )

                is LoadState.Ready ->
                    if (state.value.isEmpty()) {
                        GlossyEmptyState(text = stringResource(Res.string.search_no_results))
                    } else {
                        SearchResults(
                            results = state.value,
                            playingId = snapshot.current?.id,
                            favoriteIds = favoriteIds,
                            onOpenItem = onOpenItem,
                            onPlay = { item, context -> controller.play(item, context) },
                            onToggleFavorite = controller::toggleFavorite,
                        )
                    }
            }
        }
    }
}

@Composable
private fun SearchResults(
    results: List<GlossyItem>,
    playingId: String?,
    favoriteIds: Set<String>,
    onOpenItem: (GlossyItem) -> Unit,
    onPlay: (GlossyItem, List<GlossyItem>) -> Unit,
    onToggleFavorite: (GlossyItem) -> Unit,
) {
    val songs = remember(results) { results.filter { it.kind == GlossyItemKind.SONG } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(results) { item ->
            if (item.kind == GlossyItemKind.SONG) {
                GlossySongRow(
                    item = item,
                    isActive = item.id == playingId,
                    favorite = item.id in favoriteIds,
                    onClick = { onPlay(item, songs) },
                    onToggleFavorite = { onToggleFavorite(item) },
                )
            } else {
                GlossyItemRow(
                    item = item,
                    onClick = { onOpenItem(item) },
                    trailingIcon = Res.drawable.navigate_next,
                    onTrailingClick = { onOpenItem(item) },
                )
            }
        }
    }
}
