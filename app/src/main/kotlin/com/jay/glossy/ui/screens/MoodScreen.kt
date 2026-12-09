/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Moods, on the design's terms: the "Keep the music in sync with your mood"
 * lockup, the Magic Strip slider that reads the listener's mood from a tap, and
 * the quick playlist cards that turn each mood into a destination.
 */

package com.jay.glossy.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.ui.theme.GlossyDimens

private val MagicStripColors = listOf(
    Color(0xFFFFC6A5),
    Color(0xFFE6394F),
    Color(0xFF9B5DE5),
    Color(0xFF4A148C),
    Color(0xFF2B1B8C),
)

private data class MoodCard(
    @StringRes val nameRes: Int,
    val emoji: String,
    val start: Color,
    val end: Color,
)

private val MoodCards = listOf(
    MoodCard(R.string.mood_romantic, "\uD83D\uDC95", Color(0xFFF4A6C0), Color(0xFF7A2E5A)),
    MoodCard(R.string.mood_calm, "\uD83C\uDF0A", Color(0xFF2E6FD0), Color(0xFF101B3C)),
    MoodCard(R.string.mood_chill, "\u2744\uFE0F", Color(0xFF7FD3E8), Color(0xFF1B5A6B)),
    MoodCard(R.string.mood_hype, "\uD83D\uDD25", Color(0xFFFF7A45), Color(0xFF7A1E12)),
    MoodCard(R.string.mood_focus, "\uD83C\uDFAF", Color(0xFF6BE0B0), Color(0xFF124A3A)),
    MoodCard(R.string.mood_sleep, "\uD83C\uDF19", Color(0xFF8E7CC3), Color(0xFF1E1740)),
)

private fun emojiFor(position: Float): String = when {
    position < 0.25f -> "\uD83D\uDE2D"
    position < 0.45f -> "\uD83D\uDE22"
    position < 0.65f -> "\uD83D\uDE0A"
    else -> "\uD83D\uDE04"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodScreen(
    navController: NavController,
    onBack: () -> Unit,
) {
    val insetsPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    var stripPosition by remember { mutableFloatStateOf(0.5f) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.moods),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlossyDimens.ScreenPadding,
                end = GlossyDimens.ScreenPadding,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = insetsPadding.calculateBottomPadding() + GlossyDimens.Section,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "mood_subtitle") {
                Text(
                    text = stringResource(R.string.moods_subtitle),
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item(key = "mood_magic_strip") {
                Column {
                    Text(
                        text = stringResource(R.string.magic_strip),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Brush.horizontalGradient(MagicStripColors))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    stripPosition = (down.position.x / size.width).coerceIn(0f, 1f)
                                    do {
                                        val event = awaitPointerEvent()
                                        event.changes.firstOrNull()?.let { change ->
                                            stripPosition =
                                                (change.position.x / size.width).coerceIn(0f, 1f)
                                            change.consume()
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emojiFor(stripPosition),
                            fontSize = 26.sp,
                        )
                    }
                }
            }

            item(key = "mood_quick_title") {
                Text(
                    text = stringResource(R.string.quick_playlists),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            items(MoodCards, key = { it.nameRes }) { card ->
                val name = stringResource(card.nameRes)
                MoodCardItem(
                    card = card,
                    name = name,
                    onClick = { navController.navigate("mood/${name.lowercase()}") },
                )
            }
        }
    }
}

@Composable
private fun MoodCardItem(
    card: MoodCard,
    name: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(card.start, card.end)))
            .clickable(onClick = onClick)
            .padding(18.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = card.emoji,
                fontSize = 26.sp,
            )
            Text(
                text = name,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}
