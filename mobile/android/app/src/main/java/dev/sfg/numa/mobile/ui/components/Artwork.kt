/*
 * Copyright (C) 2026 SFG545
 *
 * This file is part of Numa.
 *
 * Numa is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * Numa is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
 * A PARTICULAR PURPOSE. See the GNU Affero General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.sfg.numa.mobile.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.PowerManager
import android.os.Trace
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.TextureView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.painter.Painter
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import dev.sfg.numa.connect.R
import dev.sfg.numa.mobile.artwork.artworkCandidates
import dev.sfg.numa.mobile.artwork.highResolutionArtworkUrl
import dev.sfg.numa.mobile.download.AnimatedArtworkCache
import dev.sfg.numa.mobile.ui.theme.NumaColors
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

@Composable
internal fun rememberArtworkForeground(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return foreground
}

@Composable
internal fun rememberArtworkThermalPressure(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var status by remember(power) {
        mutableStateOf(power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE)
    }
    var limited by remember(power) { mutableStateOf(status >= PowerManager.THERMAL_STATUS_MODERATE) }
    DisposableEffect(power) {
        val listener = PowerManager.OnThermalStatusChangedListener { status = it }
        power?.addThermalStatusListener(context.mainExecutor, listener)
        onDispose { power?.removeThermalStatusListener(listener) }
    }
    val warm = status >= PowerManager.THERMAL_STATUS_MODERATE
    LaunchedEffect(warm) {
        if (!warm && limited) delay(30_000)
        limited = warm
    }
    return limited
}

@Composable
fun RemoteArtwork(
    url: String,
    description: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallbackUrl: String = "",
    recoverySources: List<suspend () -> List<String>> = emptyList(),
    decodePixels: Int? = null,
    preferLargeVideoFrame: Boolean = false,
    loadingArtwork: Painter? = null,
    thumbnailPixels: Int? = null,
    onArtworkReady: ((Painter) -> Unit)? = null,
) {
    val context = LocalContext.current
    val sourcePixels = thumbnailPixels ?: 540
    val initialCandidates = remember(url, fallbackUrl, preferLargeVideoFrame, sourcePixels) {
        (artworkCandidates(url, sourcePixels, preferLargeVideoFrame) +
            artworkCandidates(fallbackUrl, sourcePixels, preferLargeVideoFrame)).distinct()
    }
    var candidates by remember(initialCandidates, recoverySources) { mutableStateOf(initialCandidates) }
    var attempt by remember(initialCandidates, recoverySources) { mutableStateOf(0) }
    var recoveryIndex by remember(initialCandidates, recoverySources) { mutableStateOf(0) }
    val source = candidates.getOrNull(attempt)
    var artworkReady by remember(source) { mutableStateOf(false) }
    val recover = recoverySources.getOrNull(recoveryIndex)
    if (source == null && recover != null) {
        LaunchedEffect(initialCandidates, recoverySources, recoveryIndex) {
            val recovered = try {
                recover().flatMap { artworkCandidates(it, sourcePixels) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            candidates = (candidates + recovered).distinct()
            recoveryIndex += 1
        }
    }
    Box(modifier.background(NumaColors.Bark), contentAlignment = Alignment.Center) {
        // Coil's request starts after measurement. Draw the retained cover from the first
        // frame, including when metadata temporarily supplies no usable image URL.
        if (loadingArtwork != null && !artworkReady) {
            Image(
                painter = loadingArtwork,
                contentDescription = description.takeIf { source == null },
                modifier = Modifier.matchParentSize(),
                contentScale = contentScale,
                alignment = alignment,
            )
        }
        if (source != null) {
            AsyncImage(
                model = remember(context, source, decodePixels, thumbnailPixels) {
                    artworkRequest(context, source, decodePixels ?: thumbnailPixels, crossfade = thumbnailPixels == null)
                },
                contentDescription = description,
                contentScale = contentScale,
                alignment = alignment,
                placeholder = loadingArtwork,
                error = loadingArtwork,
                onSuccess = {
                    artworkReady = true
                    onArtworkReady?.invoke(it.painter)
                },
                onError = { error ->
                    if (candidates.getOrNull(attempt) == error.result.request.data) attempt += 1
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun artworkRequest(
    context: android.content.Context,
    url: String,
    decodePixels: Int? = null,
    crossfade: Boolean = true,
): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .apply { if (decodePixels != null) size(decodePixels, decodePixels) }
    .crossfade(if (crossfade) 150 else 0)
    .build()


/** Slow, blurred artwork motion ported from desktop's ambient Pixi backdrop. */
@Composable
fun AmbientArtworkHaze(
    artworkUrl: String,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    val foreground = rememberArtworkForeground()
    val transition = rememberInfiniteTransition(label = "numa haze")
    val drift by transition.animateFloat(
        initialValue = -0.025f,
        targetValue = 0.025f,
        animationSpec = infiniteRepeatable(tween(18_000), RepeatMode.Reverse),
        label = "haze drift",
    )
    if (artworkUrl.isNotBlank()) {
        val context = LocalContext.current
        AsyncImage(
            model = artworkRequest(context, highResolutionArtworkUrl(artworkUrl, 720)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 0.32f
                    scaleX = 1.34f
                    scaleY = 1.34f
                    val active = moving && foreground
                    translationX = size.width * if (active) drift else 0f
                    translationY = size.height * if (active) -drift else 0f
                }
                .blur(64.dp),
        )
    }
}

