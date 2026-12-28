/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component.metrolistlyrics


import com.jay.glossy.shared.ui.components.lyrics.*
import com.jay.glossy.shared.ui.components.lyrics.words.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jay.glossy.R
import kotlin.math.abs
import kotlin.math.roundToInt

private const val OFFSET_STEP_MS = 50
private const val OFFSET_SLIDER_LIMIT_MS = 3_000
private const val OFFSET_HARD_LIMIT_MS = 30_000

@Composable
fun LyricsOffsetEditor(
    offsetMs: Int,
    onOffsetChange: (Int) -> Unit,
    onDone: (() -> Unit)?,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    title: String = stringResource(R.string.lyrics_offset),
    sliderColors: SliderColors =
        SliderDefaults.colors(
            thumbColor = contentColor,
            activeTrackColor = contentColor,
            inactiveTrackColor = contentColor.copy(alpha = 0.24f),
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        ),
) {
    var input by remember { mutableStateOf(offsetMs.toString()) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(offsetMs) {
        if (input.toIntOrNull() != offsetMs) {
            input = offsetMs.toString()
        }
    }

    fun setOffset(value: Int) {
        val clamped = value.coerceIn(-OFFSET_HARD_LIMIT_MS, OFFSET_HARD_LIMIT_MS)
        input = clamped.toString()
        onOffsetChange(clamped)
    }

    fun adjustOffset(delta: Int) {
        val current = input.toIntOrNull() ?: offsetMs
        setOffset(current + delta)
    }

    val buttonColors =
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = contentColor.copy(alpha = 0.12f),
            contentColor = contentColor,
        )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { setOffset(0) },
                enabled = offsetMs != 0,
            ) {
                Icon(
                    painter = painterResource(R.drawable.replay),
                    contentDescription = "Reset",
                    tint = contentColor.copy(alpha = if (offsetMs != 0) 1f else 0.38f),
                )
            }
            if (onDone != null) {
                FilledTonalIconButton(
                    onClick = {
                        input.toIntOrNull()?.let { setOffset(it) }
                        focusManager.clearFocus()
                        onDone()
                    },
                    colors = buttonColors,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.check),
                        contentDescription = "Done",
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = { adjustOffset(-OFFSET_STEP_MS) },
                colors = buttonColors,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.remove),
                    contentDescription = "Decrease offset by $OFFSET_STEP_MS ms",
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicTextField(
                        value = input,
                        onValueChange = { raw ->
                            val clean =
                                buildString {
                                    raw.forEachIndexed { idx, ch ->
                                        if (ch.isDigit() || (ch == '-' && idx == 0)) append(ch)
                                    }
                                }.take(6)
                            input = clean
                            clean.toIntOrNull()?.let { parsed ->
                                onOffsetChange(parsed.coerceIn(-OFFSET_HARD_LIMIT_MS, OFFSET_HARD_LIMIT_MS))
                            }
                        },
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.displaySmall.copy(
                                color = if (input.toIntOrNull() == null) MaterialTheme.colorScheme.error else contentColor,
                                textAlign = TextAlign.Center,
                            ),
                        cursorBrush = SolidColor(contentColor),
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions =
                            KeyboardActions(
                                onDone = {
                                    input.toIntOrNull()?.let { setOffset(it) } ?: run { input = offsetMs.toString() }
                                    focusManager.clearFocus()
                                },
                            ),
                        modifier =
                            Modifier
                                .widthIn(min = 64.dp, max = 160.dp)
                                .semantics { contentDescription = title },
                    )
                    Text(
                        text = "ms",
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    )
                }

                Text(
                    text =
                        when {
                            offsetMs > 0 -> "Lyrics appear $offsetMs ms earlier"
                            offsetMs < 0 -> "Lyrics appear ${abs(offsetMs)} ms later"
                            else -> "In sync"
                        },
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor.copy(alpha = 0.7f),
                )
            }

            FilledTonalIconButton(
                onClick = { adjustOffset(OFFSET_STEP_MS) },
                colors = buttonColors,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.add),
                    contentDescription = "Increase offset by $OFFSET_STEP_MS ms",
                )
            }
        }

        val range = -OFFSET_SLIDER_LIMIT_MS.toFloat()..OFFSET_SLIDER_LIMIT_MS.toFloat()
        Slider(
            value = offsetMs.toFloat().coerceIn(range),
            onValueChange = { value ->
                setOffset((value / OFFSET_STEP_MS).roundToInt() * OFFSET_STEP_MS)
            },
            valueRange = range,
            steps = 2 * OFFSET_SLIDER_LIMIT_MS / OFFSET_STEP_MS - 1,
            colors = sliderColors,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = title },
        )
    }
}
