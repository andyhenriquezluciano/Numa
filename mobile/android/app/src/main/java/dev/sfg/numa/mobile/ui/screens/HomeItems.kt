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

import dev.sfg.numa.mobile.catalog.PlaylistActions
import dev.sfg.numa.mobile.library.isItemHidden
import dev.sfg.numa.mobile.library.isPlaylistHidden
import dev.sfg.numa.mobile.library.libraryPlaylistId
import dev.sfg.numa.mobile.download.DownloadItem
import dev.sfg.numa.mobile.model.Album
import dev.sfg.numa.mobile.model.Artist
import dev.sfg.numa.mobile.model.CatalogItem
import dev.sfg.numa.mobile.model.CatalogSection
import dev.sfg.numa.mobile.model.LibrarySnapshot
import dev.sfg.numa.mobile.model.LoadState
import dev.sfg.numa.mobile.model.Playlist
import dev.sfg.numa.mobile.model.Track

// Pure derivations behind the Home sections. Recomposition keys live with the callers.

internal fun completedTracks(downloads: List<DownloadItem>): List<Track> =
    downloads.mapNotNull { if (it.isFinished && it.filePath.isNotBlank()) it.track else null }

internal fun homeItemKey(item: CatalogItem): String =
    if (item is CatalogItem.Collection) "playlist:${libraryPlaylistId(item.playlist.id)}" else item.stableId

internal fun offlinePlaylistItems(
    downloadedTracks: List<Track>,
    downloadedTrackIds: Set<String>,
    savedPlaylists: List<Playlist>,
): List<CatalogItem.Collection> = buildList {
    if (downloadedTracks.isNotEmpty()) {
        add(
            CatalogItem.Collection(
                Playlist(
                    id = "offline_downloads",
                    title = uiText("Downloaded Music", "Música descargada"),
                    author = "NÜMA",
                    artworkUrl =
                        downloadedTracks
                            .firstOrNull { it.artworkUrl.isNotBlank() }
                            ?.artworkUrl
                            .orEmpty(),
                    description = uiText("All offline tracks on this device", "Todas las canciones sin conexión de este dispositivo"),
                    tracks = downloadedTracks,
                )
            )
        )
    }
    savedPlaylists.forEach { playlist ->
        val matching = playlist.tracks.filter { it.id in downloadedTrackIds }
        if (matching.isNotEmpty()) {
            add(CatalogItem.Collection(playlist.copy(tracks = matching)))
        }
    }
}

internal fun offlineArtistItems(
    downloadedTracks: List<Track>,
    savedArtists: List<Artist>,
): List<CatalogItem.Performer> {
    val grouped = mutableMapOf<String, MutableList<Track>>()
    downloadedTracks.forEach { track ->
        if (track.artist.isNotBlank()) {
            grouped.getOrPut(track.artist) { mutableListOf() }.add(track)
        }
    }
    val savedByName = sortedMapOf<String, Artist>(String.CASE_INSENSITIVE_ORDER)
    savedArtists.forEach { savedByName.putIfAbsent(it.name, it) }
    return grouped.map { (artistName, artistTracks) ->
        val artistId =
            artistTracks.firstOrNull { it.artistId.isNotBlank() }?.artistId ?: artistName
        val artworkUrl =
            savedByName[artistName]?.artworkUrl
                ?: artistTracks
                    .firstOrNull { it.artworkUrl.isNotBlank() }
                    ?.artworkUrl
                    .orEmpty()
        CatalogItem.Performer(
            Artist(
                id = artistId,
                name = artistName,
                artworkUrl = artworkUrl,
                subtitle =
                    uiText("${artistTracks.size} downloaded ${if (artistTracks.size == 1) "song" else "songs"}", "${artistTracks.size} canciones descargadas"),
            )
        )
    }
}

internal fun offlineAlbumItems(downloadedTracks: List<Track>): List<CatalogItem.Record> {
    val grouped = mutableMapOf<String, MutableList<Track>>()
    downloadedTracks.forEach { track ->
        if (track.album.isNotBlank()) {
            grouped.getOrPut(track.album) { mutableListOf() }.add(track)
        }
    }
    return grouped.map { (albumTitle, albumTracks) ->
        val albumId =
            albumTracks.firstOrNull { it.albumId.isNotBlank() }?.albumId ?: albumTitle
        val artist = albumTracks.firstOrNull()?.artist.orEmpty()
        val artworkUrl =
            albumTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
        CatalogItem.Record(
            Album(
                id = albumId,
                title = albumTitle,
                artist = artist,
                artworkUrl = artworkUrl,
                year = "",
                tracks = albumTracks,
            )
        )
    }
}

/** Spotlight cards: lead album or playlist of each shelf, library shelves last, saved playlists only to fill. */
internal fun discoverEntries(
    state: LoadState<List<CatalogSection>>,
    library: LibrarySnapshot,
): List<DiscoverEntry> {
    val editorial = mutableListOf<DiscoverEntry>()
    val fromLibrary = mutableListOf<DiscoverEntry>()
    if (state is LoadState.Content) {
        for (section in state.value) {
            // Liked Music art is a flat glyph that falls apart at spotlight size.
            val lead = section.items.firstOrNull {
                it.artworkUrl.isNotBlank() &&
                    !library.isItemHidden(it) &&
                    (it is CatalogItem.Record || it is CatalogItem.Collection) &&
                    !(it is CatalogItem.Collection && PlaylistActions.isLikedMusicPlaylist(it.playlist.id))
            } ?: continue
            val bucket = if (section.title.contains("library", ignoreCase = true) ||
                section.title.contains("biblioteca", ignoreCase = true)) fromLibrary else editorial
            bucket.add(DiscoverEntry(lead, section.title))
        }
    }
    val saved = library.savedPlaylists.asSequence()
        .filterNot { PlaylistActions.isLikedMusicPlaylist(it.id) || library.isPlaylistHidden(it.id) }
        .map { DiscoverEntry(CatalogItem.Collection(it), uiText("From your library", "De tu biblioteca")) }
    return (editorial.asSequence() + fromLibrary.asSequence() + saved)
        .distinctBy { homeItemKey(it.item) }
        .take(6).toList()
}

