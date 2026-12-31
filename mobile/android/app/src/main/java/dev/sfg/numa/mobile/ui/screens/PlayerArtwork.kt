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

package dev.sfg.numa.mobile.ui.screens

import dev.sfg.numa.mobile.ui.glass.glassArtworkSource



import dev.sfg.numa.mobile.ui.text.uiText

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.lerp
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.ui.components.AnimatedArtworkVideo
import dev.sfg.numa.mobile.ui.components.KawarpArtworkBackdrop
import dev.sfg.numa.mobile.ui.components.createKawarpArtworkEngine
import dev.sfg.numa.mobile.ui.components.RemoteArtwork
import dev.sfg.numa.mobile.ui.components.ArtworkPalette
import dev.sfg.numa.mobile.ui.components.rememberArtworkPalette
import dev.sfg.numa.mobile.ui.components.rememberArtworkForeground
import dev.sfg.numa.mobile.ui.components.smoothScrimBrush

/**
 * Full-width motion canvas with a faded lower edge behind the playback controls.
 */
@Composable
fun FullBleedPlayerBackdrop(
    track: Track,
    isPlaying: Boolean,
    animatedArtworkEnabled: Boolean,
    /** Hoisted so anything drawn over the backdrop tints from the same sample. */
    palette: ArtworkPalette,
    onVideoFrame: (Bitmap?) -> Unit,
    modifier: Modifier = Modifier,
    /** Use a tiny static cover and AGSL motion instead of decoding full-screen video. */
    warpedArtworkEnabled: Boolean = false,
    reducedBackdropLoad: Boolean = false,
    /** Tablets let Kawarp own the ambient motion; this avoids a second full-rate redraw loop. */
    ambientGlowEnabled: Boolean = true,
    incomingPalette: ArtworkPalette? = null,
    /** Where the cover actually sits, so a dismissal can fly it into the pill. */
    onArtworkBounds: ((Rect) -> Unit)? = null,
    /** 0f outside a transition, rising to 1f at the handoff. Drives the cover handoff. */
    transitionProgress: Float = 0f,
    gesturesEnabled: Boolean = false,
    artworkAlpha: Float = 1f,
    /** Where the controls start over short art, in this layer's px; null when art fills the screen. */
    /** Controls and header bounds in this layer's local coordinates. */
    artworkRoom: Float? = null,
    prepareMotionBehindWarp: Boolean = false,
    revealMotion: Boolean = true,
    onMotionReady: (() -> Unit)? = null,
    onMotionUnavailable: (() -> Unit)? = null,
    artworkTop: Float = 0f,
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onLiked: () -> Unit = {},
    swipe: ArtworkSwipe? = null,
    allowFullBleed: Boolean = true,
    loadingArtwork: Painter? = null,
    onArtworkReady: ((Painter) -> Unit)? = null,
    opaqueCoverBounds: (() -> Rect?)? = null,
) {
    val progress = transitionProgress.coerceIn(0f, 1f)
    val targetBottom = if (incomingPalette != null && progress in 0.001f..0.999f) {
        lerp(palette.bottom, incomingPalette.bottom, progress)
    } else {
        palette.bottom
    }
    val targetDeep = if (incomingPalette != null && progress in 0.001f..0.999f) {
        lerp(palette.deep, incomingPalette.deep, progress)
    } else {
        palette.deep
    }
    val targetAccent = if (incomingPalette != null && progress in 0.001f..0.999f) {
        lerp(palette.accent, incomingPalette.accent, progress)
    } else {
        palette.accent
    }

    val animatedBottom = animateColorAsState(
        targetValue = targetBottom,
        animationSpec = tween(500),
        label = "PaletteBottom",
    )
    val animatedDeep = animateColorAsState(
        targetValue = targetDeep,
        animationSpec = tween(500),
        label = "PaletteDeep",
    )
    val animatedAccent = animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(500),
        label = "PaletteAccent",
    )

    val currentVideo = if (prepareMotionBehindWarp) track.expandedPhoneArtworkUrl() else track.animatedArtworkVerticalUrl
    val currentRich = allowFullBleed && (!warpedArtworkEnabled || prepareMotionBehindWarp) &&
        animatedArtworkEnabled && currentVideo.isNotBlank()
    val showRich = currentRich && revealMotion
    val fullBleedBlend = animateFloatAsState(
        targetValue = if (showRich) 1f else 0f,
        animationSpec = tween(ARTWORK_REVEAL_MS),
        label = "FullBleedBackgroundBlend",
    )
    var lastRichTrack by remember { mutableStateOf(track) }
    if (currentRich) {
        SideEffect { lastRichTrack = track }
    }
    val frameTrack = if (currentRich) track else lastRichTrack
    val useSquareRendition = prepareMotionBehindWarp && frameTrack.usesSquareArtworkInExpandedPhone()
    val motionKey = if (prepareMotionBehindWarp) frameTrack.expandedPhoneArtworkUrl() else frameTrack.animatedArtworkVerticalUrl
    var motionReady by remember(motionKey) { mutableStateOf(false) }
    var motionOpaque by remember(motionKey) { mutableStateOf(false) }
    val waitsForVideo = prepareMotionBehindWarp && motionKey.isNotBlank() &&
        !dev.sfg.numa.mobile.ui.components.isGifArtwork(motionKey)
    val revealWithBackdrop = remember(motionKey, currentRich, prepareMotionBehindWarp) { waitsForVideo && !showRich }
    LaunchedEffect(motionKey, currentRich, motionReady) {
        if (currentRich && motionReady) onMotionReady?.invoke()
    }
    val warpedEngine = remember { lazy { createKawarpArtworkEngine() } }
    val warpTransition = updateTransition(warpedArtworkEnabled, label = "ArtworkWarpVisibility")
    val warpOpacity = warpTransition.animateFloat(
        transitionSpec = { tween(ARTWORK_REVEAL_MS) },
        label = "ArtworkWarpAlpha",
    ) { visible -> if (visible) 1f else 0f }
    fun hasOpaqueWarp(): Boolean =
        warpedArtworkEnabled && warpOpacity.value == 1f && artworkAlpha == 1f &&
            (!prepareMotionBehindWarp || fullBleedBlend.value == 0f) &&
            track.artworkUrl.isNotBlank() && warpedEngine.isInitialized() && warpedEngine.value?.isReady == true

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .glassArtworkSource(priority = 100)

            .then(
                // With a swipe supplied, the body above takes both gestures and this layer only follows.
                if (gesturesEnabled && swipe == null) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { onLiked() })
                        }
                        .pointerInput(Unit) {
                            var dragDistance = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragDistance = 0f },
                                onDragEnd = {
                                    if (dragDistance > 150f) onPrevious()
                                    else if (dragDistance < -150f) onNext()
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    dragDistance += dragAmount
                                }
                            )
                        }
                } else Modifier
            )
            // Motion art scrims into flat deep, so the frame's lower edge meets the same colour.
            .drawWithCache {
                var previousStart = Color.Unspecified
                var previousEnd = Color.Unspecified
                var brush: Brush? = null
                onDrawBehind {
                    // Leave animated colours unobserved while the opaque warp covers them.
                    if (hasOpaqueWarp()) return@onDrawBehind
                    val blend = fullBleedBlend.value
                    val deep = animatedDeep.value
                    if (blend >= 1f) {
                        drawRect(deep)
                    } else {
                        val start = lerp(animatedBottom.value, deep, blend)
                        val currentBrush = brush?.takeIf { start == previousStart && deep == previousEnd }
                            ?: smoothScrimBrush(from = start, to = deep, startFraction = WASH_START).also {
                                previousStart = start
                                previousEnd = deep
                                brush = it
                            }
                        drawRect(currentBrush)
                    }
                }
            },
    ) {
        // Edge-to-edge motion art covers the glow entirely, so skip its redraw loop.
        AnimatedVisibility(
            visible = ambientGlowEnabled && !showRich,
            enter = fadeIn(tween(ARTWORK_REVEAL_MS)),
            exit = fadeOut(tween(ARTWORK_REVEAL_MS)),
        ) {
            val foreground = rememberArtworkForeground()
            val glow = if (isPlaying && foreground) {
                rememberInfiniteTransition(label = "PlayerAmbience").animateFloat(
                    initialValue = 0.28f,
                    targetValue = 0.52f,
                    animationSpec = infiniteRepeatable(tween(9_000), RepeatMode.Reverse),
                    label = "PlayerAmbienceGlow",
                )
            } else null
            // Keep the radial shader and apply the breathing opacity when drawing it.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val brush = Brush.radialGradient(
                            colors = listOf(animatedAccent.value.copy(alpha = 1f), Color.Transparent),
                            radius = AMBIENCE_RADIUS,
                        )
                        onDrawBehind { drawRect(brush, alpha = glow?.value ?: 0.24f) }
                    },
            )
        }

        // Keep this layer mounted through its exit even when the warped backdrop returns.
        run {
            val density = LocalDensity.current
            var videoAspect by remember(motionKey) { mutableStateOf<Float?>(null) }
            var lastVideoAspect by remember { mutableStateOf<Float?>(null) }
            if (currentRich && (motionReady || !waitsForVideo)) {
                val rememberedAspect = videoAspect ?: guessedVideoAspect(track, prepareMotionBehindWarp)
                SideEffect { lastVideoAspect = rememberedAspect }
            }
            var lastArtworkRoom by remember { mutableStateOf(artworkRoom) }
            if (currentRich && artworkRoom != null) {
                SideEffect { lastArtworkRoom = artworkRoom }
            }
            val frame = motionArtworkFrame(
                videoAspect.takeIf { currentRich && (motionReady || !waitsForVideo) }
                    ?: lastVideoAspect.takeIf { !useSquareRendition && (waitsForVideo || !currentRich) }
                    ?: guessedVideoAspect(frameTrack, prepareMotionBehindWarp),
                constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(),
                artworkTop, if (currentRich) artworkRoom else lastArtworkRoom,
                limitSquareCrop = useSquareRendition,
            )
            val edgeFadeStart = if (useSquareRendition) 0.78f else 0.62f
            if (warpedArtworkEnabled || warpTransition.currentState || warpTransition.isRunning) {
                val scene = dev.sfg.numa.mobile.ui.glass.LocalGlassScene.current
                val coverInset = with(density) { 24.dp.toPx() }
                KawarpArtworkBackdrop(
                    artworkUrl = track.artworkUrl,
                    isPlaying = isPlaying && warpedArtworkEnabled,
                    renderScale = if (reducedBackdropLoad) 0.38f else 0.5f,
                    reducedFrameRate = reducedBackdropLoad,
                    engine = warpedEngine.value,
                    opacity = {
                        val strength = if (prepareMotionBehindWarp) 1f - 0.20f * fullBleedBlend.value else 1f
                        warpOpacity.value * artworkAlpha * strength
                    },
                    opaqueCoverBounds = bounds@{
                        if ((scene?.artworkConsumers ?: 0) > 0 || (scene?.snapshotConsumers ?: 0) > 0) return@bounds null
                        // Skip the shader behind the fully opaque part of a settled video.
                        if (prepareMotionBehindWarp && showRich && motionOpaque && fullBleedBlend.value == 1f &&
                            artworkAlpha == 1f && progress == 0f && swipe?.atRest != false
                        ) {
                            Rect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height * edgeFadeStart)
                        } else {
                            opaqueCoverBounds?.invoke()?.takeIf {
                                it.width > coverInset * 2 && it.height > coverInset * 2
                            }?.deflate(coverInset)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val motionAnchor = TransformOrigin(0.5f, 0.28f)
            AnimatedVisibility(
                visible = currentRich,
                enter = if (prepareMotionBehindWarp) fadeIn(tween(0)) else {
                    fadeIn(tween(360)) +
                        scaleIn(tween(390), initialScale = 0.98f, transformOrigin = motionAnchor)
                },
                exit = fadeOut(tween(ARTWORK_REVEAL_MS)) +
                    scaleOut(tween(ARTWORK_REVEAL_MS), targetScale = 0.99f, transformOrigin = motionAnchor),
                modifier = Modifier
                    .offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
                    .size(with(density) { frame.width.toDp() }, with(density) { frame.height.toDp() })
                    .align(Alignment.TopStart)
                    .clipToBounds()
                    .graphicsLayer {
                        // TextureView stays attached while the framed cover remains visible.
                        val reveal = if (prepareMotionBehindWarp && currentRich) fullBleedBlend.value else 1f
                        val scale = 0.985f + 0.015f * reveal
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = motionAnchor
                        alpha = reveal.coerceAtLeast(0.01f) * artworkAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    // Fade the actual artwork to transparency so the same edge blends
                    // into both the animated backdrop and the settled palette.
                    .drawWithCache {
                        val edgeMask = smoothScrimBrush(
                            from = Color.White, to = Color.White.copy(alpha = 0f),
                            startFraction = edgeFadeStart,
                        )
                        onDrawWithContent {
                            drawContent()
                            clipRect(top = size.height * edgeFadeStart) { drawRect(edgeMask, blendMode = BlendMode.DstIn) }
                        }
                    }
                    .onGloballyPositioned {
                        if (showRich) {
                            onArtworkBounds?.invoke(it.boundsInRoot())
                        }
                    },
            ) {
                var lastFrameArtwork by remember { mutableStateOf<Painter?>(null) }
                AnimatedContent(
                    targetState = frameTrack,
                    contentKey = { it.id },
                    transitionSpec = {
                        val bothAnimated = animatedArtworkEnabled &&
                            initialState.animatedArtworkVerticalUrl.isNotBlank() &&
                            targetState.animatedArtworkVerticalUrl.isNotBlank()
                        // The incoming poster is already behind the outgoing one. On
                        // consecutive motion covers, fade just the top layer so the
                        // middle of the dissolve stays opaque and avoids a second layer.
                        val enter = if (bothAnimated) fadeIn(tween(0)) else fadeIn(tween(340))
                        (enter togetherWith fadeOut(tween(260, delayMillis = 80))).using(null)
                    },
                    label = "FullBleedArtworkTransition",
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (motionOpaque && animatedArtworkEnabled) 0f else 1f },
                ) { currentTrack ->
                    // The cover draws back into the screen as the mix builds, then keeps
                    // receding as it hands over while the arriving cover fades up at full
                    // size behind it. The enter/exit state is what keeps the two apart: the
                    // departing cover must not snap back to full size when the marker clears.
                    // Qualified because the ambience animation above shadows the scope's name.
                    val isArriving = this.transition.targetState == EnterExitState.Visible
                    val liveScale = 1f - HANDOFF_SHRINK * transitionProgress.coerceIn(0f, 1f)
                    val handoffScale = animateFloatAsState(
                        targetValue = if (isArriving) liveScale else 1f - DEPARTURE_SHRINK,
                        animationSpec = tween(560),
                        label = "ArtworkHandoffScale",
                    )
                    // Preserve the last drawn gesture offset while that poster fades out.
                    val lastShift = remember(currentTrack.id) { FloatArray(1) }

                    Box(
                        Modifier
                            .fillMaxSize()
                            // The departing cover stays on top, so the arriving one is revealed
                            // filling the frame behind it rather than sliding over it.
                            .zIndex(if (isArriving) 0f else 1f)
                            .graphicsLayer {
                                if (isArriving && currentRich) {
                                    lastShift[0] = swipe?.fullBleedOffsetFor(currentTrack.id) ?: 0f
                                }
                                transformFullBleedArtwork(lastShift[0], handoffScale.value)
                            },
                    ) {
                        RemoteArtwork(
                            url = currentTrack.artworkUrl,
                            fallbackUrl = dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl(currentTrack),
                            description = uiText("Artwork for ${currentTrack.title}", "Carátula de ${currentTrack.title}"),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            loadingArtwork = (lastFrameArtwork ?: loadingArtwork)
                                .takeIf { currentTrack.id == frameTrack.id },
                            onArtworkReady = {
                                if (currentTrack.id == frameTrack.id) {
                                    lastFrameArtwork = it
                                    if (currentRich) onArtworkReady?.invoke(it)
                                }
                            },
                        )
                    }
                }
                if (animatedArtworkEnabled && motionKey.isNotBlank()) {
                    // In a square-to-video change the whole backdrop already fades in.
                    // On exit, retain the active video until this visibility transition ends.
                    DisposableEffect(motionKey) {
                        onDispose {
                            motionReady = false
                            motionOpaque = false
                        }
                    }
                    AnimatedArtworkVideo(
                        url = motionKey,
                        active = isPlaying,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            transformFullBleedArtwork(
                                swipe?.fullBleedOffsetFor(frameTrack.id) ?: 0f,
                                1f - HANDOFF_SHRINK * progress,
                            )
                        },
                        letterboxColor = palette.top,
                        onFrame = onVideoFrame.takeIf { showRich && !reducedBackdropLoad },
                        canSampleFrame = swipe?.let { gesture -> { gesture.atRest } },
                        onVideoAspect = { videoAspect = it },
                        onMotionReady = {
                            motionReady = true
                        },
                        onMotionUnavailable = {
                            motionReady = false
                            onMotionUnavailable?.invoke()
                        },
                        firstFrameFadeMillis = if (revealWithBackdrop) 0 else ARTWORK_REVEAL_MS,
                        onMotionOpaque = { motionOpaque = it },
                        preferHd = true,
                    )
                }
            }
        }
    }
}

