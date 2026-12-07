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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import dev.sfg.numa.mobile.ui.scroll.NumaLazyColumn as LazyColumn
import dev.sfg.numa.mobile.ui.scroll.NumaLazyRow as LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sfg.numa.mobile.model.BrowseDetail
import dev.sfg.numa.mobile.model.CatalogKind
import dev.sfg.numa.mobile.model.LoadState
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.CatalogItem
import dev.sfg.numa.mobile.ui.components.ArtistSectionBottomSheet
import dev.sfg.numa.mobile.ui.components.CatalogCard
import dev.sfg.numa.mobile.ui.components.CategoryCard
import dev.sfg.numa.mobile.ui.components.DetailBackButton
import dev.sfg.numa.mobile.ui.components.DetailFloatingChrome
import dev.sfg.numa.mobile.ui.components.LoadingSkeleton
import dev.sfg.numa.mobile.ui.components.SkeletonLayout
import dev.sfg.numa.mobile.ui.components.MessagePanel
import dev.sfg.numa.mobile.ui.components.NumaSectionHeader
import dev.sfg.numa.mobile.ui.theme.CanopyColors

@Composable
fun DetailScreen(
    state: LoadState<BrowseDetail>,
    onBack: () -> Unit,
    onPlayAll: (List<Track>, String) -> Unit,
    onShuffle: (List<Track>, String) -> Unit,
    shuffleAvailable: Boolean,
    onPlay: (Track, String) -> Unit,
    onPlayTrack: (List<Track>, Int, String) -> Unit = { list, idx, src -> onPlay(list[idx], src) },
    onPlayNext: ((Track) -> Unit)?,
    onAddToQueue: ((Track) -> Unit)?,
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null,
    onRemoveSelected: ((List<Track>) -> Unit)? = null,
    onMovePlaylistTrack: ((Int, Int) -> Unit)? = null,
    /** Present for a playlist kept on this phone: songs, cover, rename and delete. */
    localEdit: LocalPlaylistEdit? = null,
    onDeletePlaylist: ((String) -> Unit)? = null,
    onSave: (BrowseDetail) -> Unit,
    onOpenDetail: (String) -> Unit,
    isSaved: Boolean = false,
    downloadedTrackIds: Set<String> = emptySet(),
    downloadingTrackIds: Set<String> = emptySet(),
    onDownloadTrack: ((Track) -> Unit)? = null,
    onDownloadTracks: ((List<Track>) -> Unit)? = null,
    onRemoveDownloadTrack: ((String) -> Unit)? = null,
    onRemoveDownloadTracks: ((List<Track>) -> Unit)? = null,
    animatedArtworkUrl: String = "",
    artistPortraitUrl: String = "",
    onShareTrack: ((Track) -> Unit)? = null,
    onShareCollection: ((BrowseDetail) -> Unit)? = null,
    onFetchSectionItems: (suspend (String, String) -> List<CatalogItem>)? = null,
    smartCrossfadeEnabled: Boolean = false,
    onPlayBestMix: ((List<Track>, String, (String) -> Unit, () -> Unit) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    playback: dev.sfg.numa.mobile.model.PlaybackSnapshot = dev.sfg.numa.mobile.model.PlaybackSnapshot(),
    onTogglePlayback: (() -> Unit)? = null,
    loadingKind: CatalogKind = CatalogKind.PLAYLIST,
    loadingTitle: String = "",
) {
    // Keyed on the state's kind so a refresh does not crossfade the page into itself.
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = {
            (fadeIn(tween(320, delayMillis = 60)) + scaleIn(tween(380, delayMillis = 60), initialScale = 0.97f)) togetherWith
                fadeOut(tween(140))
        },
        label = "DetailState",
    ) { state ->
    when (state) {
        LoadState.Loading -> Box(Modifier.fillMaxSize()) {
            val hasHero = loadingKind != CatalogKind.TRACK
            LoadingSkeleton(
                modifier = Modifier.fillMaxWidth().padding(top = if (hasHero) 0.dp else 64.dp),
                layout = when (loadingKind) {
                    CatalogKind.ALBUM -> SkeletonLayout.Album
                    CatalogKind.PLAYLIST -> SkeletonLayout.Playlist
                    CatalogKind.ARTIST -> SkeletonLayout.Artist
                    else -> SkeletonLayout.Text
                },
                collectionTitle = loadingTitle,
            )
            if (hasHero) {
                DetailFloatingChrome(onBack, scrimProgress = remember { mutableStateOf(0f) }) {
                    val actions = when (loadingKind) {
                        CatalogKind.ALBUM -> 3
                        CatalogKind.ARTIST -> 1
                        else -> 2
                    }
                    repeat(actions) { Spacer(Modifier.size(40.dp)) }
                }
            } else {
                DetailBackButton(onBack)
            }
        }
        is LoadState.Error -> Column {
            DetailBackButton(onBack)
            MessagePanel(state.title.ifBlank { uiText("Collection unavailable", "Colección no disponible") }, state.message)
        }
        is LoadState.Empty -> Column {
            DetailBackButton(onBack)
            MessagePanel(uiText("Nothing here", "No hay contenido"), state.message)
        }
        is LoadState.Content -> {
            val detail = state.value
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (detail.kind == CatalogKind.ARTIST) {
                    ArtistDetailContent(
                    detail = detail,
                    onBack = onBack,
                    onPlayAll = onPlayAll,
                    onShuffle = onShuffle,
                    onPlayTrack = onPlayTrack,
                    onPlayNext = onPlayNext,
                    shuffleAvailable = shuffleAvailable,
                    shuffleActive = playback.shuffle && (playback.currentTrack != null || playback.queue.isNotEmpty()),
                    onAdd = onAddToQueue,
                    onSave = onSave,
                    isSaved = isSaved,
                    onOpen = onOpenDetail,
                    downloadedTrackIds = downloadedTrackIds,
                    downloadingTrackIds = downloadingTrackIds,
                    onDownloadTrack = onDownloadTrack,
                    onRemoveDownloadTrack = onRemoveDownloadTrack,
                    onShareTrack = onShareTrack,
                    onShareCollection = onShareCollection,
                    onFetchSectionItems = onFetchSectionItems,
                )
                } else if (detail.tracks.isEmpty() && (detail.sections.isNotEmpty() || detail.related.isNotEmpty())) {
                    HubDetailContent(
                    detail = detail,
                    onBack = onBack,
                    onOpen = onOpenDetail,
                    onPlayTrack = onPlayTrack,
                    onFetchSectionItems = onFetchSectionItems,
                )
                } else {
                    CollectionDetailContent(
                    detail = detail,
                    playback = playback,
                    onTogglePlayback = onTogglePlayback,
                    onBack = onBack,
                    onPlayAll = onPlayAll,
                    onShuffle = onShuffle,
                    onPlayTrack = onPlayTrack,
                    onPlayNext = onPlayNext,
                    shuffleAvailable = shuffleAvailable,
                    onAdd = onAddToQueue,
                    onAddToPlaylist = onAddToPlaylist,
                    onRemoveFromPlaylist = onRemoveFromPlaylist,
                    onRemoveSelected = onRemoveSelected,
                    onMovePlaylistTrack = onMovePlaylistTrack,
                    localEdit = localEdit,
                    onDeletePlaylist = onDeletePlaylist,
                    onSave = onSave,
                    onOpen = onOpenDetail,
                    isSaved = isSaved,
                    downloadedTrackIds = downloadedTrackIds,
                    downloadingTrackIds = downloadingTrackIds,
                    onDownloadTrack = onDownloadTrack,
                    onDownloadTracks = onDownloadTracks,
                    onRemoveDownloadTrack = onRemoveDownloadTrack,
                    onRemoveDownloadTracks = onRemoveDownloadTracks,
                    animatedArtworkUrl = animatedArtworkUrl,
                    artistPortraitUrl = artistPortraitUrl,
                    onShareTrack = onShareTrack,
                    onShareCollection = onShareCollection,
                    smartCrossfadeEnabled = smartCrossfadeEnabled,
                    onPlayBestMix = onPlayBestMix,
                    onFetchSectionItems = onFetchSectionItems,
                    )
                }
            }
        }
        LoadState.Idle -> Unit
    }
    }
}

