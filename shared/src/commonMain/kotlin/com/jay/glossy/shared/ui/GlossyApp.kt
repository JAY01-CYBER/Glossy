package com.jay.glossy.shared.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.PureBlackKey
import com.jay.glossy.playback.PlaybackController
import com.jay.glossy.playback.PortablePlaybackController
import com.jay.glossy.shared.ui.screens.HomeTab
import com.jay.glossy.shared.ui.screens.PlayerTab
import com.jay.glossy.shared.ui.screens.SettingsTab
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.ui.theme.GlossyColors
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.LocalGlossyColors
import com.jay.glossy.ui.theme.glossTypography
import com.jay.glossy.ui.theme.glossyDarkColorScheme
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.favorite
import glossy.shared.generated.resources.nav_home
import glossy.shared.generated.resources.nav_player
import glossy.shared.generated.resources.nav_settings
import glossy.shared.generated.resources.play
import glossy.shared.generated.resources.settings_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

enum class SharedTab {
    HOME,
    PLAYER,
    SETTINGS,
}

@Composable
fun GlossyApp(playbackController: PlaybackController? = null) {
    val controller = playbackController ?: remember { PortablePlaybackController() }
    val (darkMode) = rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val (pureBlack) = rememberPreference(PureBlackKey, defaultValue = false)
    val systemDark = isSystemInDarkTheme()
    val useDark =
        when (darkMode) {
            DarkMode.ON -> true
            DarkMode.OFF -> false
            DarkMode.AUTO -> systemDark
        }
    val colors =
        when {
            !useDark -> GlossyColors.Light
            pureBlack -> GlossyColors.PureBlack
            else -> GlossyColors.Figma
        }

    CompositionLocalProvider(LocalGlossyColors provides colors) {
        MaterialTheme(
            colorScheme = glossyDarkColorScheme(colors),
            typography = glossTypography(Typography()),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = GlossyPalette.Page,
            ) {
                var tab by remember { mutableStateOf(SharedTab.HOME) }
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val wideLayout = maxWidth >= 720.dp
                    if (wideLayout) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail {
                                SharedNavigationItems(
                                    selected = tab,
                                    onSelect = { tab = it },
                                    item = { selected, onSelect, current ->
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = onSelect,
                                            icon = { TabIcon(current) },
                                            label = { Text(TabLabel(current)) },
                                        )
                                    },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) {
                                SharedTabContent(tab = tab, controller = controller)
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                SharedTabContent(tab = tab, controller = controller)
                            }
                            NavigationBar {
                                SharedNavigationItems(
                                    selected = tab,
                                    onSelect = { tab = it },
                                    item = { selected, onSelect, current ->
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = onSelect,
                                            icon = { TabIcon(current) },
                                            label = { Text(TabLabel(current)) },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SharedNavigationItems(
    selected: SharedTab,
    onSelect: (SharedTab) -> Unit,
    item: @Composable (Boolean, () -> Unit, SharedTab) -> T,
) {
    SharedTab.entries.forEach { current ->
        item(selected == current, { onSelect(current) }, current)
    }
}

@Composable
private fun TabIcon(tab: SharedTab) {
    val icon =
        when (tab) {
            SharedTab.HOME -> Res.drawable.favorite
            SharedTab.PLAYER -> Res.drawable.play
            SharedTab.SETTINGS -> Res.drawable.favorite
        }
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
    )
}

@Composable
private fun TabLabel(tab: SharedTab): String =
    when (tab) {
        SharedTab.HOME -> stringResource(Res.string.nav_home)
        SharedTab.PLAYER -> stringResource(Res.string.nav_player)
        SharedTab.SETTINGS -> stringResource(Res.string.settings_title)
    }

@Composable
private fun SharedTabContent(
    tab: SharedTab,
    controller: PlaybackController,
) {
    when (tab) {
        SharedTab.HOME -> HomeTab(controller)
        SharedTab.PLAYER -> PlayerTab(controller)
        SharedTab.SETTINGS -> SettingsTab()
    }
}
