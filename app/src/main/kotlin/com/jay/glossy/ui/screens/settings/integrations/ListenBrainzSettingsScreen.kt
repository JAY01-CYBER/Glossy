/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings.integrations

import androidx.compose.runtime.collectAsState
import com.jay.glossy.constants.ListenBrainzApiUrlKey
import com.jay.glossy.shared.scrobble.PendingScrobbleStore
import com.jay.glossy.shared.scrobble.ScrobbleProvider
import com.jay.glossy.shared.scrobble.SharedScrobbleEngine

import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.constants.EnableListenBrainzKey
import com.jay.glossy.constants.ListenBrainzTokenKey
import com.jay.glossy.constants.ListenBrainzUsernameKey
import com.jay.glossy.shared.scrobble.ListenBrainz
import com.jay.glossy.ui.component.IconButton
import com.jay.glossy.ui.component.Material3SettingsGroup
import com.jay.glossy.ui.component.Material3SettingsItem
import com.jay.glossy.ui.utils.backToMain
import com.jay.glossy.utils.rememberPreference
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenBrainzSettingsScreen(
    navController: NavController,
) {
    val coroutineScope = rememberCoroutineScope()

    val (enabled, onEnabledChange) = rememberPreference(EnableListenBrainzKey, false)
    val (token, onTokenChange) = rememberPreference(ListenBrainzTokenKey, "")
    val (username, onUsernameChange) = rememberPreference(ListenBrainzUsernameKey, "")
    val (apiUrl, onApiUrlChange) = rememberPreference(ListenBrainzApiUrlKey, "")
    val pendingAll by PendingScrobbleStore.pending.collectAsState()
    val pendingLbCount = pendingAll.count { it.provider == ScrobbleProvider.LISTEN_BRAINZ }
    var apiUrlInput by rememberSaveable { mutableStateOf(apiUrl) }
    var isFlushingPending by remember { mutableStateOf(false) }

    var tokenInput by rememberSaveable { mutableStateOf(token) }
    var statusMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isChecking by remember { mutableStateOf(false) }

    val savedMessage = stringResource(R.string.listenbrainz_saved)
    val invalidMessage = stringResource(R.string.listenbrainz_invalid_token)
    val hasToken = token.isNotBlank()

    Column(
        modifier = Modifier
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top),
            ),
        )

        Material3SettingsGroup(
            title = stringResource(R.string.listenbrainz_integration),
            items = listOf(
                Material3SettingsItem(
                    title = {
                        Text(
                            text = if (hasToken && username.isNotBlank()) {
                                username
                            } else {
                                stringResource(R.string.listenbrainz_token)
                            },
                        )
                    },
                    description = { Text(stringResource(R.string.listenbrainz_description)) },
                    trailingContent = {
                        Switch(
                            checked = enabled,
                            onCheckedChange = onEnabledChange,
                            enabled = hasToken,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (enabled) R.drawable.check else R.drawable.close,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    },
                    enabled = hasToken,
                    icon = painterResource(R.drawable.queue_music),
                ),
            ),
        )

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = tokenInput,
            onValueChange = {
                tokenInput = it
                statusMessage = null
            },
            label = { Text(stringResource(R.string.listenbrainz_token)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = apiUrlInput,
            onValueChange = {
                apiUrlInput = it
                statusMessage = null
            },
            label = { Text("Custom API URL (optional)") },
            placeholder = { Text(ListenBrainz.DEFAULT_API_ROOT) },
            supportingText = { Text("Leave blank for ListenBrainz, or enter a compatible server (e.g. Sonosphere, Maloja, Koito)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    val trimmed = tokenInput.trim()
                    if (trimmed.isBlank()) {
                        onTokenChange("")
                        onUsernameChange("")
                        onEnabledChange(false)
                        statusMessage = null
                        return@Button
                    }
                    isChecking = true
                    statusMessage = null
                    val normalizedUrl = ListenBrainz.normalizeApiRoot(apiUrlInput)
                    if (normalizedUrl == null) {
                        statusMessage = "Invalid API URL (must start with http:// or https://)"
                        return@Button
                    }
                    coroutineScope.launch {
                        ListenBrainz.validateToken(trimmed, apiRoot = normalizedUrl)
                            .onSuccess { validatedUser ->
                                val storedUrl = if (apiUrlInput.isBlank()) "" else normalizedUrl
                                onApiUrlChange(storedUrl)
                                ListenBrainz.customApiRoot = storedUrl
                                onTokenChange(trimmed)
                                onUsernameChange(validatedUser)
                                statusMessage = savedMessage
                            }
                            .onFailure {
                                statusMessage = invalidMessage
                            }
                        isChecking = false
                    }
                },
                enabled = !isChecking,
            ) {
                Text(stringResource(R.string.save))
            }

            statusMessage?.let { message ->
                Spacer(Modifier.size(12.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (pendingLbCount > 0) {
            Spacer(Modifier.height(16.dp))
            Material3SettingsGroup(
                title = "Offline Queue",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.sync),
                        title = { Text("Retry Pending Scrobbles ($pendingLbCount)") },
                        description = { Text(if (isFlushingPending) "Syncing queued scrobbles..." else "Queued while offline; tap to send now") },
                        enabled = !isFlushingPending && hasToken,
                        onClick = {
                            isFlushingPending = true
                            coroutineScope.launch {
                                SharedScrobbleEngine.flushPendingDirectly(
                                    lastFmEnabled = false,
                                    listenBrainzToken = token,
                                )
                                isFlushingPending = false
                            }
                        },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.delete),
                        title = { Text("Clear Queued Scrobbles") },
                        description = { Text("Discard $pendingLbCount unsent ListenBrainz scrobbles") },
                        onClick = {
                            coroutineScope.launch { PendingScrobbleStore.clear(ScrobbleProvider.LISTEN_BRAINZ) }
                        },
                    ),
                ),
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.listenbrainz_integration)) },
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
        },
    )
}