/** Canopy mobile layout for explore/hub pages such as Moods & genres, Charts, New releases, and genre categories. */
@Composable
private fun HubDetailContent(
    detail: BrowseDetail,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onPlayTrack: (List<Track>, Int, String) -> Unit,
    onFetchSectionItems: (suspend (String, String) -> List<CatalogItem>)? = null,
) {
    var activeSectionSheet by remember { mutableStateOf<SectionSheetState?>(null) }

    activeSectionSheet?.let { sheet ->
        ArtistSectionBottomSheet(
            title = sheet.title,
            initialItems = sheet.initialItems,
            browseId = sheet.browseId,
            params = sheet.params,
            onFetchFullItems = onFetchSectionItems,
            onPlay = { track -> onPlayTrack(listOf(track), 0, sheet.title) },
            onOpen = onOpen,
            onDismiss = { activeSectionSheet = null },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 128.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
            ) {
                DetailBackButton(onBack)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                )
                if (detail.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (detail.sections.isNotEmpty()) {
            detail.sections.forEach { section ->
                val allCategories = section.items.all { it is CatalogItem.Category }
                val hasMoreViaApi = section.browseId.isNotBlank()
                val canViewAll = !allCategories && (hasMoreViaApi || section.items.size > 3)

                item {
                    NumaSectionHeader(
                        title = section.title,
                        action = if (canViewAll) uiText("View all", "Ver todo") else null,
                        onAction = if (canViewAll) {
                            {
                                activeSectionSheet = SectionSheetState(
                                    title = section.title,
                                    initialItems = section.items,
                                    browseId = section.browseId,
                                    params = section.params,
                                )
                            }
                        } else null,
                    )
                }

                if (allCategories) {
                    val pairs = section.items.filterIsInstance<CatalogItem.Category>().chunked(2)
                    items(pairs) { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { catItem ->
                                CategoryCard(
                                    item = catItem,
                                    onClick = { onOpen(catItem.stableId) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                } else {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(section.items, key = { index, it -> "${it.stableId}_$index" }) { _, item ->
                                CatalogCard(item, onClick = {
                                    if (item is CatalogItem.Song) {
                                        onPlayTrack(listOf(item.track), 0, section.title)
                                    } else {
                                        onOpen(item.stableId)
                                    }
                                })
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        } else if (detail.related.isNotEmpty()) {
            val canViewAll = detail.related.size > 3
            item {
                NumaSectionHeader(
                    title = uiText("Explore", "Explorar"),
                    action = if (canViewAll) uiText("View all", "Ver todo") else null,
                    onAction = if (canViewAll) {
                        {
                            activeSectionSheet = SectionSheetState(
                                title = uiText("Explore", "Explorar"),
                                initialItems = detail.related,
                            )
                        }
                    } else null,
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(detail.related, key = { index, it -> "${it.stableId}_$index" }) { _, item ->
                        CatalogCard(item, onClick = {
                            if (item is CatalogItem.Song) {
                                onPlayTrack(listOf(item.track), 0, detail.title)
                            } else {
                                onOpen(item.stableId)
                            }
                        })
                    }
                }
            }
        }
    }
}

/** A pending section sheet: title, initial preview items, and (optionally) the API browse key. */
internal data class SectionSheetState(
    val title: String,
    val initialItems: List<CatalogItem>,
    val browseId: String = "",
    val params: String = "",
)
