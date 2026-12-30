package com.jay.glossy.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.glossyOnSwatchFor
import com.jay.glossy.ui.theme.glossySwatchFor
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.action_retry
import glossy.shared.generated.resources.arrow_back
import glossy.shared.generated.resources.error
import glossy.shared.generated.resources.favorite
import glossy.shared.generated.resources.favorite_border
import glossy.shared.generated.resources.music_note
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Default rose accent from the Figma palette, stored in [com.jay.glossy.constants.SelectedThemeColorKey]. */
val DefaultAccentArgb: Int = 0xFFEDB8C3.toInt()

@Composable
fun GlossyCover(
    artworkUrl: String?,
    seed: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    val swatch = remember(seed) { glossySwatchFor(seed) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(swatch),
        contentAlignment = Alignment.Center,
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(Res.drawable.music_note),
                contentDescription = null,
                tint = glossyOnSwatchFor(swatch).copy(alpha = 0.85f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
fun GlossySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(
        modifier = modifier.padding(horizontal = GlossyDimens.ScreenPadding),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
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
    }
}

@Composable
fun GlossyChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = if (selected) GlossyPalette.Accent else GlossyPalette.Chip
    val content = if (selected) GlossyPalette.OnAccent else GlossyPalette.TextSecondary
    val outline = GlossyPalette.ChipOutline
    val shape = RoundedCornerShape(GlossyDimens.CornerPill)
    Box(
        modifier = modifier
            .clip(shape)
            .background(container)
            .then(if (selected) Modifier else Modifier.border(1.dp, outline, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GlossyIconButton(
    icon: DrawableResource,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    enabled: Boolean = true,
    iconSize: Dp = 24.dp,
) {
    val iconColor = tint ?: GlossyPalette.TextPrimary
    IconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = if (enabled) iconColor else GlossyPalette.TextMuted,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun GlossyTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backDescription: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            GlossyIconButton(
                icon = Res.drawable.arrow_back,
                contentDescription = backDescription,
                onClick = onBack,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = GlossyPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = if (onBack == null) 12.dp else 0.dp),
        )
        actions()
    }
}

@Composable
fun GlossyLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = GlossyPalette.Accent,
            strokeWidth = 3.dp,
        )
    }
}

@Composable
fun GlossyEmptyState(
    text: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(Res.drawable.music_note),
            contentDescription = null,
            tint = GlossyPalette.TextMuted,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = GlossyPalette.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun GlossyErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(Res.drawable.error),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = GlossyPalette.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text(
                text = stringResource(Res.string.action_retry),
                color = GlossyPalette.Accent,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun GlossyMediaCard(
    item: GlossyItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
) {
    Column(
        modifier = modifier
            .width(136.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        GlossyCover(
            artworkUrl = item.artworkUrl,
            seed = item.id,
            modifier = Modifier.size(136.dp),
            corner = 16.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isActive) GlossyPalette.Accent else GlossyPalette.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = GlossyPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GlossyShelf(
    section: GlossySection,
    playingId: String?,
    onItemClick: (GlossyItem, List<GlossyItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!section.title.isNullOrBlank()) {
            GlossySectionHeader(title = section.title)
            Spacer(Modifier.height(10.dp))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = GlossyDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(section.items) { item ->
                GlossyMediaCard(
                    item = item,
                    isActive = item.id == playingId,
                    onClick = { onItemClick(item, section.items) },
                )
            }
        }
    }
}

@Composable
fun GlossySongRow(
    item: GlossyItem,
    isActive: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    showFavorite: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlossyCover(
            artworkUrl = item.artworkUrl,
            seed = item.id,
            modifier = Modifier.size(46.dp),
            corner = 10.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) GlossyPalette.Accent else GlossyPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = GlossyPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.durationMs > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatDuration(item.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = GlossyPalette.TextMuted,
            )
        }
        if (showFavorite) {
            GlossyIconButton(
                icon = if (favorite) Res.drawable.favorite else Res.drawable.favorite_border,
                contentDescription = null,
                onClick = onToggleFavorite,
                tint = if (favorite) GlossyPalette.Accent else GlossyPalette.TextSecondary,
                iconSize = 20.dp,
            )
        }
    }
}

@Composable
fun GlossyItemRow(
    item: GlossyItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: DrawableResource? = null,
    onTrailingClick: (() -> Unit)? = null,
    trailingTint: Color? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlossyCover(
            artworkUrl = item.artworkUrl,
            seed = item.id,
            modifier = Modifier.size(46.dp),
            corner = if (item.kind == GlossyItemKind.ARTIST) 23.dp else 10.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = GlossyPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = GlossyPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingIcon != null && onTrailingClick != null) {
            GlossyIconButton(
                icon = trailingIcon,
                contentDescription = null,
                onClick = onTrailingClick,
                tint = trailingTint ?: GlossyPalette.TextSecondary,
                iconSize = 20.dp,
            )
        }
    }
}

@Composable
fun GlossySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = GlossyPalette.Accent,
            activeTrackColor = GlossyPalette.Accent,
            inactiveTrackColor = GlossyPalette.ChipOutline,
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
            disabledThumbColor = GlossyPalette.TextMuted,
            disabledActiveTrackColor = GlossyPalette.ChipOutline,
            disabledInactiveTrackColor = GlossyPalette.Chip,
        ),
    )
}

fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "$minutes:${seconds.toString().padStart(2, '0')}"
    }
}
