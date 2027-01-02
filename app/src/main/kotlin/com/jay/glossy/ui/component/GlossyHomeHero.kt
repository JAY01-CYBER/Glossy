/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * The two pieces that open the home feed in the design:
 *
 *  - [GlossyDailyDrop], the full-bleed "Daily Drop" card: artwork edge to
 *    edge, a badge and a menu button at the top, a line saying why the song
 *    is here, and one round play button in the corner. The picks of the day
 *    swipe through it, with a row of dots underneath.
 *  - [GlossyMixCard], the two-across mix tile of the "Made for …" shelf: cover
 *    with its own label, title and caption underneath.
 *
 * Both paint from [GlossyPalette], so they follow the scheme the theme resolved
 * — the design's own dark colours are not baked in.
 */

package com.jay.glossy.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.jay.glossy.R
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.glossySwatchFor
import com.jay.glossy.utils.joinToArtistString
import com.jay.glossy.viewmodels.DailyDiscoverItem
import com.metrolist.innertube.models.SongItem

/**
 * The "why" line of the Daily Drop card: one of the daily-discover messages,
 * chosen from the seed so a given pick always says the same thing.
 */
@Composable
fun dailyDropReason(item: DailyDiscoverItem): String {
    val messages =
        listOf(
            R.string.daily_discover_sounds_like,
            R.string.daily_discover_because_you_listen_to,
            R.string.daily_discover_similar_to,
            R.string.daily_discover_based_on,
            R.string.daily_discover_for_fans_of,
        )
    val messageRes =
        remember(item.seed.id) {
            messages[kotlin.math.abs(item.seed.id.hashCode()) % messages.size]
        }
    val andStr = stringResource(R.string.and)
    val seedName =
        remember(item.seed.id, andStr) {
            "${item.seed.title} • ${item.seed.artists.joinToArtistString(" $andStr ") { it.name }}"
        }
    return stringResource(messageRes, seedName)
}

/**
 * One day's picks as a single full-bleed card the listener swipes through.
 *
 * [items] is the day's set, already filtered for anything sent away with
 * "Not for me"; [onDismiss] is handed the pick to swap out. After a
 * dismissal the pager settles on a pick that still exists, so the card never
 * rests on an empty page.
 */
