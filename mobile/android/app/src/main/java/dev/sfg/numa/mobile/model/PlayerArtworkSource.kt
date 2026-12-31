package dev.sfg.numa.mobile.model

/** Prefer the rendition composed for the visible player, preserving offline fallbacks. */
fun Track.playerMotionArtwork(square: Boolean = false): String = if (square) {
    animatedArtworkUrl.ifBlank { animatedArtworkVerticalUrl }
} else {
    animatedArtworkVerticalUrl.ifBlank { animatedArtworkUrl }
}

internal fun Track.expandedPhoneArtwork(portraitHasInset: Boolean = false): String =
    if (usesSquareExpandedPhoneArtwork(portraitHasInset)) animatedArtworkUrl else animatedArtworkVerticalUrl

internal fun Track.hasSeparateArtworkRenditions(): Boolean =
    animatedArtworkVerticalUrl.isNotBlank() && animatedArtworkUrl.isNotBlank() &&
        animatedArtworkUrl != animatedArtworkVerticalUrl

internal fun Track.usesSquareExpandedPhoneArtwork(portraitHasInset: Boolean = false): Boolean =
    hasSeparateArtworkRenditions() && (portraitHasInset || hasKnownInsetPortrait())

/** The Currents portrait loop embeds a second copy of the cover in the video. */
private fun Track.hasKnownInsetPortrait(): Boolean =
    artist.trim().equals("Tame Impala", ignoreCase = true) &&
        (album.trim().equals("Currents", ignoreCase = true) ||
            (album.isBlank() && title.trim().equals("Let It Happen", ignoreCase = true)))
