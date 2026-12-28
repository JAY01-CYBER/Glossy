/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jay.glossy.LocalDatabase
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.constants.EnableBetterLyricsKey
import com.jay.glossy.constants.EnableBiniLyricsKey
import com.jay.glossy.constants.EnableKugouKey
import com.jay.glossy.constants.EnableLimusicKey
import com.jay.glossy.constants.EnableLyprioKey
import com.jay.glossy.lyrics.LyprioLyricsProvider
import com.jay.glossy.constants.EnableLrcLibKey
import com.jay.glossy.constants.EnableLrcredKey
import com.jay.glossy.constants.EnableLyricsPlus
import com.jay.glossy.constants.EnableMegalobizKey
import com.jay.glossy.constants.EnableNetEaseKey
import com.jay.glossy.constants.EnablePaxsenixKey
import com.jay.glossy.constants.EnableSimpMusicKey
import com.jay.glossy.constants.EnableSpotifyLyricsKey
import com.jay.glossy.constants.EnableUnisonKey
import com.jay.glossy.constants.EnableYouLyPlusKey
import com.jay.glossy.constants.LyricsProviderOrderKey
import com.jay.glossy.constants.LyricsYoutubeCaptionsEnabledKey
import com.jay.glossy.constants.LyricsYoutubeMusicEnabledKey
import com.jay.glossy.lyrics.LyricsProviderRegistry
import com.jay.glossy.utils.rememberPreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSourcesSettingsScreen(
    navController: NavController,
) {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val (enableSpotify, onEnableSpotify) = rememberPreference(EnableSpotifyLyricsKey, false)
    val (enableNetEase, onEnableNetEase) = rememberPreference(EnableNetEaseKey, true)
    val (enableYouLyPlus, onEnableYouLyPlus) = rememberPreference(EnableYouLyPlusKey, true)
    val (enableUnison, onEnableUnison) = rememberPreference(EnableUnisonKey, true)
    val (enableBini, onEnableBini) = rememberPreference(EnableBiniLyricsKey, true)
    val (enableSimpMusic, onEnableSimpMusic) = rememberPreference(EnableSimpMusicKey, true)
    val (enableLimusic, onEnableLimusic) = rememberPreference(EnableLimusicKey, true)
    val (enableLyprio, onEnableLyprio) = rememberPreference(EnableLyprioKey, true)
    val (enableLrcred, onEnableLrcred) = rememberPreference(EnableLrcredKey, true)
    val (enableBetterLyrics, onEnableBetterLyrics) = rememberPreference(EnableBetterLyricsKey, true)
    val (enableLrcLib, onEnableLrcLib) = rememberPreference(EnableLrcLibKey, true)
    val (enableKuGou, onEnableKuGou) = rememberPreference(EnableKugouKey, true)
    val (enablePaxsenix, onEnablePaxsenix) = rememberPreference(EnablePaxsenixKey, true)
    val (enableMegalobiz, onEnableMegalobiz) = rememberPreference(EnableMegalobizKey, true)
    val (enableLyricsPlus, onEnableLyricsPlus) = rememberPreference(EnableLyricsPlus, true)
    val (enableYtSub, onEnableYtSub) = rememberPreference(LyricsYoutubeCaptionsEnabledKey, true)
    val (enableYt, onEnableYt) = rememberPreference(LyricsYoutubeMusicEnabledKey, true)

    val (orderCsv, onOrderCsvChange) = rememberPreference(LyricsProviderOrderKey, "")

    val defaultOrder = remember { LyricsProviderRegistry.getDefaultProviderOrder() }
    val normalizedOrder = remember(orderCsv) {
        val parsed = LyricsProviderRegistry.deserializeProviderOrder(orderCsv)
        parsed.filter { it in defaultOrder } + defaultOrder.filter { it !in parsed }
    }
    val rows = remember(normalizedOrder) { mutableStateListOf<String>().apply { addAll(normalizedOrder) } }

    val switches: Map<String, Pair<Boolean, (Boolean) -> Unit>> = mapOf(
        "Spotify" to (enableSpotify to onEnableSpotify),
        "NetEase" to (enableNetEase to onEnableNetEase),
        "YouLyPlus" to (enableYouLyPlus to onEnableYouLyPlus),
        "Unison" to (enableUnison to onEnableUnison),
        "BiniLyrics" to (enableBini to onEnableBini),
        "SimpMusic" to (enableSimpMusic to onEnableSimpMusic),
        "Limusic" to (enableLimusic to onEnableLimusic),
        "Lyprio" to (enableLyprio to onEnableLyprio),
        "Lrcred" to (enableLrcred to onEnableLrcred),
        "BetterLyrics" to (enableBetterLyrics to onEnableBetterLyrics),
        "LrcLib" to (enableLrcLib to onEnableLrcLib),
        "KuGou" to (enableKuGou to onEnableKuGou),
        "Paxsenix" to (enablePaxsenix to onEnablePaxsenix),
        "Megalobiz" to (enableMegalobiz to onEnableMegalobiz),
        "LyricsPlus" to (enableLyricsPlus to onEnableLyricsPlus),
        "YouTubeSubtitle" to (enableYtSub to onEnableYtSub),
        "YouTube" to (enableYt to onEnableYt),
    )

    val descriptions = remember {
        mapOf(
            "Lyprio" to if (LyprioLyricsProvider.isConfigured) {
                "Multi-source MLX word-synced lyrics (Lyprio)"
            } else {
                "Requires LYPRIO_BASE_URL & LYPRIO_HMAC_KEY build secrets"
            },
            "BetterLyrics" to "Word-synced TTML / MLX lyrics",
            "Paxsenix" to "Apple Music syllable-synced lyrics",
            "LrcLib" to "Community synced & YAML word-synced lyrics",
            "Limusic" to "Word-synced & line-synced lyrics",
            "Lrcred" to "Synced & syllable-timed lyrics (lrc.red)",
            "Unison" to "Word-synced TTML lyrics",
            "SimpMusic" to "Rich synced lyrics via SimpMusic API",
            "KuGou" to "Synced Chinese & international lyrics",
            "YouTubeSubtitle" to "YouTube captions & timed transcripts",
            "YouTube" to "Official YouTube Music timed lyrics",
            "Spotify" to "Signed-in Spotify account lyrics",
            "NetEase" to "NetEase Cloud Music lyrics",
            "YouLyPlus" to "YouLyPlus synced lyrics",
            "BiniLyrics" to "BiniLyrics provider",
            "Megalobiz" to "Megalobiz LRC archive",
            "LyricsPlus" to "LyricsPlus provider",
        )
    }

    var showClearDialog by remember { mutableStateOf(false) }
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear fetched lyrics") },
            text = { Text("Remove all cached lyrics from the local database? They will be fetched again when songs play.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        database.query { deleteAllLyrics() }
                        scope.launch { snackbarHostState.showSnackbar("Cleared fetched lyrics") }
                    },
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }

    fun persist() {
        onOrderCsvChange(LyricsProviderRegistry.serializeProviderOrder(rows.toList()))
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Lyrics sources") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            rows.clear()
                            rows.addAll(defaultOrder)
                            persist()
                        },
                    ) { Text("Reset") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LyricsSectionCard(title = "Provider priority") {
                rows.forEachIndexed { index, providerName ->
                    val switchPair = switches[providerName]
                    val enabled = switchPair?.first ?: true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (enabled) 1f else 0.5f)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val item = rows.removeAt(index)
                                        rows.add(index - 1, item)
                                        persist()
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.arrow_upward),
                                    contentDescription = "Move up",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < rows.lastIndex) {
                                        val item = rows.removeAt(index)
                                        rows.add(index + 1, item)
                                        persist()
                                    }
                                },
                                enabled = index < rows.lastIndex,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.arrow_downward),
                                    contentDescription = "Move down",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. $providerName",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            descriptions[providerName]?.let { desc ->
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (switchPair != null) {
                            Switch(
                                checked = switchPair.first,
                                onCheckedChange = switchPair.second,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(if (switchPair.first) R.drawable.check else R.drawable.close),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        }
                    }
                    if (index < rows.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        )
                    }
                }
            }

            LyricsSectionCard(title = "Fetched lyrics") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clear fetched lyrics",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "Delete all locally stored lyrics so they can be re-fetched fresh",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