private fun GraphicsLayerScope.transformFullBleedArtwork(swipeOffset: Float, handoffScale: Float) {
    val shift = swipeOffset * FULL_ARTWORK_SWIPE_TRAVEL
    translationX = shift
    if (shift == 0f || size.width <= 0f) {
        transformOrigin = TransformOrigin.Center
        scaleX = handoffScale
        scaleY = handoffScale
        val cornerRadius = (ARTWORK_CORNER_SPAN * (1f - handoffScale)).coerceAtLeast(0f)
        clip = cornerRadius > 0.5f
        if (clip) shape = RoundedCornerShape(cornerRadius.dp)
    } else {
        // Grow around the far edge by exactly the distance moved. The original near
        // edge stays at the edge of the viewport while the image follows the gesture.
        transformOrigin = TransformOrigin(if (shift > 0f) 1f else 0f, 0.28f)
        val coverScale = 1f + abs(shift) / size.width
        scaleX = coverScale
        scaleY = coverScale
        clip = false
    }
}

/**
 * The full-bleed backdrop's palette. Sampling depends on which strip of the cover the
 * tall crop actually leaves on screen, so anything that wants to match the backdrop's
 * colour has to sample through here rather than calling [rememberArtworkPalette] itself
 * — a square sample of the same cover lands on a different colour.
 */
