/* Copyright (C) 2026 SFG545
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package dev.sfg.numa.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.local.isLocalPlaylistId
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

@Composable
internal fun PlaylistArtwork(
    id: String,
    title: String,
    url: String,
    modifier: Modifier = Modifier,
    fullView: Boolean = false,
    shape: Shape = if (fullView) RectangleShape else RoundedCornerShape(14.dp),
    thumbnailSize: Dp? = null,
) {
    val local = isLocalPlaylistId(id)
    val context = androidx.compose.ui.platform.LocalContext.current
    val graph = runCatching { dev.sfg.numa.mobile.NumaGraph.from(context) }.getOrNull()
    val localCover: String? = if (local && graph != null) {
        val snapshot by graph.localLibrary.library.collectAsState()
        snapshot.playlists.firstOrNull { it.id == id }?.artworkPath
            ?.let { dev.sfg.numa.mobile.local.formatLocalFileUri(it) }
    } else null
    val customCover: String? = if (!local && graph != null) {
        val covers by graph.playlistCovers.covers.collectAsState()
        graph.playlistCovers.cover(id, covers)
    } else null
    val automaticCover = if (graph != null) {
        val automatic by graph.automaticPlaylistCovers.state.collectAsState()
        val key = dev.sfg.numa.mobile.artwork.coverPlaylistKey(id)
        automatic.artwork[key]?.takeIf { key in automatic.enabled }.orEmpty()
    } else ""
    val artwork = automaticCover.ifBlank { customCover ?: localCover ?: url }
    val identity = id.removePrefix("VL")
    val liked = identity == "LM" || identity == "FEmusic_liked_videos"
    val episodes = identity == "SE"
    val showArtwork = automaticCover.isNotBlank() || !customCover.isNullOrBlank() || artwork.isNotBlank() && (local || !isGeneratedPlaylistPlaceholder(artwork)) && !liked && !episodes
    if (showArtwork) {
        val thumbnailPixels = thumbnailSize?.let { size -> with(LocalDensity.current) { size.roundToPx() } }
        val sourcePixels = if (fullView) 1200 else thumbnailPixels ?: 600
        val candidates = remember(artwork, sourcePixels) {
            dev.sfg.numa.mobile.artwork.artworkCandidates(artwork, sourcePixels)
        }
        var attempt by remember(candidates) { mutableIntStateOf(0) }
        val candidate = candidates.getOrNull(attempt).orEmpty()
        Box(modifier.clip(shape).background(Color(0xFF14171A)), contentAlignment = Alignment.Center) {
            if (candidate.isNotBlank()) {
                val useStillCover = automaticCover.isNotBlank()
                val request = remember(context, candidate, useStillCover, thumbnailPixels) {
                    ImageRequest.Builder(context).data(candidate)
                        .crossfade(if (thumbnailPixels == null) 150 else 0)
                        .apply {
                            if (thumbnailPixels != null) size(thumbnailPixels, thumbnailPixels)
                            if (useStillCover) {
                                decoderFactory(coil3.decode.BitmapFactoryDecoder.Factory())
                                memoryCacheKey("playlist-still:$candidate")
                            }
                        }.build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    onError = { if (attempt < candidates.lastIndex) attempt += 1 },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    } else {
        val colors = when {
            local -> listOf(Color(0xFF35C8ED), Color(0xFF7950DC))
            episodes -> listOf(Color(0xFFE4AFC4), Color(0xFF8970FF))
            else -> listOf(Color(0xFF9464EE), Color(0xFFF54FA1))
        }
        Box(modifier.clip(shape).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
            Icon(
                when { liked -> Icons.Rounded.Favorite; episodes -> Icons.Rounded.Podcasts; else -> Icons.AutoMirrored.Rounded.QueueMusic },
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.fillMaxSize(0.46f),
            )
        }
    }
}

private fun isGeneratedPlaylistPlaceholder(url: String): Boolean =
    url.contains("music.youtube.com/img/", ignoreCase = true) ||
        url.contains("default_playlist", ignoreCase = true) ||
        url.contains("no_thumbnail", ignoreCase = true) ||
        url.contains("gstatic.com/youtube/media/ytm/images", ignoreCase = true) ||
        url.contains("placeholder", ignoreCase = true) ||
        url.contains("empty_playlist", ignoreCase = true) ||
        url.contains("yt_empty", ignoreCase = true) ||
        url.startsWith("data:", ignoreCase = true)

