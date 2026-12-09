/* Copyright (C) 2026 SFG545. SPDX-License-Identifier: AGPL-3.0-or-later */

package dev.sfg.numa.mobile.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sfg.numa.mobile.MobileUpdateMetadata
import dev.sfg.numa.mobile.UpdateState
import dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl
import dev.sfg.numa.mobile.download.DownloadItem
import dev.sfg.numa.mobile.download.DownloadStatus
import dev.sfg.numa.mobile.ui.text.uiText
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

@Composable
internal fun DownloadOverlays(
    downloads: StateFlow<Map<String, DownloadItem>>,
    updates: StateFlow<UpdateState>,
    onInstall: (MobileUpdateMetadata) -> Unit,
    onDismissUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by updates.collectAsStateWithLifecycle()
    val items by downloads.collectAsStateWithLifecycle()
    val update = state as? UpdateState.Downloading
    val activeSongs = remember(items) {
        items.values.filter { it.isDownloading }.sortedBy { it.status != DownloadStatus.DOWNLOADING }
    }
    if (update != null || activeSongs.isNotEmpty()) {
        DownloadProgressControl(update, activeSongs, modifier)
    }
    UpdateDialog(state, onInstall, onDismissUpdate)
}

@Composable
private fun DownloadProgressControl(
    update: UpdateState.Downloading?,
    songs: List<DownloadItem>,
    modifier: Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = uiText("Downloads", "Descargas")
    Box(modifier) {
        Surface(
            onClick = { expanded = !expanded },
            modifier = Modifier.size(48.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 5.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = label)
            }
        }
        if (expanded) {
            val offset = with(LocalDensity.current) { IntOffset(-56.dp.roundToPx(), 0) }
            Popup(
                alignment = Alignment.CenterEnd,
                offset = offset,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    modifier = Modifier.width(248.dp),
                    shape = MaterialTheme.shapes.large,
                    tonalElevation = 5.dp,
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        if (update != null) {
                            val percent = update.progressPercent
                            ProgressSummary(
                                title = uiText("Update", "Actualización") + " " + update.version,
                                detail = percent?.let {
                                    val remaining = 100 - it
                                    uiText("$it% downloaded · $remaining% left", "$it% descargado · falta $remaining%")
                                } ?: uiText("Downloading…", "Descargando…"),
                                percent = percent,
                                running = true,
                            )
                        }
                        if (songs.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 232.dp),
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

@Composable
private fun SongDownloadSummary(item: DownloadItem) {
    val running = item.status == DownloadStatus.DOWNLOADING
    val percent = if (item.totalBytes > 0) (item.progress * 100).roundToInt().coerceIn(0, 100) else null
    val detail = when (item.status) {
        DownloadStatus.WAITING_FOR_WIFI -> uiText("Waiting for Wi-Fi", "En espera de Wi‑Fi")
        DownloadStatus.QUEUED -> uiText("Queued", "En cola")
        else -> percent?.let { "$it%" } ?: uiText("Downloading…", "Descargando…")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RemoteArtwork(
            url = item.track.artworkUrl,
            fallbackUrl = trackArtworkFallbackUrl(item.track),
            description = "",
            modifier = Modifier.size(36.dp).clip(MaterialTheme.shapes.small),
            decodePixels = 128,
        )
        ProgressSummary(item.track.title, detail, percent, running, Modifier.weight(1f))
    }
}

@Composable
private fun ProgressSummary(
    title: String,
    detail: String,
    percent: Int?,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (running) {
            val bar = Modifier.fillMaxWidth().height(3.dp)
            if (percent == null) LinearProgressIndicator(modifier = bar)
            else LinearProgressIndicator(progress = { percent / 100f }, modifier = bar)
        }
    }
}
