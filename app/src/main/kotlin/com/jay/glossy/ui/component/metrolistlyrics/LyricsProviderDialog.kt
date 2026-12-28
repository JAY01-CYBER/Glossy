/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics


import com.jay.glossy.shared.ui.components.lyrics.*
import com.jay.glossy.shared.ui.components.lyrics.words.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.jay.glossy.R
import com.jay.glossy.lyrics.LyricsResult
import com.jay.glossy.shared.lyrics.MlxParser
import com.jay.glossy.shared.model.LyricsTimingKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ParsedProviderResult(
    val result: LyricsResult,
    val groupKey: String,
    val displayTitle: String,
    val durationMs: Long?,
    val timingKind: LyricsTimingKind,
    val preview: String,
)

private data class ProviderGroup(
    val name: String,
    val results: List<ParsedProviderResult>,
)

private fun parseProviderResult(
    result: LyricsResult,
    fallbackTitle: String,
    fallbackArtist: String,
): ParsedProviderResult {
    val groupKey = result.providerName.substringBefore('/').trim().ifBlank { result.providerName }
    val doc = runCatching { MlxParser.parse(result.lyrics) }.getOrNull()
    val lines = doc?.lines.orEmpty()
    val timingKind =
        if (lines.isNotEmpty()) {
            lyricsTimingKind(lines)
        } else {
            LyricsTimingKind.UNSYNCED
        }
    val previewLines =
        lines
            .mapNotNull { it.text.trim().takeIf(String::isNotBlank) }
            .take(40)
    val preview =
        if (previewLines.isNotEmpty()) {
            previewLines.joinToString("\n")
        } else {
            result.lyrics.trim()
        }
    val header =
        listOfNotNull(
            doc?.song?.title?.takeIf(String::isNotBlank) ?: fallbackTitle.takeIf(String::isNotBlank),
            doc?.song?.album?.takeIf(String::isNotBlank),
            doc?.song?.artist?.takeIf(String::isNotBlank) ?: fallbackArtist.takeIf(String::isNotBlank),
        ).joinToString(" - ")
    val durationMs = doc?.song?.durationMs?.takeIf { it > 0L }
    return ParsedProviderResult(
        result = result,
        groupKey = groupKey,
        displayTitle = header.ifBlank { result.providerName },
        durationMs = durationMs,
        timingKind = timingKind,
        preview = preview,
    )
}

private fun timingKindLabel(kind: LyricsTimingKind): String =
    when (kind) {
        LyricsTimingKind.WORD_SYNCED -> "Word-synced"
        LyricsTimingKind.LINE_SYNCED -> "Line-synced"
        LyricsTimingKind.UNSYNCED -> "Unsynced"
    }

private fun formatProviderDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

private fun groupedShape(index: Int, count: Int): RoundedCornerShape =
    when {
        count <= 1 -> RoundedCornerShape(16.dp)
        index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RoundedCornerShape(4.dp)
    }

@Composable
fun LyricsProviderDialog(
    results: List<LyricsResult>,
    isLoading: Boolean,
    fallbackTitle: String,
    fallbackArtist: String,
    noResultsText: String,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (LyricsResult) -> Unit,
) {
    DisposableEffect(Unit) { onDispose { onCancel() } }

    var groups by remember { mutableStateOf<List<ProviderGroup>>(emptyList()) }
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(results, fallbackTitle, fallbackArtist) {
        val parsed =
            withContext(Dispatchers.Default) {
                results
                    .map { parseProviderResult(it, fallbackTitle, fallbackArtist) }
                    .groupBy { it.groupKey }
                    .map { (name, items) -> ProviderGroup(name = name, results = items) }
            }
        groups = parsed
        if (parsed.isNotEmpty() && expandedGroups.isEmpty()) {
            expandedGroups[parsed.first().name] = true
        }
    }

    val dismiss = {
        onCancel()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 720.dp)
            .fillMaxWidth(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Choose lyrics",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = dismiss) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = "Close",
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (groups.isEmpty()) {
                    if (isLoading) {
                        ProviderLoadingRows()
                    } else {
                        Text(
                            text = noResultsText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                groups.forEachIndexed { index, group ->
                    key(group.name) {
                        val isExpanded = expandedGroups[group.name] ?: false
                        val timingSummary =
                            group.results
                                .map { it.timingKind }
                                .distinct()
                                .sortedByDescending {
                                    when (it) {
                                        LyricsTimingKind.WORD_SYNCED -> 2
                                        LyricsTimingKind.LINE_SYNCED -> 1
                                        LyricsTimingKind.UNSYNCED -> 0
                                    }
                                }
                                .joinToString(" · ") { timingKindLabel(it) }
                        val subtitle =
                            if (group.results.size > 1) {
                                "$timingSummary · ${group.results.size} versions"
                            } else {
                                timingSummary
                            }

                        Surface(
                            shape = groupedShape(index, groups.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedGroups[group.name] = !isExpanded }
                                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = group.name,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    ExpandButton(expanded = isExpanded) {
                                        expandedGroups[group.name] = !isExpanded
                                    }
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        group.results.forEachIndexed { resultIndex, item ->
                                            LyricsResultCard(
                                                item = item,
                                                index = resultIndex,
                                                count = group.results.size,
                                                onSelect = {
                                                    onCancel()
                                                    onSelect(item.result)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (groups.isNotEmpty() && isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .semantics { contentDescription = "Loading more lyrics providers" },
                    )
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun LyricsResultCard(
    item: ParsedProviderResult,
    index: Int,
    count: Int,
    onSelect: () -> Unit,
) {
    var expanded by remember(item.result) { mutableStateOf(false) }
    val shape = groupedShape(index, count)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .clickable(onClick = onSelect)
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            item.durationMs?.let(::formatProviderDurationMs),
                            timingKindLabel(item.timingKind),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.result.providerName.contains('/')) {
                        Text(
                            text = item.result.providerName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ExpandButton(expanded = expanded) { expanded = !expanded }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Text(
                    text = item.preview,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = if (expanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandButton(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val state = if (expanded) "Expanded" else "Collapsed"
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        modifier = Modifier.semantics { stateDescription = state },
    ) {
        Icon(
            painter = painterResource(if (expanded) R.drawable.expand_less else R.drawable.expand_more),
            contentDescription = if (expanded) "Collapse" else "Expand",
        )
    }
}

@Composable
private fun ProviderLoadingRows() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Loading lyrics providers" }
            .loadingShimmer()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (index == 2) 0.65f else 1f)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.small),
            )
        }
    }
}
