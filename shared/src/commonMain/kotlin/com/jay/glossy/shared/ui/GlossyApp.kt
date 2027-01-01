package com.jay.glossy.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jay.glossy.constants.DarkModeKey
import com.jay.glossy.constants.DynamicThemeKey
import com.jay.glossy.constants.PureBlackKey
import com.jay.glossy.constants.ReduceMotionKey
import com.jay.glossy.constants.SelectedThemeColorKey
import com.jay.glossy.playback.PlaybackController
import com.jay.glossy.playback.PortablePlaybackController
import com.jay.glossy.shared.ui.components.lyrics.NavigationBackHandler
import com.jay.glossy.shared.ui.components.lyrics.isDesktop
import com.jay.glossy.shared.ui.screens.GlossyDetailScreen
import com.jay.glossy.shared.ui.screens.HomeTab
import com.jay.glossy.shared.ui.screens.LibraryTab
import com.jay.glossy.shared.ui.screens.PlayerTab
import com.jay.glossy.shared.ui.screens.SearchTab
import com.jay.glossy.shared.ui.screens.SettingsTab
import com.jay.glossy.ui.screens.settings.DarkMode
import com.jay.glossy.ui.component.navFluidWash
import com.jay.glossy.ui.component.rememberNavFluid
import com.jay.glossy.ui.theme.GlossyColors
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.GlossyShapes
import com.jay.glossy.ui.theme.LocalGlossyColors
import com.jay.glossy.ui.theme.glossTypography
import com.jay.glossy.ui.theme.glossyDarkColorScheme
import com.jay.glossy.ui.theme.glossyLightColorScheme
import com.jay.glossy.ui.theme.glossyOnSwatchFor
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import glossy.shared.generated.resources.Res
import glossy.shared.generated.resources.home_filled
import glossy.shared.generated.resources.library_music
import glossy.shared.generated.resources.nav_home
import glossy.shared.generated.resources.nav_library
import glossy.shared.generated.resources.nav_player
import glossy.shared.generated.resources.nav_search
import glossy.shared.generated.resources.nav_settings
import glossy.shared.generated.resources.pause
import glossy.shared.generated.resources.play
import glossy.shared.generated.resources.player_next
import glossy.shared.generated.resources.player_pause
import glossy.shared.generated.resources.player_play
import glossy.shared.generated.resources.search
import glossy.shared.generated.resources.settings
import glossy.shared.generated.resources.skip_next
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

enum class SharedTab {
    HOME,
    SEARCH,
    LIBRARY,
    SETTINGS,
}

private data class SharedTabSpec(
    val tab: SharedTab,
    val label: StringResource,
    val icon: DrawableResource,
)

private sealed interface SharedPage {
    data object Tabs : SharedPage

    data class Detail(val request: DetailRequest, val title: String) : SharedPage

    data object Player : SharedPage
}

/**
 * Shared Glossy app used by desktop and iOS. Every screen is backed by the
 * shared InnerTube engine, lyrics engine, playback controller and DataStore.
 */
