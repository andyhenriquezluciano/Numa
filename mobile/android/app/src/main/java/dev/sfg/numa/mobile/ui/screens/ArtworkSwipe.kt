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

import dev.sfg.numa.mobile.ui.text.uiText

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.model.PlaybackSnapshot
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl
import dev.sfg.numa.mobile.ui.components.RemoteArtwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Horizontal skip gesture whose artwork follows the finger. Same split as [PlayerCollapse]:
 * the finger writes a plain float and only the settle animates.
 */
@Stable
class ArtworkSwipe internal constructor(private val scope: CoroutineScope) {
    private val settle = Animatable(0f)
    private var dragOffset by mutableFloatStateOf(0f)
    private var dragging by mutableStateOf(false)
    private var recenteringDepartedCover by mutableStateOf(false)
    private var settleJob: Job? = null

    /** Set between a committed fling and the queue catching up, so the card skips its own fade. */
    var handingOff by mutableStateOf(false)
        private set
    private var departingTrackId: String? = null
    private var departingQueueIndex = -1

    /** Cover width plus the gap to its neighbour: where a committed skip parks the cover. */
    var span by mutableFloatStateOf(1f)
    var flingVelocity = 1f

    /** Read from graphicsLayer only, or the whole player recomposes per pointer event. */
    private val offset: Float get() = if (dragging) dragOffset else settle.value
    val atRest: Boolean get() = !dragging && !handingOff && !settle.isRunning && abs(offset) < 0.5f

    // The replacement cover starts centered even if the effect that resets the gesture
    // has not run yet.
    fun offsetFor(trackId: String, queueIndex: Int? = null): Float {
        val isDepartingTrack = trackId == departingTrackId &&
            (queueIndex == null || queueIndex == departingQueueIndex)
        return if (recenteringDepartedCover || (handingOff && !isDepartingTrack)) 0f else offset
    }

    /** The outgoing video can still be visible while the new song resolves its artwork. */
    fun fullBleedOffsetFor(trackId: String): Float =
        if (recenteringDepartedCover && trackId == departingTrackId) settle.value else offsetFor(trackId)

    fun coverTravel(offset: Float): Float = (abs(offset) / span).coerceIn(0f, 1f)

    fun drag(delta: Float, hasPrevious: Boolean, hasNext: Boolean) {
        if (!dragging) return
        val next = dragOffset + delta
        // Rubber-band towards a missing neighbour; there is nothing to skip to.
        val blocked = (next > 0 && !hasPrevious) || (next < 0 && !hasNext)
        dragOffset = (if (blocked) dragOffset + delta * EDGE_RESISTANCE else next).coerceIn(-span, span)
    }

    fun start() {
        if (handingOff) return
        settleJob?.cancel()
        dragOffset = if (recenteringDepartedCover) 0f else settle.value
        recenteringDepartedCover = false
        dragging = true
    }

    fun stop(
        velocity: Float,
        trackId: String,
        queueIndex: Int,
        hasPrevious: Boolean,
        hasNext: Boolean,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
    ) {
        if (!dragging) return
        val travelled = dragOffset
        val direction = when {
            travelled < -span * COMMIT_FRACTION || velocity < -flingVelocity -> -1f
            travelled > span * COMMIT_FRACTION || velocity > flingVelocity -> 1f
            else -> 0f
        }.let { if ((it < 0 && !hasNext) || (it > 0 && !hasPrevious)) 0f else it }
        settleJob = scope.launch {
            settle.snapTo(travelled)
            dragging = false
            if (direction == 0f) {
                settle.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                return@launch
            }
            val destination = direction * span
            val remaining = (abs(destination - travelled) / span).coerceIn(0f, 1f)
            if (remaining > 0f) {
                settle.animateTo(destination, tween((240 * remaining).toInt().coerceAtLeast(90)))
            }
            departingTrackId = trackId
            departingQueueIndex = queueIndex
            handingOff = true
            if (direction < 0) onNext() else onPrevious()
            // A skip the engine refuses must not leave the cover parked off-screen.
            delay(HANDOFF_TIMEOUT_MS)
            if (handingOff) resetOffset()
        }
    }

    /** The queue has moved and the neighbour on screen is the current track, so recentre. */
    fun land() {
        settleJob?.cancel()
        // The new card is already centred. Only the departing full-bleed cover
        // still follows this offset, easing back if it remains onscreen.
        recenteringDepartedCover = true
        handingOff = false
        settleJob = scope.launch {
            settle.animateTo(0f, tween(230))
            recenteringDepartedCover = false
        }
    }

    private suspend fun resetOffset() {
        settle.snapTo(0f)
        handingOff = false
    }
}

@Composable
internal fun rememberArtworkSwipe(trackId: String?, queueIndex: Int): ArtworkSwipe {
    val scope = rememberCoroutineScope()
    val swipe = remember { ArtworkSwipe(scope) }
    swipe.flingVelocity = with(LocalDensity.current) { 900.dp.toPx() }
    LaunchedEffect(trackId, queueIndex) { if (swipe.handingOff) swipe.land() }
    return swipe
}

