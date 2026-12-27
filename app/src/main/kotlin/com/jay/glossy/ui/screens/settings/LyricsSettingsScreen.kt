/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.screens.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.R
import com.jay.glossy.constants.ActiveLyricsAboveArtworkKey
import com.jay.glossy.constants.ActiveLyricsTextPositionKey
import com.jay.glossy.constants.GlobalLyricsOffsetMsKey
import com.jay.glossy.constants.HideStatusBarOnFullscreenKey
import com.jay.glossy.constants.LyricsActiveByRealTimingKey
import com.jay.glossy.constants.LyricsAlwaysShowBackgroundLinesKey
import com.jay.glossy.constants.LyricsAnimationStyle
import com.jay.glossy.constants.LyricsAnimationStyleKey
import com.jay.glossy.constants.LyricsClickKey
import com.jay.glossy.constants.LyricsLineSpacingKey
import com.jay.glossy.constants.LyricsNeutralColorKey
import com.jay.glossy.constants.LyricsPlusLighterKey
import com.jay.glossy.constants.LyricsProgressiveBlurKey
import com.jay.glossy.constants.LyricsScrollKey
import com.jay.glossy.constants.LyricsTextPositionKey
import com.jay.glossy.constants.LyricsTextSizeDefault
import com.jay.glossy.constants.LyricsTextSizeKey
import com.jay.glossy.constants.PreferWordSyncedLyricsKey
import com.jay.glossy.constants.RespectAgentPositioningKey
import com.jay.glossy.constants.ShowLyricsOnPlayerKey
import com.jay.glossy.constants.SubtitleTextSizeKey
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import kotlin.math.roundToInt

private data class ChoiceOption(val id: String, val label: String, val description: String = "")

private fun LyricsAnimationStyle.toMetrolistId(): String =
    when (this) {
        LyricsAnimationStyle.APPLE -> "APPLE"
        LyricsAnimationStyle.BRACCATO -> "BRACCATO"
        LyricsAnimationStyle.EXPRESSIVE, LyricsAnimationStyle.GLOW, LyricsAnimationStyle.SLIDE -> "EXPRESSIVE"
        LyricsAnimationStyle.SIMPLE, LyricsAnimationStyle.FADE, LyricsAnimationStyle.KARAOKE -> "SIMPLE"
        LyricsAnimationStyle.NONE -> "NONE"
    }

