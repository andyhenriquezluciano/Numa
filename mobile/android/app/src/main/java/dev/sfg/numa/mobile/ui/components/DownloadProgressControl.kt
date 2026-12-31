/* Copyright (C) 2026 SFG545. SPDX-License-Identifier: AGPL-3.0-or-later */

package dev.sfg.numa.mobile.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sfg.numa.mobile.MobileUpdateMetadata
import dev.sfg.numa.mobile.UpdateState
import dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl
import dev.sfg.numa.mobile.download.DownloadItem
import dev.sfg.numa.mobile.download.DownloadStatus
import dev.sfg.numa.mobile.ui.glass.GlassScene
import dev.sfg.numa.mobile.ui.glass.GlassTone
import dev.sfg.numa.mobile.ui.glass.LocalGlassScene
import dev.sfg.numa.mobile.ui.glass.LocalGlassSnapshot
import dev.sfg.numa.mobile.ui.glass.glassPane
import dev.sfg.numa.mobile.ui.glass.rememberModalGlassSnapshot
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.theme.CanopyColors
import dev.sfg.numa.mobile.ui.theme.asTrackAccent
import dev.sfg.numa.mobile.ui.theme.currentRosePine
import dev.sfg.numa.mobile.ui.theme.playbackAccent
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

@Composable
internal fun DownloadOverlays(
    downloads: StateFlow<Map<String, DownloadItem>>,
    updates: StateFlow<UpdateState>,
    onInstall: (MobileUpdateMetadata) -> Unit,
    onDismissUpdate: () -> Unit,
    onPauseSongs: () -> Unit,
    onResumeSongs: () -> Unit,
    onStopSongs: () -> Unit,
    onStopUpdate: () -> Unit,
    scene: GlassScene,
    modifier: Modifier = Modifier,
) {
    val state by updates.collectAsStateWithLifecycle()
    val items by downloads.collectAsStateWithLifecycle()
    val update = state as? UpdateState.Downloading
    val activeSongs = remember(items) {
        items.values.filter { it.isDownloading || it.status == DownloadStatus.PAUSED }
            .sortedBy { it.status != DownloadStatus.DOWNLOADING }
    }
    if (update != null || activeSongs.isNotEmpty()) {
        CompositionLocalProvider(LocalGlassScene provides scene) {
            DownloadProgressControl(update, activeSongs, onPauseSongs, onResumeSongs, onStopSongs, onStopUpdate, modifier)
        }
    }
    UpdateDialog(state, onInstall, onDismissUpdate)
}

