/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Home header: one rose card holding the time-based greeting — "Good morning" /
 * "Good afternoon" / "Good evening", picked from the device clock — above the
 * listener's first name.
 *
 * The card is the whole header. The app's own top bar already draws the Glossy
 * wordmark and its actions, so this section adds no second brand row of its own:
 * no wordmark, no action pill, no ghosted app name and no per-user controls
 * inside the card. It is the greeting and the name, nothing else.
 *
 * Optionally the card carries a loop of video behind that type — picked in
 * Settings › Appearance › Home Screen Layout, where the slider beside it sets
 * how strongly the clip shows (two thirds by default). The clip is decoration:
 * silent, unclickable, and finished with a light scrim, so the greeting and the
 * name keep the contrast they have on the plain card. With Reduce animation on,
 * or the system's animations off, the plain card simply draws.
 *
 * Colours come from [GlossyPalette], so the card follows the skin: the rose
 * gradient of the design is the Materialistic theme's `primaryContainer` band,
 * and the ink on top is the matching `onPrimaryContainer`.
 */
package com.jay.glossy.ui.component

import android.content.Context
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.jay.glossy.R
import com.jay.glossy.constants.CustomGreetingAnimationNameKey
import com.jay.glossy.constants.CustomGreetingAnimationPathKey
import com.jay.glossy.constants.DefaultGreetingAnimationOpacity
import com.jay.glossy.constants.GreetingAnimation
import com.jay.glossy.constants.GreetingAnimationKey
import com.jay.glossy.constants.GreetingAnimationOpacityKey
import com.jay.glossy.ui.theme.GlossyDimens
import com.jay.glossy.ui.theme.GlossyPalette
import com.jay.glossy.ui.theme.OutfitFontFamily
import com.jay.glossy.utils.rememberEnumPreference
import com.jay.glossy.utils.rememberPreference
import com.kyant.backdrop.Backdrop
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Home header: the greeting card, and nothing else. */
@Composable
fun GreetingSection(
    userName: String,
    glassBackdrop: Backdrop? = null,
) {
    val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = stringResource(
        when (currentHour) {
            in 5..11 -> R.string.glossy_good_morning
            in 12..16 -> R.string.glossy_good_afternoon
            else -> R.string.glossy_good_evening
        }
    )
    val firstName = remember(userName) {
        userName.trim().substringBefore(' ').takeIf { it.isNotBlank() } ?: userName
    }

    // A filled band means the skin wants a tonal header — Material 3's
    // primaryContainer — and the ink has to come from onPrimaryContainer rather
    // than the page's own onSurface. A skin without a band falls back to its
    // accent soft surface so the card still reads as a card.
    val band = GlossyPalette.HeaderBand
    val tonal = band.alpha > 0f
    val fill = if (tonal) band else GlossyPalette.AccentSoft
    val ink = if (tonal) GlossyPalette.OnHeaderBand else GlossyPalette.TextPrimary

    val cardShape = RoundedCornerShape(22.dp)

    val (greetingAnimation) = rememberEnumPreference(
        GreetingAnimationKey,
        defaultValue = GreetingAnimation.OFF,
    )
    // Custom animation path and name
    val (customAnimationPath) = rememberPreference(
        CustomGreetingAnimationPathKey,
        defaultValue = "",
    )
    val (customAnimationName) = rememberPreference(
        CustomGreetingAnimationNameKey,
        defaultValue = "",
    )
    // The listener's own strength for the clip, chosen in Settings › Appearance.
    // Applied to the video alone so the gradient, the wash and the type keep the
    // contrast they were tuned for.
    val (greetingOpacity) = rememberPreference(
        GreetingAnimationOpacityKey,
        defaultValue = DefaultGreetingAnimationOpacity,
    )
    // Reduce animation is a promise, not a suggestion: the clip is not composed
    // at all when it is on, so the card keeps its still gradient.
    val motionAllowed = rememberAmbientMotionEnabled()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = GlossyDimens.ScreenPadding,
                end = GlossyDimens.ScreenPadding,
                top = 10.dp,
                bottom = 4.dp,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(cardShape)
                .then(
                    if (glassBackdrop != null) {
                        Modifier.liquidGlassSurface(
                            backdrop = glassBackdrop,
                            shape = cardShape,
                            tint = fill.copy(alpha = 0.36f),
                        )
                    } else {
                        Modifier.background(
                            Brush.linearGradient(
                                colors = listOf(fill, lerp(fill, Color.White, 0.12f)),
                            ),
                        )
                    },
                ),
        ) {
            if (greetingAnimation != GreetingAnimation.OFF && motionAllowed) {
                // The clip is a mood, not a picture: it is drawn bright enough
                // to read as motion, then the card's own colour is washed back
                // over it so the type never has to compete with a bright frame.
                GreetingVideoLoop(
                    animation = greetingAnimation,
                    opacity = greetingOpacity,
                    customPath = if (greetingAnimation == GreetingAnimation.CUSTOM) customAnimationPath else "",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cardShape),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    fill.copy(alpha = 0.45f),
                                    fill.copy(alpha = 0.20f),
                                ),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                Text(
                    text = greeting,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ink.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = firstName,
                    fontFamily = OutfitFontFamily,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * One muted, looping clip behind the greeting.
 *
 * The player lives as long as the card is composed: scrolled away, it is
 * released, and started over when the card comes back. It also follows the
 * window — a home screen left behind must not keep decoding frames — and it
 * never touches audio.
 */
@Composable
private fun GreetingVideoLoop(
    animation: GreetingAnimation,
    opacity: Float,
    customPath: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // GIF is an image format Media3 cannot extract, so an imported GIF skips
    // ExoPlayer and is drawn frame by frame instead.
    if (animation == GreetingAnimation.CUSTOM &&
        customPath.isNotBlank() &&
        customPath.endsWith(".gif", ignoreCase = true)
    ) {
        GreetingGifLoop(
            path = customPath,
            opacity = opacity,
            modifier = modifier,
        )
        return
    }

    val mediaItem = when (animation) {
        GreetingAnimation.BOHO_HOME -> {
            MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(R.raw.greeting_boho))
        }
        GreetingAnimation.STREET_MARKET -> {
            MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(R.raw.greeting_market))
        }
        GreetingAnimation.CUSTOM -> {
            if (customPath.isNotBlank()) {
                MediaItem.fromUri(customPath)
            } else {
                return
            }
        }
        GreetingAnimation.OFF -> return
    }

    val exoPlayer = remember(mediaItem) {
        // Two of the bundled clips ship with their own audio track. Turning the
        // volume down only silences the output: the track is still decoded and
        // ExoPlayer still asks for audio focus. Deselecting the audio type is
        // what makes the loop decoration in fact as well as in name, so it can
        // never speak over whatever the listener is playing.
        val videoOnlySelector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build(),
            )
        }
        ExoPlayer.Builder(context)
            .setTrackSelector(videoOnlySelector)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus= */ false)
            .build()
            .apply {
                setMediaItem(mediaItem)
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                playWhenReady = true
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> exoPlayer.playWhenReady = true
                Lifecycle.Event.ON_STOP -> exoPlayer.playWhenReady = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            (LayoutInflater.from(viewContext)
                .inflate(R.layout.view_greeting_video, null) as PlayerView).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                // A still frame is shown by the gradient underneath if the clip
                // has not decoded yet, so there is no black flash to cover up.
                player = exoPlayer
            }
        },
        // Set on every frame of the preference flow rather than once in the
        // factory: dragging the slider has to move the clip immediately.
        update = { view -> view.alpha = opacity.coerceIn(0.05f, 1f) },
    )
}

