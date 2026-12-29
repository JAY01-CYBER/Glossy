package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.DynamicThemeKey
import com.jay.glossy.constants.ListenTogetherUsernameKey
import com.jay.glossy.constants.PureBlackKey
import com.jay.glossy.constants.ReduceMotionKey
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.settings_appearance
import glossy.shared.generated.resources.settings_dark_auto
import glossy.shared.generated.resources.settings_dark_mode
import glossy.shared.generated.resources.settings_dark_off
import glossy.shared.generated.resources.settings_dark_on
import glossy.shared.generated.resources.settings_dynamic_theme
import glossy.shared.generated.resources.settings_playback
import glossy.shared.generated.resources.settings_profile
import glossy.shared.generated.resources.settings_pure_black
import glossy.shared.generated.resources.settings_reduce_motion
import glossy.shared.generated.resources.settings_saved_hint
import glossy.shared.generated.resources.settings_title
import glossy.shared.generated.resources.settings_username
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsTab() {
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, false)
    val (dynamicTheme, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, true)
    val (reduceMotion, onReduceMotionChange) = rememberPreference(ReduceMotionKey, false)
    val (username, onUsernameChange) = rememberPreference(ListenTogetherUsernameKey, "")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )

        SettingsCard(title = stringResource(Res.string.settings_appearance)) {
            Text(
                text = stringResource(Res.string.settings_dark_mode),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DarkModeButton(
                    label = stringResource(Res.string.settings_dark_auto),
                    selected = darkMode == DarkMode.AUTO,
                    onClick = { onDarkModeChange(DarkMode.AUTO) },
                    modifier = Modifier.weight(1f),
                )
                DarkModeButton(
                    label = stringResource(Res.string.settings_dark_on),
                    selected = darkMode == DarkMode.ON,
                    onClick = { onDarkModeChange(DarkMode.ON) },
                    modifier = Modifier.weight(1f),
                )
                DarkModeButton(
                    label = stringResource(Res.string.settings_dark_off),
                    selected = darkMode == DarkMode.OFF,
                    onClick = { onDarkModeChange(DarkMode.OFF) },
                    modifier = Modifier.weight(1f),
                )
            }
            SwitchRow(
                label = stringResource(Res.string.settings_pure_black),
                checked = pureBlack,
                onCheckedChange = onPureBlackChange,
            )
        }

        SettingsCard(title = stringResource(Res.string.settings_playback)) {
            SwitchRow(
                label = stringResource(Res.string.settings_dynamic_theme),
                checked = dynamicTheme,
                onCheckedChange = onDynamicThemeChange,
            )
            SwitchRow(
                label = stringResource(Res.string.settings_reduce_motion),
                checked = reduceMotion,
                onCheckedChange = onReduceMotionChange,
            )
        }

        SettingsCard(title = stringResource(Res.string.settings_profile)) {
            OutlinedTextField(
                value = username,
                onValueChange = onUsernameChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(Res.string.settings_username)) },
            )
        }

        Text(
            text = stringResource(Res.string.settings_saved_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun DarkModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Button(
            onClick = onClick,
            modifier = modifier,
        ) {
            Text(label)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
        ) {
            Text(label)
        }
    }
}
