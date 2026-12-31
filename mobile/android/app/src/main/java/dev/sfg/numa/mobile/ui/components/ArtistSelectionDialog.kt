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

import dev.sfg.numa.mobile.ui.glass.glassPane
import dev.sfg.numa.mobile.ui.glass.GlassTone

import dev.sfg.numa.mobile.ui.text.uiText

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import dev.sfg.numa.mobile.ui.scroll.NumaLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.ui.glass.GlassDialog
import dev.sfg.numa.mobile.NumaGraph
import dev.sfg.numa.mobile.model.Artist

@Composable
fun ArtistSelectionDialog(
    artists: List<Artist>,
    onDismiss: () -> Unit,
    onArtistSelected: (String) -> Unit,
) {
    val graph = NumaGraph.from(LocalContext.current)
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    GlassDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = androidx.compose.ui.graphics.Color.Transparent,
            modifier = Modifier.glassPane(RoundedCornerShape(20.dp), GlassTone.OVERLAY).fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Text(
                    text = uiText("View Artist", "Ver artista"),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyColumn {
                    items(artists, key = { it.name.lowercase(java.util.Locale.ROOT) }) { artist ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !opening) {
                                    opening = true
                                    scope.launch {
                                        val id = graph.catalog.artistBrowseId(artist)
                                        opening = false
                                        if (id.isNotBlank()) {
                                            onDismiss()
                                            onArtistSelected(id)
                                        } else {
                                            graph.postWarning(uiText("Artist profile unavailable", "Perfil del artista no disponible"))
                                        }
                                    }
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        ) {
                            ArtistPortrait(artist)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtistPortrait(artist: Artist, size: Dp = 48.dp) {
    val graph = NumaGraph.from(LocalContext.current)
    val catalog = graph.catalog
    val recover = remember(graph, artist) {
        listOf<suspend () -> List<String>>(
            { listOf(catalog.findArtist(artist)?.artworkUrl.orEmpty()) },
            { listOf(graph.artistImages.images(artist.name)?.portraitUrl.orEmpty()) },
            { listOf(catalog.artistArtwork(artist)) },
        )
    }
    var ready by remember(artist) { mutableStateOf(false) }
    Box(Modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        RemoteArtwork(
            url = artist.artworkUrl,
            description = "",
            modifier = Modifier.matchParentSize(),
            recoverySources = recover,
            onArtworkReady = { ready = true },
        )
        if (!ready) {
            Box(
                Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}
