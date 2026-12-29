/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.explicit
import glossy.shared.generated.resources.favorite
import glossy.shared.generated.resources.library_add_check
import glossy.shared.generated.resources.offline
import org.jetbrains.compose.resources.painterResource

val ListTileShape = RoundedCornerShape(16.dp)

// Values match androidx.media3.exoplayer.offline.Download constants.
private const val STATE_QUEUED = 0
private const val STATE_DOWNLOADING = 2
private const val STATE_COMPLETED = 3

object Icon {
    @Composable
    fun Favorite() {
        Icon(
            painter = painterResource(Res.drawable.favorite),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .size(16.dp)
                .padding(end = 4.dp)
        )
    }

    @Composable
    fun Library() {
        Icon(
            painter = painterResource(Res.drawable.library_add_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier
                .size(16.dp)
                .padding(end = 4.dp)
        )
    }

    @Composable
    fun Download(state: Int?) {
        when (state) {
            STATE_COMPLETED -> Icon(
                painter = painterResource(Res.drawable.offline),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier
                    .size(16.dp)
                    .padding(end = 4.dp)
            )
            STATE_QUEUED, STATE_DOWNLOADING -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(14.dp)
                    .padding(end = 4.dp)
            )
            else -> { /* no icon */ }
        }
    }

    @Composable
    fun Explicit() {
        Icon(
            painter = painterResource(Res.drawable.explicit),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier
                .size(16.dp)
                .padding(end = 4.dp)
        )
    }
}
