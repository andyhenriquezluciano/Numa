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

import android.graphics.Bitmap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import androidx.media3.common.Player
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.sfg.numa.mobile.app.MusicVideoState
import dev.sfg.numa.mobile.model.LoadState
import dev.sfg.numa.mobile.model.LyricLine
import dev.sfg.numa.mobile.model.PlaybackSnapshot
import dev.sfg.numa.mobile.model.PlaybackTarget
import dev.sfg.numa.mobile.model.PlaybackTargetState
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.TransitionMarker
import dev.sfg.numa.mobile.ui.foldable.FoldableNowPlayingBody
import dev.sfg.numa.mobile.ui.foldable.isFoldableActive
import dev.sfg.numa.mobile.audio.isFoldableHardware
import dev.sfg.numa.mobile.ui.theme.CanopyColors
import dev.sfg.numa.mobile.ui.theme.currentRosePine
import androidx.compose.ui.graphics.Color

/** Full player: backdrop, then the phone, tablet or foldable body, plus the collapse flight. */
@Composable
fun NowPlayingScreen(
    playback: PlaybackSnapshot,
    targets: PlaybackTargetState,
    lyrics: LoadState<List<LyricLine>>,
    animatedArtworkEnabled: Boolean,
    expandedAnimatedArtwork: Boolean = true,
    animatedBackgroundEnabled: Boolean,
    modifier: Modifier = Modifier,
    gesturesEnabled: Boolean = false,
    liked: Boolean,
    /** The pill's bounds in root coordinates; the player collapses into it. */
    collapseBounds: Rect? = null,
    /** The pill's artwork thumbnail, which the player's cover flies into. */
    collapseArtworkBounds: Rect? = null,
    /**
     * The cover's resting bounds — the other end of the flight. Hoisted because it has to
     * outlive the player: measuring it needs the player on screen, but the opening flight
     * needs it before the player has been laid out.
     */
    restingCoverBounds: Rect? = null,
    onRestingCoverBounds: (Rect) -> Unit = {},
    transition: dev.sfg.numa.mobile.model.TransitionMarker? = null,
    /** Raw overlap progress, including the part after visible identity moves to the incoming song. */
    mixProgress: Float? = null,
    showBitrate: Boolean = false,
    bitrateKbps: Int = 0,
    isQobuz: Boolean = false,
    remoteVolume: Float = 1f,
    onRemoteVolumeChange: (Float) -> Unit = {},
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onLiked: () -> Unit,
    onDevices: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearUpcoming: () -> Unit,
    downloadedTrackIds: Set<String> = emptySet(),
    onDownloadTrack: ((Track) -> Unit)? = null,
    onRemoveDownloadTrack: ((String) -> Unit)? = null,
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onOpenCollection: ((String) -> Unit)? = null,
    autoplayEnabled: Boolean = true,
    autoplayLoading: Boolean = false,
    autoplayError: String = "",
    onAutoplayEnabled: ((Boolean) -> Unit)? = null,
    sleepTimerRemainingSeconds: Long = 0L,
    sleepTimerEndOfTrack: Boolean = false,
    onStartSleepTimer: (Int) -> Unit = {},
    onStartSleepTimerAtEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    smartCrossfade: Boolean = false,
    musicVideo: MusicVideoState = MusicVideoState(),
    videoPlayer: Player? = null,
    onToggleMusicVideo: () -> Unit = {},
    onVideoQuality: (Int) -> Unit = {},
    artworkResolving: Boolean = false,
    cachedMotionArtwork: (Track) -> Boolean? = { null },
    onCoverageChanged: (androidx.compose.runtime.State<Boolean>?) -> Unit = {},
) {
    // Lyrics and the queue are modes of the player, not destinations, so their state lives here.
    // Only one can hold the panel at a time.
    var panel by remember { mutableStateOf(PlayerPanel.NONE) }
    var sleepTimerDialogOpen by remember { mutableStateOf(false) }
    val selectPanel: (PlayerPanel) -> Unit = { destination ->
        if (musicVideo.playing) onToggleMusicVideo()
        panel = destination
    }
    val onLyrics = { selectPanel(PlayerPanel.LYRICS) }
    val onQueue = { selectPanel(PlayerPanel.QUEUE) }
    
    val context = LocalContext.current
    // Hinge posture only exists on foldables; elsewhere the subscription is pure open-time cost.
    val activity = remember(context) { context.findActivity() }
    if (activity != null && remember(context) { context.isFoldableHardware() }) {
        val windowInfoTracker = remember { WindowInfoTracker.getOrCreate(context) }
        val layoutInfo by windowInfoTracker.windowLayoutInfo(activity).collectAsState(initial = null)
        val hinge = layoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()?.state
        LaunchedEffect(hinge) {
            if (hinge == FoldingFeature.State.HALF_OPENED && panel == PlayerPanel.NONE) panel = PlayerPanel.QUEUE
        }
    }

    // Back closes an open panel before it closes the player.
    BackHandler(enabled = panel != PlayerPanel.NONE) { panel = PlayerPanel.NONE }
    val track = playback.currentTrack
    if (track == null) {
        NothingPlaying(onBack)
        return
    }

    var showArtistDialog by remember(track.id) { mutableStateOf(false) }
    val selectableArtists = remember(track.artists, track.artist, track.artistId) { selectableTrackArtists(track) }
    val onOpenArtist = artistOpenAction(
        track = track,
        onOpenCollection = onOpenCollection,
        onMultipleArtists = { showArtistDialog = true },
    )

    if (showArtistDialog) {
        dev.sfg.numa.mobile.ui.components.ArtistSelectionDialog(
            artists = selectableArtists,
            onDismiss = { showArtistDialog = false },
            onArtistSelected = { id ->
                showArtistDialog = false
                onOpenCollection?.invoke(id)
            },
        )
    }

    val localControls = targets.selected is PlaybackTarget.LocalPhone
    // A Connect target accepts every transport and queue command.
    val canControl = true
    val activeMixProgress =
        mixProgress ?: 0f
    val (incomingTrack, outgoingTrack) = rememberMixTracks(playback.queue, transition, track)
    val rose = currentRosePine()

    val isFoldable = isFoldableActive()
    val wideLayout = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp() >= 600.dp
    }
    val collapse = rememberPlayerCollapse(onBack)
    val videoVisible = androidx.compose.runtime.rememberUpdatedState(musicVideo.playing)
    val coversApp = remember(collapse) {
        androidx.compose.runtime.derivedStateOf { !videoVisible.value && collapse.progress == 0f }
    }
    androidx.compose.runtime.DisposableEffect(coversApp) {
        onCoverageChanged(coversApp)
        onDispose { onCoverageChanged(null) }
    }
    // Collapse progress is read only in layers and callbacks; reading it here would recompose
    // the whole player on every frame of the open and dismiss animations.
    val settledOpen = { collapse.progress == 0f }
    val dragHandle = Modifier.playerDragHandle(collapse)
    val swipe = rememberArtworkSwipe(track.id, playback.currentIndex)
    // Back mirrors the drag rather than cutting straight to the previous screen.
    BackHandler(enabled = panel == PlayerPanel.NONE) { collapse.dismiss() }
    var playerSize by remember { mutableStateOf(IntSize.Zero) }

    // The cover is a shared element: the body fades out early and this outer box keeps
    // the flying artwork clear of that fade, so the cover itself carries the motion all
    // the way onto the pill's thumbnail.
    CompositionLocalProvider(LocalPlayerVideoOptions provides PlayerVideoOptions(
        state = musicVideo,
        targets = targets,
        artworkSelected = panel == PlayerPanel.NONE && !musicVideo.playing,
        onSong = { selectPanel(PlayerPanel.NONE) },
        onVideo = {
            panel = PlayerPanel.NONE
            onToggleMusicVideo()
        },
        onLyrics = onLyrics,
        onQueue = onQueue,
    )) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { playerSize = it }
            // Being hit-testable is what blocks the page below; events are observed, never
            // consumed, so the player's own drags and taps behave as before.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    ) {
        if (!musicVideo.playing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = collapse.progress
                    if (progress <= 0f) return@graphicsLayer
                    if (playerSize.width == 0) {
                        // Not measured yet — stay hidden rather than flashing at full size.
                        alpha = 0f
                        return@graphicsLayer
                    }
                    // The body no longer has to land on the pill; the cover does that. It
                    // just settles back and clears out, which avoids squashing the controls
                    // into a bar on the way down.
                    val target = collapseBounds
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    val shrink = lerp(1f, BODY_SHRINK, progress)
                    scaleX = shrink
                    scaleY = shrink
                    translationY = lerp(0f, (target?.top ?: size.height) * 0.5f, progress)
                    // Early, so the cover finishes its flight over the page underneath
                    // rather than over a ghost of the player.
                    alpha = (1f - progress / BODY_FADE_COMPLETE).coerceIn(0f, 1f)
                    shape = RoundedCornerShape(lerp(0f, 34f, progress).dp)
                    clip = true
                }
                .background(rose?.Base ?: CanopyColors.PlayerBackdrop),
        ) {
            val thermalPressure = dev.sfg.numa.mobile.ui.components.rememberArtworkThermalPressure()
            val motionEnabled = rose == null && animatedArtworkEnabled && expandedAnimatedArtwork
            val trackVideo = track.animatedArtworkVerticalUrl
            val waitingForArtwork = motionEnabled && !wideLayout && !isFoldable && trackVideo.isBlank() &&
                track.animatedArtworkUrl.isBlank() && !track.isLocal && artworkResolving && cachedMotionArtwork(track) != false
            var lastFullBleedTrack by remember { mutableStateOf<Track?>(null) }
            var waitingExpired by remember(track.id) { mutableStateOf(false) }
            LaunchedEffect(track.id, waitingForArtwork) {
                if (waitingForArtwork) {
                    kotlinx.coroutines.delay(1_200)
                    waitingExpired = true
                }
            }
            // Metadata can publish the song before its motion URL arrives. Keep the
            // outgoing video playing briefly so the square layout never flashes in between.
            val backdropTrack = lastFullBleedTrack.takeIf { waitingForArtwork && !waitingExpired } ?: track
            val expandedPhone = !wideLayout && !isFoldable
            val motionVideo = if (expandedPhone) backdropTrack.expandedPhoneArtworkUrl() else backdropTrack.animatedArtworkVerticalUrl
            val hasRichArtwork = motionEnabled && motionVideo.isNotBlank()
            var lastPlayerArtwork by remember { mutableStateOf<Painter?>(null) }
            var videoFrame by remember(motionVideo) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(videoFrame, motionVideo, expandedPhone) {
                if (expandedPhone) videoFrame?.let { inspectPortraitArtwork(backdropTrack, motionVideo, it) }
            }
            var artworkRoom by remember { mutableStateOf<Float?>(null) }
            var framedArtworkBounds by remember { mutableStateOf<Rect?>(null) }
            var framedCoverSettled by remember(track.id) { mutableStateOf(false) }
            var fullBleedWasVisible by remember { mutableStateOf(false) }
            var motionReady by remember(motionVideo, hasRichArtwork) { mutableStateOf(false) }
            var motionUnavailable by remember(motionVideo, hasRichArtwork) { mutableStateOf(false) }
            val waitForMotion = remember(motionVideo, hasRichArtwork, expandedPhone) {
                expandedPhone && !fullBleedWasVisible && framedArtworkBounds != null &&
                    !dev.sfg.numa.mobile.ui.components.isGifArtwork(motionVideo)
            }
            val showRichArtwork = hasRichArtwork && !motionUnavailable && (!waitForMotion || motionReady)
            val keepDepartingCover = !showRichArtwork &&
                ((waitingForArtwork && !waitingExpired) || (hasRichArtwork && waitForMotion && !motionUnavailable))
            LaunchedEffect(track.id, showRichArtwork, panel) {
                framedCoverSettled = false
                if (!showRichArtwork && panel == PlayerPanel.NONE) {
                    kotlinx.coroutines.delay(ARTWORK_REVEAL_MS.toLong())
                    framedCoverSettled = true
                }
            }
            SideEffect {
                fullBleedWasVisible = showRichArtwork
                if (backdropTrack.id == track.id) {
                    lastFullBleedTrack = track.takeIf { showRichArtwork }
                }
            }
            var artworkTop by remember { mutableStateOf(0f) }
            val palette = if (rose == null) rememberFullBleedPalette(backdropTrack, videoFrame, expandedPhone) else null
            val incomingPalette = if (rose == null) incomingTrack?.let {
                rememberFullBleedPalette(it, expandedPhone = expandedPhone)
            } else null
            val lyricAccent = Color.White
            val opaqueCoverBounds: (() -> Rect?)? = if (wideLayout || isFoldable || panel != PlayerPanel.NONE || showRichArtwork) {
                null
            } else {
                {
                    framedArtworkBounds
                        ?.takeIf { framedCoverSettled && settledOpen() && swipe.atRest && activeMixProgress == 0f }
                }
            }
            if (palette != null) PlayerBackdropLayer(
                track = backdropTrack,
                isPlaying = playback.isPlaying || (backdropTrack.id != track.id && playback.showsPause),
                panel = panel,
                wideLayout = wideLayout,
                isFoldable = isFoldable,
                hasRichArtwork = hasRichArtwork,
                palette = palette,
                incomingPalette = incomingPalette,
                animatedArtworkEnabled = animatedArtworkEnabled && expandedAnimatedArtwork,
                animatedBackgroundEnabled = animatedBackgroundEnabled,
                reducedBackdropLoad = thermalPressure,
                gesturesEnabled = gesturesEnabled,
                transitionProgress = activeMixProgress,
                onNext = onNext,
                onPrevious = onPrevious,
                onLiked = onLiked,
                onVideoFrame = { videoFrame = it },
                loadingArtwork = lastPlayerArtwork,
                onArtworkReady = { lastPlayerArtwork = it },
                onArtworkBounds = {
                    if ((!wideLayout || isFoldable) && hasRichArtwork && settledOpen() && swipe.atRest) {
                        onRestingCoverBounds(it)
                    }
                },
                swipe = swipe.takeIf { !wideLayout && !isFoldable },
                artworkRoom = artworkRoom,
                revealMotion = showRichArtwork,
                onMotionReady = {
                    motionReady = true
                    motionUnavailable = false
                },
                onMotionUnavailable = {
                    motionReady = false
                    motionUnavailable = true
                },
                artworkTop = artworkTop,
                opaqueCoverBounds = opaqueCoverBounds,
            )

            if (isFoldable) {
                FoldableNowPlayingBody(
                    track = track,
                    playback = playback,
                    targets = targets,
                    lyrics = lyrics,
                    lyricAccent = lyricAccent,
                    onCoverBounds = { if (settledOpen()) onRestingCoverBounds(it) },
                    animatedArtworkEnabled = animatedArtworkEnabled,
                    liked = liked,
                    panel = panel,
                    canControl = canControl,
                    localControls = localControls,
                    transition = transition,
                    mixProgress = activeMixProgress,
                    showBitrate = showBitrate,
                    bitrateKbps = bitrateKbps,
                    isQobuz = isQobuz,
                    remoteVolume = remoteVolume,
                    modifier = dragHandle,
                    onRemoteVolumeChange = onRemoteVolumeChange,
                    onBack = onBack,
                    onSeek = onSeek,
                    onToggle = onToggle,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onShuffle = onShuffle,
                    onRepeat = onRepeat,
                    onLiked = onLiked,
                    onDevices = onDevices,
                    onPlayQueueIndex = onPlayQueueIndex,
                    onRemoveQueueIndex = onRemoveQueueIndex,
                    onMoveQueueItem = onMoveQueueItem,
                    onClearUpcoming = onClearUpcoming,
                    downloadedTrackIds = downloadedTrackIds,
                    onDownloadTrack = onDownloadTrack,
                    onRemoveDownloadTrack = onRemoveDownloadTrack,
                    onAddToPlaylist = onAddToPlaylist,
                    onShare = onShare,
                    onOpenCollection = onOpenCollection,
                    onOpenArtist = onOpenArtist,
                    onLyricsPanel = onLyrics,
                    onQueuePanel = onQueue,
                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                    sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                    onSleepTimer = { sleepTimerDialogOpen = true },
                    autoplayEnabled = autoplayEnabled,
                    autoplayLoading = autoplayLoading,
                    autoplayError = autoplayError,
                    onAutoplayEnabled = onAutoplayEnabled,
                    smartCrossfade = smartCrossfade,
                )
                return@Box
            }

            if (wideLayout) {
                TabletPlayerBody(
                    track = track,
                    playback = playback,
                    targets = targets,
                    lyrics = lyrics,
                    onCoverBounds = { if (settledOpen()) onRestingCoverBounds(it) },
                    animatedArtworkEnabled = animatedArtworkEnabled,
                    liked = liked,
                    panel = panel,
                    canControl = canControl,
                    localControls = localControls,
                    transition = transition,
                    mixProgress = activeMixProgress,
                    showBitrate = showBitrate,
                    bitrateKbps = bitrateKbps,
                    isQobuz = isQobuz,
                    remoteVolume = remoteVolume,
                    modifier = dragHandle,
                    onRemoteVolumeChange = onRemoteVolumeChange,
                    onBack = onBack,
                    onSeek = onSeek,
                    onToggle = onToggle,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onShuffle = onShuffle,
                    onRepeat = onRepeat,
                    onLiked = onLiked,
                    onDevices = onDevices,
                    onPlayQueueIndex = onPlayQueueIndex,
                    onRemoveQueueIndex = onRemoveQueueIndex,
                    onMoveQueueItem = onMoveQueueItem,
                    onClearUpcoming = onClearUpcoming,
                    downloadedTrackIds = downloadedTrackIds,
                    onDownloadTrack = onDownloadTrack,
                    onRemoveDownloadTrack = onRemoveDownloadTrack,
                    onAddToPlaylist = onAddToPlaylist,
                    onShare = onShare,
                    onOpenCollection = onOpenCollection,
                    onOpenArtist = onOpenArtist,
                    onLyricsPanel = onLyrics,
                    onQueuePanel = onQueue,
                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                    sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                    onSleepTimer = { sleepTimerDialogOpen = true },
                    autoplayEnabled = autoplayEnabled,
                    autoplayLoading = autoplayLoading,
                    autoplayError = autoplayError,
                    onAutoplayEnabled = onAutoplayEnabled,
                    smartCrossfade = smartCrossfade,
                )
                return@Box
            }
            PhonePlayerBody(
                track = track,
                playback = playback,
                targets = targets,
                lyrics = lyrics,
                lyricAccent = lyricAccent,
                hasRichArtwork = showRichArtwork,
                keepDepartingCover = keepDepartingCover,
                expandedMotionEnabled = motionEnabled,
                cachedMotionArtwork = cachedMotionArtwork,
                loadingArtwork = lastPlayerArtwork,
                onArtworkReady = { lastPlayerArtwork = it },
                animatedArtworkEnabled = animatedArtworkEnabled && !hasRichArtwork,
                incomingTrack = incomingTrack,
                outgoingTrack = outgoingTrack,
                onCoverBounds = {
                    if (settledOpen() && swipe.atRest) {
                        framedArtworkBounds = it
                        onRestingCoverBounds(it)
                    }
                },
                transition = transition,
                mixProgress = activeMixProgress,
                canControl = canControl,
                localControls = localControls,
                liked = liked,
                panel = panel,
                swipe = swipe,
                gesturesEnabled = gesturesEnabled,
                showBitrate = showBitrate,
                bitrateKbps = bitrateKbps,
                isQobuz = isQobuz,
                remoteVolume = remoteVolume,
                modifier = dragHandle,
                onRemoteVolumeChange = onRemoteVolumeChange,
                onBack = onBack,
                onSeek = onSeek,
                onToggle = onToggle,
                onPrevious = onPrevious,
                onNext = onNext,
                onShuffle = onShuffle,
                onRepeat = onRepeat,
                onLiked = onLiked,
                onDevices = onDevices,
                onPlayQueueIndex = onPlayQueueIndex,
                onRemoveQueueIndex = onRemoveQueueIndex,
                onMoveQueueItem = onMoveQueueItem,
                onClearUpcoming = onClearUpcoming,
                downloadedTrackIds = downloadedTrackIds,
                onDownloadTrack = onDownloadTrack,
                onRemoveDownloadTrack = onRemoveDownloadTrack,
                onAddToPlaylist = onAddToPlaylist,
                onShare = onShare,
                onOpenCollection = onOpenCollection,
                onOpenArtist = onOpenArtist,
                onLyricsPanel = onLyrics,
                onQueuePanel = onQueue,
                sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                sleepTimerEndOfTrack = sleepTimerEndOfTrack,
                onSleepTimer = { sleepTimerDialogOpen = true },
                autoplayEnabled = autoplayEnabled,
                autoplayLoading = autoplayLoading,
                autoplayError = autoplayError,
                onAutoplayEnabled = onAutoplayEnabled,
                smartCrossfade = smartCrossfade,
                onArtworkRoom = { artworkRoom = it },
                onArtworkTop = { artworkTop = it },
            )
        }

        SharedCoverFlight(
            url = track.artworkUrl,
            description = track.title,
            progress = { collapse.progress },
            source = restingCoverBounds,
            destination = collapseArtworkBounds,
        )

        }
        MusicVideoLayer(
            musicVideo = musicVideo,
            player = videoPlayer,
            track = track,
            playback = playback,
            liked = liked,
            localControls = localControls,
            actions = MusicVideoActions(
                onBack, onToggleMusicVideo, onToggle, onPrevious, onNext,
                onSeek, onShuffle, onRepeat, onLiked, onDevices, onVideoQuality,
            ),
        )
    }

    }

    if (sleepTimerDialogOpen) {
        SleepTimerDialog(
            remainingSeconds = sleepTimerRemainingSeconds,
            endOfTrack = sleepTimerEndOfTrack,
            onStart = onStartSleepTimer,
            onStartAtEndOfTrack = onStartSleepTimerAtEndOfTrack,
            onCancel = onCancelSleepTimer,
            onDismiss = { sleepTimerDialogOpen = false },
        )
    }
}

/** Fraction of the collapse over which the player body fades out entirely. */
private const val BODY_FADE_COMPLETE = 0.55f

/** How far the body draws back as it goes, so it recedes rather than merely fading. */
private const val BODY_SHRINK = 0.90f

@Composable
internal fun rememberMixTracks(queue: List<Track>, marker: TransitionMarker?, current: Track): Pair<Track?, Track> =
    remember(queue, marker?.incomingTrackId, marker?.trackId, current) {
        mixTracks(queue, marker, current)
    }

internal fun mixTracks(queue: List<Track>, marker: TransitionMarker?, current: Track): Pair<Track?, Track> {
    val inId = marker?.incomingTrackId
    val outId = marker?.trackId
    if (inId.isNullOrBlank() && outId.isNullOrBlank()) return null to current
    var incoming: Track? = null
    var outgoing: Track? = null
    for (item in queue) {
        if (incoming == null && !inId.isNullOrBlank() && item.id == inId) incoming = item
        if (outgoing == null && !outId.isNullOrBlank() && item.id == outId) outgoing = item
        if ((incoming != null || inId.isNullOrBlank()) && (outgoing != null || outId.isNullOrBlank())) break
    }
    return incoming to (outgoing ?: current)
}