/** Plays optional HLS/video artwork silently; the still artwork stays beneath it. */
@Composable
@UnstableApi
fun AnimatedArtworkVideo(
    url: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onFrame: ((Bitmap) -> Unit)? = null,
    canSampleFrame: (() -> Boolean)? = null,
    alignment: Alignment = Alignment.Center,
    /** Display width over height, reported once the stream's size is known. */
    onVideoAspect: ((Float) -> Unit)? = null,
    fitContent: Boolean = false,
    letterboxColor: Color = Color.Transparent,
    onMotionReady: (() -> Unit)? = null,
    onMotionUnavailable: (() -> Unit)? = null,
    firstFrameFadeMillis: Int = 400,
    onMotionOpaque: ((Boolean) -> Unit)? = null,
    preferHd: Boolean = false,
) {
    if (url.isBlank()) return
    if (!rememberArtworkForeground()) return
    val playing = active
    // GIF covers chosen by the user are not video; the platform decoder animates them.
    if (isGifArtwork(url)) {
        AnimatedGifArtwork(url, playing, modifier.background(letterboxColor), fitContent)
        return
    }
    val currentOnVideoAspect by rememberUpdatedState(onVideoAspect)
    val currentOnFrame by rememberUpdatedState(onFrame)
    val currentCanSampleFrame by rememberUpdatedState(canSampleFrame)
    val currentOnMotionReady by rememberUpdatedState(onMotionReady)
    val currentOnMotionUnavailable by rememberUpdatedState(onMotionUnavailable)
    val currentOnMotionOpaque by rememberUpdatedState(onMotionOpaque)
    val context = LocalContext.current
    val thermalPressure = rememberArtworkThermalPressure()
    var failed by remember(url) { mutableStateOf(false) }
    var firstFrameReady by remember(url) { mutableStateOf(false) }
    val remote = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
    val graph = remember(context, remote) { if (remote) dev.sfg.numa.mobile.NumaGraph.from(context) else null }
    val connection = graph?.networkMonitor?.validatedConnection
    var attemptedConnection by remember(url) { mutableStateOf<Long?>(null) }
    if (failed) {
        if (connection != null) LaunchedEffect(url, attemptedConnection) {
            connection.first { it != null && it != attemptedConnection }
            failed = false
        }
        return
    }

    val player = remember(context, preferHd) {
        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context)
            .setDataSourceFactory(AnimatedArtworkCache.dataSourceFactory(context))

        // Bound decorative buffering independently of music playback.
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_000, 10_000, 120, 240)
            .setTargetBufferBytes(12 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        // Avoid decoding 4K/high-frame-rate artwork on a phone.
        val trackSelector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setTrackSelector(trackSelector)
            .build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
            }
    }

    LaunchedEffect(player, thermalPressure, preferHd) {
        val maxSize = if (thermalPressure) 1280 else 1920
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(maxSize, maxSize)
            .setMaxVideoFrameRate(if (thermalPressure) 24 else 30)
            .setMaxVideoBitrate(if (thermalPressure) 2_500_000 else if (preferHd) 8_500_000 else 6_000_000)
            .setForceHighestSupportedBitrate(preferHd && !thermalPressure)
            .build()
    }

    LaunchedEffect(url, playing) {
        if (player.currentMediaItem?.localConfiguration?.uri?.toString() != url) {
            if (graph != null) {
                // Rapid skips cancel obsolete artwork loads before opening a network stream.
                delay(250)
                withTimeoutOrNull(4_000) { graph.playbackBuffering.first { !it } }
            }
            attemptedConnection = connection?.value
            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .apply {
                    if (url.contains(".m3u8")) {
                        setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                    } else if (url.contains(".mp4")) {
                        setMimeType(androidx.media3.common.MimeTypes.VIDEO_MP4)
                    }
                }
                .build()
            player.setMediaItem(mediaItem)
            player.prepare()
        }
        player.playWhenReady = playing
    }

    DisposableEffect(player) {
        onDispose { retireArtworkPlayer(player) }
    }

    DisposableEffect(player, url) {
        val listener = object : Player.Listener {
            private fun isCurrentSource() = player.currentMediaItem?.localConfiguration?.uri?.toString() == url

            override fun onRenderedFirstFrame() {
                if (!isCurrentSource()) return
                firstFrameReady = true
                currentOnMotionReady?.invoke()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (isCurrentSource() && videoSize.width > 0 && videoSize.height > 0) {
                    currentOnVideoAspect?.invoke(videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isCurrentSource()) return
                Log.w("AnimatedArtwork", "Animated artwork failed; retaining the still image: ${error.message}", error)
                failed = true
                firstFrameReady = false
                currentOnMotionOpaque?.invoke(false)
                currentOnMotionUnavailable?.invoke()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    val animatedAlpha by androidx.compose.runtime.key(url) {
        animateFloatAsState(
            targetValue = if (firstFrameReady) 1f else 0f,
            animationSpec = tween(firstFrameFadeMillis),
            label = "AnimatedArtworkAlpha",
            finishedListener = { currentOnMotionOpaque?.invoke(it == 1f) },
        )
    }

    var playerView by remember(player) { mutableStateOf<PlayerView?>(null) }

    // The texture is the zoom-cropped frame as drawn, so a caller tinting the screen
    // around the video can sample it directly without replaying the crop.
    if (onFrame != null && !thermalPressure) {
        LaunchedEffect(playerView, firstFrameReady, url, playing) {
            val texture = playerView?.videoSurfaceView as? TextureView ?: return@LaunchedEffect
            if (!firstFrameReady || !playing) return@LaunchedEffect
            // TextureView readback waits for the renderer. Let the artwork handoff
            // finish before sampling; the cover palette already supplies the tint.
            delay(FRAME_SAMPLE_SETTLE_MS)
            while (true) {
                while (currentCanSampleFrame?.invoke() == false) delay(96)
                if (texture.isAvailable && texture.width > 0 && texture.height > 0) {
                    val height = (FRAME_SAMPLE_WIDTH * texture.height / texture.width).coerceAtLeast(1)
                    Trace.beginSection("NumaArtwork.sampleVideoFrame")
                    val frame = try {
                        texture.getBitmap(FRAME_SAMPLE_WIDTH, height)
                    } finally {
                        Trace.endSection()
                    }
                    frame?.let { currentOnFrame?.invoke(it) }
                }
                delay(FRAME_SAMPLE_INTERVAL_MS)
            }
        }
    }

    AndroidView(
        factory = { targetContext ->
            val layoutParent = android.widget.FrameLayout(targetContext)
            (LayoutInflater.from(targetContext).inflate(R.layout.animated_artwork_player, layoutParent, false) as PlayerView).apply {
                setVideoSurfaceAlignment(alignment)
                setBackgroundColor(letterboxColor.toArgb())
                resizeMode = if (fitContent) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                this.player = player
                setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                // PlayerView/video surfaces may request that the display stay awake while
                // video is rendering. Canvas is decorative artwork, not foreground video,
                // so it must always respect the user's normal Android screen timeout.
                keepScreenOn = false
                videoSurfaceView?.keepScreenOn = false
                playerView = this
            }
        },
        update = { view ->
            // Compose reuses PlayerView when the source changes. Attach the replacement decoder.
            if (view.player !== player) view.player = player
            view.setBackgroundColor(letterboxColor.toArgb())
            view.resizeMode = if (fitContent) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            view.setVideoSurfaceAlignment(alignment)
            view.alpha = 1f
            // Reassert after player state changes in case Media3 refreshed the surface flags.
            view.keepScreenOn = false
            view.videoSurfaceView?.keepScreenOn = false
        },
        modifier = modifier
            .clipToBounds()
            .graphicsLayer {
                alpha = animatedAlpha
                clip = true
            },
    )
}

private fun retireArtworkPlayer(player: ExoPlayer) {
    // The outgoing surface has already finished its fade. Stop decoding now and
    // let the playback thread begin teardown before the blocking release.
    player.playWhenReady = false
    player.stop()
    Handler(player.applicationLooper).post {
        Trace.beginSection("NumaArtwork.releaseVideo")
        try {
            player.release()
        } finally {
            Trace.endSection()
        }
    }
}

private fun PlayerView.setVideoSurfaceAlignment(alignment: Alignment) {
    val surface = videoSurfaceView ?: return
    val gravity = if (alignment == Alignment.TopCenter) {
        Gravity.TOP or Gravity.CENTER_HORIZONTAL
    } else {
        Gravity.CENTER
    }
    val params = surface.layoutParams as? android.widget.FrameLayout.LayoutParams
        ?: android.widget.FrameLayout.LayoutParams(surface.layoutParams)
    if (params.gravity != gravity) {
        params.gravity = gravity
        surface.layoutParams = params
    }
}

private const val FRAME_SAMPLE_WIDTH = 64
private const val FRAME_SAMPLE_SETTLE_MS = 700L
// Each sample retints the whole backdrop over 500 ms; motion covers rarely change palette faster than this.
private const val FRAME_SAMPLE_INTERVAL_MS = 4_000L

@Composable
fun ArtworkTile(
    url: String,
    description: String,
    modifier: Modifier = Modifier,
    radius: Int = 14,
    alignment: Alignment = Alignment.Center,
    fallbackUrl: String = "",
    recoverySources: List<suspend () -> List<String>> = emptyList(),
    thumbnailSize: Dp? = null,
) {
    RemoteArtwork(
        url = url,
        description = description,
        modifier = modifier.clip(RoundedCornerShape(radius.dp)),
        alignment = alignment,
        fallbackUrl = fallbackUrl,
        recoverySources = recoverySources,
        thumbnailPixels = thumbnailSize?.let { size -> with(LocalDensity.current) { size.roundToPx() } },
    )
}
