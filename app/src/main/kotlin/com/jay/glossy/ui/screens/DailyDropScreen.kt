/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * The Daily Drop section: the greeting, the "One song, chosen today" lockup,
 * the full-bleed swipeable pick card from the design and a shelf of today's
 * other picks. Daily Drop replaces the old Moods tab in the bottom bar.
 */

package com.jay.glossy.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.LocalPlayerConnection
import com.jay.glossy.R
import com.jay.glossy.constants.AutoRadioQueueKey
import com.jay.glossy.extensions.toMediaItem
import com.jay.glossy.playback.queues.ListQueue
import com.jay.glossy.playback.queues.YouTubeQueue
import com.jay.glossy.ui.component.GlossyDailyDrop
import com.jay.glossy.ui.component.GreetingSection
import com.jay.glossy.ui.component.LocalMenuState
import com.jay.glossy.ui.menu.DailyDropMenu
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.glossySwatchFor
import com.jay.glossy.utils.joinToArtistString
import com.jay.glossy.utils.rememberPreference
import com.jay.glossy.viewmodels.DailyDiscoverItem
import com.jay.glossy.viewmodels.HomeViewModel
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.models.toMediaMetadata
import kotlinx.coroutines.launch

@Composable
fun DailyDropScreen(
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val discovered by viewModel.dailyDiscover.collectAsStateWithLifecycle()
    val dismissedIds by viewModel.dailyDiscoverDismissed.collectAsStateWithLifecycle()
    val accountName by viewModel.accountName.collectAsStateWithLifecycle()
    val autoRadioQueue by rememberPreference(AutoRadioQueueKey, defaultValue = true)
    val (guestName) = rememberPreference(stringPreferencesKey("guest_name"), "")

    LaunchedEffect(Unit) { viewModel.loadHomeData() }

    val userName = when {
        !accountName.isNullOrBlank() && !accountName.equals("Guest", ignoreCase = true) -> accountName
        guestName.isNotBlank() -> guestName
        else -> "Guest"
    }
    val picks = remember(discovered, dismissedIds) {
        discovered?.filterNot { it.recommendation.id in dismissedIds }.orEmpty()
    }
    val pagerState = rememberPagerState(pageCount = { picks.size.coerceAtLeast(1) })

    val playPick: (DailyDiscoverItem) -> Unit = { item ->
        val song = item.recommendation as? SongItem
        val metadata = song?.toMediaMetadata()
        if (song != null && metadata != null) {
            playerConnection.playQueue(
                if (autoRadioQueue) {
                    YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), metadata)
                } else {
                    ListQueue(title = song.title, items = listOf(song.toMediaItem()))
                },
            )
        }
    }

    val openMenu: (DailyDiscoverItem) -> Unit = { item ->
        (item.recommendation as? SongItem)?.let { song ->
            menuState.show {
                DailyDropMenu(
                    song = song,
                    onDismiss = { menuState.dismiss() },
                    onNotForMe = { viewModel.dismissDailyDiscover(song.id) },
                )
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(GlossyPalette.Page),
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
    ) {
        item(key = "daily_drop_greeting", contentType = "greeting") {
            GreetingSection(userName = userName)
        }

        item(key = "daily_drop_header", contentType = "header") {
            SimpSectionHeader(
                subtitle = stringResource(R.string.daily_drop_label),
                title = stringResource(R.string.daily_drop_title),
                onClick = if (picks.isNotEmpty()) {
                    {
                        scope.launch {
                            listState.animateScrollToItem(3)
                        }
                    }
                } else {
                    null
                },
            )
        }

        when {
            picks.isNotEmpty() -> {
                item(key = "daily_drop_hero", contentType = "hero") {
                    GlossyDailyDrop(
                        items = picks,
                        pagerState = pagerState,
                        onClick = playPick,
                        onLongClick = { item ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openMenu(item)
                        },
                        onMoreClick = openMenu,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                item(key = "daily_drop_set", contentType = "set") {
                    DailyDropSetShelf(
                        items = picks,
                        currentIndex = pagerState.currentPage,
                        onPickClick = { index ->
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        onPickLongClick = { index ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openMenu(picks[index])
                        },
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }

            discovered == null -> {
                item(key = "daily_drop_loading", contentType = "loading") {
                    DailyDropLoading()
                }
            }

            else -> {
                item(key = "daily_drop_empty", contentType = "empty") {
                    DailyDropEmptyState()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DailyDropSetShelf(
    items: List<DailyDiscoverItem>,
    currentIndex: Int,
    onPickClick: (Int) -> Unit,
    onPickLongClick: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        contentPadding = PaddingValues(horizontal = GlossyDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.recommendation.id },
        ) { index, item ->
            val song = item.recommendation as? SongItem
            val artists = remember(item.recommendation.id) {
                song?.artists
                    ?.joinToArtistString(" · ") { it.name }
                    .orEmpty()
            }
            val description = remember(item.recommendation.id, artists) {
                if (artists.isBlank()) {
                    item.recommendation.title
                } else {
                    "${item.recommendation.title} · $artists"
                }
            }
            val selected = index == currentIndex
            val shape = RoundedCornerShape(12.dp)
            val swatch = remember(item.recommendation.id) {
                glossySwatchFor(item.recommendation.id)
            }

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(shape)
                    .background(swatch)
                    .border(
                        width = if (selected) 2.dp else GlossyDimens.Hairline,
                        color = if (selected) GlossyPalette.Accent else GlossyPalette.Border,
                        shape = shape,
                    )
                    .combinedClickable(
                        onClickLabel = item.recommendation.title,
                        onClick = { onPickClick(index) },
                        onLongClick = { onPickLongClick(index) },
                    ),
            ) {
                AsyncImage(
                    model = item.recommendation.thumbnail,
                    contentDescription = description,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
private fun DailyDropLoading() {
    val shape = RoundedCornerShape(GlossyDimens.CornerHero)
    Box(
        modifier = Modifier
            .padding(horizontal = GlossyDimens.ScreenPadding, vertical = 14.dp)
            .fillMaxWidth()
            .height(392.dp)
            .clip(shape)
            .background(GlossyPalette.Row)
            .border(GlossyDimens.Hairline, GlossyPalette.Border, shape),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = GlossyPalette.Accent,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun DailyDropEmptyState() {
    val shape = RoundedCornerShape(GlossyDimens.CornerHero)
    val accent = GlossyPalette.Accent
    val pill = RoundedCornerShape(GlossyDimens.CornerPill)
    Box(
        modifier = Modifier
            .padding(horizontal = GlossyDimens.ScreenPadding, vertical = 14.dp)
            .fillMaxWidth()
            .height(392.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(GlossyPalette.AccentSoft, GlossyPalette.Row),
                ),
            )
            .border(GlossyDimens.Hairline, accent.copy(alpha = 0.26f), shape),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 14.dp)
                .clip(pill)
                .background(accent.copy(alpha = 0.14f))
                .border(GlossyDimens.Hairline, Color.White.copy(alpha = 0.14f), pill)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = stringResource(R.string.daily_drop_badge),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp,
                color = GlossyPalette.TextPrimary,
                maxLines = 1,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.daily_drop_empty_title),
                fontSize = 31.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.8).sp,
                color = GlossyPalette.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.daily_drop_empty_desc),
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                color = GlossyPalette.TextSecondary,
            )
        }
    }
}
