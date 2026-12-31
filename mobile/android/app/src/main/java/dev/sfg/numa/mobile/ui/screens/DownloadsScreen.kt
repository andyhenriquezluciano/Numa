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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sfg.numa.mobile.NumaGraph
import dev.sfg.numa.mobile.download.DownloadItem
import dev.sfg.numa.mobile.download.DownloadStatus
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.ui.components.ArtworkTile
import dev.sfg.numa.mobile.ui.components.ExplicitBadge
import dev.sfg.numa.mobile.ui.components.NumaChromeHeight
import dev.sfg.numa.mobile.ui.motion.pressScale
import dev.sfg.numa.mobile.ui.scroll.NumaLazyColumn as LazyColumn
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.theme.LocalAccent

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    totalBytesUsed: Long,
    onPlay: (List<Track>, Int) -> Unit,
    onRemoveDownload: (String) -> Unit,
) {
    val sections = remember(downloads) { DownloadSections(downloads) }
    val batch by NumaGraph.from(LocalContext.current).downloads.batchProgress.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = NumaChromeHeight),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 12.dp)) {
                Text(
                    uiText("Downloads", "Descargas"),
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    uiText("Offline tracks • ${formatStorageSize(totalBytesUsed)} used", "Canciones sin conexión · ${formatStorageSize(totalBytesUsed)} utilizados"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        downloadsList(sections, totalBytesUsed, onPlay, onRemoveDownload, batch)
    }
}

@Composable
private fun DownloadTrackTitle(track: Track) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            track.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (track.explicit) {
            Spacer(Modifier.width(6.dp))
            ExplicitBadge()
        }
    }
}

@Composable
internal fun DownloadedTrackRow(
    item: DownloadItem,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onPlay,
        color = Color.Transparent,
        interactionSource = source,
        modifier = modifier.fillMaxWidth().pressScale(source, 0.97f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkTile(item.track.artworkUrl, item.track.title, Modifier.size(48.dp), 8)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                DownloadTrackTitle(item.track)
                Text(
                    "${item.track.artist} • ${formatStorageSize(item.bytesDownloaded)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onPlay, shape = MaterialTheme.shapes.small) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = uiText("Play offline", "Reproducir sin conexión"), tint = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onDelete, shape = MaterialTheme.shapes.small) {
                Icon(Icons.Rounded.Delete, contentDescription = uiText("Delete download", "Eliminar descarga"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun DownloadingRow(
    item: DownloadItem,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkTile(item.track.artworkUrl, item.track.title, Modifier.size(48.dp), 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            DownloadTrackTitle(item.track)
            Spacer(Modifier.height(4.dp))
            if (item.status == DownloadStatus.DOWNLOADING) {
                val progress by animateFloatAsState(item.progress, tween(450), label = "DownloadProgress")
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = LocalAccent.current,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            } else if (item.status == DownloadStatus.FAILED) {
                Text(
                    item.errorMessage.ifBlank { uiText("Download failed", "La descarga falló") },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                )
            } else {
                Text(
                    if (item.status == DownloadStatus.WAITING_FOR_WIFI) uiText("Waiting for Wi-Fi", "En espera de Wi-Fi") else uiText("Queued…", "En cola…"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onCancel, shape = MaterialTheme.shapes.small) {
            Icon(Icons.Rounded.Delete, contentDescription = uiText("Cancel download", "Cancelar descarga"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val mb = bytes.toDouble() / (1024 * 1024)
    return if (mb >= 1000) {
        String.format(java.util.Locale.getDefault(), "%.1f GB", mb / 1024)
    } else {
        String.format(java.util.Locale.getDefault(), "%.1f MB", mb)
    }
}