/** Spotify-style 6-grid: playlists, then saved albums, then catalog items. */
internal fun quickGridItems(
    library: LibrarySnapshot,
    state: LoadState<List<CatalogSection>>,
    onOpenDetail: (String) -> Unit,
    openCatalogItem: (CatalogItem) -> Unit,
    playCatalogItem: (CatalogItem) -> Unit,
): List<QuickGridItem> = buildList {
    val seen = mutableSetOf<String>()
    library.hiddenPlaylistIds.forEach {
        seen.add("playlist:${libraryPlaylistId(it)}")
    }

    library.savedPlaylists.asSequence()
        .filterNot { library.isPlaylistHidden(it.id) }
        .distinctBy { libraryPlaylistId(it.id) }
        .take(6)
        .forEach { playlist ->
            seen.add("playlist:${libraryPlaylistId(playlist.id)}")
            add(
                QuickGridItem(
                    id = "pl_${playlist.id}",
                    title = dev.sfg.numa.mobile.ui.text.playlistDisplayTitle(playlist.id, playlist.title, playlist.author),
                    artworkUrl = playlist.artworkUrl,
                    onClick = { onOpenDetail(playlist.id) },
                    onPlay = { playCatalogItem(CatalogItem.Collection(playlist)) },
                )
            )
        }
    if (size < 6) {
        library.savedAlbums.take(6 - size).forEach { album ->
            add(
                QuickGridItem(
                    id = "alb_${album.id}",
                    title = album.title,
                    artworkUrl = album.artworkUrl,
                    onClick = { onOpenDetail(album.id) },
                    onPlay = { playCatalogItem(CatalogItem.Record(album)) },
                )
            )
        }
    }
    if (size < 6 && state is LoadState.Content) {
        catalogWithArtwork(state, library).filter { item ->
            seen.add(homeItemKey(item))
        }.take(6 - size).forEach { item ->
            val isPlaylist = item is CatalogItem.Collection ||
                item.stableId.removePrefix("VL").startsWith("PL") ||
                item.stableId.startsWith("local-playlist:")
            val playlistId = if (item is CatalogItem.Collection) item.playlist.id else if (isPlaylist) item.stableId else ""
            val itemId = if (playlistId.isNotBlank()) "st_playlist:$playlistId" else "st_${item.stableId}"
            add(
                QuickGridItem(
                    id = itemId,
                    title = item.title,
                    artworkUrl = item.artworkUrl,
                    onClick = { openCatalogItem(item) },
                    onPlay = { playCatalogItem(item) },
                )
            )
        }
    }
}

internal fun openHomeItem(item: CatalogItem, play: (Track) -> Unit, detail: (String) -> Unit) {
    when (item) {
        is CatalogItem.Song -> play(item.track)
        else -> detail(item.stableId)
    }
}

internal fun playHomeItem(
    item: CatalogItem,
    play: (Track) -> Unit,
    detail: (String) -> Unit,
    playItem: ((CatalogItem) -> Unit)?,
    playCollection: ((String, String) -> Unit)?,
) {
    when {
        playItem != null -> playItem(item)
        playCollection == null -> openHomeItem(item, play, detail)
        else -> when (item) {
            is CatalogItem.Song -> play(item.track)
            is CatalogItem.Collection -> playCollection(item.playlist.id, item.title)
            is CatalogItem.Record -> playCollection(item.album.id, item.title)
            is CatalogItem.Performer -> playCollection(item.artist.id, item.title)
            is CatalogItem.Category -> detail(item.stableId)
        }
    }
}

internal inline fun <reified T : CatalogItem> extractItemsOfKind(
    state: LoadState<List<CatalogSection>>,
    library: LibrarySnapshot? = null,
): List<T> {
    if (state !is LoadState.Content) return emptyList()
    return state.value.asSequence().flatMap { it.items }.filterIsInstance<T>()
        .filterNot { library?.isItemHidden(it) == true }.toList()
}

private fun catalogWithArtwork(state: LoadState<List<CatalogSection>>, library: LibrarySnapshot): Sequence<CatalogItem> =
    if (state is LoadState.Content) state.value.asSequence().flatMap { it.items }
        .filter { it.artworkUrl.isNotBlank() && !library.isItemHidden(it) }
    else emptySequence()

internal fun featuredItems(state: LoadState<List<CatalogSection>>, library: LibrarySnapshot): List<CatalogItem> =
    (catalogWithArtwork(state, library) +
        library.savedPlaylists.asSequence().filterNot { library.isPlaylistHidden(it.id) }.map { CatalogItem.Collection(it) } +
        library.savedAlbums.asSequence().map { CatalogItem.Record(it) } +
        library.likedTracks.asSequence().map { CatalogItem.Song(it) })
        .distinctBy(::homeItemKey).take(6).toList()