@Composable
fun GlossyApp(playbackController: PlaybackController? = null) {
    val controller = remember { SharedGlossyController(playbackController ?: PortablePlaybackController()) }
    DisposableEffect(controller) {
        onDispose { controller.close() }
    }
    LaunchedEffect(controller) {
        controller.start()
    }

    val (darkMode) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack) = rememberPreference(PureBlackKey, false)
    val (dynamicTheme) = rememberPreference(DynamicThemeKey, true)
    val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, DefaultAccentArgb)
    val (reduceMotion) = rememberPreference(ReduceMotionKey, false)
    val systemDark = isSystemInDarkTheme()
    val useDark =
        when (darkMode) {
            DarkMode.ON -> true
            DarkMode.OFF -> false
            DarkMode.AUTO -> systemDark
        }
    val baseColors =
        when {
            !useDark -> GlossyColors.Light
            pureBlack -> GlossyColors.PureBlack
            else -> GlossyColors.Figma
        }
    val accent = Color(selectedThemeColorInt)
    val colors =
        if (dynamicTheme) {
            baseColors.copy(
                accent = accent,
                onAccent = glossyOnSwatchFor(accent),
                accentSoft = accent.copy(alpha = 0.24f),
                onHeaderBand = accent,
            )
        } else {
            baseColors
        }

    CompositionLocalProvider(LocalGlossyColors provides colors) {
        MaterialTheme(
            colorScheme = if (useDark) glossyDarkColorScheme(colors) else glossyLightColorScheme(colors),
            typography = glossTypography(Typography()),
            shapes = GlossyShapes,
        ) {
            val pageColor = GlossyPalette.Page
            val washColor = GlossyPalette.Accent
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = pageColor,
            ) {
                // Soft accent wash at the top of the window, the same ambience
                // the Android home header paints over its page.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(washColor.copy(alpha = 0.12f), pageColor, pageColor),
                                startY = 0f,
                                endY = 520f,
                            ),
                        ),
                ) {
                var tab by remember { mutableStateOf(SharedTab.HOME) }
                val pages = remember { mutableStateListOf<SharedPage>(SharedPage.Tabs) }
                val page = pages.last()

                val tabSpecs =
                    listOf(
                        SharedTabSpec(SharedTab.HOME, Res.string.nav_home, Res.drawable.home_filled),
                        SharedTabSpec(SharedTab.SEARCH, Res.string.nav_search, Res.drawable.search),
                        SharedTabSpec(SharedTab.LIBRARY, Res.string.nav_library, Res.drawable.library_music),
                        SharedTabSpec(SharedTab.SETTINGS, Res.string.nav_settings, Res.drawable.settings),
                    )

                val selectTab: (SharedTab) -> Unit = { newTab ->
                    tab = newTab
                    while (pages.size > 1) {
                        pages.removeAt(pages.lastIndex)
                    }
                }
                val popPage: () -> Unit = {
                    if (pages.size > 1) {
                        pages.removeAt(pages.lastIndex)
                    }
                }
                val openPlayer: () -> Unit = {
                    if (page != SharedPage.Player) pages.add(SharedPage.Player)
                }
                val openItem: (GlossyItem) -> Unit = { item ->
                    when (item.kind) {
                        GlossyItemKind.SONG -> controller.play(item)
                        else ->
                            item.toDetailRequest()?.let { request ->
                                pages.add(SharedPage.Detail(request, item.title))
                            }
                    }
                }

                if (!isDesktop) {
                    NavigationBackHandler(enabled = pages.size > 1 || tab != SharedTab.HOME) {
                        if (pages.size > 1) {
                            pages.removeAt(pages.lastIndex)
                        } else {
                            tab = SharedTab.HOME
                        }
                    }
                }

                LaunchedEffect(page) {
                    if (page is SharedPage.Detail) {
                        controller.openDetail(page.request)
                    }
                }

                if (page == SharedPage.Player) {
                    PlayerTab(controller = controller, onBack = popPage)
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val wideLayout = maxWidth >= 720.dp
                        if (wideLayout) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                NavigationRail(containerColor = GlossyPalette.Page) {
                                    tabSpecs.forEach { spec ->
                                        NavigationRailItem(
                                            selected = tab == spec.tab,
                                            onClick = { selectTab(spec.tab) },
                                            icon = {
                                                Icon(
                                                    painter = painterResource(spec.icon),
                                                    contentDescription = null,
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(spec.label),
                                                    maxLines = 1,
                                                )
                                            },
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    ) {
                                        PageContent(
                                            page = page,
                                            tab = tab,
                                            controller = controller,
                                            onOpenItem = openItem,
                                            onBack = popPage,
                                        )
                                    }
                                    MiniPlayerBar(
                                        controller = controller,
                                        onOpenPlayer = openPlayer,
                                    )
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                ) {
                                    PageContent(
                                        page = page,
                                        tab = tab,
                                        controller = controller,
                                        onOpenItem = openItem,
                                        onBack = popPage,
                                    )
                                }
                                MiniPlayerBar(
                                    controller = controller,
                                    onOpenPlayer = openPlayer,
                                )
                                GlossyFloatingNavBar(
                                    tabs = tabSpecs,
                                    selected = tab,
                                    motionEnabled = !reduceMotion,
                                    onSelect = selectTab,
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun PageContent(
    page: SharedPage,
    tab: SharedTab,
    controller: SharedGlossyController,
    onOpenItem: (GlossyItem) -> Unit,
    onBack: () -> Unit,
) {
    when (page) {
        SharedPage.Tabs ->
            when (tab) {
                SharedTab.HOME -> HomeTab(controller = controller, onOpenItem = onOpenItem)
                SharedTab.SEARCH -> SearchTab(controller = controller, onOpenItem = onOpenItem)
                SharedTab.LIBRARY -> LibraryTab(controller = controller, onOpenItem = onOpenItem)
                SharedTab.SETTINGS -> SettingsTab(controller = controller)
            }

        is SharedPage.Detail ->
            GlossyDetailScreen(
                controller = controller,
                onBack = onBack,
                onOpenItem = onOpenItem,
            )

        SharedPage.Player -> Unit
    }
}

@Composable
private fun MiniPlayerBar(
    controller: SharedGlossyController,
    onOpenPlayer: () -> Unit,
) {
    val snapshot by controller.playback.snapshot.collectAsState()
    val current = snapshot.current ?: return
    val progress =
        if (snapshot.durationMs > 0L) {
            (snapshot.positionMs.toFloat() / snapshot.durationMs).coerceIn(0f, 1f)
        } else {
            0f
        }
    val shape = RoundedCornerShape(GlossyDimens.CornerMiniPlayer)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(shape)
            .background(GlossyPalette.MiniBar)
            .border(1.dp, GlossyPalette.Border, shape)
            .clickable(onClick = onOpenPlayer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlossyCover(
                artworkUrl = current.artworkUrl,
                seed = current.id,
                modifier = Modifier.size(42.dp),
                corner = 10.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = GlossyPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current.artist.isNotBlank()) {
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = GlossyPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlossyIconButton(
                icon = if (snapshot.isPlaying) Res.drawable.pause else Res.drawable.play,
                contentDescription = stringResource(
                    if (snapshot.isPlaying) Res.string.player_pause else Res.string.player_play,
                ),
                onClick = { controller.playback.togglePlayPause() },
            )
            GlossyIconButton(
                icon = Res.drawable.skip_next,
                contentDescription = stringResource(Res.string.player_next),
                onClick = { controller.playback.skipToNext() },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(GlossyPalette.Chip),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(GlossyPalette.Accent),
            )
        }
    }
}

/**
 * Android-style floating navigation pill: a rounded glass bar with the fluid
 * accent wash, the selected tab sitting on an accent-tinted pill inside it.
 */
@Composable
private fun GlossyFloatingNavBar(
    tabs: List<SharedTabSpec>,
    selected: SharedTab,
    motionEnabled: Boolean,
    onSelect: (SharedTab) -> Unit,
) {
    val fluid = rememberNavFluid(enabled = motionEnabled)
    val shape = RoundedCornerShape(GlossyDimens.CornerPill)
    val accent = GlossyPalette.Accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            .height(64.dp)
            .clip(shape)
            .navFluidWash(
                base = GlossyPalette.MiniBar,
                rose = accent,
                violet = accent.copy(alpha = 0.65f),
                shade = GlossyPalette.Page,
                fluid = fluid,
            )
            .border(1.dp, GlossyPalette.Border, shape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { spec ->
            val active = selected == spec.tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (active) accent.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(spec.tab) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(spec.icon),
                    contentDescription = null,
                    tint = if (active) accent else GlossyPalette.TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(spec.label),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) accent else GlossyPalette.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
