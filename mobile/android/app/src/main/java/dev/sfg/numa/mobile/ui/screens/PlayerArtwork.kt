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

import kotlin.math.abs
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.lerp
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.playerMotionArtwork
import dev.sfg.numa.mobile.ui.components.AnimatedArtworkVideo
import dev.sfg.numa.mobile.ui.components.KawarpArtworkBackdrop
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
    artworkTop: Float = 0f,
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onLiked: () -> Unit = {},
    swipe: ArtworkSwipe? = null,
    fullBleedStaticArtwork: Boolean = false,
    loadingArtwork: Painter? = null,
    onArtworkReady: ((Painter) -> Unit)? = null,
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

    val currentVideo = track.playerMotionArtwork()
    val currentRich = (!warpedArtworkEnabled || prepareMotionBehindWarp) &&
        ((animatedArtworkEnabled && currentVideo.isNotBlank()) || fullBleedStaticArtwork)
    val showRich = currentRich && revealMotion
    val fullBleedBlend = animateFloatAsState(
        targetValue = if (showRich) 1f else 0f,
        animationSpec = tween(ARTWORK_REVEAL_MS),
        label = "FullBleedBackgroundBlend",
    )
    var lastRichTrack by remember { mutableStateOf(track) }
    val motionKey = currentVideo
    var motionReady by remember(motionKey, currentRich) { mutableStateOf(false) }
    var motionOpaque by remember(motionKey, currentRich) { mutableStateOf(false) }
    val waitsForVideo = prepareMotionBehindWarp && currentVideo.isNotBlank() &&
        !dev.sfg.numa.mobile.ui.components.isGifArtwork(currentVideo)
    if (currentRich && (!waitsForVideo || motionReady || lastRichTrack.id == track.id)) {
        SideEffect { lastRichTrack = track }
    }
    val frameTrack = lastRichTrack
    val exitSwipeOffset = remember(currentRich, frameTrack.id) {
        if (!currentRich && swipe?.handingOff == true) swipe.offsetFor(frameTrack.id) else 0f
    }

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
            .drawBehind {
                val deep = animatedDeep.value
                val blend = fullBleedBlend.value
                if (blend >= 1f) {
                    drawRect(deep)
                } else {
                    drawRect(
                        smoothScrimBrush(
                            from = lerp(animatedBottom.value, deep, blend),
                            to = deep,
                            startFraction = WASH_START,
                        ),
                    )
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
            // Ambient wash of the cover's dominant colour, breathing while a track plays.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedAccent.value.copy(alpha = glow?.value ?: 0.24f),
                                    Color.Transparent,
                                ),
                                radius = AMBIENCE_RADIUS,
                            ),
                        )
                    },
            )
        }

        AnimatedVisibility(
            visible = warpedArtworkEnabled,
            enter = fadeIn(tween(ARTWORK_REVEAL_MS)),
            exit = fadeOut(tween(ARTWORK_REVEAL_MS)),
        ) {
            KawarpArtworkBackdrop(
                artworkUrl = track.artworkUrl,
                isPlaying = isPlaying && warpedArtworkEnabled,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = artworkAlpha },
            )
        }

        // Keep this layer mounted through its exit even when the warped backdrop returns.
        run {
            val density = LocalDensity.current
            var videoAspect by remember(motionKey) { mutableStateOf<Float?>(null) }
            var lastVideoAspect by remember { mutableStateOf<Float?>(null) }
            if (currentRich && (motionReady || !waitsForVideo)) {
                SideEffect { lastVideoAspect = videoAspect }
            }
            var lastArtworkRoom by remember { mutableStateOf(artworkRoom) }
            if (currentRich && artworkRoom != null) {
                SideEffect { lastArtworkRoom = artworkRoom }
            }
            val frame = motionArtworkFrame(
                (if (currentRich && (motionReady || !waitsForVideo)) videoAspect else lastVideoAspect)
                    ?: guessedVideoAspect(frameTrack),
                constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(),
                artworkTop, if (currentRich) artworkRoom else lastArtworkRoom,
            )
            val motionAnchor = TransformOrigin(0.5f, 0.28f)
            AnimatedVisibility(
                visible = currentRich,
                enter = if (prepareMotionBehindWarp) fadeIn(tween(0)) else {
                    fadeIn(tween(360)) +
                        scaleIn(tween(390), initialScale = 0.94f, transformOrigin = motionAnchor)
                },
                exit = fadeOut(tween(ARTWORK_REVEAL_MS)) +
                    scaleOut(tween(ARTWORK_REVEAL_MS), targetScale = 0.98f, transformOrigin = motionAnchor),
                modifier = Modifier
                    .offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
                    .size(with(density) { frame.width.toDp() }, with(density) { frame.height.toDp() })
                    .align(Alignment.TopStart)
                    .clipToBounds()
                    .graphicsLayer {
                        val shift = if (currentRich) swipe?.offsetFor(track.id) ?: 0f else exitSwipeOffset
                        val swipeFraction = (abs(shift) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        translationX = shift * 0.24f
                        // TextureView stays attached while the framed cover remains visible.
                        val reveal = if (prepareMotionBehindWarp && currentRich) fullBleedBlend.value else 1f
                        val scale = 0.96f + 0.04f * reveal
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = motionAnchor
                        alpha = reveal.coerceAtLeast(0.01f) * artworkAlpha * (1f - swipeFraction * 0.35f)
                    }
                    // Fade the scrim and artwork together. Drawing the scrim outside the
                    // layer would expose its dark edge while the decoder warms up.
                    .drawWithCache {
                        val scrim = smoothScrimBrush(
                            from = animatedDeep.value.copy(alpha = 0f), to = animatedDeep.value,
                            startFraction = 0.62f, endFraction = 1f,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(scrim)
                        }
                    }
                    .onGloballyPositioned {
                        if (showRich) {
                            onArtworkBounds?.invoke(it.boundsInRoot())
                        }
                    },
            ) {
                var lastFrameArtwork by remember { mutableStateOf<Painter?>(null) }
                if (!motionOpaque || !showRich) {
                    AnimatedContent(
                        targetState = frameTrack,
                        contentKey = { it.id },
                        transitionSpec = {
                            fadeIn(tween(280)) togetherWith fadeOut(tween(300))
                        },
                        label = "FullBleedArtworkTransition",
                        modifier = Modifier.fillMaxSize(),
                    ) { currentTrack ->
                        // The cover draws back into the screen as the mix builds, then keeps
                        // receding as it hands over while the arriving cover fades up at full
                        // size behind it. The enter/exit state is what keeps the two apart: the
                        // departing cover must not snap back to full size when the marker clears.
                        // Qualified because the ambience animation above shadows the scope's name.
                        val isArriving = this.transition.targetState == EnterExitState.Visible
                        val liveScale = 1f - HANDOFF_SHRINK * transitionProgress.coerceIn(0f, 1f)
                        val scale by animateFloatAsState(
                            targetValue = if (isArriving) liveScale else 1f - DEPARTURE_SHRINK,
                            animationSpec = tween(560),
                            label = "ArtworkHandoffScale",
                        )
                        // Pulling away from the edges is what turns the full bleed into a card,
                        // so the corners round in step with the shrink rather than on their own.
                        val cornerRadius = (ARTWORK_CORNER_SPAN * (1f - scale)).coerceAtLeast(0f)

                        Box(
                            Modifier
                                .fillMaxSize()
                                // The departing cover stays on top, so the arriving one is revealed
                                // filling the frame behind it rather than sliding over it.
                                .zIndex(if (isArriving) 0f else 1f)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    shape = RoundedCornerShape(cornerRadius.dp)
                                    clip = cornerRadius > 0.5f
                                },
                        ) {
                            RemoteArtwork(
                                url = currentTrack.artworkUrl,
                                fallbackUrl = dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl(currentTrack),
                                description = uiText("Artwork for ${currentTrack.title}", "Carátula de ${currentTrack.title}"),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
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
                }
                if (currentRich && animatedArtworkEnabled && currentVideo.isNotBlank()) {
                    // Warm one decoder while the previous poster stays visible. The video has
                    // its own opacity, so there is no swap through the arriving still.
                    val firstFrameFade = if (prepareMotionBehindWarp && !showRich) 160 else ARTWORK_REVEAL_MS
                    AnimatedArtworkVideo(
                        url = currentVideo,
                        active = isPlaying,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val scale = 1f - HANDOFF_SHRINK * progress
                            scaleX = scale
                            scaleY = scale
                            val corners = ARTWORK_CORNER_SPAN * (1f - scale)
                            shape = RoundedCornerShape(corners.dp)
                            clip = corners > 0.5f
                        },
                        fitContent = false,
                        letterboxColor = palette.top,
                        onFrame = onVideoFrame.takeIf { showRich },
                        onVideoAspect = { videoAspect = it },
                        onMotionReady = {
                            motionReady = true
                            onMotionReady?.invoke()
                        },
                        firstFrameFadeMillis = firstFrameFade,
                        onMotionOpaque = { motionOpaque = it },
                    )
                }
            }
        }
    }
}

