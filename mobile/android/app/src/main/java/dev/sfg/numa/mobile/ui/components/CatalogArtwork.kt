package dev.sfg.numa.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.sfg.numa.mobile.model.CatalogItem
import dev.sfg.numa.mobile.artwork.trackArtworkFallbackUrl

/** Every catalog placement shares playlist identities, custom covers and defaults. */
@Composable
internal fun CatalogArtwork(
    item: CatalogItem,
    modifier: Modifier = Modifier,
    radius: Int = 14,
    thumbnailSize: Dp? = null,
) {
    if (item is CatalogItem.Collection) {
        PlaylistArtwork(item.playlist.id, item.title, item.artworkUrl, modifier, thumbnailSize = thumbnailSize)
    } else {
        ArtworkTile(
            item.artworkUrl,
            item.title,
            modifier,
            radius,
            fallbackUrl = if (item is CatalogItem.Song) trackArtworkFallbackUrl(item.track) else "",
            thumbnailSize = thumbnailSize,
        )
    }
}