@Composable
private fun DownloadProgressControl(
    update: UpdateState.Downloading?,
    songs: List<DownloadItem>,
    onPauseSongs: () -> Unit,
    onResumeSongs: () -> Unit,
    onStopSongs: () -> Unit,
    onStopUpdate: () -> Unit,
    modifier: Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = uiText("Downloads", "Descargas")
    val textColor = currentRosePine()?.Text ?: MaterialTheme.colorScheme.onSurface
    val buttonShape = MaterialTheme.shapes.medium
    Box(modifier) {
        Surface(
            onClick = { expanded = !expanded },
            modifier = Modifier.size(48.dp).glassPane(buttonShape, GlassTone.CHROME),
            shape = buttonShape,
            color = Color.Transparent,
            contentColor = textColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = label)
            }
        }
        if (expanded) {
            val offset = with(LocalDensity.current) { IntOffset(-56.dp.roundToPx(), 0) }
            val snapshot = rememberModalGlassSnapshot(open = true)
            val menuShape = MaterialTheme.shapes.large
            CompositionLocalProvider(LocalGlassSnapshot provides snapshot) {
                Popup(
                    alignment = Alignment.CenterEnd,
                    offset = offset,
                    onDismissRequest = { expanded = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    Surface(
                        modifier = Modifier.width(248.dp).glassPane(menuShape, GlassTone.OVERLAY),
                        shape = menuShape,
                        color = Color.Transparent,
                        contentColor = textColor,
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (update != null) {
                                val percent = update.progressPercent
                                ProgressSummary(
                                    title = uiText("Update", "Actualización") + " " + update.version,
                                    detail = percent?.let {
                                        val remaining = 100 - it
                                        uiText("$it% · $remaining% left", "$it% · falta $remaining%")
                                    },
                                    percent = percent,
                                    running = true,
                                )
                                DownloadAction(Icons.Rounded.Stop, uiText("Stop update", "Detener actualización"), onStopUpdate)
                            }
                            if (songs.isNotEmpty()) {
                                val paused = songs.all { it.status == DownloadStatus.PAUSED }
                                Row {
                                    if (paused) DownloadAction(Icons.Rounded.PlayArrow, uiText("Resume", "Reanudar"), onResumeSongs)
                                    else DownloadAction(Icons.Rounded.Pause, uiText("Pause", "Pausar"), onPauseSongs)
                                    DownloadAction(Icons.Rounded.Stop, uiText("Stop", "Detener"), onStopSongs)
                                }
                                val listState = rememberLazyListState()
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.heightIn(max = 232.dp)
                                        .downloadScrollbar(listState, playbackAccent())
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(songs, key = { it.track.id }) { item ->
                                        SongDownloadSummary(item)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongDownloadSummary(item: DownloadItem) {
    val running = item.status == DownloadStatus.DOWNLOADING
    val percent = if (item.totalBytes > 0) (item.progress * 100).roundToInt().coerceIn(0, 100) else null
    val detail = when (item.status) {
        DownloadStatus.WAITING_FOR_WIFI -> uiText("Waiting for Wi-Fi", "En espera de Wi‑Fi")
        DownloadStatus.QUEUED -> uiText("Queued", "En cola")
        DownloadStatus.PAUSED -> uiText("Paused", "En pausa")
        else -> percent?.let { "$it%" }
    }
    val coverUrl = item.track.artworkUrl.ifBlank { trackArtworkFallbackUrl(item.track) }
    val accent = if (running) {
        val coverAccent = rememberArtworkPalette(coverUrl, animate = false).accent
        if (coverAccent == CanopyColors.PlayerBackdrop) playbackAccent() else coverAccent.asTrackAccent()
    } else playbackAccent()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RemoteArtwork(
            url = coverUrl,
            fallbackUrl = trackArtworkFallbackUrl(item.track),
            description = "",
            modifier = Modifier.size(36.dp).clip(MaterialTheme.shapes.small),
            decodePixels = 128,
        )
        ProgressSummary(item.track.title, detail, percent, running, Modifier.weight(1f), accent)
    }
}

@Composable
private fun DownloadAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = playbackAccent())) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(label)
    }
}

@Composable
private fun ProgressSummary(
    title: String,
    detail: String?,
    percent: Int?,
    running: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = playbackAccent(),
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (running) {
            val bar = Modifier.fillMaxWidth().height(3.dp)
            val track = accent.copy(alpha = 0.24f)
            if (percent == null) LinearProgressIndicator(modifier = bar, color = accent, trackColor = track)
            else LinearProgressIndicator(progress = { percent / 100f }, modifier = bar, color = accent, trackColor = track)
        }
    }
}

private fun Modifier.downloadScrollbar(
    state: androidx.compose.foundation.lazy.LazyListState,
    accent: Color,
): Modifier = drawWithContent {
    drawContent()
    val indicator = state.scrollIndicatorState ?: return@drawWithContent
    val range = indicator.contentSize - indicator.viewportSize
    if (range <= 0 || indicator.contentSize == Int.MAX_VALUE) return@drawWithContent
    val width = 3.dp.toPx()
    val thumb = (size.height * indicator.viewportSize / indicator.contentSize)
        .coerceIn(16.dp.toPx().coerceAtMost(size.height), size.height)
    val y = (size.height - thumb) * (indicator.scrollOffset.toFloat() / range).coerceIn(0f, 1f)
    val x = if (layoutDirection == LayoutDirection.Ltr) size.width - width else 0f
    drawRoundRect(accent.copy(alpha = 0.18f), Offset(x, 0f), Size(width, size.height), CornerRadius(width / 2))
    drawRoundRect(accent, Offset(x, y), Size(width, thumb), CornerRadius(width / 2))
}