@Composable
internal fun Modifier.artworkSwipe(
    swipe: ArtworkSwipe,
    trackId: String,
    queueIndex: Int,
    enabled: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier = if (!enabled) this else draggable(
    orientation = Orientation.Horizontal,
    state = rememberDraggableState { delta -> swipe.drag(delta, hasPrevious, hasNext) },
    onDragStarted = { swipe.start() },
    onDragStopped = { velocity ->
        swipe.stop(velocity, trackId, queueIndex, hasPrevious, hasNext, onPrevious, onNext)
    },
)

/** Queue neighbours of the visible track, for the covers waiting either side of it. */
internal fun PlaybackSnapshot.neighbours(): Pair<Track?, Track?> {
    val index = currentIndex
    if (index !in queue.indices) return null to null
    return queue.getOrNull(index - 1) to queue.getOrNull(index + 1)
}

/**
 * The current cover with its neighbours parked a gap away on either side, all riding the swipe.
 * Neighbours are composed even at rest so their artwork is already decoded when a swipe starts.
 */
@Composable
internal fun SwipeableCover(
    swipe: ArtworkSwipe,
    current: Track,
    queueIndex: Int,
    previous: Track?,
    next: Track?,
    revealBackdropOnPrevious: Boolean,
    revealBackdropOnNext: Boolean,
    departing: Boolean,
    fallbackArtwork: Painter?,
    onCurrentArtworkReady: ((Painter) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable (loadingArtwork: Painter?, onArtworkReady: (Painter) -> Unit) -> Unit,
) {
    val gap = with(LocalDensity.current) { NEIGHBOUR_GAP.toPx() }
    val decoded = remember { mutableStateMapOf<Track, Painter>() }
    var lastVisible by remember { mutableStateOf<Painter?>(null) }
    val currentArtwork = decoded[current]
    LaunchedEffect(current, previous, next) {
        decoded.keys.retainAll(setOfNotNull(current, previous, next))
        // A cached neighbour may become visible before its new image request completes.
        decoded[current]?.let { lastVisible = it }
    }
    Box(modifier.onSizeChanged { swipe.span = it.width + gap }) {
        listOf(previous to -1f, next to 1f).forEach { (track, side) ->
            if (track == null) return@forEach
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val offset = swipe.offsetFor(current.id, queueIndex)
                        val shift = offset + side * (size.width + gap)
                        translationX = shift
                        // The neighbour on the opposite side stays outside the visible gesture.
                        alpha = if (offset * side < -0.5f) 1f else 0f
                        val distance = (abs(shift) / (size.width + gap)).coerceIn(0f, 1f)
                        scaleX = 1f - NEIGHBOUR_SHRINK * distance
                        scaleY = scaleX
                    }
                    .clip(CoverShape),
            ) {
                RemoteArtwork(
                    url = track.artworkUrl,
                    fallbackUrl = trackArtworkFallbackUrl(track),
                    description = uiText("Artwork for ${track.title}", "Carátula de ${track.title}"),
                    modifier = Modifier.matchParentSize(),
                    loadingArtwork = decoded[track] ?: currentArtwork ?: lastVisible ?: fallbackArtwork,
                    onArtworkReady = { decoded[track] = it },
                )
            }
        }
        Box(
            Modifier.graphicsLayer {
                val distance = if (departing) swipe.fullBleedOffsetFor(current.id)
                    else swipe.offsetFor(current.id, queueIndex)
                // A full-bleed destination has no square card to push into view.
                // Keep the departing card visible until the new backdrop is ready.
                val revealBackdrop = departing ||
                    (distance < 0f && revealBackdropOnNext) || (distance > 0f && revealBackdropOnPrevious)
                val offset = if (revealBackdrop) distance * BACKDROP_SWIPE_TRAVEL else distance
                translationX = offset
                val travel = swipe.coverTravel(offset)
                scaleX = 1f - NEIGHBOUR_SHRINK * travel
                scaleY = scaleX
                rotationZ = sign(offset) * TILT_DEGREES * travel
            },
        ) {
            content(currentArtwork ?: lastVisible ?: fallbackArtwork) {
                decoded[current] = it
                lastVisible = it
                onCurrentArtworkReady?.invoke(it)
            }
        }
    }
}

private val CoverShape = RoundedCornerShape(22.dp)
private val NEIGHBOUR_GAP = 28.dp
private const val NEIGHBOUR_SHRINK = 0.08f
private const val TILT_DEGREES = 2f
private const val BACKDROP_SWIPE_TRAVEL = 0.22f
private const val COMMIT_FRACTION = 0.35f
private const val EDGE_RESISTANCE = 0.25f
private const val HANDOFF_TIMEOUT_MS = 1_500L