/**
 * The full-bleed backdrop's palette. Sampling depends on which strip of the cover the
 * tall crop actually leaves on screen, so anything that wants to match the backdrop's
 * colour has to sample through here rather than calling [rememberArtworkPalette] itself
 * — a square sample of the same cover lands on a different colour.
 */
@Composable
fun rememberFullBleedPalette(track: Track, videoFrame: Bitmap? = null): ArtworkPalette {
    val visibleAspect = maxOf(guessedVideoAspect(track), screenAspect())
    return rememberArtworkPalette(track.artworkUrl, visibleAspect, videoFrame, animate = false)
}

@Composable
private fun screenAspect(): Float {
    val container = LocalWindowInfo.current.containerSize
    return container.width / container.height.toFloat().coerceAtLeast(1f)
}

/** Shape to lay out before the video reports its size. Apple's tall motion art is 3:4. */
private fun guessedVideoAspect(track: Track): Float =
    if (track.animatedArtworkVerticalUrl.isNotBlank()) TALL_ART_ASPECT else 1f

/** Where the palette wash starts ramping from the cover tone to the deep tone. */
internal const val ARTWORK_REVEAL_MS = 340
private const val WASH_START = 0.45f

private const val TALL_ART_ASPECT = 0.75f

private const val AMBIENCE_RADIUS = 1400f

/** How far the cover has drawn back by the moment the two tracks hand over. */
private const val HANDOFF_SHRINK = 0.14f

/** How far it keeps going once it is no longer the playing track. */
private const val DEPARTURE_SHRINK = 0.22f

/** Corner radius, in dp, the cover would reach if it shrank all the way to nothing. */
private const val ARTWORK_CORNER_SPAN = 130f