/**
 * Loops an imported GIF behind the greeting.
 *
 * GIF is not a container Media3 can extract, so it never goes through
 * ExoPlayer. Android 9+ decodes it into an [AnimatedImageDrawable] (native
 * frame timing, hardware drawn); older releases fall back to [Movie]. Decoding
 * runs off the main thread either way.
 */
@Composable
private fun GreetingGifLoop(
    path: String,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        DecodedGreetingGif(path = path, opacity = opacity, modifier = modifier)
    } else {
        LegacyGreetingGif(path = path, opacity = opacity, modifier = modifier)
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeGreetingGif(path: String): Drawable? =
    runCatching {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path)))?.also { drawable ->
            if (drawable is AnimatedImageDrawable) {
                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            }
        }
    }.getOrNull()

@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun DecodedGreetingGif(
    path: String,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val drawable =
        produceState<Drawable?>(initialValue = null, path) {
            value = withContext(Dispatchers.IO) { decodeGreetingGif(path) }
        }.value
    val imageView = remember(context) {
        ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
    }

    DisposableEffect(lifecycleOwner, imageView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> (imageView.drawable as? AnimatedImageDrawable)?.start()
                Lifecycle.Event.ON_STOP -> (imageView.drawable as? AnimatedImageDrawable)?.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (imageView.drawable as? AnimatedImageDrawable)?.stop()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { imageView },
        update = { view ->
            if (view.drawable !== drawable) {
                view.setImageDrawable(drawable)
                // A decode that finishes while the window is stopped must not
                // start animating in the background; ON_START picks it up.
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    (drawable as? AnimatedImageDrawable)?.start()
                }
            }
            view.alpha = opacity.coerceIn(0.05f, 1f)
        },
    )
}

