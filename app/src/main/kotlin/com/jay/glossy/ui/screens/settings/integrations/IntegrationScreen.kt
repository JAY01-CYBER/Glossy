/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings.integrations

import com.jay.glossy.R

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.spotify.SpotifyLoginPrewarm
import com.jay.glossy.ui.component.IconButton
import com.jay.glossy.ui.component.IntegrationCard
import com.jay.glossy.ui.component.IntegrationCardItem
import com.jay.glossy.ui.utils.backToMain
import com.jay.glossy.shared.ui.components.expressiveStaggerEntrance

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntegrationScreen(
    navController: NavController
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        SpotifyLoginPrewarm.warm(context)
    }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Box(Modifier.expressiveStaggerEntrance(0)) {
            IntegrationCard(
                title = "Presence",
                items = listOf(
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.discord),
                        title = { Text("Discord") },
                        description = { Text("Show your current track on Discord Rich Presence") },
                        onClick = { navController.navigate("settings/integrations/discord") },
                    ),
                ),
            )
        }

        Spacer(Modifier.height(16.dp))

        Box(Modifier.expressiveStaggerEntrance(1)) {
            IntegrationCard(
                title = "Scrobbling",
                items = listOf(
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.ic_brand_lastfm),
                        title = { Text("Last.fm") },
                        description = { Text("Scrobble your listening history to Last.fm") },
                        onClick = { navController.navigate("settings/integrations/lastfm") },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.ic_brand_listenbrainz),
                        title = { Text("ListenBrainz") },
                        description = { Text("Track and scrobble your listens to ListenBrainz") },
                        onClick = { navController.navigate("settings/integrations/listenbrainz") },
                    ),
                ),
            )
        }

        Spacer(Modifier.height(16.dp))

        Box(Modifier.expressiveStaggerEntrance(2)) {
            IntegrationCard(
                title = "Music Services",
                items = listOf(
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.ic_brand_spotify),
                        title = { Text("Spotify") },
                        description = { Text("Connect your Spotify account for Canvas & playlists") },
                        onClick = { navController.navigate("settings/integrations/spotify") },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.key),
                        title = { Text("Spotify Token Login") },
                        description = { Text("Paste your sp_dc token to enable Canvas & playlist import") },
                        onClick = { navController.navigate("settings/integrations/spotify_token") },
                    ),
                ),
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.integrations)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        }
    )
}
