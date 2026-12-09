/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * The music behind a mood. Tapping Romantic, Calm, Hype and friends opens this
 * page, which shows real YouTube Music playlists and albums picked for that
 * mood instead of the generic "Mood and Genres" grid.
 */

package com.jay.glossy.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.ui.component.GlossyEyebrow
import com.jay.glossy.ui.component.GlossyMixCard
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.viewmodels.MoodMusicViewModel

private data class MoodVisual(
    val slug: String,
    @StringRes val nameRes: Int,
    val emoji: String,
    val start: Color,
    val end: Color,
)

private val MoodVisuals = listOf(
    MoodVisual("romantic", R.string.mood_romantic, "\uD83D\uDC95", Color(0xFFF4A6C0), Color(0xFF7A2E5A)),
    MoodVisual("calm", R.string.mood_calm, "\uD83C\uDF0A", Color(0xFF2E6FD0), Color(0xFF101B3C)),
    MoodVisual("chill", R.string.mood_chill, "\u2744\uFE0F", Color(0xFF7FD3E8), Color(0xFF1B5A6B)),
    MoodVisual("hype", R.string.mood_hype, "\uD83D\uDD25", Color(0xFFFF7A45), Color(0xFF7A1E12)),
    MoodVisual("focus", R.string.mood_focus, "\uD83C\uDFAF", Color(0xFF6BE0B0), Color(0xFF124A3A)),
    MoodVisual("sleep", R.string.mood_sleep, "\uD83C\uDF19", Color(0xFF8E7CC3), Color(0xFF1E1740)),
    MoodVisual("sad", R.string.mood_sad, "\uD83D\uDE2D", Color(0xFF6C7BA8), Color(0xFF161C33)),
    MoodVisual("melancholy", R.string.mood_melancholy, "\uD83D\uDE22", Color(0xFF7E89C0), Color(0xFF232A4D)),
    MoodVisual("happy", R.string.mood_happy, "\uD83D\uDE0A", Color(0xFFFFC24B), Color(0xFF7A4A0E)),
    MoodVisual("euphoric", R.string.mood_euphoric, "\uD83D\uDE04", Color(0xFFFF7A45), Color(0xFF7A1E12)),
)

private fun visualFor(slug: String): MoodVisual =
    MoodVisuals.firstOrNull { it.slug == slug } ?: MoodVisuals.first()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodMusicScreen(
    navController: NavController,
    onBack: () -> Unit,
    viewModel: MoodMusicViewModel = hiltViewModel(),
) {
    val insetsPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visual = visualFor(viewModel.moodSlug)
    val moodName = stringResource(visual.nameRes)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlossyDimens.ScreenPadding,
                end = GlossyDimens.ScreenPadding,
                top = innerPadding.calculateTopPadding(),
                bottom = insetsPadding.calculateBottomPadding() + GlossyDimens.Section,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "mood_hero", span = { GridItemSpan(2) }) {
                MoodHero(visual = visual, moodName = moodName)
            }

            if (state.isLoading) {
                item(key = "mood_loading", span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = GlossyPalette.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            } else {
                if (state.playlists.isNotEmpty()) {
                    item(key = "mood_playlists_label", span = { GridItemSpan(2) }) {
                        SectionHeader(stringResource(R.string.playlists))
                    }
                    items(
                        items = state.playlists,
                        key = { "mood_playlist_${it.id}" },
                    ) { playlist ->
                        GlossyMixCard(
                            title = playlist.title,
                            seed = playlist.id,
                            subtitle = playlist.author?.name,
                            imageUrl = playlist.thumbnail,
                            label = stringResource(R.string.playlists),
                            onClick = {
                                navController.navigate("online_playlist/${playlist.id}")
                            },
                        )
                    }
                }

                if (state.albums.isNotEmpty()) {
                    item(key = "mood_albums_label", span = { GridItemSpan(2) }) {
                        SectionHeader(stringResource(R.string.albums))
                    }
                    items(
                        items = state.albums,
                        key = { "mood_album_${it.browseId}" },
                    ) { album ->
                        GlossyMixCard(
                            title = album.title,
                            seed = album.browseId,
                            subtitle = album.artists
                                ?.joinToString(" · ") { it.name },
                            imageUrl = album.thumbnail,
                            label = stringResource(R.string.albums),
                            onClick = {
                                navController.navigate("album/${album.browseId}")
                            },
                        )
                    }
                }

                if (state.playlists.isEmpty() && state.albums.isEmpty()) {
                    item(key = "mood_empty", span = { GridItemSpan(2) }) {
                        Text(
                            text = stringResource(R.string.glossy_mix_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlossyPalette.TextSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodHero(
    visual: MoodVisual,
    moodName: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(GlossyDimens.CornerHero))
            .background(
                Brush.linearGradient(
                    listOf(
                        visual.start.copy(alpha = 0.92f),
                        visual.end,
                    ),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.10f),
                            Color.Black.copy(alpha = 0.55f),
                        ),
                    ),
                ),
        )
        Text(
            text = visual.emoji,
            fontSize = 64.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 20.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            GlossyEyebrow(
                text = stringResource(R.string.moods),
                color = Color.White.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = moodName,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = GlossyPalette.TextSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
}
