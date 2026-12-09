/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Moods, on the design's terms: the gradient "Keep the music in sync with your
 * mood" lockup, the featured playlist, the Magic Strip that follows the
 * listener's finger from sad to happy, and the quick playlist cards that turn
 * each mood into a destination.
 */

package com.jay.glossy.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.ui.theme.GlossyDimens
import kotlinx.coroutines.delay

private val MagicStripColors = listOf(
    Color(0xFFFF8A3D),
    Color(0xFFE5388F),
    Color(0xFFB23BD6),
    Color(0xFF6D5BF6),
)

private val HeadlineGradient = listOf(
    Color(0xFFE77BF5),
    Color(0xFF8A6CF6),
    Color(0xFF6D9BF6),
)

private val FeaturedDots = Color(0xFFFF3D8B)

private data class MoodCard(
    val slug: String,
    @StringRes val nameRes: Int,
    val emoji: String,
    val start: Color,
    val end: Color,
)

private val MoodCards = listOf(
    MoodCard("romantic", R.string.mood_romantic, "\uD83D\uDC95", Color(0xFFF4A6C0), Color(0xFF7A2E5A)),
    MoodCard("calm", R.string.mood_calm, "\uD83C\uDF0A", Color(0xFF2E6FD0), Color(0xFF101B3C)),
    MoodCard("chill", R.string.mood_chill, "\u2744\uFE0F", Color(0xFF7FD3E8), Color(0xFF1B5A6B)),
    MoodCard("hype", R.string.mood_hype, "\uD83D\uDD25", Color(0xFFFF7A45), Color(0xFF7A1E12)),
    MoodCard("focus", R.string.mood_focus, "\uD83C\uDFAF", Color(0xFF6BE0B0), Color(0xFF124A3A)),
    MoodCard("sleep", R.string.mood_sleep, "\uD83C\uDF19", Color(0xFF8E7CC3), Color(0xFF1E1740)),
)

private data class MoodBand(
    val slug: String,
    @StringRes val nameRes: Int,
    val emoji: String,
    val start: Color,
    val end: Color,
)

/**
 * The Magic Strip runs sad -> happy, so the featured playlist follows the same
 * four bands as the knob emoji instead of an unrelated slice of [MoodCards].
 */
private val MoodBands = listOf(
    MoodBand("sad", R.string.mood_sad, "\uD83D\uDE2D", Color(0xFF6C7BA8), Color(0xFF161C33)),
    MoodBand("melancholy", R.string.mood_melancholy, "\uD83D\uDE22", Color(0xFF7E89C0), Color(0xFF232A4D)),
    MoodBand("happy", R.string.mood_happy, "\uD83D\uDE0A", Color(0xFFFFC24B), Color(0xFF7A4A0E)),
    MoodBand("euphoric", R.string.mood_euphoric, "\uD83D\uDE04", Color(0xFFFF7A45), Color(0xFF7A1E12)),
)

private fun bandIndexFor(position: Float): Int = when {
    position < 0.25f -> 0
    position < 0.45f -> 1
    position < 0.65f -> 2
    else -> 3
}

private fun emojiFor(position: Float): String = MoodBands[bandIndexFor(position)].emoji

private fun Modifier.bounceClick(
    scaleDown: Float = 0.95f,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "cardBounceScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}

private fun Modifier.entrance(
    delayMillis: Int = 0,
    travelPx: Float = 48f,
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        )
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * travelPx
    }
}

@Composable
private fun rememberSweep(
    periodMillis: Int = 3800,
    phase: Float = 0f,
): State<Float> {
    val transition = rememberInfiniteTransition(label = "sweep")
    return transition.animateFloat(
        initialValue = phase,
        targetValue = phase + 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )
}

