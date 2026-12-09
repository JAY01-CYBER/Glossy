/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Loads real YouTube Music results for a single mood (romantic, calm, hype …)
 * so the mood cards open a page of that mood's music instead of the generic
 * "Mood and Genres" grid.
 */

package com.jay.glossy.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.PlaylistItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MoodMusicUiState(
    val playlists: List<PlaylistItem> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class MoodMusicViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val moodSlug: String = savedStateHandle.get<String>("name").orEmpty().lowercase()

    private val _state = MutableStateFlow(MoodMusicUiState())
    val state = _state.asStateFlow()

    init {
        val query = moodQuery(moodSlug)
        viewModelScope.launch(Dispatchers.IO) {
            val (playlists, albums) = coroutineScope {
                val playlistsDeferred = async {
                    YouTube
                        .search(query, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST)
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<PlaylistItem>()
                        ?.distinctBy { it.id }
                        .orEmpty()
                }
                val albumsDeferred = async {
                    YouTube
                        .search(query, YouTube.SearchFilter.FILTER_ALBUM)
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<AlbumItem>()
                        ?.distinctBy { it.browseId }
                        .orEmpty()
                }
                playlistsDeferred.await() to albumsDeferred.await()
            }
            _state.value = MoodMusicUiState(
                playlists = playlists,
                albums = albums,
                isLoading = false,
            )
        }
    }

    private fun moodQuery(slug: String): String = when (slug) {
        "romantic" -> "romantic love songs playlist"
        "calm" -> "calm relaxing music playlist"
        "chill" -> "chill lo-fi music playlist"
        "hype" -> "hype upbeat party music playlist"
        "focus" -> "focus study concentration music playlist"
        "sleep" -> "sleep relaxing night music playlist"
        "sad" -> "sad emotional songs playlist"
        "melancholy" -> "melancholy heartbreak music playlist"
        "happy" -> "happy cheerful feel good music playlist"
        "euphoric" -> "euphoric energetic party music playlist"
        else -> "$slug music playlist"
    }
}