@Composable
fun rememberFullBleedPalette(
    track: Track,
    videoFrame: Bitmap? = null,
    expandedPhone: Boolean = false,
): ArtworkPalette {
    val visibleAspect = maxOf(guessedVideoAspect(track, expandedPhone), screenAspect())
    return rememberArtworkPalette(track.artworkUrl, visibleAspect, videoFrame, animate = false)
}

@Composable
private fun screenAspect(): Float {
    val container = LocalWindowInfo.current.containerSize
    return container.width / container.height.toFloat().coerceAtLeast(1f)
}

/** Shape to lay out before the video reports its size. Apple's tall motion art is 3:4. */
private fun guessedVideoAspect(track: Track, expandedPhone: Boolean): Float =
    if (track.animatedArtworkVerticalUrl.isNotBlank() &&
        !(expandedPhone && track.usesSquareArtworkInExpandedPhone())
    ) TALL_ART_ASPECT else 1f

/** Where the palette wash starts ramping from the cover tone to the deep tone. */
internal const val ARTWORK_REVEAL_MS = 340
private const val WASH_START = 0.45f
private const val FULL_ARTWORK_SWIPE_TRAVEL = 0.18f

private const val TALL_ART_ASPECT = 0.75f

private const val AMBIENCE_RADIUS = 1400f

/** How far the cover has drawn back by the moment the two tracks hand over. */
private const val HANDOFF_SHRINK = 0.10f

/** How far it keeps going once it is no longer the playing track. */
private const val DEPARTURE_SHRINK = 0.14f

/** Corner radius, in dp, the cover would reach if it shrank all the way to nothing. */
private const val ARTWORK_CORNER_SPAN = 130f
