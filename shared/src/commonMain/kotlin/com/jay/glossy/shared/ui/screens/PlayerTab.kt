package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.playback.PlaybackController
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.player_empty
import glossy.shared.generated.resources.player_next
import glossy.shared.generated.resources.player_pause
import glossy.shared.generated.resources.player_play
import glossy.shared.generated.resources.player_previous
import glossy.shared.generated.resources.player_queue
import glossy.shared.generated.resources.player_seek
import glossy.shared.generated.resources.player_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlayerTab(controller: PlaybackController) {
    val snapshot by controller.snapshot.collectAsState()
    val current = snapshot.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(Res.string.player_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = current?.title ?: stringResource(Res.string.player_empty),
            style = MaterialTheme.typography.titleLarge,
        )
        if (current != null && current.artist.isNotBlank()) {
            Text(
                text = current.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column {
            Slider(
                value = snapshot.positionMs.toFloat(),
                onValueChange = { controller.seekTo(it.toLong()) },
                valueRange = 0f..maxOf(snapshot.durationMs.toFloat(), 1f),
                enabled = current != null,
            )
            Text(
                text = "${formatPosition(snapshot.positionMs)} / ${formatPosition(snapshot.durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.player_seek),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { controller.skipToPrevious() },
                enabled = current != null,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(Res.string.player_previous))
            }
            Button(
                onClick = { controller.togglePlayPause() },
                enabled = current != null,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    stringResource(
                        if (snapshot.isPlaying) Res.string.player_pause else Res.string.player_play,
                    ),
                )
            }
            OutlinedButton(
                onClick = { controller.skipToNext() },
                enabled = current != null,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(Res.string.player_next))
            }
        }

        HorizontalDivider()
        Text(
            text = stringResource(Res.string.player_queue),
            style = MaterialTheme.typography.titleMedium,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(snapshot.queue) { index, item ->
                val selected = index == snapshot.currentIndex
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { controller.playAt(index) }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (item.artist.isNotBlank()) {
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatPosition(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
