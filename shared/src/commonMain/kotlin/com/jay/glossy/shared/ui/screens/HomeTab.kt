package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.shared.ui.GlossyChip
import com.jay.glossy.shared.ui.GlossyEmptyState
import com.jay.glossy.shared.ui.GlossyErrorState
import com.jay.glossy.shared.ui.GlossyIconButton
import com.jay.glossy.shared.ui.GlossyItem
import com.jay.glossy.shared.ui.GlossyItemKind
import com.jay.glossy.shared.ui.GlossyLoading
import com.jay.glossy.shared.ui.GlossyPage
import com.jay.glossy.shared.ui.GlossyShelf
import com.jay.glossy.shared.ui.LoadState
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.action_refresh
import glossy.shared.generated.resources.error_generic
import glossy.shared.generated.resources.glossy_app_name
import glossy.shared.generated.resources.home_empty
import glossy.shared.generated.resources.home_greeting
import glossy.shared.generated.resources.refresh
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeTab(
    controller: SharedGlossyController,
    onOpenItem: (GlossyItem) -> Unit,
) {
    val home by controller.home.collectAsState()
    val snapshot by controller.playback.snapshot.collectAsState()

    when (val state = home) {
        LoadState.Idle, LoadState.Loading -> GlossyLoading()
        is LoadState.Failed ->
            GlossyErrorState(
                message = state.message.ifBlank { stringResource(Res.string.error_generic) },
                onRetry = controller::refreshHome,
            )

        is LoadState.Ready ->
            HomeContent(
                page = state.value,
                playingId = snapshot.current?.id,
                controller = controller,
                onOpenItem = onOpenItem,
            )
    }
}

@Composable
private fun HomeContent(
    page: GlossyPage,
    playingId: String?,
    controller: SharedGlossyController,
    onOpenItem: (GlossyItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GlossyDimens.ScreenPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.glossy_app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = GlossyPalette.TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.home_greeting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlossyPalette.TextSecondary,
                    )
                }
                GlossyIconButton(
                    icon = Res.drawable.refresh,
                    contentDescription = stringResource(Res.string.action_refresh),
                    onClick = controller::refreshHome,
                    tint = GlossyPalette.TextSecondary,
                )
            }
        }

        if (page.chips.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = GlossyDimens.ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(page.chips) { chip ->
                        GlossyChip(
                            text = chip.title,
                            selected = false,
                            onClick = { onOpenItem(chip) },
                        )
                    }
                }
            }
        }

        if (page.sections.isEmpty()) {
            item {
                GlossyEmptyState(
                    text = stringResource(Res.string.home_empty),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                )
            }
        } else {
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
        }
    }
}
