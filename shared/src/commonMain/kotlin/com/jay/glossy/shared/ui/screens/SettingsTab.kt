package com.jay.glossy.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.constants.ContentCountryKey
import com.jay.glossy.constants.ContentLanguageKey
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.DynamicThemeKey
import com.jay.glossy.constants.ListenTogetherUsernameKey
import com.jay.glossy.constants.PureBlackKey
import com.jay.glossy.constants.ReduceMotionKey
import com.jay.glossy.constants.SelectedThemeColorKey
import com.jay.glossy.shared.SharedPlatform
import com.jay.glossy.shared.ui.DefaultAccentArgb
import com.jay.glossy.shared.ui.GlossyTopBar
import com.jay.glossy.shared.ui.SharedGlossyController
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.settings_about
import glossy.shared.generated.resources.settings_about_text
import glossy.shared.generated.resources.settings_accent_color
import glossy.shared.generated.resources.settings_appearance
import glossy.shared.generated.resources.settings_apply
import glossy.shared.generated.resources.settings_content
import glossy.shared.generated.resources.settings_content_hint
import glossy.shared.generated.resources.settings_country
import glossy.shared.generated.resources.settings_dark_auto
import glossy.shared.generated.resources.settings_dark_mode
import glossy.shared.generated.resources.settings_dark_off
import glossy.shared.generated.resources.settings_dark_on
import glossy.shared.generated.resources.settings_dynamic_theme
import glossy.shared.generated.resources.settings_language
import glossy.shared.generated.resources.settings_platform
import glossy.shared.generated.resources.settings_playback
import glossy.shared.generated.resources.settings_profile
import glossy.shared.generated.resources.settings_pure_black
import glossy.shared.generated.resources.settings_reduce_motion
import glossy.shared.generated.resources.settings_saved_hint
import glossy.shared.generated.resources.settings_title
import glossy.shared.generated.resources.settings_username
import org.jetbrains.compose.resources.stringResource

private val AccentPresets =
    listOf(
        0xFFEDB8C3.toInt(),
        0xFF6C9BF5.toInt(),
        0xFF1D9E75.toInt(),
        0xFFB79CFF.toInt(),
        0xFFE5B567.toInt(),
    )

@Composable
fun SettingsTab(controller: SharedGlossyController) {
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, false)
    val (dynamicTheme, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, true)
    val (reduceMotion, onReduceMotionChange) = rememberPreference(ReduceMotionKey, false)
    val (username, onUsernameChange) = rememberPreference(ListenTogetherUsernameKey, "")
    val (selectedAccent, onSelectedAccentChange) =
        rememberPreference(SelectedThemeColorKey, DefaultAccentArgb)
    val (storedLanguage, _) = rememberPreference(ContentLanguageKey, "en")
    val (storedCountry, _) = rememberPreference(ContentCountryKey, "US")
    var language by remember { mutableStateOf(storedLanguage) }
    var country by remember { mutableStateOf(storedCountry) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            GlossyTopBar(title = stringResource(Res.string.settings_title))
        }
        item {
            SettingsCard(
                title = stringResource(Res.string.settings_appearance),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(Res.string.settings_dark_mode),
                    style = MaterialTheme.typography.titleSmall,
                    color = GlossyPalette.TextPrimary,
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
                SwitchRow(
                    label = stringResource(Res.string.settings_dynamic_theme),
                    checked = dynamicTheme,
                    onCheckedChange = onDynamicThemeChange,
                )
                Text(
                    text = stringResource(Res.string.settings_accent_color),
                    style = MaterialTheme.typography.titleSmall,
                    color = GlossyPalette.TextPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentPresets.forEach { argb ->
                        val color = Color(argb)
                        val selected = selectedAccent == argb
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, GlossyPalette.TextPrimary, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onSelectedAccentChange(argb) },
                        )
                    }
                }
                SwitchRow(
                    label = stringResource(Res.string.settings_reduce_motion),
                    checked = reduceMotion,
                    onCheckedChange = onReduceMotionChange,
                )
            }
        }
        item {
            SettingsCard(
                title = stringResource(Res.string.settings_content),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = language,
                    onValueChange = { language = it.take(8) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.settings_language)) },
                )
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it.take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.settings_country)) },
                )
                Button(
                    onClick = {
                        controller.applyContentLocale(
                            language.trim().lowercase().ifBlank { "en" },
                            country.trim().uppercase().ifBlank { "US" },
                        )
                    },
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(stringResource(Res.string.settings_apply))
                }
                Text(
                    text = stringResource(Res.string.settings_content_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlossyPalette.TextSecondary,
                )
            }
        }
        item {
            SettingsCard(
                title = stringResource(Res.string.settings_profile),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = onUsernameChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.settings_username)) },
                )
            }
        }
        item {
            SettingsCard(
                title = stringResource(Res.string.settings_about),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(Res.string.settings_platform),
                    style = MaterialTheme.typography.labelLarge,
                    color = GlossyPalette.TextSecondary,
                )
                Text(
                    text = SharedPlatform.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = GlossyPalette.TextPrimary,
                )
                Text(
                    text = stringResource(Res.string.settings_about_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlossyPalette.TextSecondary,
                )
            }
        }
        item {
            Text(
                text = stringResource(Res.string.settings_saved_hint),
                style = MaterialTheme.typography.bodySmall,
                color = GlossyPalette.TextSecondary,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = GlossyPalette.Row,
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
                fontWeight = FontWeight.SemiBold,
                color = GlossyPalette.Accent,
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
            color = GlossyPalette.TextPrimary,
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
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text(label, maxLines = 1)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text(label, maxLines = 1)
        }
    }
}