/**
 * Android 8.x path for [GreetingGifLoop]: decodes with [Movie] and ticks the
 * frames by hand while the view is attached and the window is started.
 */
@Composable
private fun LegacyGreetingGif(
    path: String,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val movie =
        produceState<Movie?>(initialValue = null, path) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching { Movie.decodeFile(path) }.getOrNull()
                }
        }.value
    val gifView = remember(context) { GifLoopView(context) }

    DisposableEffect(lifecycleOwner, gifView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> gifView.setPlaying(true)
                Lifecycle.Event.ON_STOP -> gifView.setPlaying(false)
                else -> Unit
            }
        }
        gifView.setPlaying(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gifView.setPlaying(false)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { gifView },
        update = { view ->
            view.setMovie(movie)
            view.alpha = opacity.coerceIn(0.05f, 1f)
        },
    )
}

/**
 * Draws one [Movie] scaled to fill the view (centre-cropped, matching the
 * PlayerView's `resize_mode="zoom"`) and advances it on the display's frame
 * clock only while it is attached and wanted.
 */
private class GifLoopView(context: Context) : View(context) {
    private var movie: Movie? = null
    private var attached = false
    private var playing = true
    private var running = false
    private var accumulatedMs = 0L
    private var runStartedAtMs = 0L

    private val tick =
        object : Runnable {
            override fun run() {
                if (!running) return
                invalidate()
                postOnAnimation(this)
            }
        }

    init {
        // Skia's Movie painter is only dependable on a software canvas; the
        // card is a single 104dp strip, so the offscreen layer costs little.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setMovie(value: Movie?) {
        if (movie === value) return
        val now = SystemClock.uptimeMillis()
        if (running) {
            accumulatedMs += now - runStartedAtMs
            running = false
            removeCallbacks(tick)
        }
        movie = value
        accumulatedMs = 0L
        if (shouldRun()) {
            runStartedAtMs = now
            running = true
            postOnAnimation(tick)
        }
        invalidate()
    }

    fun setPlaying(value: Boolean) {
        if (playing == value) return
        playing = value
        syncRunning()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        syncRunning()
    }

    override fun onDetachedFromWindow() {
        attached = false
        syncRunning()
        super.onDetachedFromWindow()
    }

    private fun shouldRun(): Boolean =
        attached && playing && (movie?.duration() ?: 0) > 0

    private fun syncRunning() {
        val shouldRun = shouldRun()
        if (shouldRun == running) return
        val now = SystemClock.uptimeMillis()
        if (shouldRun) {
            runStartedAtMs = now
            running = true
            removeCallbacks(tick)
            postOnAnimation(tick)
        } else {
            accumulatedMs += now - runStartedAtMs
            running = false
            removeCallbacks(tick)
        }
    }

    private fun elapsedMs(): Long =
        if (running) accumulatedMs + (SystemClock.uptimeMillis() - runStartedAtMs) else accumulatedMs

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val gif = movie ?: return
        val gifWidth = gif.width()
        val gifHeight = gif.height()
        val viewWidth = width
        val viewHeight = height
        if (gifWidth <= 0 || gifHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return

        val duration = gif.duration()
        gif.setTime(if (duration > 0) (elapsedMs() % duration).toInt() else 0)
        val scale = maxOf(viewWidth.toFloat() / gifWidth, viewHeight.toFloat() / gifHeight)
        val dx = (viewWidth - gifWidth * scale) / 2f
        val dy = (viewHeight - gifHeight * scale) / 2f
        val save = canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        gif.draw(canvas, 0f, 0f)
        canvas.restoreToCount(save)
    }
}