@Composable
fun GlossyDailyDrop(
    items: List<DailyDiscoverItem>,
    onClick: (DailyDiscoverItem) -> Unit,
    onLongClick: (DailyDiscoverItem) -> Unit,
    onMoreClick: (DailyDiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
    pagerState: PagerState? = null,
) {
    if (items.isEmpty()) return

    val internalPagerState = rememberPagerState(pageCount = { items.size })
    val state = pagerState ?: internalPagerState

    // A dismissed pick shifts every later one down a slot; keep the settled
    // page on a real pick rather than letting it run off the end.
    LaunchedEffect(items.size) {
        if (state.currentPage >= items.size) {
            state.scrollToPage(items.size - 1)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = state,
            // The page is the full width; the 24dp side padding is the
            // screen's own, so neighbours peek in at the edges as in the
            // design rather than sitting in a gutter.
            contentPadding = PaddingValues(horizontal = GlossyDimens.ScreenPadding),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val item = items[page]
            GlossyDailyDropCard(
                item = item,
                onClick = { onClick(item) },
                onLongClick = { onLongClick(item) },
                onMoreClick = { onMoreClick(item) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Dots: one per pick, the current one stretched to a bar.
        if (items.size > 1) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            ) {
                repeat(items.size) { index ->
                    val active = index == state.settledPage
                    Box(
                        modifier =
                            Modifier
                                .height(6.dp)
                                .width(if (active) 18.dp else 6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (active) GlossyPalette.Accent else GlossyPalette.TextMuted.copy(alpha = 0.45f),
                                ),
                    )
                }
            }
        }
    }
}

/**
 * One pick of the day: the artwork edge to edge, a badge and the round menu
 * button at the top, and — over a scrim — the reason the song is here, its
 * name, its artist, and one big play button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlossyDailyDropCard(
    item: DailyDiscoverItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = item.recommendation as? SongItem
    val artists =
        remember(item.recommendation.id) {
            song?.artists?.joinToArtistString(" · ") { it.name }.orEmpty()
        }
    val reason = dailyDropReason(item)
    val menuLabel = stringResource(R.string.daily_drop_menu)

    // Captured here rather than inside the draw lambdas: palette reads are
    // composition-only.
    val accent = GlossyPalette.Accent
    val onAccent = GlossyPalette.OnAccent
    val shape = RoundedCornerShape(GlossyDimens.CornerHero)
    val pill = RoundedCornerShape(GlossyDimens.CornerPill)

    Box(
        modifier =
            modifier
                .height(392.dp)
                .clip(shape)
                .background(GlossyPalette.Row)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        AsyncImage(
            model = item.recommendation.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // The design's wash: clear across the artwork so it reads edge to
        // edge, then heavy under the words so they stay legible whatever the
        // sleeve does.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.10f),
                            0.26f to Color.Black.copy(alpha = 0.0f),
                            0.54f to Color.Black.copy(alpha = 0.42f),
                            0.78f to Color.Black.copy(alpha = 0.80f),
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
        )

        // Top row: the badge on the left, the menu button on the right.
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 14.dp, top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier =
                    Modifier
                        .clip(pill)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(GlossyDimens.Hairline, Color.White.copy(alpha = 0.14f), pill)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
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
                    color = Color.White,
                    maxLines = 1,
                )
            }

            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(GlossyDimens.Hairline, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable(onClickLabel = menuLabel, onClick = onMoreClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.more_horiz),
                    contentDescription = menuLabel,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // The words, bottom-left; the play button sits bottom-right.
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 92.dp, bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.explore_outlined),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = reason,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.recommendation.title,
                fontSize = 31.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.8).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artists.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = artists,
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // "3 min · Single · 2024" — whatever of it the item knows.
            val durationSec = song?.duration?.takeIf { it > 0 }
            val durationText = if (durationSec != null) {
                stringResource(R.string.daily_drop_min, (durationSec / 60).coerceAtLeast(1))
            } else {
                null
            }
            val singleText = stringResource(R.string.daily_drop_single)
            val albumName = song?.album?.name
            val meta = remember(durationText, albumName, singleText) {
                buildList {
                    durationText?.let { add(it) }
                    add(albumName?.takeIf { it.isNotBlank() } ?: singleText)
                }
            }
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    meta.forEachIndexed { index, part ->
                        if (index > 0) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(3.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.35f)),
                            )
                        }
                        Text(
                            text = part,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (index == 0) FontWeight.Medium else FontWeight.Normal,
                            color = Color.White.copy(alpha = if (index == 0) 0.92f else 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(accent)
                    // A soft ring around the button, as in the design, so it
                    // sits on the artwork rather than in it.
                    .border(6.dp, accent.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.play),
                contentDescription = stringResource(R.string.play),
                tint = onAccent,
                modifier = Modifier.size(24.dp),
            )
        }

        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .border(GlossyDimens.Hairline, accent.copy(alpha = 0.26f), shape),
        )
    }
}

/**
 * One mix on the "Made for …" shelf: the cover with its label in the corner,
 * then the title and the caption under it.
 *
 * [label] is the small caps line over the artwork ("MADE FOR YOU"); [subtitle]
 * is the caption under the title, which for an account playlist is its author.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlossyMixCard(
    title: String,
    seed: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    imageUrl: String? = null,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val swatch = remember(seed) { glossySwatchFor(seed) }
    val coverShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.52f)
                    .clip(coverShape)
                    .background(swatch),
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Keeps the label legible on a pale cover without darkening the
            // whole image the way an even overlay would.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.38f), Color.Transparent),
                            ),
                        ),
            )
            if (!label.isNullOrBlank()) {
                Text(
                    text = label.uppercase(),
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp,
                    color = Color.White,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.30f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = GlossyPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = GlossyPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}