@Composable
private fun rememberEmojiFloat(periodMillis: Int = 1600): State<Float> {
    val transition = rememberInfiniteTransition(label = "emojiFloat")
    return transition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "emojiFloat",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodScreen(
    navController: NavController,
    onBack: () -> Unit,
) {
    val insetsPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    var stripPosition by remember { mutableFloatStateOf(0.35f) }
    val featuredBandIndex by remember {
        derivedStateOf { bandIndexFor(stripPosition) }
    }
    val featuredBand = MoodBands[featuredBandIndex]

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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = GlossyDimens.ScreenPadding,
                end = GlossyDimens.ScreenPadding,
                top = innerPadding.calculateTopPadding(),
                bottom = insetsPadding.calculateBottomPadding() + GlossyDimens.Section,
            ),
            verticalArrangement = Arrangement.spacedBy(GlossyDimens.Section),
        ) {
            item(key = "mood_headline") {
                Text(
                    text = stringResource(R.string.moods_subtitle),
                    modifier = Modifier.entrance(delayMillis = 0),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        brush = Brush.linearGradient(HeadlineGradient),
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                )
            }

            item(key = "mood_featured") {
                Column(
                    modifier = Modifier.entrance(delayMillis = 90),
                    verticalArrangement = Arrangement.spacedBy(GlossyDimens.Related),
                ) {
                    SectionLabel(stringResource(R.string.featured_playlist))
                    FeaturedPlaylistCard(
                        card = featuredBand,
                        onClick = { navController.navigate("mood/${featuredBand.slug}") },
                    )
                }
            }

            item(key = "mood_magic_strip") {
                Column(
                    modifier = Modifier.entrance(delayMillis = 180),
                    verticalArrangement = Arrangement.spacedBy(GlossyDimens.Related),
                ) {
                    SectionLabel(stringResource(R.string.magic_strip))
                    MagicStrip(
                        position = stripPosition,
                        onPositionChange = { stripPosition = it },
                    )
                }
            }

            item(key = "mood_quick") {
                Column(
                    modifier = Modifier.entrance(delayMillis = 270),
                    verticalArrangement = Arrangement.spacedBy(GlossyDimens.Related),
                ) {
                    SectionLabel(
                        text = stringResource(R.string.quick_playlists),
                        trailing = {
                            Icon(
                                painter = painterResource(R.drawable.navigate_next),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(GlossyDimens.Related),
                        contentPadding = PaddingValues(end = 8.dp),
                    ) {
                        itemsIndexed(MoodCards, key = { _, card -> card.nameRes }) { index, card ->
                            val name = stringResource(card.nameRes)
                            QuickPlaylistCard(
                                card = card,
                                name = name,
                                index = index,
                                modifier = Modifier.entrance(delayMillis = index * 70),
                                onClick = { navController.navigate("mood/${card.slug}") },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

@Composable
private fun FeaturedPlaylistCard(
    card: MoodBand,
    onClick: () -> Unit,
) {
    val sweep = rememberSweep(periodMillis = 4200, phase = 0f)
    val background = remember(card) {
        listOf(
            lerp(Color.Black, card.end, 0.40f),
            card.end,
            lerp(Color.Black, card.start, 0.15f),
        )
    }
    val dotColor = remember(card) { lerp(FeaturedDots, card.start, 0.45f) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(GlossyDimens.CornerHero))
            .background(Brush.linearGradient(background))
            .bounceClick(onClick = onClick),
    ) {
        HalftoneDots(
            modifier = Modifier.fillMaxSize(),
            dotColor = dotColor,
        )
        Canvas(Modifier.fillMaxSize()) {
            val x = -size.width * 0.4f + (sweep.value % 1f) * size.width * 1.8f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    start = Offset(x - size.width * 0.35f, 0f),
                    end = Offset(x + size.width * 0.35f, size.height),
                ),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xCC0A0008),
                            Color.Transparent,
                            Color(0xF20A0008),
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = card.emoji,
                fontSize = 26.sp,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(card.nameRes),
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.featured_subtitle),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun HalftoneDots(
    modifier: Modifier = Modifier,
    dotColor: Color = FeaturedDots,
) {
    Canvas(modifier) {
        val columns = 15
        val rows = 8
        val stepX = size.width / columns
        val stepY = size.height / rows
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val progress = row.toFloat() / rows
                val cx = stepX * (column + 0.5f)
                val cy = stepY * (row + 0.5f)
                val radius = stepX * (0.10f + 0.32f * progress)
                drawCircle(
                    color = dotColor.copy(alpha = 0.30f + 0.55f * progress),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

@Composable
private fun MagicStrip(
    position: Float,
    onPositionChange: (Float) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .width(220.dp)
            .height(76.dp)
            .clip(RoundedCornerShape(GlossyDimens.CornerPill))
            .background(Brush.horizontalGradient(MagicStripColors))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onPositionChange((down.position.x / size.width).coerceIn(0f, 1f))
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let { change ->
                            onPositionChange((change.position.x / size.width).coerceIn(0f, 1f))
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
        ) {
            val ticks = 56
            val centerY = size.height / 2f
            for (i in 0..ticks) {
                val x = size.width * i / ticks
                val half = if (i % 7 == 0) size.height * 0.24f else size.height * 0.14f
                drawLine(
                    color = Color.White.copy(alpha = 0.20f),
                    start = Offset(x, centerY - half),
                    end = Offset(x, centerY + half),
                    strokeWidth = 1.4f,
                )
            }
        }

        val knobSize = 44.dp
        val knobOffset = (maxWidth - knobSize) * position
        val emoji = emojiFor(position)
        val pop = remember { Animatable(1f) }
        LaunchedEffect(emoji) {
            pop.snapTo(0.6f)
            pop.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        val glow = rememberInfiniteTransition(label = "knobGlow").animateFloat(
            initialValue = 0.9f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "knobGlow",
        )
        val isDragging = remember { mutableStateOf(false) }
        val lift = remember { Animatable(0f) }
        LaunchedEffect(isDragging.value) {
            val target = if (isDragging.value) -36f else 0f
            lift.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .align(Alignment.CenterStart)
                .size(knobSize)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging.value = true
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        isDragging.value = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val g = glow.value
                        scaleX = g
                        scaleY = g
                        alpha = ((1.35f - g) * 0.55f).coerceIn(0f, 0.55f)
                    }
                    .background(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        ),
                        CircleShape,
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF160512), CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emoji,
                    fontSize = 22.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    modifier = Modifier.graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        translationY = lift.value
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickPlaylistCard(
    card: MoodCard,
    name: String,
    index: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val float = rememberEmojiFloat(periodMillis = 1600 + index * 140)
    val sweep = rememberSweep(periodMillis = 3600, phase = (index * 0.17f) % 1f)
    Box(
        modifier = modifier
            .width(140.dp)
            .height(150.dp)
            .clip(RoundedCornerShape(GlossyDimens.Section))
            .background(Brush.linearGradient(listOf(card.start, card.end)))
            .bounceClick(onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val x = -size.width * 0.4f + (sweep.value % 1f) * size.width * 1.8f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    start = Offset(x - size.width * 0.35f, 0f),
                    end = Offset(x + size.width * 0.35f, size.height),
                ),
            )
        }
        Text(
            text = card.emoji,
            fontSize = 22.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    translationY = float.value
                    rotationZ = float.value * 1.5f
                },
        )
        Text(
            text = name,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        )
    }
}
