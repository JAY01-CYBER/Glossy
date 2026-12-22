/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.component

import com.jay.glossy.R

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jay.glossy.LocalGlassBackdrop
import com.jay.glossy.LocalPlayerAwareWindowInsets
import com.jay.glossy.ui.utils.isScrollingUp
import com.kyant.backdrop.Backdrop

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    lazyListState: LazyListState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
    hideWhenIdle: Boolean = false,
    glassBackdrop: Backdrop? = null,
) {
    val isScrollingUp = lazyListState.isScrollingUp()
    val isFabVisible by remember(visible, isScrollingUp, hideWhenIdle) {
        derivedStateOf {
            // A list that is not moving still reports "scrolling up" — no delta
            // has arrived since the last one, so the comparison leans upwards —
            // which parked the stack over whatever sat in the corner and hid the
            // card button underneath it. [hideWhenIdle] makes the stack exist
            // only while a gesture or fling is actually moving the list up.
            visible && isScrollingUp && (!hideWhenIdle || lazyListState.isScrollInProgress)
        }
    }

    AnimatedVisibility(
        visible = isFabVisible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier =
        Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp)
        ) {
            if (onRecognitionClick != null) {
                SmallFloatingActionButton(
                    onClick = onRecognitionClick,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.recognize_music),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            HideOnScrollFabButton(
                icon = icon,
                onClick = onClick,
                glassBackdrop = glassBackdrop,
            )
        }
    }
}

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    lazyListState: LazyGridState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
    hideWhenIdle: Boolean = false,
    glassBackdrop: Backdrop? = null,
) {
    val isScrollingUp = lazyListState.isScrollingUp()
    val isFabVisible by remember(visible, isScrollingUp, hideWhenIdle) {
        derivedStateOf {
            // A list that is not moving still reports "scrolling up" — no delta
            // has arrived since the last one, so the comparison leans upwards —
            // which parked the stack over whatever sat in the corner and hid the
            // card button underneath it. [hideWhenIdle] makes the stack exist
            // only while a gesture or fling is actually moving the list up.
            visible && isScrollingUp && (!hideWhenIdle || lazyListState.isScrollInProgress)
        }
    }

    AnimatedVisibility(
        visible = isFabVisible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier =
        Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp)
        ) {
            if (onRecognitionClick != null) {
                SmallFloatingActionButton(
                    onClick = onRecognitionClick,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.recognize_music),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            HideOnScrollFabButton(
                icon = icon,
                onClick = onClick,
                glassBackdrop = glassBackdrop,
            )
        }
    }
}

@Composable
fun BoxScope.HideOnScrollFAB(
    visible: Boolean = true,
    scrollState: ScrollState,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    onRecognitionClick: (() -> Unit)? = null,
    hideWhenIdle: Boolean = false,
    glassBackdrop: Backdrop? = null,
) {
    val isScrollingUp = scrollState.isScrollingUp()
    val isFabVisible by remember(visible, isScrollingUp, hideWhenIdle) {
        derivedStateOf {
            // See the LazyListState overload: a settled scroll still reports
            // "up", so [hideWhenIdle] also requires movement.
            visible && isScrollingUp && (!hideWhenIdle || scrollState.isScrollInProgress)
        }
    }

    AnimatedVisibility(
        visible = isFabVisible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier =
        Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp)
        ) {
            if (onRecognitionClick != null) {
                SmallFloatingActionButton(
                    onClick = onRecognitionClick,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mic),
                        contentDescription = stringResource(R.string.recognize_music),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            HideOnScrollFabButton(
                icon = icon,
                onClick = onClick,
                glassBackdrop = glassBackdrop,
            )
        }
    }
}

@Composable
private fun HideOnScrollFabButton(
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    glassBackdrop: Backdrop?,
) {
    if (glassBackdrop != null) {
        val fabShape = RoundedCornerShape(16.dp)
        val glassTint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier
                .clip(fabShape)
                .liquidGlassSurface(
                    backdrop = glassBackdrop,
                    shape = fabShape,
                    tint = glassTint,
                ),
            shape = fabShape,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
            )
        }
    } else {
        FloatingActionButton(
            onClick = onClick,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
            )
        }
    }
}

@Composable
fun BoxScope.GlossyCreatePlaylistFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glassBackdrop = LocalGlassBackdrop.current
    val fabModifier = modifier
        .align(Alignment.BottomEnd)
        .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        )
        .padding(16.dp)
    if (glassBackdrop != null) {
        val fabShape = RoundedCornerShape(16.dp)
        val glassTint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        FloatingActionButton(
            onClick = onClick,
            modifier = fabModifier
                .clip(fabShape)
                .liquidGlassSurface(
                    backdrop = glassBackdrop,
                    shape = fabShape,
                    tint = glassTint,
                ),
            shape = fabShape,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = stringResource(R.string.create_playlist),
            )
        }
    } else {
        FloatingActionButton(
            onClick = onClick,
            modifier = fabModifier,
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = stringResource(R.string.create_playlist),
            )
        }
    }
}
