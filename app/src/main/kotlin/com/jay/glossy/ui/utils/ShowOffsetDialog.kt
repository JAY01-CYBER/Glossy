/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.utils

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jay.glossy.LocalDatabase
import com.jay.glossy.db.entities.SongEntity
import com.jay.glossy.db.entities.lyricsClockOffset
import com.jay.glossy.ui.component.LocalBottomSheetPageState
import com.jay.glossy.ui.component.metrolistlyrics.LyricsOffsetEditor

@Composable
fun ShowOffsetDialog(
    songProvider: () -> SongEntity?,
    onDone: (() -> Unit)? = null,
) {
    val database = LocalDatabase.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val song = songProvider()
    var timingOffsetMs by rememberSaveable(song?.id) { mutableIntStateOf(song?.lyricsClockOffset ?: 0) }

    LaunchedEffect(song?.id, song?.lyricsOffset) {
        song?.let { current ->
            val clockOffset = current.lyricsClockOffset
            if (timingOffsetMs != clockOffset) {
                timingOffsetMs = clockOffset
            }
        }
    }

    LyricsOffsetEditor(
        offsetMs = timingOffsetMs,
        onOffsetChange = { newClockOffset ->
            timingOffsetMs = newClockOffset
            val storedOffset = -newClockOffset
            songProvider()?.let { current ->
                if (current.lyricsOffset != storedOffset) {
                    database.query {
                        upsert(current.copy(lyricsOffset = storedOffset))
                    }
                }
            }
        },
        onDone = onDone ?: { bottomSheetPageState.dismiss() },
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
    )
}
