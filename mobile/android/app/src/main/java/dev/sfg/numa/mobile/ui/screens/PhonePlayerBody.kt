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

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import dev.sfg.numa.mobile.ui.theme.currentRosePine
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.model.LoadState
import dev.sfg.numa.mobile.model.LyricLine
import dev.sfg.numa.mobile.model.PlaybackSnapshot
import dev.sfg.numa.mobile.model.PlaybackTargetState
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.TransitionMarker
import dev.sfg.numa.mobile.ui.components.SmartCrossfadeBadge

/**
 * Phone layout: header, then the cover or whichever panel replaced it, then title and controls.
 * Panels only ever take the cover's slot, so the title and transport never move under the thumb.
 */
@Composable
internal fun PhonePlayerBody(
    track: Track,
    playback: PlaybackSnapshot,
    targets: PlaybackTargetState,
    lyrics: LoadState<List<LyricLine>>,
    lyricAccent: Color,
    /** Set when the backdrop already shows motion artwork, so no framed cover is drawn. */
    hasRichArtwork: Boolean,
    keepDepartingCover: Boolean,
    expandedMotionEnabled: Boolean,
    cachedMotionArtwork: (Track) -> Boolean?,
    loadingArtwork: Painter?,
    onArtworkReady: (Painter) -> Unit,
    animatedArtworkEnabled: Boolean,
    incomingTrack: Track?,
    outgoingTrack: Track,
    onCoverBounds: ((Rect) -> Unit)?,
    transition: TransitionMarker?,
    mixProgress: Float,
    canControl: Boolean,
    localControls: Boolean,
    liked: Boolean,
    panel: PlayerPanel,
    swipe: ArtworkSwipe,
    gesturesEnabled: Boolean,
    showBitrate: Boolean,
    bitrateKbps: Int,
    isQobuz: Boolean,
    remoteVolume: Float,
    modifier: Modifier,
    onRemoteVolumeChange: (Float) -> Unit,
    onBack: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onLiked: () -> Unit,
    onDevices: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearUpcoming: () -> Unit,
    downloadedTrackIds: Set<String>,
    onDownloadTrack: ((Track) -> Unit)?,
    onRemoveDownloadTrack: ((String) -> Unit)?,
    onAddToPlaylist: ((Track) -> Unit)?,
    onShare: (() -> Unit)?,
    onOpenCollection: ((String) -> Unit)?,
    onOpenArtist: (() -> Unit)?,
    onLyricsPanel: () -> Unit,
    onQueuePanel: () -> Unit,
    sleepTimerRemainingSeconds: Long,
    sleepTimerEndOfTrack: Boolean,
    onSleepTimer: () -> Unit,
    autoplayEnabled: Boolean,
    autoplayLoading: Boolean,
    autoplayError: String,
    onAutoplayEnabled: ((Boolean) -> Unit)?,
    smartCrossfade: Boolean,
    /** Where the controls start over short motion art, in the body's px; they spread below it. */
    /** Reports the px above the controls at their natural height, for the art to grow into. */
    onArtworkRoom: (Float?) -> Unit = {},
    onArtworkTop: (Float) -> Unit = {},
) {
    val queueOpen = panel == PlayerPanel.QUEUE
    val isDownloaded = downloadedTrackIds.contains(track.id)
    val onOpenAlbum = track.albumId.takeIf { it.isNotBlank() }
        ?.let { id -> onOpenCollection?.let { open -> { open(id) } } }
    val (previous, next) = playback.neighbours()
    fun canPreviewSquare(neighbour: Track): Boolean =
        !expandedMotionEnabled || (neighbour.animatedArtworkVerticalUrl.isBlank() &&
            (neighbour.animatedArtworkUrl.isNotBlank() || neighbour.isLocal || cachedMotionArtwork(neighbour) == false))
    val (squarePrevious, squareNext) = remember(previous, next, expandedMotionEnabled, cachedMotionArtwork) {
        previous?.takeIf(::canPreviewSquare) to next?.takeIf(::canPreviewSquare)
    }
    var lastFramedPosition by remember { mutableStateOf<Pair<Track, Int>?>(null) }
    if (!hasRichArtwork && !keepDepartingCover) {
        SideEffect { lastFramedPosition = track to playback.currentIndex }
    }
    val swipeEnabled = gesturesEnabled && canControl && panel == PlayerPanel.NONE
    var bodyTop by remember { mutableStateOf(0f) }
    var controlsTop by remember { mutableStateOf<Float?>(null) }
    val artworkRoom = controlsTop?.minus(bodyTop)
    LaunchedEffect(artworkRoom) { onArtworkRoom(artworkRoom) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { bodyTop = it.positionInRoot().y }
            .systemBarsPadding()
            .padding(bottom = PhonePlayerBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlayerHeader(
            track = track,
            playingFrom = playback.playingFromLabel(),
            onCollapse = onBack,
            modifier = modifier.onGloballyPositioned {
                onArtworkTop(it.positionInRoot().y + it.size.height - bodyTop)
            },
            onViewQueue = onQueuePanel,
            onAddToPlaylist = onAddToPlaylist?.let { action -> { action(track) } },
            onShare = onShare,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            isDownloaded = isDownloaded,
            onDownload = onDownloadTrack?.let { action -> { action(track) } },
            onRemoveDownload = onRemoveDownloadTrack?.let { action -> { action(track.id) } },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Motion art has no framed cover to measure, so the slot's width is the skip distance.
                .onSizeChanged { if (hasRichArtwork) swipe.span = it.width.toFloat() }
                .artworkSwipe(
                    swipe = swipe,
                    trackId = track.id,
                    queueIndex = playback.currentIndex,
                    enabled = swipeEnabled,
                    hasPrevious = previous != null,
                    hasNext = next != null,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )
                // This box sits over the backdrop and takes its touches, so it owns double-tap too.
                .then(
                    if (gesturesEnabled && panel == PlayerPanel.NONE) {
                        Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { onLiked() }) }
                    } else Modifier,
                )
                .then(if (queueOpen && currentRosePine() == null) Modifier.queueBottomFade() else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            when {
                queueOpen -> PlayerQueuePanel(
                    playback = playback,
                    editable = canControl,
                    onPlayIndex = onPlayQueueIndex,
                    onRemove = onRemoveQueueIndex,
                    onMove = onMoveQueueItem,
                    onClearUpcoming = onClearUpcoming,
                    onRepeat = onRepeat,
                    autoplayEnabled = autoplayEnabled,
                    autoplayLoading = autoplayLoading,
                    autoplayError = autoplayError,
                    onAutoplayEnabled = onAutoplayEnabled,
                    smartCrossfade = smartCrossfade,
                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                    sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                    onSleepTimer = onSleepTimer,
                )

                panel == PlayerPanel.LYRICS -> when (lyrics) {
                    is LoadState.Content -> LyricLines(
                        lines = lyrics.value,
                        songId = track.id,
                        onSeek = onSeek,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                    )

                    LoadState.Loading -> LyricsNotice(uiText("Finding lyrics…", "Buscando letras…"), isLoading = true)
                    is LoadState.Empty -> LyricsNotice(lyrics.message, icon = Icons.Rounded.MusicNote)
                    is LoadState.Error -> LyricsNotice(lyrics.message, icon = Icons.Rounded.Info)
                    LoadState.Idle -> LyricsNotice(uiText("Start a song to see its lyrics.", "Reproduce una canción para ver su letra."), icon = Icons.Rounded.MusicNote)
                }

                else -> androidx.compose.animation.AnimatedVisibility(
                    visible = !hasRichArtwork,
                    enter = fadeIn(tween(ARTWORK_REVEAL_MS)) +
                        scaleIn(tween(ARTWORK_REVEAL_MS), initialScale = 0.98f),
                    exit = fadeOut(tween(ARTWORK_REVEAL_MS)),
                ) {
                    // A video being prepared must never replace the departing frame
                    // with its own square poster before it is revealed full bleed.
                    val departing = lastFramedPosition.takeIf { hasRichArtwork || keepDepartingCover }
                    val (framedTrack, framedIndex) = departing ?: (track to playback.currentIndex)
                    SwipeableCover(
                        swipe = swipe,
                        current = framedTrack,
                        queueIndex = framedIndex,
                        previous = squarePrevious.takeIf { departing == null },
                        next = squareNext.takeIf { departing == null },
                        revealBackdropOnPrevious = previous != null && squarePrevious == null,
                        revealBackdropOnNext = next != null && squareNext == null,
                        departing = departing != null,
                        fallbackArtwork = loadingArtwork,
                        onCurrentArtworkReady = onArtworkReady.takeIf { departing == null },
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    ) { loadingArtwork, onArtworkReady ->
                        NowPlayingArtworkCard(
                            track = framedTrack,
                            incomingTrack = incomingTrack.takeIf { departing == null },
                            outgoingTrack = outgoingTrack,
                            transitionProgress = if (departing == null) mixProgress else 0f,
                            transitionStyle = transition?.style.orEmpty(),
                            animatedArtworkEnabled = animatedArtworkEnabled && departing == null,
                            isPlaying = playback.isPlaying,
                            onArtworkBounds = onCoverBounds.takeIf { departing == null },
                            instantTrackChange = swipe.handingOff || departing != null,
                            loadingArtwork = loadingArtwork,
                            onArtworkReady = onArtworkReady,
                        )
                    }
                }
            }
        }

        // Compact controls leave the remaining height to the artwork.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    if (panel == PlayerPanel.NONE) controlsTop = it.positionInRoot().y
                }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val gap: @Composable (Dp) -> Unit = { min ->
                Spacer(Modifier.height(min))
            }
            SmartCrossfadeBadge(
                visible = mixProgress in 0.001f..0.999f && transition != null,
                style = transition?.style.orEmpty(),
                incomingTrack = incomingTrack,
                progress = mixProgress,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            Spacer(Modifier.height(12.dp))
            TrackInfoRow(
                track = track,
                liked = liked,
                onLiked = onLiked,
                onMore = onQueuePanel,
                onShare = onShare,
                isDownloaded = isDownloaded,
                onDownload = onDownloadTrack?.let { action -> { action(track) } },
                onRemoveDownload = onRemoveDownloadTrack?.let { action -> { action(track.id) } },
                onAddToPlaylist = onAddToPlaylist?.let { action -> { action(track) } },
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                showMenu = false,
            )
            if (panel == PlayerPanel.NONE) {
                val lineHeight = MaterialTheme.typography.bodyLarge.lineHeight
                val peekHeight = with(LocalDensity.current) { lineHeight.toDp() * LYRIC_PEEK_MAX_LINES }
                    .coerceAtLeast(44.dp)
                // Reserve both dimensions while the lyrics load. The matching child
                // uses the space already assigned to this box.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(peekHeight + 16.dp)
                        .padding(top = 16.dp),
                ) {
                    LyricPeek(
                        lyrics = lyrics,
                        songId = track.id,
                        accent = lyricAccent,
                        onOpen = onLyricsPanel,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            } else {
                gap(24.dp)
            }

            PlayerControlStack(
                playback = playback,
                targets = targets,
                canControl = canControl,
                localControls = localControls,
                transition = transition,
                mixProgress = mixProgress,
                showBitrate = showBitrate,
                bitrateKbps = bitrateKbps,
                isQobuz = isQobuz,
                remoteVolume = remoteVolume,
                lyricsActive = panel == PlayerPanel.LYRICS,
                queueActive = queueOpen,
                onRemoteVolumeChange = onRemoteVolumeChange,
                onSeek = onSeek,
                onToggle = onToggle,
                onPrevious = onPrevious,
                onNext = onNext,
                onShuffle = onShuffle,
                onRepeat = onRepeat,
                onLyrics = onLyricsPanel,
                onDevices = onDevices,
                onQueue = onQueuePanel,
                sleepTimerActive = sleepTimerRemainingSeconds > 0 || sleepTimerEndOfTrack,
                onSleepTimer = onSleepTimer,
                gap = gap,
            )
        }
    }
}

internal val PhonePlayerBottomPadding = 20.dp

/** Fade the queue into the track title without tinting its top controls. */
private fun Modifier.queueBottomFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black,
                0.88f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }


