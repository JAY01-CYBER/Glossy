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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.DynamicThemeKey
import com.jay.glossy.constants.PureBlackKey
import com.jay.glossy.constants.ReduceMotionKey
import com.jay.glossy.playback.PlaybackController
import com.jay.glossy.shared.SharedPlatform
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.glossy_app_name
import glossy.shared.generated.resources.home_platform
import glossy.shared.generated.resources.home_playback_summary
import glossy.shared.generated.resources.home_settings_summary
import glossy.shared.generated.resources.home_subtitle
import glossy.shared.generated.resources.nav_player
import glossy.shared.generated.resources.player_empty
import glossy.shared.generated.resources.settings_dark_mode
import glossy.shared.generated.resources.settings_dynamic_theme
import glossy.shared.generated.resources.settings_pure_black
import glossy.shared.generated.resources.settings_reduce_motion
import glossy.shared.generated.resources.settings_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeTab(controller: PlaybackController) {
    val snapshot by controller.snapshot.collectAsState()
    val (darkMode) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack) = rememberPreference(PureBlackKey, false)
    val (dynamicTheme) = rememberPreference(DynamicThemeKey, true)
    val (reduceMotion) = rememberPreference(ReduceMotionKey, false)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.glossy_app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(Res.string.home_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HomeCard(title = stringResource(Res.string.home_platform)) {
            Text(
                text = SharedPlatform.name,
                style = MaterialTheme.typography.titleMedium,
            )
        }

        HomeCard(title = stringResource(Res.string.nav_player)) {
            Text(
                text = snapshot.current?.title ?: stringResource(Res.string.player_empty),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(Res.string.home_playback_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HomeCard(title = stringResource(Res.string.settings_title)) {
            HomeSettingLine(stringResource(Res.string.settings_dark_mode), darkMode.name)
            HomeSettingLine(stringResource(Res.string.settings_pure_black), pureBlack.toString())
            HomeSettingLine(stringResource(Res.string.settings_dynamic_theme), dynamicTheme.toString())
            HomeSettingLine(stringResource(Res.string.settings_reduce_motion), reduceMotion.toString())
            Text(
                text = stringResource(Res.string.home_settings_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HomeCard(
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
private fun HomeSettingLine(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