private fun metrolistIdToAnimationStyle(id: String): LyricsAnimationStyle =
    when (id) {
        "APPLE" -> LyricsAnimationStyle.APPLE
        "BRACCATO" -> LyricsAnimationStyle.BRACCATO
        "EXPRESSIVE" -> LyricsAnimationStyle.EXPRESSIVE
        "SIMPLE" -> LyricsAnimationStyle.SIMPLE
        "NONE" -> LyricsAnimationStyle.NONE
        else -> LyricsAnimationStyle.APPLE
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSettingsScreen(
    navController: NavController,
) {
    // Alignment
    val (lyricsTextPosition, onLyricsTextPositionChange) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.CENTER)
    val (activeLyricsTextPosition, onActiveLyricsTextPositionChange) = rememberEnumPreference(ActiveLyricsTextPositionKey, LyricsPosition.CENTER)
    val (respectAgentPositioning, onRespectAgentPositioningChange) = rememberPreference(RespectAgentPositioningKey, true)

    // Behavior
    val (preferWordSynced, onPreferWordSyncedChange) = rememberPreference(PreferWordSyncedLyricsKey, true)
    val (globalOffsetMs, onGlobalOffsetMsChange) = rememberPreference(GlobalLyricsOffsetMsKey, 0)
    val (clickToSeek, onClickToSeekChange) = rememberPreference(LyricsClickKey, true)
    val (autoScroll, onAutoScrollChange) = rememberPreference(LyricsScrollKey, true)
    val (showOnPlayer, onShowOnPlayerChange) = rememberPreference(ShowLyricsOnPlayerKey, false)
    val (activeAboveArtwork, onActiveAboveArtworkChange) = rememberPreference(ActiveLyricsAboveArtworkKey, false)
    val (hideStatusBarFullscreen, onHideStatusBarFullscreenChange) = rememberPreference(HideStatusBarOnFullscreenKey, false)

    // Display
    val (neutralColor, onNeutralColorChange) = rememberPreference(LyricsNeutralColorKey, false)
    val (animationStyle, onAnimationStyleChange) = rememberEnumPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.APPLE)
    val (textSize, onTextSizeChange) = rememberPreference(LyricsTextSizeKey, LyricsTextSizeDefault)
    val (alwaysShowBackgroundLines, onAlwaysShowBackgroundLinesChange) = rememberPreference(LyricsAlwaysShowBackgroundLinesKey, false)
    val (lineSpacing, onLineSpacingChange) = rememberPreference(LyricsLineSpacingKey, 1.3f)
    val (subtitleTextSize, onSubtitleTextSizeChange) = rememberPreference(SubtitleTextSizeKey, 16f)

    // Accessibility & Effects
    val (activeByRealTiming, onActiveByRealTimingChange) = rememberPreference(LyricsActiveByRealTimingKey, false)
    val (progressiveBlur, onProgressiveBlurChange) = rememberPreference(LyricsProgressiveBlurKey, false)
    val (plusLighter, onPlusLighterChange) = rememberPreference(LyricsPlusLighterKey, true)

    val positionChoices = remember {
        listOf(
            ChoiceOption("LEFT", "Left"),
            ChoiceOption("CENTER", "Center"),
            ChoiceOption("RIGHT", "Right"),
        )
    }
    val colorChoices = remember {
        listOf(
            ChoiceOption("Theme", "Follow theme"),
            ChoiceOption("Neutral", "Neutral"),
        )
    }
    val animationChoices = remember {
        listOf(
            ChoiceOption("APPLE", "Apple", "Fluid Apple Music syllable sweep with lift and glow"),
            ChoiceOption("BRACCATO", "Braccato", "Crisp syllable-tracked fill with expressive spring focus"),
            ChoiceOption("EXPRESSIVE", "Expressive", "Dynamic luminous highlight with gentle float"),
            ChoiceOption("SIMPLE", "Simple", "Clean, lightweight word-by-word highlight"),
            ChoiceOption("NONE", "None", "Line-level focus without per-word animation"),
        )
    }

    var dialogTitle by remember { mutableStateOf<String?>(null) }
    var dialogChoices by remember { mutableStateOf<List<ChoiceOption>>(emptyList()) }
    var dialogSelected by remember { mutableStateOf("") }
    var dialogOnSelect by remember { mutableStateOf<(String) -> Unit>({}) }

    if (dialogTitle != null) {
        AlertDialog(
            onDismissRequest = { dialogTitle = null },
            title = { Text(dialogTitle.orEmpty()) },
            text = {
                Column {
                    dialogChoices.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    dialogOnSelect(option.id)
                                    dialogTitle = null
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = option.id == dialogSelected,
                                onClick = {
                                    dialogOnSelect(option.id)
                                    dialogTitle = null
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                if (option.description.isNotBlank()) {
                                    Text(
                                        option.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogTitle = null }) { Text("Close") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lyrics") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back")
                    }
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
            // Live Metrolist-style Lyrics Preview Card
            LyricsSettingsLivePreview(
                lyricsPosition = lyricsTextPosition,
                respectAgentPositioning = respectAgentPositioning,
                neutralColor = neutralColor,
                animationStyleId = animationStyle.toMetrolistId(),
                textSize = textSize,
                lineSpacing = lineSpacing,
                subtitleTextSize = subtitleTextSize,
                alwaysShowBackgroundLines = alwaysShowBackgroundLines,
                progressiveBlur = progressiveBlur,
            )

            // 1. ALIGNMENT
            LyricsSectionCard(title = "Alignment") {
                LyricsChoiceItem(
                    title = "Lyrics alignment",
                    value = positionChoices.firstOrNull { it.id == lyricsTextPosition.name }?.label ?: "Center",
                    onClick = {
                        dialogTitle = "Lyrics alignment"
                        dialogChoices = positionChoices
                        dialogSelected = lyricsTextPosition.name
                        dialogOnSelect = { id -> onLyricsTextPositionChange(LyricsPosition.valueOf(id)) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsChoiceItem(
                    title = "Active lyrics alignment",
                    value = positionChoices.firstOrNull { it.id == activeLyricsTextPosition.name }?.label ?: "Center",
                    onClick = {
                        dialogTitle = "Active lyrics alignment"
                        dialogChoices = positionChoices
                        dialogSelected = activeLyricsTextPosition.name
                        dialogOnSelect = { id -> onActiveLyricsTextPositionChange(LyricsPosition.valueOf(id)) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Respect agent positioning",
                    description = "Align duet singers to opposite sides when supported by synced lyrics",
                    checked = respectAgentPositioning,
                    onCheckedChange = onRespectAgentPositioningChange,
                )
            }

            // 2. BEHAVIOR
            LyricsSectionCard(title = "Behavior") {
                LyricsSwitchItem(
                    title = "Prefer word-synced lyrics",
                    description = "Prioritize syllable and word-by-word timed lyrics over line-synced results",
                    checked = preferWordSynced,
                    onCheckedChange = onPreferWordSyncedChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsOffsetStepperItem(
                    offsetMs = globalOffsetMs,
                    onOffsetChange = onGlobalOffsetMsChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Tap to seek",
                    description = "Jump playback to the tapped lyric line",
                    checked = clickToSeek,
                    onCheckedChange = onClickToSeekChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Auto scroll",
                    description = "Keep the active lyric line centered during playback",
                    checked = autoScroll,
                    onCheckedChange = onAutoScrollChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Show lyrics on player",
                    description = "Display the active lyric line directly on the player screen",
                    checked = showOnPlayer,
                    onCheckedChange = onShowOnPlayerChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Active line above artwork",
                    description = "Place the live lyric line above the album artwork",
                    checked = activeAboveArtwork,
                    enabled = showOnPlayer,
                    onCheckedChange = onActiveAboveArtworkChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Hide status bar in fullscreen",
                    description = "Use immersive fullscreen when viewing lyrics",
                    checked = hideStatusBarFullscreen,
                    onCheckedChange = onHideStatusBarFullscreenChange,
                )
            }

            // 3. DISPLAY
            LyricsSectionCard(title = "Display") {
                val colorChoiceId = if (neutralColor) "Neutral" else "Theme"
                LyricsChoiceItem(
                    title = "Lyrics text color",
                    value = colorChoices.first { it.id == colorChoiceId }.label,
                    onClick = {
                        dialogTitle = "Lyrics text color"
                        dialogChoices = colorChoices
                        dialogSelected = colorChoiceId
                        dialogOnSelect = { id -> onNeutralColorChange(id == "Neutral") }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                val animId = animationStyle.toMetrolistId()
                LyricsChoiceItem(
                    title = "Lyrics animation style",
                    value = animationChoices.firstOrNull { it.id == animId }?.label ?: "Apple",
                    onClick = {
                        dialogTitle = "Lyrics animation style"
                        dialogChoices = animationChoices
                        dialogSelected = animId
                        dialogOnSelect = { id -> onAnimationStyleChange(metrolistIdToAnimationStyle(id)) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSliderItem(
                    title = "Lyrics text size",
                    valueLabel = "${textSize.roundToInt()} sp",
                    value = textSize.coerceIn(10f, 40f),
                    valueRange = 10f..40f,
                    defaultValue = LyricsTextSizeDefault,
                    onValueChange = { onTextSizeChange(it.roundToInt().toFloat()) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Always show background vocals",
                    description = "Keep background vocal lines visible even before they start",
                    checked = alwaysShowBackgroundLines,
                    onCheckedChange = onAlwaysShowBackgroundLinesChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSliderItem(
                    title = "Line spacing",
                    valueLabel = "${(lineSpacing * 10).roundToInt() / 10f}x",
                    value = lineSpacing.coerceIn(1.0f, 2.0f),
                    valueRange = 1.0f..2.0f,
                    defaultValue = 1.3f,
                    onValueChange = { onLineSpacingChange((it * 10).roundToInt() / 10f) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSliderItem(
                    title = "Subtitle & translation text size",
                    valueLabel = "${subtitleTextSize.roundToInt()} sp",
                    value = subtitleTextSize.coerceIn(10f, 28f),
                    valueRange = 10f..28f,
                    defaultValue = 16f,
                    onValueChange = { onSubtitleTextSizeChange(it.roundToInt().toFloat()) },
                )
            }

            // 4. ACCESSIBILITY & EFFECTS
            LyricsSectionCard(title = "Accessibility") {
                LyricsSwitchItem(
                    title = "Active by real timing",
                    description = "Dim lines outside their exact active timestamp window",
                    checked = activeByRealTiming,
                    onCheckedChange = onActiveByRealTimingChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Progressive blur",
                    description = "Gradually blur inactive lyrics farther away from the active line",
                    checked = progressiveBlur,
                    onCheckedChange = onProgressiveBlurChange,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsSwitchItem(
                    title = "Plus-lighter blending",
                    description = "Use additive highlights for luminous active lyrics over artwork",
                    checked = plusLighter,
                    onCheckedChange = onPlusLighterChange,
                )
            }

            // 5. SOURCES, TRANSLATION & ROMANIZATION (EXACT METROLIST SUB-SCREENS)
            LyricsSectionCard(title = "Lyrics") {
                LyricsNavItem(
                    iconRes = R.drawable.lyrics,
                    title = "Lyrics sources",
                    description = "Provider priority, toggles, and cached lyrics",
                    onClick = { navController.navigate("settings/lyrics/sources") },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsNavItem(
                    iconRes = R.drawable.translate,
                    title = "AI lyrics translation",
                    description = "Providers, target language, and translation mode",
                    onClick = { navController.navigate("settings/ai") },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                LyricsNavItem(
                    iconRes = R.drawable.language,
                    title = "Romanization",
                    description = "Display romanized scripts and languages",
                    onClick = { navController.navigate("settings/content/romanization") },
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LyricsSettingsLivePreview(
    lyricsPosition: LyricsPosition,
    respectAgentPositioning: Boolean,
    neutralColor: Boolean,
    animationStyleId: String,
    textSize: Float,
    lineSpacing: Float,
    subtitleTextSize: Float,
    alwaysShowBackgroundLines: Boolean,
    progressiveBlur: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "lyricsPreview")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    val align = when (lyricsPosition) {
        LyricsPosition.LEFT -> TextAlign.Start
        LyricsPosition.CENTER -> TextAlign.Center
        LyricsPosition.RIGHT -> TextAlign.End
    }
    val activeColor = if (neutralColor) Color.White else MaterialTheme.colorScheme.primary
    val inactiveColor = if (neutralColor) Color.White.copy(alpha = 0.42f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val previewSize = (textSize * 0.62f).coerceIn(14f, 24f).sp
    val previewLineHeight = (previewSize.value * lineSpacing).sp
    val previewSubSize = (subtitleTextSize * 0.8f).coerceIn(11f, 16f).sp
    val words = remember { listOf("Feel", "the", "rhythm", "come", "alive") }
    val litCount = if (animationStyleId == "NONE") words.size else (sweep * words.size).toInt().coerceIn(1, words.size)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (neutralColor) Color(0xFF16181D) else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Waiting for the night to fall",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = (previewSize.value * 0.86f).sp,
                    lineHeight = previewLineHeight,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = inactiveColor,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (progressiveBlur) Modifier.blur(2.dp) else Modifier),
            )

            Text(
                text = buildAnnotatedString {
                    words.forEachIndexed { idx, word ->
                        val isLit = idx < litCount
                        withStyle(
                            SpanStyle(
                                color = if (isLit) activeColor else inactiveColor,
                                fontWeight = if (isLit) FontWeight.Bold else FontWeight.SemiBold,
                            ),
                        ) {
                            append(word)
                            if (idx < words.lastIndex) append(" ")
                        }
                    }
                },
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = previewSize,
                    lineHeight = previewLineHeight,
                ),
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Preview • $animationStyleId style",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = previewSubSize),
                color = activeColor.copy(alpha = 0.72f),
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )

            if (alwaysShowBackgroundLines) {
                Text(
                    text = "(come alive, come alive)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = (previewSize.value * 0.75f).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = inactiveColor,
                    textAlign = if (respectAgentPositioning) TextAlign.End else align,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun LyricsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun LyricsSwitchItem(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description.isNotBlank()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            thumbContent = {
                Icon(
                    painter = painterResource(if (checked) R.drawable.check else R.drawable.close),
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

@Composable
private fun LyricsChoiceItem(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun LyricsSliderItem(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (kotlin.math.abs(value - defaultValue) > 0.05f) {
                    TextButton(onClick = { onValueChange(defaultValue) }) {
                        Text("Reset")
                    }
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
        )
    }
}

@Composable
private fun LyricsOffsetStepperItem(
    offsetMs: Int,
    onOffsetChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Global lyrics offset", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Shift synced lyrics earlier or later across all songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (offsetMs > 0) "+${offsetMs} ms" else "${offsetMs} ms",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { onOffsetChange((offsetMs - 100).coerceIn(-5000, 5000)) },
                modifier = Modifier.weight(1f),
            ) { Text("-100 ms") }
            TextButton(
                onClick = { onOffsetChange(0) },
                enabled = offsetMs != 0,
            ) { Text("Reset") }
            FilledTonalButton(
                onClick = { onOffsetChange((offsetMs + 100).coerceIn(-5000, 5000)) },
                modifier = Modifier.weight(1f),
            ) { Text("+100 ms") }
        }
    }
}

@Composable
private fun LyricsNavItem(
    iconRes: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(R.drawable.navigate_next),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
