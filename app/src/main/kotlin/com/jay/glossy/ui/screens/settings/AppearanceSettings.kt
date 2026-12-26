/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import com.jay.glossy.R

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.constants.CanvasCornerSizeKey
import com.jay.glossy.constants.CanvasStyle
import com.jay.glossy.constants.CanvasStyleKey
import com.jay.glossy.constants.CustomGreetingAnimationNameKey
import com.jay.glossy.constants.CustomGreetingAnimationPathKey
import com.jay.glossy.constants.DefaultCanvasCornerSize
import com.jay.glossy.constants.MaxCanvasCornerSize
import com.jay.glossy.constants.MinCanvasCornerSize
import com.jay.glossy.constants.BackgroundBlurEnabledKey
import com.jay.glossy.constants.BackgroundBlurStrengthKey
import com.jay.glossy.constants.CanvasOnMobileDataKey
import com.jay.glossy.constants.CanvasPreloadKey
import com.jay.glossy.constants.CanvasThumbnailAnimationKey
import com.jay.glossy.constants.SpotlightCanvasKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.jay.glossy.constants.ChipSortTypeKey
import com.jay.glossy.constants.CropAlbumArtKey
import com.jay.glossy.constants.DefaultOpenTabKey
import com.jay.glossy.constants.DensityScale
import com.jay.glossy.constants.DensityScaleKey
import com.jay.glossy.constants.DynamicThemeKey
import com.jay.glossy.constants.AppIconKey
import com.jay.glossy.constants.DefaultGreetingAnimationOpacity
import com.jay.glossy.constants.GreetingAnimation
import com.jay.glossy.constants.GreetingAnimationKey
import com.jay.glossy.constants.GreetingAnimationOpacityKey
import com.jay.glossy.constants.EnableHighRefreshRateKey
import com.jay.glossy.constants.EnableLandscapeScalingKey
import com.jay.glossy.constants.ExperimentalLyricsKey
import com.jay.glossy.constants.GridItemSize
import com.jay.glossy.constants.GridItemsSizeKey
import com.jay.glossy.constants.HidePlayerThumbnailKey
import com.jay.glossy.constants.ReduceMotionKey
import com.jay.glossy.constants.HideStatusBarOnFullscreenKey
import com.jay.glossy.constants.LibraryFilter
import com.jay.glossy.constants.LiquidGlassEnabledKey
import com.jay.glossy.constants.ListenTogetherInTopBarKey
import com.jay.glossy.constants.LyricsAnimationStyle
import com.jay.glossy.constants.LyricsAnimationStyleKey
import com.jay.glossy.constants.LyricsClickKey
import com.jay.glossy.constants.LyricsGlowEffectKey
import com.jay.glossy.constants.LyricsLineSpacingKey
import com.jay.glossy.constants.LyricsScrollKey
import com.jay.glossy.constants.LyricsTextPositionKey
import com.jay.glossy.constants.LyricsTextSizeDefault
import com.jay.glossy.constants.LyricsTextSizeKey
import com.jay.glossy.constants.MiniPlayerBackgroundStyle
import com.jay.glossy.constants.MiniPlayerBackgroundStyleKey
import com.jay.glossy.constants.MiniPlayerPlayingAnimation
import com.jay.glossy.constants.MiniPlayerPlayingAnimationKey
import com.jay.glossy.constants.CustomFontNameKey
import com.jay.glossy.constants.MiniPlayerStyle
import com.jay.glossy.constants.MiniLyricsStyle
import com.jay.glossy.constants.MiniLyricsStyleKey
import com.jay.glossy.constants.MiniLyricsAnimationStyle
import com.jay.glossy.constants.MiniLyricsAnimationStyleKey
import com.jay.glossy.constants.MiniPlayerStyleKey
import com.jay.glossy.constants.PlayerBackgroundStyle
import com.jay.glossy.constants.PlayerBackgroundStyleKey
import com.jay.glossy.constants.PlayerButtonsStyle
import com.jay.glossy.constants.PlayerButtonsStyleKey
import com.jay.glossy.constants.PureBlackMiniPlayerKey
import com.jay.glossy.constants.RespectAgentPositioningKey
import com.jay.glossy.constants.SelectedThemeColorKey
import com.jay.glossy.constants.ShowCachedPlaylistKey
import com.jay.glossy.constants.ShowDownloadedPlaylistKey
import com.jay.glossy.constants.ShowLikedPlaylistKey
import com.jay.glossy.constants.ShowTopPlaylistKey
import com.jay.glossy.constants.ShowUploadedPlaylistKey
import com.jay.glossy.constants.SliderStyle
import com.jay.glossy.constants.SliderStyleKey
import com.jay.glossy.constants.SlimNavBarKey
import com.jay.glossy.constants.SquigglySliderKey
import com.jay.glossy.constants.SwipeSensitivityKey
import com.jay.glossy.constants.SwipeThumbnailKey
import com.jay.glossy.constants.ThumbnailShadowKey
import com.jay.glossy.constants.SwipeToRemoveSongKey
import com.jay.glossy.constants.SwipeToSongKey
import com.jay.glossy.constants.UseNewMiniPlayerDesignKey
import com.jay.glossy.constants.QuickPickShape
import com.jay.glossy.constants.QuickPickShapeKey
import com.jay.glossy.constants.QuickPicksStyle
import com.jay.glossy.constants.QuickPicksStyleKey
import com.jay.glossy.constants.ShowFeaturedCarouselKey
import com.jay.glossy.constants.UseFloatingNavBarKey
import com.jay.glossy.constants.AppFont
import com.jay.glossy.constants.SelectedFontKey
import com.jay.glossy.ui.component.DefaultDialog
import com.jay.glossy.ui.component.EnumDialog
import com.jay.glossy.ui.component.IconButton
import com.jay.glossy.ui.component.Material3SettingsGroup
import com.jay.glossy.ui.component.Material3SettingsItem
import com.jay.glossy.ui.component.NowPlayingAnimationPreview
import com.jay.glossy.ui.component.PlayerSliderTrack
import com.jay.glossy.ui.component.SquigglySlider
import com.jay.glossy.ui.component.WavySlider
import com.jay.glossy.ui.component.rememberDefaultReduceMotion
import com.jay.glossy.ui.player.CanvasDiagnostics
import com.jay.glossy.ui.player.CanvasUrlHealth
import com.jay.glossy.ui.theme.DefaultThemeColor
import com.jay.glossy.ui.theme.PlayerSliderColors
import com.jay.glossy.ui.utils.backToMain
import com.jay.glossy.utils.AppIcon
import com.jay.glossy.utils.IconUtils
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppearanceSettings(
    navController: NavController,
    activity: Activity,
    snackbarHostState: SnackbarHostState,
) {
    val (dynamicTheme, onDynamicThemeChange) =
        rememberPreference(
            DynamicThemeKey,
            defaultValue = true,
        )
    // The launcher icon is a component switch, not a theme value: the choice is
    // stored so the picker can show what is selected, but the icon itself is
    // applied to the package manager and only takes hold after a restart.
    val (appIcon, onAppIconChange) = rememberEnumPreference(
        AppIconKey,
        defaultValue = AppIcon.CLASSIC,
    )
    val iconContext = LocalContext.current
    val iconScope = rememberCoroutineScope()
    var showAppIconDialog by rememberSaveable { mutableStateOf(false) }

    // Which clip loops behind the home greeting card. Kept here rather than in
    // Home so the choice can be made while looking at its own description.
    val (greetingAnimation, onGreetingAnimationChange) = rememberEnumPreference(
        GreetingAnimationKey,
        defaultValue = GreetingAnimation.OFF,
    )
    // Custom greeting animation path and name
    val (customGreetingAnimationPath, onCustomGreetingAnimationPathChange) =
        rememberPreference(
            CustomGreetingAnimationPathKey,
            defaultValue = "",
        )
    val (customGreetingAnimationName, onCustomGreetingAnimationNameChange) =
        rememberPreference(
            CustomGreetingAnimationNameKey,
            defaultValue = "",
        )
    // How strongly the chosen clip shows through the card's wash. Sits beside
    // the clip picker because the two are one decision: which loop, and how
    // loud it is behind the greeting.
    val (greetingOpacity, onGreetingOpacityChange) =
        rememberPreference(
            GreetingAnimationOpacityKey,
            defaultValue = DefaultGreetingAnimationOpacity,
        )
    var showGreetingAnimationDialog by rememberSaveable { mutableStateOf(false) }

    // Import custom greeting animation
    val scope = rememberCoroutineScope()
    val importGreetingAnimation =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                when (val result = withContext(Dispatchers.IO) { copyGreetingAnimation(activity, uri) }) {
                    is GreetingAnimationImport.Imported -> {
                        onCustomGreetingAnimationPathChange(result.path)
                        onCustomGreetingAnimationNameChange(result.name)
                        // Importing is the whole intent of the import tap, so the new
                        // clip becomes the chosen one instead of waiting for a second
                        // tap on its own row.
                        onGreetingAnimationChange(GreetingAnimation.CUSTOM)
                    }
                    GreetingAnimationImport.Unsupported ->
                        Toast.makeText(activity, R.string.greeting_animation_import_unsupported, Toast.LENGTH_LONG).show()
                    GreetingAnimationImport.TooLarge ->
                        Toast.makeText(activity, R.string.greeting_animation_import_too_large, Toast.LENGTH_LONG).show()
                    GreetingAnimationImport.Failed ->
                        Toast.makeText(activity, R.string.greeting_animation_import_failed, Toast.LENGTH_LONG).show()
                }
            }
        }

    val (enableHighRefreshRate, onEnableHighRefreshRateChange) =
        rememberPreference(
            EnableHighRefreshRateKey,
            defaultValue = true,
        )
    val (enableLandscapeScaling, onEnableLandscapeScalingChange) =
        rememberPreference(
            EnableLandscapeScalingKey,
            defaultValue = false,
        )
    val (selectedThemeColorInt) =
        rememberPreference(
            SelectedThemeColorKey,
            defaultValue = DefaultThemeColor.toArgb(),
        )
    val isUsingCustomColor = selectedThemeColorInt != DefaultThemeColor.toArgb()

    val (selectedFontValue) = rememberPreference(SelectedFontKey, defaultValue = AppFont.SYSTEM.value)
    val currentFont = AppFont.fromValue(selectedFontValue)
    // Named here for the imported font only: it is the one choice whose label is
    // whatever the listener brought with them, not a typeface Glossy named.
    val (customFontName) = rememberPreference(CustomFontNameKey, defaultValue = "")

    // Ambient motion. Low-RAM phones start with this already on, which is what
    // "support in low end devices" means here — nobody has to hunt for it.
    val (reduceMotion, onReduceMotionChange) = rememberPreference(
        ReduceMotionKey,
        defaultValue = rememberDefaultReduceMotion(),
    )

    val (playerStyle, onPlayerStyleChange) = rememberEnumPreference(
        com.jay.glossy.constants.PlayerStyleKey, 
        defaultValue = com.jay.glossy.constants.PlayerStyle.MODERN
    )
    var showPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }

    val (miniPlayerBackground, onMiniPlayerBackgroundChange) =
        rememberEnumPreference(
            MiniPlayerBackgroundStyleKey,
            defaultValue = MiniPlayerBackgroundStyle.DEFAULT,
        )

    val availableMiniPlayerBackgroundStyles =
        MiniPlayerBackgroundStyle.entries.filter {
            it != MiniPlayerBackgroundStyle.BLUR || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        }

    var showMiniPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }

    val (miniPlayerStyle, onMiniPlayerStyleChange) = rememberEnumPreference(
        MiniPlayerStyleKey,
        defaultValue = MiniPlayerStyle.MODERN
    )
    var showMiniPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }

    val (miniPlayerPlayingAnimation, onMiniPlayerPlayingAnimationChange) =
        rememberEnumPreference(
            MiniPlayerPlayingAnimationKey,
            defaultValue = MiniPlayerPlayingAnimation.BARS,
        )
    var showMiniPlayerPlayingAnimationDialog by rememberSaveable { mutableStateOf(false) }
        
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) =
        rememberPreference(
            HidePlayerThumbnailKey,
            defaultValue = false,
        )
    val (cropAlbumArt, onCropAlbumArtChange) =
        rememberPreference(
            CropAlbumArtKey,
            defaultValue = false,
        )
    val (thumbnailShadow, onThumbnailShadowChange) =
        rememberPreference(
            ThumbnailShadowKey,
            defaultValue = true,
        )
    val (playerBackground, onPlayerBackgroundChange) =
        rememberEnumPreference(
            PlayerBackgroundStyleKey,
            defaultValue = PlayerBackgroundStyle.DEFAULT,
        )

    // NEW PREFERENCE STATE FOR CANVAS
    val (canvasThumbnailAnimation, onCanvasThumbnailAnimationChange) =
        rememberPreference(
            CanvasThumbnailAnimationKey,
            defaultValue = false, // DEFAULT OFF RAKHA HAI MANGI HUI TAZA
        )

    // Its own switch, on by default: the Spotlight carousel is a browsing
    // surface, so a user who keeps the full-screen player backdrop off can still
    // have the featured cards moving.
    val (spotlightCanvas, onSpotlightCanvasChange) =
        rememberPreference(
            SpotlightCanvasKey,
            defaultValue = true,
        )

    val (canvasStyle, onCanvasStyleChange) =
        rememberEnumPreference(
            CanvasStyleKey,
            defaultValue = CanvasStyle.ALL,
        )

    // On by default: turning canvases on should give the user canvases, not
    // canvases-only-on-Wi-Fi. The switch is there for anyone who wants to keep
    // the video downloads off their data plan.
    val (canvasOnMobileData, onCanvasOnMobileDataChange) =
        rememberPreference(
            CanvasOnMobileDataKey,
            defaultValue = true,
        )

    // Also on by default. A canvas is a provider lookup plus a download, and
    // doing both only once the card is on screen is what made it arrive late;
    // this is the switch for anyone who would rather spend nothing ahead of
    // time. The metered-connection rule still sits on top of it.
    val (canvasPreload, onCanvasPreloadChange) =
        rememberPreference(
            CanvasPreloadKey,
            defaultValue = true,
        )
    var showCanvasStyleDialog by rememberSaveable { mutableStateOf(false) }

    // What the canvas check has done lately (CanvasVerifier), read here so the
    // row can report it and the dialog can show the detail.
    val canvasLookups by CanvasDiagnostics.lookups.collectAsStateWithLifecycle()
    var showCanvasCheckDialog by rememberSaveable { mutableStateOf(false) }

    // One corner size for every canvas surface. Read back as dp by
    // rememberCanvasCornerSize(), which is what the player and the Featured
    // cards actually use, so the slider never disagrees with what is drawn.
    val (canvasCornerSize, onCanvasCornerSizeChange) =
        rememberPreference(
            CanvasCornerSizeKey,
            defaultValue = DefaultCanvasCornerSize,
        )
    var showCanvasCornerDialog by rememberSaveable { mutableStateOf(false) }

    val (defaultOpenTab, onDefaultOpenTabChange) =
        rememberEnumPreference(
            DefaultOpenTabKey,
            defaultValue = NavigationTab.HOME,
        )
    val (playerButtonsStyle, onPlayerButtonsStyleChange) =
        rememberEnumPreference(
            PlayerButtonsStyleKey,
            defaultValue = PlayerButtonsStyle.DEFAULT,
        )
    val (lyricsPosition, onLyricsPositionChange) =
        rememberEnumPreference(
            LyricsTextPositionKey,
            defaultValue = LyricsPosition.CENTER,
        )
    val (lyricsClick, onLyricsClickChange) = rememberPreference(LyricsClickKey, defaultValue = true)
    val (lyricsScroll, onLyricsScrollChange) =
        rememberPreference(
            LyricsScrollKey,
            defaultValue = true,
        )
    val (hideStatusBarOnFullscreen, onHideStatusBarOnFullscreenChange) =
        rememberPreference(
            HideStatusBarOnFullscreenKey,
            defaultValue = false,
        )
    val (respectAgentPositioning, onRespectAgentPositioningChange) = rememberPreference(RespectAgentPositioningKey, defaultValue = true)
    // Must agree with the default in Lyrics.kt, which reads the same key: off is
    // the original full-screen lyrics, and the experimental view is opt-in.
    val (experimentalLyrics, onExperimentalLyricsChange) = rememberPreference(ExperimentalLyricsKey, defaultValue = false)

    val (lyricsGlowEffect, onLyricsGlowEffectChange) = rememberPreference(LyricsGlowEffectKey, defaultValue = false)
    val (lyricsAnimationStyle, onLyricsAnimationStyleChange) =
        rememberEnumPreference(
            LyricsAnimationStyleKey,
            defaultValue = LyricsAnimationStyle.FADE,
        )
    val (lyricsTextSize, onLyricsTextSizeChange) = rememberPreference(LyricsTextSizeKey, defaultValue = LyricsTextSizeDefault)
    val (lyricsLineSpacing, onLyricsLineSpacingChange) = rememberPreference(LyricsLineSpacingKey, defaultValue = 1.2f)

    val (showFeaturedCarousel, onShowFeaturedCarouselChange) = rememberPreference(ShowFeaturedCarouselKey, defaultValue = true)

    val (backgroundBlurEnabled, onBackgroundBlurEnabledChange) =
        rememberPreference(BackgroundBlurEnabledKey, defaultValue = true)
    val (backgroundBlurStrength, onBackgroundBlurStrengthChange) =
        rememberPreference(BackgroundBlurStrengthKey, defaultValue = 0.6f)
    val (quickPicksStyle, onQuickPicksStyleChange) = rememberEnumPreference(QuickPicksStyleKey, defaultValue = QuickPicksStyle.GRID)
    var showQuickPicksStyleDialog by rememberSaveable { mutableStateOf(false) }

    val (miniLyricsStyle, onMiniLyricsStyleChange) =
        rememberEnumPreference(MiniLyricsStyleKey, defaultValue = MiniLyricsStyle.CLASSIC)
    var showMiniLyricsStyleDialog by rememberSaveable { mutableStateOf(false) }

    val (miniLyricsAnimationStyle, onMiniLyricsAnimationStyleChange) =
        rememberEnumPreference(MiniLyricsAnimationStyleKey, defaultValue = MiniLyricsAnimationStyle.FADE)
    var showMiniLyricsAnimationStyleDialog by rememberSaveable { mutableStateOf(false) }

    val (quickPickShape, onQuickPickShapeChange) =
        rememberEnumPreference(
            QuickPickShapeKey,
            defaultValue = QuickPickShape.DEFAULT,
        )
    var showQuickPickShapeDialog by rememberSaveable { mutableStateOf(false) }

    var showExperimentalLyricsBetaDialog by remember { mutableStateOf(false) }
    var showLyricsAnimationStyleDialog by remember { mutableStateOf(false) }
    var showLyricsTextSizeDialog by remember { mutableStateOf(false) }
    var showLyricsLineSpacingDialog by remember { mutableStateOf(false) }

    val (sliderStyle, onSliderStyleChange) =
        rememberEnumPreference(
            SliderStyleKey,
            defaultValue = SliderStyle.DEFAULT,
        )
    val (squigglySlider, onSquigglySliderChange) =
        rememberPreference(
            SquigglySliderKey,
            defaultValue = false,
        )
    val (swipeThumbnail, onSwipeThumbnailChange) =
        rememberPreference(
            SwipeThumbnailKey,
            defaultValue = true,
        )
    val (swipeSensitivity, onSwipeSensitivityChange) =
        rememberPreference(
            SwipeSensitivityKey,
            defaultValue = 0.73f,
        )
    val (gridItemSize, onGridItemSizeChange) =
        rememberEnumPreference(
            GridItemsSizeKey,
            defaultValue = GridItemSize.SMALL,
        )

    val (slimNav, onSlimNavChange) =
        rememberPreference(
            SlimNavBarKey,
            defaultValue = false,
        )
        
    val (useFloatingNavBar, onUseFloatingNavBarChange) = 
        rememberPreference(
            UseFloatingNavBarKey,
            defaultValue = true,
        )

    val (liquidGlass, onLiquidGlassChange) =
        rememberPreference(
            LiquidGlassEnabledKey,
            defaultValue = false,
        )

    val context = activity as Context
    val sharedPreferences = remember { context.getSharedPreferences("metrolist_settings", Context.MODE_PRIVATE) }
    val prefDensityScale =
        remember(sharedPreferences) {
            sharedPreferences.getFloat("density_scale_factor", 1.0f)
        }
    val (densityScale, setDensityScale) = rememberPreference(DensityScaleKey, defaultValue = prefDensityScale)
    var showRestartDialog by rememberSaveable { mutableStateOf(false) }
    var showDensityScaleDialog by rememberSaveable { mutableStateOf(false) }

    val onDensityScaleChange: (Float) -> Unit = { newScale ->
        setDensityScale(newScale)
        sharedPreferences.edit {
            putFloat("density_scale_factor", newScale)
        }
        showRestartDialog = true
    }

    val (listenTogetherInTopBar, onListenTogetherInTopBarChange) =
        rememberPreference(
            ListenTogetherInTopBarKey,
            defaultValue = true,
        )

    val (swipeToSong, onSwipeToSongChange) =
        rememberPreference(
            SwipeToSongKey,
            defaultValue = false,
        )

    val (swipeToRemoveSong, onSwipeToRemoveSongChange) =
        rememberPreference(
            SwipeToRemoveSongKey,
            defaultValue = false,
        )

    val (showLikedPlaylist, onShowLikedPlaylistChange) =
        rememberPreference(
            ShowLikedPlaylistKey,
            defaultValue = true,
        )
    val (showDownloadedPlaylist, onShowDownloadedPlaylistChange) =
        rememberPreference(
            ShowDownloadedPlaylistKey,
            defaultValue = true,
        )
    val (showTopPlaylist, onShowTopPlaylistChange) =
        rememberPreference(
            ShowTopPlaylistKey,
            defaultValue = true,
        )
    val (showCachedPlaylist, onShowCachedPlaylistChange) =
        rememberPreference(
            ShowCachedPlaylistKey,
            defaultValue = true,
        )
    val (showUploadedPlaylist, onShowUploadedPlaylistChange) =
        rememberPreference(
            ShowUploadedPlaylistKey,
            defaultValue = true,
        )

    val availableBackgroundStyles =
        PlayerBackgroundStyle.entries.filter {
            it != PlayerBackgroundStyle.BLUR || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        }

    val (defaultChip, onDefaultChipChange) =
        rememberEnumPreference(
            key = ChipSortTypeKey,
            defaultValue = LibraryFilter.LIBRARY,
        )

    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerButtonsStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsPositionDialog by rememberSaveable { mutableStateOf(false) }

    if (showCanvasStyleDialog) {
        EnumDialog(
            onDismiss = { showCanvasStyleDialog = false },
            onSelect = {
                onCanvasStyleChange(it)
                com.jay.glossy.ui.player.CanvasResolver.invalidateStyle()
                // A different engine answers differently, so everything the
                // preloader remembered about "this song has no canvas" is now
                // worth retrying.
                com.jay.glossy.ui.player.CanvasPrefetcher.reset()
                showCanvasStyleDialog = false
            },
            title = "Canvas Style",
            current = canvasStyle,
            values = CanvasStyle.entries.toList(),
            valueText = {
                when (it) {
                    CanvasStyle.ALL -> "All Providers (fastest — races all sources)"
                    CanvasStyle.GLOSSY -> "Glossy (Tidal + Apple Music)"
                    CanvasStyle.SPOTIFY -> "Spotify Canvas"
                    CanvasStyle.YOUTUBE -> "YouTube (InnerTube visualizer)"
                }
            },
        )
    }

    if (showCanvasCheckDialog) {
        CanvasCheckDialog(onDismiss = { showCanvasCheckDialog = false })
    }

    if (showPlayerStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerStyleDialog = false },
            onSelect = {
                onPlayerStyleChange(it)
                showPlayerStyleDialog = false
            },
            title = "Player Design Style",
            current = playerStyle,
            values = com.jay.glossy.constants.PlayerStyle.values().toList(),
            valueText = {
                when (it) {
                    com.jay.glossy.constants.PlayerStyle.CLASSIC -> "Classic (Old Style)"
                    com.jay.glossy.constants.PlayerStyle.MODERN -> "Modern (Animated Style)"
                    com.jay.glossy.constants.PlayerStyle.WAVY -> "Glossy Wavy (New!)"
                    com.jay.glossy.constants.PlayerStyle.VIVI_NEW -> "Vivi Old Design"
                    com.jay.glossy.constants.PlayerStyle.APPLE_MUSIC -> "Apple Music"
                    com.jay.glossy.constants.PlayerStyle.VINYL -> "Vinyl (Turntable)"
                    com.jay.glossy.constants.PlayerStyle.CAPSULE -> "Capsule (Maroon)"
                    com.jay.glossy.constants.PlayerStyle.CINEMATIC -> "Cinematic (Full-Bleed)"
                }
            },
        )
    }
    
    if (showGreetingAnimationDialog) {
        GreetingAnimationDialog(
            selected = greetingAnimation,
            customPath = customGreetingAnimationPath,
            customName = customGreetingAnimationName,
            onSelect = { animation ->
                onGreetingAnimationChange(animation)
                showGreetingAnimationDialog = false
            },
            // The picker opens over the app; the dialog stays underneath so the
            // imported filename lands right in view when the picker comes back.
            // OpenDocument takes a MIME list through EXTRA_MIME_TYPES; GetContent
            // only accepts a single type, so "video/*,image/gif" was read as one
            // invalid type and pickers hid every file, GIFs included.
            onImport = { importGreetingAnimation.launch(arrayOf("video/*", "image/gif")) },
            onDismiss = { showGreetingAnimationDialog = false },
        )
    }

    if (showAppIconDialog) {
        EnumDialog(
            onDismiss = { showAppIconDialog = false },
            onSelect = { chosen ->
                showAppIconDialog = false
                if (chosen != appIcon) {
                    onAppIconChange(chosen)
                    IconUtils.setIcon(iconContext, chosen)
                    // The launcher reads the alias at bind time, so the new icon
                    // only appears on the home screen after the app restarts.
                    iconScope.launch {
                        val result =
                            snackbarHostState.showSnackbar(
                                message = "Icon changed. Restart to see it on your home screen.",
                                actionLabel = "Restart",
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            val launchIntent =
                                iconContext.packageManager
                                    .getLaunchIntentForPackage(iconContext.packageName)
                            launchIntent?.component?.let { component ->
                                activity.startActivity(Intent.makeRestartActivityTask(component))
                                Runtime.getRuntime().exit(0)
                            }
                        }
                    }
                }
            },
            title = "App icon",
            current = appIcon,
            values = AppIcon.picker,
            valueText = { it.label },
            valuePreview = { AppIconPreview(icon = it) },
        )
    }

    if (showMiniPlayerPlayingAnimationDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerPlayingAnimationDialog = false },
            onSelect = {
                onMiniPlayerPlayingAnimationChange(it)
                showMiniPlayerPlayingAnimationDialog = false
            },
            title = "Mini Player Playing Animation",
            current = miniPlayerPlayingAnimation,
            values = MiniPlayerPlayingAnimation.entries.toList(),
            valueText = {
                when (it) {
                    MiniPlayerPlayingAnimation.BARS -> "Bars (Equalizer)"
                    MiniPlayerPlayingAnimation.NOTES -> "Notes (Floating)"
                }
            },
            valuePreview = { NowPlayingAnimationPreview(animation = it) },
        )
    }

    if (showMiniPlayerStyleDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerStyleDialog = false },
            onSelect = {
                onMiniPlayerStyleChange(it)
                showMiniPlayerStyleDialog = false
            },
            title = "Mini Player Design Style",
            current = miniPlayerStyle,
            values = MiniPlayerStyle.values().toList(),
            valueText = {
                when (it) {
                    MiniPlayerStyle.LEGACY -> "Legacy (Old Style)"
                    MiniPlayerStyle.MODERN -> "Modern (Default)"
                    MiniPlayerStyle.GLOSSY_SPECIAL -> "Glossy Special Edition"
                    MiniPlayerStyle.STUDIO -> "Studio"
                }
            },
        )
    }

    if (showQuickPicksStyleDialog) {
        EnumDialog(
            onDismiss = { showQuickPicksStyleDialog = false },
            onSelect = {
                onQuickPicksStyleChange(it)
                showQuickPicksStyleDialog = false
            },
            title = "Quick Picks Layout Style",
            current = quickPicksStyle,
            values = QuickPicksStyle.values().toList(),
            valueText = {
                when (it) {
                    QuickPicksStyle.GRID -> "Grid (4 Rows)"
                    QuickPicksStyle.LIST -> "List (1 Row)"
                    QuickPicksStyle.CAROUSEL -> "Carousel Banner"
                }
            },
        )
    }

    if (showMiniLyricsStyleDialog) {
        EnumDialog(
            onDismiss = { showMiniLyricsStyleDialog = false },
            onSelect = {
                onMiniLyricsStyleChange(it)
                showMiniLyricsStyleDialog = false
            },
            title = stringResource(R.string.mini_lyrics_style),
            current = miniLyricsStyle,
            values = MiniLyricsStyle.entries,
            valueText = {
                when (it) {
                    MiniLyricsStyle.CLASSIC -> stringResource(R.string.mini_lyrics_style_classic)
                    MiniLyricsStyle.CANVAS_GLOW -> stringResource(R.string.mini_lyrics_style_canvas_glow)
                }
            },
            valueDescription = {
                when (it) {
                    MiniLyricsStyle.CLASSIC -> stringResource(R.string.mini_lyrics_style_classic_desc)
                    MiniLyricsStyle.CANVAS_GLOW -> stringResource(R.string.mini_lyrics_style_canvas_glow_desc)
                }
            },
        )
    }

    if (showMiniLyricsAnimationStyleDialog) {
        EnumDialog(
            onDismiss = { showMiniLyricsAnimationStyleDialog = false },
            onSelect = {
                onMiniLyricsAnimationStyleChange(it)
                showMiniLyricsAnimationStyleDialog = false
            },
            title = stringResource(R.string.mini_lyrics_animation_style),
            current = miniLyricsAnimationStyle,
            values = MiniLyricsAnimationStyle.entries,
            valueText = {
                when (it) {
                    MiniLyricsAnimationStyle.NONE -> stringResource(R.string.lyrics_animation_none)
                    MiniLyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_fade)
                    MiniLyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_glow)
                    MiniLyricsAnimationStyle.SLIDE -> stringResource(R.string.lyrics_animation_slide)
                    MiniLyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_karaoke)
                    MiniLyricsAnimationStyle.APPLE -> stringResource(R.string.lyrics_animation_apple)
                }
            },
            valueDescription = {
                when (it) {
                    MiniLyricsAnimationStyle.NONE -> stringResource(R.string.lyrics_animation_none_desc)
                    MiniLyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_fade_desc)
                    MiniLyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_glow_desc)
                    MiniLyricsAnimationStyle.SLIDE -> stringResource(R.string.lyrics_animation_slide_desc)
                    MiniLyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_karaoke_desc)
                    MiniLyricsAnimationStyle.APPLE -> stringResource(R.string.lyrics_animation_apple_desc)
                }
            },
        )
    }

    if (showQuickPickShapeDialog) {
        EnumDialog(
            onDismiss = { showQuickPickShapeDialog = false },
            onSelect = {
                onQuickPickShapeChange(it)
                showQuickPickShapeDialog = false
            },
            title = "Quick Picks Shape",
            current = quickPickShape,
            values = QuickPickShape.values().toList(),
            valueText = {
                when (it) {
                    QuickPickShape.DEFAULT -> "Default (Rounded)"
                    QuickPickShape.CIRCLE -> "Circle"
                    QuickPickShape.SQUIRCLE -> "Squircle (Smooth Apple Style)"
                    QuickPickShape.LEAF -> "Leaf"
                    QuickPickShape.INVERTED_LEAF -> "Inverted Leaf"
                    QuickPickShape.TEARDROP -> "Teardrop"
                    QuickPickShape.MESSAGE_BUBBLE -> "Message Bubble"
                    QuickPickShape.TICKET -> "Ticket Style"
                    QuickPickShape.INVERTED_TICKET -> "Inverted Ticket"
                    QuickPickShape.CUT_CORNER -> "Cut Corners"
                    QuickPickShape.OCTAGON -> "Octagon"
                    QuickPickShape.DIAMOND -> "Diamond"
                    QuickPickShape.BOOKMARK -> "Bookmark Style"
                    QuickPickShape.FOLDER -> "Folder Style"
                    QuickPickShape.DYNAMIC -> "Dynamic (All Mixed)"
                }
            },
        )
    }

    if (showLyricsPositionDialog) {
        EnumDialog(
            onDismiss = { showLyricsPositionDialog = false },
            onSelect = {
                onLyricsPositionChange(it)
                showLyricsPositionDialog = false
            },
            title = stringResource(R.string.lyrics_text_position),
            current = lyricsPosition,
            values = LyricsPosition.values().toList(),
            valueText = {
                when (it) {
                    LyricsPosition.LEFT -> stringResource(R.string.left)
                    LyricsPosition.CENTER -> stringResource(R.string.center)
                    LyricsPosition.RIGHT -> stringResource(R.string.right)
                }
            },
        )
    }

    if (showLyricsAnimationStyleDialog) {
        EnumDialog(
            onDismiss = { showLyricsAnimationStyleDialog = false },
            onSelect = {
                onLyricsAnimationStyleChange(it)
                showLyricsAnimationStyleDialog = false
            },
            title = stringResource(R.string.lyrics_animation_style_title),
            current = lyricsAnimationStyle,
            values = LyricsAnimationStyle.values().toList(),
            valueText = {
                when (it) {
                    LyricsAnimationStyle.NONE -> stringResource(R.string.lyrics_animation_none)
                    LyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_fade)
                    LyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_glow)
                    LyricsAnimationStyle.SLIDE -> stringResource(R.string.lyrics_animation_slide)
                    LyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_karaoke)
                    LyricsAnimationStyle.APPLE -> stringResource(R.string.lyrics_animation_apple)
                }
            },
        )
    }

    if (showLyricsTextSizeDialog) {
        var tempTextSize by remember { mutableFloatStateOf(lyricsTextSize) }
        DefaultDialog(
            onDismiss = {
                tempTextSize = lyricsTextSize
                showLyricsTextSizeDialog = false
            },
            buttons = {
                TextButton(
                    onClick = { tempTextSize = LyricsTextSizeDefault },
                ) {
                    Text(stringResource(R.string.reset))
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        tempTextSize = lyricsTextSize
                        showLyricsTextSizeDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        onLyricsTextSizeChange(tempTextSize)
                        showLyricsTextSizeDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.lyrics_text_size),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Text(
                    text = "${tempTextSize.roundToInt()} sp",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Slider(
                    value = tempTextSize,
                    onValueChange = { tempTextSize = it },
                    valueRange = 12f..48f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showLyricsLineSpacingDialog) {
        var tempLineSpacing by remember { mutableFloatStateOf(lyricsLineSpacing) }
        DefaultDialog(
            onDismiss = {
                tempLineSpacing = lyricsLineSpacing
                showLyricsLineSpacingDialog = false
            },
            buttons = {
                TextButton(
                    onClick = { tempLineSpacing = 1.3f },
                ) {
                    Text(stringResource(R.string.reset))
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        tempLineSpacing = lyricsLineSpacing
                        showLyricsLineSpacingDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        onLyricsLineSpacingChange(tempLineSpacing)
                        showLyricsLineSpacingDialog = false
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.lyrics_line_spacing),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Text(
                    text = String.format(Locale.US, "%.1f", tempLineSpacing),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Slider(
                    value = tempLineSpacing,
                    onValueChange = { tempLineSpacing = it },
                    valueRange = 1.0f..3.0f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showPlayerButtonsStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerButtonsStyleDialog = false },
            onSelect = {
                onPlayerButtonsStyleChange(it)
                showPlayerButtonsStyleDialog = false
            },
            title = stringResource(R.string.player_buttons_style),
            current = playerButtonsStyle,
            values = PlayerButtonsStyle.values().toList(),
            valueText = {
                when (it) {
                    PlayerButtonsStyle.DEFAULT -> stringResource(R.string.default_style)
                    PlayerButtonsStyle.PRIMARY -> stringResource(R.string.primary_color_style)
                    PlayerButtonsStyle.TERTIARY -> stringResource(R.string.tertiary_color_style)
                }
            },
        )
    }

    if (showPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showPlayerBackgroundDialog = false },
            onSelect = {
                onPlayerBackgroundChange(it)
                showPlayerBackgroundDialog = false
            },
            title = stringResource(R.string.player_background_style),
            current = playerBackground,
            values = availableBackgroundStyles,
            valueText = {
                when (it) {
                    PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                    PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                    PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                    PlayerBackgroundStyle.ANIMATED_MESH -> "Animated Mesh"
                }
            },
        )
    }

    if (showMiniPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerBackgroundDialog = false },
            onSelect = {
                onMiniPlayerBackgroundChange(it)
                showMiniPlayerBackgroundDialog = false
            },
            title = stringResource(R.string.mini_player_background_style),
            current = miniPlayerBackground,
            values = availableMiniPlayerBackgroundStyles,
            valueText = {
                when (it) {
                    MiniPlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                    MiniPlayerBackgroundStyle.TRANSPARENT -> stringResource(R.string.transparent)
                    MiniPlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                    MiniPlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                    MiniPlayerBackgroundStyle.PURE_BLACK -> stringResource(R.string.pure_black)
                    MiniPlayerBackgroundStyle.GLOW -> "Glow (animated)"
                }
            },
        )
    }

    var showDefaultOpenTabDialog by rememberSaveable { mutableStateOf(false) }
    if (showDefaultOpenTabDialog) {
        EnumDialog(
            onDismiss = { showDefaultOpenTabDialog = false },
            onSelect = {
                onDefaultOpenTabChange(it)
                showDefaultOpenTabDialog = false
            },
            title = stringResource(R.string.default_open_tab),
            current = defaultOpenTab,
            values = NavigationTab.values().toList(),
            valueText = {
                when (it) {
                    NavigationTab.HOME -> stringResource(R.string.home)
                    NavigationTab.SEARCH -> stringResource(R.string.search)
                    NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                }
            },
        )
    }

    var showDefaultChipDialog by rememberSaveable { mutableStateOf(false) }
    if (showDefaultChipDialog) {
        EnumDialog(
            onDismiss = { showDefaultChipDialog = false },
            onSelect = {
                onDefaultChipChange(it)
                showDefaultChipDialog = false
            },
            title = stringResource(R.string.default_lib_chips),
            current = defaultChip,
            values = LibraryFilter.values().toList(),
            valueText = {
                when (it) {
                    LibraryFilter.SONGS -> stringResource(R.string.songs)
                    LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                    LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                    LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                    LibraryFilter.PODCASTS -> stringResource(R.string.filter_podcasts)
                    LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                    LibraryFilter.SPOTIFY -> "Spotify"
                }
            },
        )
    }

    var showGridSizeDialog by rememberSaveable { mutableStateOf(false) }
    if (showGridSizeDialog) {
        EnumDialog(
            onDismiss = { showGridSizeDialog = false },
            onSelect = {
                onGridItemSizeChange(it)
                showGridSizeDialog = false
            },
            title = stringResource(R.string.grid_cell_size),
            current = gridItemSize,
            values = GridItemSize.values().toList(),
            valueText = {
                when (it) {
                    GridItemSize.BIG -> stringResource(R.string.big)
                    GridItemSize.SMALL -> stringResource(R.string.small)
                }
            },
        )
    }

    if (showRestartDialog) {
        DefaultDialog(
            onDismiss = { showRestartDialog = false },
            buttons = {
                TextButton(
                    onClick = { showRestartDialog = false },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showRestartDialog = false
                        val intent =
                            context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            }
                        context.startActivity(intent)
                        Runtime.getRuntime().exit(0)
                    },
                ) {
                    Text(text = stringResource(R.string.restart))
                }
            },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.restart_required),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.density_restart_message),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    if (showDensityScaleDialog) {
        DefaultDialog(
            onDismiss = { showDensityScaleDialog = false },
            buttons = {
                TextButton(
                    onClick = { showDensityScaleDialog = false },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
        ) {
            Column {
                DensityScale.entries.forEach { scale ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDensityScaleChange(scale.value)
                                    showDensityScaleDialog = false
                                }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = scale.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color =
                                if (densityScale == scale.value) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )
                    }
                }
            }
        }
    }

    if (showSliderOptionDialog) {
        DefaultDialog(
            buttons = {
                TextButton(
                    onClick = { showSliderOptionDialog = false },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
            onDismiss = {
                showSliderOptionDialog = false
            },
        ) {
            val sliderPreviewColors =
                PlayerSliderColors.getSliderColors(
                    MaterialTheme.colorScheme.primary,
                    PlayerBackgroundStyle.DEFAULT,
                    isSystemInDarkTheme(),
                )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier =
                            Modifier
                                .aspectRatio(1f)
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    if (sliderStyle == SliderStyle.DEFAULT &&
                                        !squigglySlider
                                    ) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(16.dp),
                                ).clickable {
                                    onSliderStyleChange(SliderStyle.DEFAULT)
                                    onSquigglySliderChange(false)
                                    showSliderOptionDialog = false
                                }.padding(12.dp),
                    ) {
                        val sliderValue = 0.35f
                        Slider(
                            value = sliderValue,
                            valueRange = 0f..1f,
                            onValueChange = { /* preview only */ },
                            colors = sliderPreviewColors,
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.default_),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier =
                            Modifier
                                .aspectRatio(1f)
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    if (sliderStyle == SliderStyle.WAVY &&
                                        !squigglySlider
                                    ) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(16.dp),
                                ).clickable {
                                    onSliderStyleChange(SliderStyle.WAVY)
                                    onSquigglySliderChange(false)
                                    showSliderOptionDialog = false
                                }.padding(12.dp),
                    ) {
                        val sliderValue = 0.5f
                        WavySlider(
                            value = sliderValue,
                            valueRange = 0f..1f,
                            onValueChange = { /* preview only */ },
                            colors = sliderPreviewColors,
                            modifier = Modifier.weight(1f),
                            isPlaying = true,
                            enabled = false,
                        )
                        Text(
                            text = stringResource(R.string.wavy),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier =
                            Modifier
                                .aspectRatio(1f)
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    if (sliderStyle ==
                                        SliderStyle.SLIM
                                    ) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(16.dp),
                                ).clickable {
                                    onSliderStyleChange(SliderStyle.SLIM)
                                    onSquigglySliderChange(false)
                                    showSliderOptionDialog = false
                                }.padding(12.dp),
                    ) {
                        val sliderValue = 0.65f
                        val sliderState = remember { SliderState(value = sliderValue, trackRange = 0f..1f) }
                        Slider(
                            state = sliderState,
                            onValueChange = { /* preview only */ },
                            thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                            track = { sliderState ->
                                PlayerSliderTrack(
                                    sliderState = sliderState,
                                    colors = sliderPreviewColors,
                                )
                            },
                            colors = sliderPreviewColors,
                            enabled = false,
                            modifier = Modifier.weight(1f),
                        )

                        Text(
                            text = stringResource(R.string.slim),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier =
                            Modifier
                                .aspectRatio(1f)
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    if (sliderStyle == SliderStyle.WAVY &&
                                        squigglySlider
                                    ) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(16.dp),
                                ).clickable {
                                    onSliderStyleChange(SliderStyle.WAVY)
                                    onSquigglySliderChange(true)
                                    showSliderOptionDialog = false
                                }.padding(12.dp),
                    ) {
                        val sliderValue = 0.5f
                        SquigglySlider(
                            value = sliderValue,
                            valueRange = 0f..1f,
                            onValueChange = { /* preview only */ },
                            modifier = Modifier.weight(1f),
                            enabled = false,
                            colors = sliderPreviewColors,
                            isPlaying = true,
                        )
                        Text(
                            text = stringResource(R.string.squiggly),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        
        Material3SettingsGroup(
            title = "Home Screen Layout",
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.nav_bar),
                    title = { Text("Show Featured Spotlight") },
                    description = { Text("Show large animated banner on home screen") },
                    trailingContent = {
                        Switch(
                            checked = showFeaturedCarousel,
                            onCheckedChange = onShowFeaturedCarouselChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(id = if (showFeaturedCarousel) R.drawable.check else R.drawable.close),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowFeaturedCarouselChange(!showFeaturedCarousel) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.grid_view),
                    title = { Text("Quick Picks Style") },
                    description = {
                        Text(
                            when (quickPicksStyle) {
                                QuickPicksStyle.GRID -> "Grid (4 Rows)"
                                QuickPicksStyle.LIST -> "List (1 Row)"
                                QuickPicksStyle.CAROUSEL -> "Carousel Banner"
                            }
                        )
                    },
                    onClick = { showQuickPicksStyleDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.slow_motion_video),
                    title = { Text(stringResource(R.string.greeting_animation_title)) },
                    description = {
                        val customLabel = when {
                            customGreetingAnimationName.isNotBlank() -> customGreetingAnimationName
                            customGreetingAnimationPath.isNotBlank() ->
                                stringResource(R.string.greeting_animation_custom_title)
                            else -> stringResource(R.string.greeting_animation_custom_none)
                        }
                        Text(
                            text = when (greetingAnimation) {
                                GreetingAnimation.OFF -> stringResource(R.string.greeting_animation_off_title)
                                GreetingAnimation.BOHO_HOME -> stringResource(R.string.greeting_animation_boho_title)
                                GreetingAnimation.STREET_MARKET -> stringResource(R.string.greeting_animation_market_title)
                                GreetingAnimation.CUSTOM -> customLabel
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = { showGreetingAnimationDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.tune),
                    title = { Text(stringResource(R.string.greeting_animation_opacity_title)) },
                    description = {
                        Column {
                            Text("${(greetingOpacity * 100).toInt()}%")
                            Slider(
                                value = greetingOpacity,
                                onValueChange = onGreetingOpacityChange,
                                valueRange = 0.1f..1f,
                                enabled = greetingAnimation != GreetingAnimation.OFF,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    enabled = greetingAnimation != GreetingAnimation.OFF,
                    onClick = null
                )
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = "Background Blur",
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.gradient),
                    title = { Text("Frosted Background") },
                    description = { Text("Blur + soft color glow behind the whole app") },
                    trailingContent = {
                        Switch(
                            checked = backgroundBlurEnabled,
                            onCheckedChange = onBackgroundBlurEnabledChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(id = if (backgroundBlurEnabled) R.drawable.check else R.drawable.close),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onBackgroundBlurEnabledChange(!backgroundBlurEnabled) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.tune),
                    title = { Text("Blur Strength") },
                    description = {
                        Column {
                            Text("${(backgroundBlurStrength * 100).toInt()}%")
                            Slider(
                                value = backgroundBlurStrength,
                                onValueChange = onBackgroundBlurStrengthChange,
                                valueRange = 0.1f..1f,
                                enabled = backgroundBlurEnabled,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    enabled = backgroundBlurEnabled,
                    onClick = null
                )
            )
        )
        
        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.theme),
            items =
                buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.speed),
                            title = { Text(stringResource(R.string.enable_high_refresh_rate)) },
                            description = { Text(stringResource(R.string.enable_high_refresh_rate_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = enableHighRefreshRate,
                                    onCheckedChange = onEnableHighRefreshRateChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (enableHighRefreshRate) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableHighRefreshRateChange(!enableHighRefreshRate) },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.slow_motion_video),
                            title = { Text(stringResource(R.string.reduce_animation_title)) },
                            description = { Text(stringResource(R.string.reduce_animation_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = reduceMotion,
                                    onCheckedChange = onReduceMotionChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (reduceMotion) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onReduceMotionChange(!reduceMotion) },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.fullscreen),
                            title = { Text(stringResource(R.string.enable_landscape_scaling)) },
                            description = { Text(stringResource(R.string.enable_landscape_scaling_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = enableLandscapeScaling,
                                    onCheckedChange = onEnableLandscapeScalingChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (enableLandscapeScaling) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableLandscapeScalingChange(!enableLandscapeScaling) },
                        ),
                    )
                    if (!isUsingCustomColor) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text(stringResource(R.string.enable_dynamic_theme)) },
                                trailingContent = {
                                    Switch(
                                        checked = dynamicTheme,
                                        onCheckedChange = onDynamicThemeChange,
                                        thumbContent = {
                                            Icon(
                                                painter =
                                                    painterResource(
                                                        id = if (dynamicTheme) R.drawable.check else R.drawable.close,
                                                    ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onDynamicThemeChange(!dynamicTheme) },
                            ),
                        )
                    }
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text("App icon") },
                            description = { Text(appIcon.label) },
                            onClick = { showAppIconDialog = true },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.theme)) },
                            description = { Text(stringResource(R.string.theme_desc)) },
                            onClick = { navController.navigate("settings/appearance/theme") },
                        ),
                    )
                    
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text("App Font") },
                            description = {
                                Text(
                                    if (currentFont == AppFont.CUSTOM && customFontName.isNotBlank()) {
                                        customFontName
                                    } else {
                                        currentFont.displayName
                                    }
                                )
                            },
                            onClick = { navController.navigate("settings/appearance/font") },
                        ),
                    )
                },
        )

        Spacer(modifier = Modifier.height(27.dp))

        val (pureBlackMiniPlayer, onPureBlackMiniPlayerChange) =
            rememberPreference(
                PureBlackMiniPlayerKey,
                defaultValue = false,
            )

        Material3SettingsGroup(
            title = stringResource(id = R.string.mini_player),
            items = buildList {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.nav_bar),
                        title = { Text("Mini Player Design Style") },
                        description = {
                            Text(
                                when (miniPlayerStyle) {
                                    MiniPlayerStyle.LEGACY -> "Legacy (Old Style)"
                                    MiniPlayerStyle.MODERN -> "Modern (Default)"
                                    MiniPlayerStyle.GLOSSY_SPECIAL -> "Glossy Special Edition"
                                    MiniPlayerStyle.STUDIO -> "Studio"
                                }
                            )
                        },
                        onClick = { showMiniPlayerStyleDialog = true },
                    ),
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.equalizer),
                        title = { Text("Playing Animation") },
                        description = {
                            Text(
                                when (miniPlayerPlayingAnimation) {
                                    MiniPlayerPlayingAnimation.BARS -> "Bars (Equalizer)"
                                    MiniPlayerPlayingAnimation.NOTES -> "Notes (Floating)"
                                },
                            )
                        },
                        trailingContent = {
                            NowPlayingAnimationPreview(animation = miniPlayerPlayingAnimation)
                        },
                        onClick = { showMiniPlayerPlayingAnimationDialog = true },
                    ),
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.gradient),
                        title = {
                            Text(
                                text = stringResource(R.string.mini_player_background_style),
                                color = if (miniPlayerStyle == MiniPlayerStyle.LEGACY) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        },
                        description = {
                            Text(
                                text = if (miniPlayerStyle == MiniPlayerStyle.LEGACY) {
                                    stringResource(R.string.mini_player_background_not_available)
                                } else {
                                    when (miniPlayerBackground) {
                                        MiniPlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                                        MiniPlayerBackgroundStyle.TRANSPARENT -> stringResource(R.string.transparent)
                                        MiniPlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                                        MiniPlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                                        MiniPlayerBackgroundStyle.PURE_BLACK -> stringResource(R.string.pure_black)
                                        MiniPlayerBackgroundStyle.GLOW -> "Glow (animated)"
                                    }
                                },
                                color = if (miniPlayerStyle == MiniPlayerStyle.LEGACY) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        onClick = { if (miniPlayerStyle != MiniPlayerStyle.LEGACY) showMiniPlayerBackgroundDialog = true },
                    ),
                )
            },
        )

        Spacer(modifier = Modifier.height(27.dp))

        var showSensitivityDialog by rememberSaveable { mutableStateOf(false) }

        Material3SettingsGroup(
            title = stringResource(R.string.player),
            items =
                listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.palette),
                        title = { Text("Player Design Style") },
                        description = {
                            Text(
                                when (playerStyle) {
                                    com.jay.glossy.constants.PlayerStyle.CLASSIC -> "Classic (Old Style)"
                                    com.jay.glossy.constants.PlayerStyle.MODERN -> "Modern (Animated Style)"
                                    com.jay.glossy.constants.PlayerStyle.WAVY -> "Glossy Wavy (New!)"
                                    com.jay.glossy.constants.PlayerStyle.VIVI_NEW -> "Vivi Old Design"
                                    com.jay.glossy.constants.PlayerStyle.APPLE_MUSIC -> "Apple Music"
                                    com.jay.glossy.constants.PlayerStyle.VINYL -> "Vinyl (Turntable)"
                                    com.jay.glossy.constants.PlayerStyle.CAPSULE -> "Capsule (Maroon)"
                                    com.jay.glossy.constants.PlayerStyle.CINEMATIC -> "Cinematic (Full-Bleed)"
                                }
                            )
                        },
                        onClick = { showPlayerStyleDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text(stringResource(R.string.mini_lyrics_style)) },
                        description = {
                            Text(
                                when (miniLyricsStyle) {
                                    MiniLyricsStyle.CLASSIC -> stringResource(R.string.mini_lyrics_style_classic)
                                    MiniLyricsStyle.CANVAS_GLOW -> stringResource(R.string.mini_lyrics_style_canvas_glow)
                                },
                            )
                        },
                        onClick = { showMiniLyricsStyleDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.animation),
                        title = { Text(stringResource(R.string.mini_lyrics_animation_style)) },
                        description = {
                            Text(
                                when (miniLyricsAnimationStyle) {
                                    MiniLyricsAnimationStyle.NONE -> stringResource(R.string.lyrics_animation_none)
                                    MiniLyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_fade)
                                    MiniLyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_glow)
                                    MiniLyricsAnimationStyle.SLIDE -> stringResource(R.string.lyrics_animation_slide)
                                    MiniLyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_karaoke)
                                    MiniLyricsAnimationStyle.APPLE -> stringResource(R.string.lyrics_animation_apple)
                                },
                            )
                        },
                        onClick = { showMiniLyricsAnimationStyleDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.gradient),
                        title = { Text(stringResource(R.string.player_background_style)) },
                        description = {
                            Text(
                                when (playerBackground) {
                                    PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                                    PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                                    PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                                    PlayerBackgroundStyle.ANIMATED_MESH -> "Animated Mesh"
                                },
                            )
                        },
                        onClick = { showPlayerBackgroundDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.hide_image),
                        title = { Text(stringResource(R.string.hide_player_thumbnail)) },
                        description = { Text(stringResource(R.string.hide_player_thumbnail_desc)) },
                        trailingContent = {
                            Switch(
                                checked = hidePlayerThumbnail,
                                onCheckedChange = onHidePlayerThumbnailChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (hidePlayerThumbnail) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onHidePlayerThumbnailChange(!hidePlayerThumbnail) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.crop),
                        title = { Text(stringResource(R.string.crop_album_art)) },
                        description = { Text(stringResource(R.string.crop_album_art_desc)) },
                        trailingContent = {
                            Switch(
                                checked = cropAlbumArt,
                                onCheckedChange = onCropAlbumArtChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (cropAlbumArt) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onCropAlbumArtChange(!cropAlbumArt) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.hide_image),
                        title = { Text(stringResource(R.string.thumbnail_shadow)) },
                        description = { Text(stringResource(R.string.thumbnail_shadow_desc)) },
                        trailingContent = {
                            Switch(
                                checked = thumbnailShadow,
                                onCheckedChange = onThumbnailShadowChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (thumbnailShadow) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onThumbnailShadowChange(!thumbnailShadow) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.palette),
                        title = { Text(stringResource(R.string.player_buttons_style)) },
                        description = {
                            Text(
                                when (playerButtonsStyle) {
                                    PlayerButtonsStyle.DEFAULT -> stringResource(R.string.default_style)
                                    PlayerButtonsStyle.PRIMARY -> stringResource(R.string.primary_color_style)
                                    PlayerButtonsStyle.TERTIARY -> stringResource(R.string.tertiary_color_style)
                                },
                            )
                        },
                        onClick = { showPlayerButtonsStyleDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.sliders),
                        title = { Text(stringResource(R.string.player_slider_style)) },
                        description = {
                            Text(
                                when (sliderStyle) {
                                    SliderStyle.DEFAULT -> {
                                        stringResource(R.string.default_)
                                    }

                                    SliderStyle.WAVY -> {
                                        if (squigglySlider) {
                                            stringResource(R.string.squiggly)
                                        } else {
                                            stringResource(
                                                R.string.wavy,
                                            )
                                        }
                                    }

                                    SliderStyle.SLIM -> {
                                        stringResource(R.string.slim)
                                    }
                                },
                            )
                        },
                        onClick = { showSliderOptionDialog = true },
                    ),
                    // One switch for the whole canvas feature: the player
                    // artwork, the Apple Music design and the Featured cards
                    // all follow it. Off means nothing is resolved, downloaded
                    // or decoded. The frosted app backdrop is not a canvas
                    // surface and is unaffected either way.
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.play), 
                        title = { Text("Canvas Background") },
                        description = { Text("Animated looping artwork on the player and the Featured cards") },
                        trailingContent = {
                            Switch(
                                checked = canvasThumbnailAnimation,
                                onCheckedChange = onCanvasThumbnailAnimationChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (canvasThumbnailAnimation) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = { onCanvasThumbnailAnimationChange(!canvasThumbnailAnimation) }
                    ),
                    // The carousel switch sits outside the Canvas Background
                    // gate on purpose: it stands on its own, so it is offered
                    // even when the full-screen backdrop is off.
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.play),
                        title = { Text(stringResource(R.string.spotlight_canvas)) },
                        description = { Text(stringResource(R.string.spotlight_canvas_desc)) },
                        trailingContent = {
                            Switch(
                                checked = spotlightCanvas,
                                onCheckedChange = onSpotlightCanvasChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (spotlightCanvas) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = { onSpotlightCanvasChange(!spotlightCanvas) }
                    ),
                ) +
                    // The engine choice only matters while the canvas is on, so
                    // the style row appears with the switch instead of sitting
                    // there inert when canvases are disabled.
                    if (canvasThumbnailAnimation) {
                        listOf(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.play),
                                title = { Text("Canvas Style") },
                                description = {
                                    Text(
                                        when (canvasStyle) {
                                            CanvasStyle.ALL -> "All Providers (fastest — races all sources)"
                                            CanvasStyle.GLOSSY -> "Glossy (Tidal + Apple Music)"
                                            CanvasStyle.SPOTIFY -> "Spotify Canvas"
                                            CanvasStyle.YOUTUBE -> "YouTube (InnerTube visualizer)"
                                        }
                                    )
                                },
                                onClick = { showCanvasStyleDialog = true }
                            ),
                        )
                    } else {
                        emptyList()
                    } +
                    // One mobile-data policy for every canvas surface, so the
                    // row has to be reachable while either switch is on —
                    // otherwise a user running the carousel only would have no
                    // way to keep the clips off a data cap.
                    if (canvasThumbnailAnimation || spotlightCanvas) {
                        listOf(
                            // Shape first, network second: this is the control a
                            // user comes back to, and it has nothing to do with
                            // the connection.
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text(stringResource(R.string.canvas_corner_size)) },
                                description = {
                                    Text(stringResource(R.string.canvas_corner_size_value, canvasCornerSize))
                                },
                                onClick = { showCanvasCornerDialog = true },
                            ),
                            // Preload before the mobile-data switch, because
                            // that switch is what this one spends.
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.cloud),
                                title = { Text(stringResource(R.string.canvas_preload)) },
                                description = { Text(stringResource(R.string.canvas_preload_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = canvasPreload,
                                        onCheckedChange = onCanvasPreloadChange,
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (canvasPreload) R.drawable.check else R.drawable.close
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                },
                                onClick = { onCanvasPreloadChange(!canvasPreload) }
                            ),
                            // Canvases are looping video downloads; this is the
                            // opt-out for keeping them on Wi-Fi only.
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.cloud),
                                title = { Text(stringResource(R.string.canvas_mobile_data)) },
                                description = { Text(stringResource(R.string.canvas_mobile_data_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = canvasOnMobileData,
                                        onCheckedChange = onCanvasOnMobileDataChange,
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (canvasOnMobileData) R.drawable.check else R.drawable.close
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                },
                                onClick = { onCanvasOnMobileDataChange(!canvasOnMobileData) }
                            ),
                            // The check itself, reported. Every canvas surface
                            // resolves through one place, so this row covers the
                            // player and the Featured carousel alike: it is the
                            // answer to "why is there no canvas for this song",
                            // which is otherwise invisible — a provider that had
                            // nothing, an answer that turned out to belong to
                            // another song, and a URL that stopped serving all
                            // look identical on screen.
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.info),
                                title = { Text(stringResource(R.string.canvas_check)) },
                                description = {
                                    Text(canvasCheckSummary(canvasLookups.firstOrNull()))
                                },
                                onClick = { showCanvasCheckDialog = true },
                            ),
                        )
                    } else {
                        emptyList()
                    } +
                    listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.swipe),
                            title = { Text(stringResource(R.string.enable_swipe_thumbnail)) },
                            trailingContent = {
                                Switch(
                                    checked = swipeThumbnail,
                                    onCheckedChange = onSwipeThumbnailChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (swipeThumbnail) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onSwipeThumbnailChange(!swipeThumbnail) },
                        ),
                    ) +
                    if (swipeThumbnail) {
                        listOf(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text(stringResource(R.string.swipe_sensitivity)) },
                                description = {
                                    Text(
                                        stringResource(
                                            R.string.sensitivity_percentage,
                                            (swipeSensitivity * 100).roundToInt(),
                                        ),
                                    )
                                },
                                onClick = { showSensitivityDialog = true },
                            ),
                        )
                    } else {
                        emptyList()
                    },
        )

        if (showSensitivityDialog) {
            var tempSensitivity by remember { mutableFloatStateOf(swipeSensitivity) }

            DefaultDialog(
                onDismiss = {
                    tempSensitivity = swipeSensitivity
                    showSensitivityDialog = false
                },
                buttons = {
                    TextButton(
                        onClick = {
                            tempSensitivity = 0.73f
                        },
                    ) {
                        Text(stringResource(R.string.reset))
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    TextButton(
                        onClick = {
                            tempSensitivity = swipeSensitivity
                            showSensitivityDialog = false
                        },
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    TextButton(
                        onClick = {
                            onSwipeSensitivityChange(tempSensitivity)
                            showSensitivityDialog = false
                        },
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.swipe_sensitivity),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )

                    Text(
                        text =
                            stringResource(
                                R.string.sensitivity_percentage,
                                (tempSensitivity * 100).roundToInt(),
                            ),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )

                    Slider(
                        value = tempSensitivity,
                        onValueChange = { tempSensitivity = it },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (showCanvasCornerDialog) {
            DefaultDialog(
                onDismiss = { showCanvasCornerDialog = false },
                buttons = {
                    TextButton(
                        onClick = { onCanvasCornerSizeChange(DefaultCanvasCornerSize) },
                    ) {
                        Text(stringResource(R.string.reset))
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    TextButton(
                        onClick = { showCanvasCornerDialog = false },
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.canvas_corner_size),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )

                    Text(
                        text = stringResource(R.string.canvas_corner_size_value, canvasCornerSize),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )

                    // Live: this preference is exactly what the player and the
                    // Featured cards draw with, so dragging it *is* the preview.
                    Slider(
                        value = canvasCornerSize.toFloat(),
                        onValueChange = { onCanvasCornerSizeChange(it.roundToInt()) },
                        valueRange = MinCanvasCornerSize.toFloat()..MaxCanvasCornerSize.toFloat(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.lyrics),
            items =
                buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.experimental_lyrics)) },
                            description = { Text(stringResource(R.string.experimental_lyrics_desc)) },
                            showBadge = true,
                            trailingContent = {
                                Switch(
                                    checked = experimentalLyrics,
                                    onCheckedChange = {
                                        if (!experimentalLyrics) {
                                            showExperimentalLyricsBetaDialog = true
                                        } else {
                                            onExperimentalLyricsChange(false)
                                        }
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (experimentalLyrics) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = {
                                if (!experimentalLyrics) {
                                    showExperimentalLyricsBetaDialog = true
                                } else {
                                    onExperimentalLyricsChange(false)
                                }
                            },
                        ),
                    )

                    if (!experimentalLyrics) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.lyrics),
                                title = { Text(stringResource(R.string.lyrics_glow_effect)) },
                                description = { Text(stringResource(R.string.lyrics_glow_effect_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = lyricsGlowEffect,
                                        onCheckedChange = onLyricsGlowEffectChange,
                                        thumbContent = {
                                            Icon(
                                                painter =
                                                    painterResource(
                                                        id = if (lyricsGlowEffect) R.drawable.check else R.drawable.close,
                                                    ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onLyricsGlowEffectChange(!lyricsGlowEffect) },
                            ),
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.lyrics),
                                title = { Text(stringResource(R.string.lyrics_animation_style_title)) },
                                description = {
                                    Text(
                                        when (lyricsAnimationStyle) {
                                            LyricsAnimationStyle.NONE -> stringResource(R.string.lyrics_animation_none)
                                            LyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_fade)
                                            LyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_glow)
                                            LyricsAnimationStyle.SLIDE -> stringResource(R.string.lyrics_animation_slide)
                                            LyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_karaoke)
                                            LyricsAnimationStyle.APPLE -> stringResource(R.string.lyrics_animation_apple)
                                        },
                                    )
                                },
                                onClick = { showLyricsAnimationStyleDialog = true },
                            ),
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.lyrics),
                                title = { Text(stringResource(R.string.lyrics_text_size)) },
                                description = { Text("${lyricsTextSize.roundToInt()} sp") },
                                onClick = { showLyricsTextSizeDialog = true },
                            ),
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.lyrics),
                                title = { Text(stringResource(R.string.lyrics_line_spacing)) },
                                description = { Text(String.format(Locale.US, "%.1f", lyricsLineSpacing)) },
                                onClick = { showLyricsLineSpacingDialog = true },
                            ),
                        )
                    }

                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_text_position)) },
                            description = {
                                Text(
                                    when (lyricsPosition) {
                                        LyricsPosition.LEFT -> stringResource(R.string.left)
                                        LyricsPosition.CENTER -> stringResource(R.string.center)
                                        LyricsPosition.RIGHT -> stringResource(R.string.right)
                                    },
                                )
                            },
                            onClick = { showLyricsPositionDialog = true },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.respect_agent_positioning)) },
                            description = { Text(stringResource(R.string.respect_agent_positioning_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = respectAgentPositioning,
                                    onCheckedChange = onRespectAgentPositioningChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (respectAgentPositioning) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onRespectAgentPositioningChange(!respectAgentPositioning) },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_click_change)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsClick,
                                    onCheckedChange = onLyricsClickChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (lyricsClick) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onLyricsClickChange(!lyricsClick) },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_auto_scroll)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsScroll,
                                    onCheckedChange = onLyricsScrollChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (lyricsScroll) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onLyricsScrollChange(!lyricsScroll) },
                        ),
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.hide_status_bar_fullscreen)) },
                            description = { Text(stringResource(R.string.hide_status_bar_fullscreen_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = hideStatusBarOnFullscreen,
                                    onCheckedChange = onHideStatusBarOnFullscreenChange,
                                    thumbContent = {
                                        Icon(
                                            painter =
                                                painterResource(
                                                    id = if (hideStatusBarOnFullscreen) R.drawable.check else R.drawable.close,
                                                ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onHideStatusBarOnFullscreenChange(!hideStatusBarOnFullscreen) },
                        ),
                    )
                },
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.misc),
            items =
                listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.palette), 
                        title = { Text("Quick Picks Thumbnail Shape") },
                        description = {
                            Text(
                                when (quickPickShape) {
                                    QuickPickShape.DEFAULT -> "Default (Rounded)"
                                    QuickPickShape.CIRCLE -> "Circle"
                                    QuickPickShape.SQUIRCLE -> "Squircle (Smooth Apple Style)"
                                    QuickPickShape.LEAF -> "Leaf"
                                    QuickPickShape.INVERTED_LEAF -> "Inverted Leaf"
                                    QuickPickShape.TEARDROP -> "Teardrop"
                                    QuickPickShape.MESSAGE_BUBBLE -> "Message Bubble"
                                    QuickPickShape.TICKET -> "Ticket Style"
                                    QuickPickShape.INVERTED_TICKET -> "Inverted Ticket"
                                    QuickPickShape.CUT_CORNER -> "Cut Corners"
                                    QuickPickShape.OCTAGON -> "Octagon"
                                    QuickPickShape.DIAMOND -> "Diamond"
                                    QuickPickShape.BOOKMARK -> "Bookmark Style"
                                    QuickPickShape.FOLDER -> "Folder Style"
                                    QuickPickShape.DYNAMIC -> "Dynamic (All Mixed)"
                                }
                            )
                        },
                        onClick = { showQuickPickShapeDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.nav_bar),
                        title = { Text(stringResource(R.string.default_open_tab)) },
                        description = {
                            Text(
                                when (defaultOpenTab) {
                                    NavigationTab.HOME -> stringResource(R.string.home)
                                    NavigationTab.SEARCH -> stringResource(R.string.search)
                                    NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                                },
                            )
                        },
                        onClick = { showDefaultOpenTabDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tab),
                        title = { Text(stringResource(R.string.default_lib_chips)) },
                        description = {
                            Text(
                                when (defaultChip) {
                                    LibraryFilter.SONGS -> stringResource(R.string.songs)
                                    LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                                    LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                                    LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                                    LibraryFilter.PODCASTS -> stringResource(R.string.filter_podcasts)
                                    LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                                    LibraryFilter.SPOTIFY -> "Spotify"
                                },
                            )
                        },
                        onClick = { showDefaultChipDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.swipe),
                        title = { Text(stringResource(R.string.swipe_song_to_add)) },
                        trailingContent = {
                            Switch(
                                checked = swipeToSong,
                                onCheckedChange = onSwipeToSongChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (swipeToSong) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onSwipeToSongChange(!swipeToSong) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.swipe),
                        title = { Text(stringResource(R.string.swipe_song_to_remove)) },
                        trailingContent = {
                            Switch(
                                checked = swipeToRemoveSong,
                                onCheckedChange = onSwipeToRemoveSongChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (swipeToRemoveSong) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onSwipeToRemoveSongChange(!swipeToRemoveSong) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.nav_bar),
                        title = { Text(stringResource(R.string.slim_navbar)) },
                        trailingContent = {
                            Switch(
                                checked = slimNav,
                                onCheckedChange = onSlimNavChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (slimNav) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onSlimNavChange(!slimNav) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.nav_bar),
                        title = { Text("Floating Navigation Bar") },
                        description = { Text("Use a modern floating bottom navigation bar") },
                        trailingContent = {
                            Switch(
                                checked = useFloatingNavBar,
                                onCheckedChange = onUseFloatingNavBarChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (useFloatingNavBar) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onUseFloatingNavBarChange(!useFloatingNavBar) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.nav_bar),
                        title = { Text(stringResource(R.string.liquid_glass)) },
                        description = { Text(stringResource(R.string.liquid_glass_desc)) },
                        trailingContent = {
                            Switch(
                                checked = liquidGlass,
                                onCheckedChange = onLiquidGlassChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (liquidGlass) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onLiquidGlassChange(!liquidGlass) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.group_outlined),
                        title = { Text(stringResource(R.string.listen_together_in_top_bar)) },
                        description = { Text(stringResource(R.string.listen_together_in_top_bar_desc)) },
                        trailingContent = {
                            Switch(
                                checked = listenTogetherInTopBar,
                                onCheckedChange = onListenTogetherInTopBarChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (listenTogetherInTopBar) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onListenTogetherInTopBarChange(!listenTogetherInTopBar) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.grid_view),
                        title = { Text(stringResource(R.string.grid_cell_size)) },
                        description = {
                            Text(
                                when (gridItemSize) {
                                    GridItemSize.BIG -> stringResource(R.string.big)
                                    GridItemSize.SMALL -> stringResource(R.string.small)
                                },
                            )
                        },
                        onClick = { showGridSizeDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.grid_view),
                        title = { Text(stringResource(R.string.display_density)) },
                        description = {
                            Text(DensityScale.fromValue(densityScale).label)
                        },
                        onClick = { showDensityScaleDialog = true },
                    ),
                ),
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.auto_playlists),
            items =
                listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.favorite),
                        title = { Text(stringResource(R.string.show_liked_playlist)) },
                        trailingContent = {
                            Switch(
                                checked = showLikedPlaylist,
                                onCheckedChange = onShowLikedPlaylistChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (showLikedPlaylist) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowLikedPlaylistChange(!showLikedPlaylist) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.offline),
                        title = { Text(stringResource(R.string.show_downloaded_playlist)) },
                        trailingContent = {
                            Switch(
                                checked = showDownloadedPlaylist,
                                onCheckedChange = onShowDownloadedPlaylistChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (showDownloadedPlaylist) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowDownloadedPlaylistChange(!showDownloadedPlaylist) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.trending_up),
                        title = { Text(stringResource(R.string.show_top_playlist)) },
                        trailingContent = {
                            Switch(
                                checked = showTopPlaylist,
                                onCheckedChange = onShowTopPlaylistChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (showTopPlaylist) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowTopPlaylistChange(!showTopPlaylist) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.cached),
                        title = { Text(stringResource(R.string.show_cached_playlist)) },
                        trailingContent = {
                            Switch(
                                checked = showCachedPlaylist,
                                onCheckedChange = onShowCachedPlaylistChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (showCachedPlaylist) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowCachedPlaylistChange(!showCachedPlaylist) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.backup),
                        title = { Text(stringResource(R.string.show_uploaded_playlist)) },
                        trailingContent = {
                            Switch(
                                checked = showUploadedPlaylist,
                                onCheckedChange = onShowUploadedPlaylistChange,
                                thumbContent = {
                                    Icon(
                                        painter =
                                            painterResource(
                                                id = if (showUploadedPlaylist) R.drawable.check else R.drawable.close,
                                            ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowUploadedPlaylistChange(!showUploadedPlaylist) },
                    ),
                ),
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (showExperimentalLyricsBetaDialog) {
            DefaultDialog(
                onDismiss = { showExperimentalLyricsBetaDialog = false },
                title = { Text(stringResource(R.string.experimental_lyrics_beta_title)) },
                buttons = {
                    TextButton(onClick = { showExperimentalLyricsBetaDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = {
                        showExperimentalLyricsBetaDialog = false
                        onExperimentalLyricsChange(true)
                    }) {
                        Text(stringResource(R.string.enable))
                    }
                },
            ) {
                Text(stringResource(R.string.experimental_lyrics_beta_message))
            }
        }
    }

    TopAppBar(
        title = { Text(stringResource(R.string.appearance)) },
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

enum class DarkMode {
    ON,
    OFF,
    AUTO,
}

enum class NavigationTab {
    HOME,
    SEARCH,
    LIBRARY,
}

enum class LyricsPosition {
    LEFT,
    CENTER,
    RIGHT,
}

enum class PlayerTextAlignment {
    SIDED,
    CENTER,
}

/**
 * The one-line report the Canvas check row shows: what the last lookup did and
 * how long it took. The row exists to answer "why is there no canvas for this
 * song", so it says the song and the outcome rather than staying silent until
 * the dialog is opened.
 */
@Composable
private fun canvasCheckSummary(lookup: CanvasDiagnostics.Lookup?): String {
    if (lookup == null) return stringResource(R.string.canvas_check_none)

    val who = if (lookup.artist.isBlank()) lookup.title else "${lookup.title} — ${lookup.artist}"
    val elapsed = lookup.elapsedMillis.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val chosen = lookup.chosenProvider
    return if (chosen == null) {
        stringResource(R.string.canvas_check_summary_none, who, elapsed)
    } else {
        stringResource(R.string.canvas_check_summary_shown, who, chosen, elapsed)
    }
}

/**
 * The canvas check's report: the last few lookups, and for each one what every
 * provider said and why it was used or refused.
 *
 * This is the surface that makes the check legible. On screen a song with no
 * canvas, a song whose canvas was refused for belonging to another track, and a
 * song whose clip simply stopped serving all look the same — the still artwork.
 * Here they are three different lines, which is the whole point of checking in
 * one place.
 */
@Composable
private fun CanvasCheckDialog(onDismiss: () -> Unit) {
    val lookups by CanvasDiagnostics.lookups.collectAsStateWithLifecycle()

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.canvas_check_dialog_title)) },
        buttons = {
            if (lookups.isNotEmpty()) {
                TextButton(onClick = { CanvasDiagnostics.clear() }) {
                    Text(stringResource(R.string.canvas_check_clear))
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        if (lookups.isEmpty()) {
            Text(
                text = stringResource(R.string.canvas_check_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                lookups.forEach { lookup -> CanvasCheckEntry(lookup) }
            }
        }
    }
}

/** One lookup: the song, what the URL is known to do, and every provider's answer. */
@Composable
private fun CanvasCheckEntry(lookup: CanvasDiagnostics.Lookup) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
    ) {
        Text(
            text = lookup.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (lookup.artist.isNotBlank()) {
            Text(
                text = lookup.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val elapsed = lookup.elapsedMillis.coerceIn(0L, Int.MAX_VALUE.toLong())
        Text(
            text =
                stringResource(canvasHealthLabelResource(lookup.health)) +
                    " · ${lookup.style} · $elapsed ms",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        lookup.answers.forEach { answer ->
            val verdict = stringResource(canvasVerdictLabelResource(answer.verdict))
            val claimed = answer.claimed?.let { stringResource(R.string.canvas_check_claimed, it) }
            Text(
                text =
                    listOfNotNull("${answer.provider}: $verdict", claimed)
                        .joinToString("  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun canvasVerdictLabelResource(verdict: CanvasDiagnostics.Verdict): Int =
    when (verdict) {
        CanvasDiagnostics.Verdict.MATCHED -> R.string.canvas_check_verdict_matched
        CanvasDiagnostics.Verdict.UNVERIFIED -> R.string.canvas_check_verdict_unverified
        CanvasDiagnostics.Verdict.WRONG_SONG -> R.string.canvas_check_verdict_wrong_song
        CanvasDiagnostics.Verdict.EMPTY -> R.string.canvas_check_verdict_empty
        CanvasDiagnostics.Verdict.FAILED -> R.string.canvas_check_verdict_failed
        CanvasDiagnostics.Verdict.DEAD_URL -> R.string.canvas_check_verdict_dead_url
    }

private fun canvasHealthLabelResource(health: CanvasUrlHealth): Int =
    when (health) {
        CanvasUrlHealth.PLAYABLE -> R.string.canvas_check_health_playable
        CanvasUrlHealth.UNPLAYABLE -> R.string.canvas_check_health_unplayable
        CanvasUrlHealth.UNKNOWN -> R.string.canvas_check_health_unknown
    }

/** Clip extensions the greeting animation picker accepts. */
private val GreetingAnimationExtensions = setOf("mp4", "gif", "mov", "webm")

/** Hard ceiling for an imported clip; the guidance in the picker names the same limit. */
private const val GreetingAnimationMaxBytes = 10L * 1024L * 1024L

private sealed interface GreetingAnimationImport {
    data class Imported(val path: String, val name: String) : GreetingAnimationImport
    data object Unsupported : GreetingAnimationImport
    data object TooLarge : GreetingAnimationImport
    data object Failed : GreetingAnimationImport
}

/**
 * Copies a picked clip into the app's own files directory so the greeting card
 * can keep playing it after the picker's temporary URI grant expires.
 *
 * Runs on an IO dispatcher. Writes through a `.part` file so a failed or
 * oversize import never clobbers the clip that was already there.
 */
private fun copyGreetingAnimation(activity: Activity, uri: Uri): GreetingAnimationImport {
    val resolver = activity.contentResolver
    val displayName = queryDisplayName(activity, uri)
    val extension =
        displayName
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it in GreetingAnimationExtensions }
            ?: greetingAnimationExtensionForMimeType(resolver.getType(uri))
            ?: return GreetingAnimationImport.Unsupported
    val target = File(activity.filesDir, "greeting_animation.$extension")
    val partial = File(activity.filesDir, "greeting_animation.$extension.part")
    return try {
        var total = 0L
        var tooLarge = false
        val source = resolver.openInputStream(uri) ?: return GreetingAnimationImport.Failed
        source.use { input ->
            partial.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > GreetingAnimationMaxBytes) {
                        tooLarge = true
                        break
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
        if (tooLarge) {
            partial.delete()
            return GreetingAnimationImport.TooLarge
        }
        if (total == 0L) {
            partial.delete()
            return GreetingAnimationImport.Failed
        }
        if (target.exists()) target.delete()
        if (!partial.renameTo(target)) {
            partial.delete()
            return GreetingAnimationImport.Failed
        }
        // One clip slot: drop older copies that used a different extension.
        GreetingAnimationExtensions
            .map { File(activity.filesDir, "greeting_animation.$it") }
            .filter { it != target && it.exists() }
            .forEach { it.delete() }
        GreetingAnimationImport.Imported(
            path = target.absolutePath,
            name = displayName?.takeIf { it.isNotBlank() } ?: target.name,
        )
    } catch (_: Exception) {
        partial.delete()
        GreetingAnimationImport.Failed
    }
}

/** The provider's own display name for a picked file, falling back to the URI tail. */
private fun queryDisplayName(activity: Activity, uri: Uri): String? =
    runCatching {
        activity.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }

private fun greetingAnimationExtensionForMimeType(mimeType: String?): String? =
    when (mimeType?.lowercase()) {
        "video/mp4", "video/m4v" -> "mp4"
        "image/gif" -> "gif"
        "video/quicktime" -> "mov"
        "video/webm" -> "webm"
        else -> null
    }

/**
 * The greeting animation picker: import row, clip guidance, then the built-in
 * clips and the listener's imported file. The imported filename stands in for
 * the custom row's title and the import row's subtitle once one exists.
 */
@Composable
private fun GreetingAnimationDialog(
    selected: GreetingAnimation,
    customPath: String,
    customName: String,
    onSelect: (GreetingAnimation) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasCustomClip = customPath.isNotBlank()
    val customTitle =
        if (customName.isNotBlank()) {
            customName
        } else {
            stringResource(R.string.greeting_animation_custom_title)
        }

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.greeting_animation_title)) },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                // Tall guidance plus every clip row can outgrow a short screen;
                // the picker scrolls instead of clipping its last row.
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.greeting_animation_guidance_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.greeting_animation_guidance_length),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.greeting_animation_guidance_format),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                onClick = onImport,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.upload),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (hasCustomClip) R.string.greeting_animation_import_replace
                                else R.string.greeting_animation_import_action
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (hasCustomClip && customName.isNotBlank()) {
                                customName
                            } else {
                                stringResource(R.string.greeting_animation_import_desc)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            GreetingAnimation.entries.forEach { animation ->
                val isCustom = animation == GreetingAnimation.CUSTOM
                val enabled = !isCustom || hasCustomClip
                val isSelected = selected == animation
                val title = when (animation) {
                    GreetingAnimation.OFF -> stringResource(R.string.greeting_animation_off_title)
                    GreetingAnimation.BOHO_HOME -> stringResource(R.string.greeting_animation_boho_title)
                    GreetingAnimation.STREET_MARKET -> stringResource(R.string.greeting_animation_market_title)
                    GreetingAnimation.CUSTOM -> if (hasCustomClip) customTitle else stringResource(R.string.greeting_animation_custom_title)
                }
                val description = when (animation) {
                    GreetingAnimation.OFF -> stringResource(R.string.greeting_animation_off_desc)
                    GreetingAnimation.CUSTOM -> stringResource(
                        if (hasCustomClip) R.string.greeting_animation_custom_desc
                        else R.string.greeting_animation_custom_none
                    )
                    else -> stringResource(R.string.greeting_animation_builtin_desc)
                }
                val contentColor =
                    if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                val secondaryColor =
                    if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)

                Surface(
                    onClick = { onSelect(animation) },
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            enabled = enabled,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The icon picker's row preview. Launcher icons are adaptives on API 26+, which
 * Compose cannot paint straight from a resource id, so each one is rasterised
 * once per dialog and drawn as a rounded tile.
 */
@Composable
private fun AppIconPreview(icon: AppIcon) {
    val context = LocalContext.current
    val bitmap = remember(icon) {
        ContextCompat.getDrawable(context, icon.previewRes)
            ?.toBitmap(width = 72, height = 72)
            ?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp)),
        )
    }
}
