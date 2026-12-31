package dev.sfg.numa.mobile.ui.components

import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.expandedPhoneArtwork
import dev.sfg.numa.mobile.model.playerMotionArtwork
import dev.sfg.numa.mobile.model.usesSquareExpandedPhoneArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerArtworkSourceTest {
    private val track = Track("song", "Title", "Artist")

    @Test fun expandedPhonePrefersTheOriginalPortraitRendition() {
        val dualFormat = track.copy(animatedArtworkUrl = "square.mp4", animatedArtworkVerticalUrl = "portrait.mp4")
        assertEquals("portrait.mp4", dualFormat.expandedPhoneArtwork())
        assertFalse(dualFormat.usesSquareExpandedPhoneArtwork())

        val portraitOnly = track.copy(animatedArtworkVerticalUrl = "portrait.mp4")
        assertEquals("portrait.mp4", portraitOnly.expandedPhoneArtwork())
        assertFalse(portraitOnly.usesSquareExpandedPhoneArtwork())
        assertFalse(dualFormat.copy(animatedArtworkUrl = "portrait.mp4").usesSquareExpandedPhoneArtwork())
        assertEquals("", dualFormat.copy(animatedArtworkVerticalUrl = "").expandedPhoneArtwork())
    }

    @Test fun expandedPhoneAvoidsTheInsetInTheKnownCurrentsRendition() {
        val currents = track.copy(
            title = "Let It Happen",
            artist = "Tame Impala",
            album = "Currents",
            animatedArtworkUrl = "square.mp4",
            animatedArtworkVerticalUrl = "portrait.mp4",
        )
        assertEquals("square.mp4", currents.expandedPhoneArtwork())
        assertTrue(currents.usesSquareExpandedPhoneArtwork())
        assertEquals("square.mp4", currents.copy(album = "").expandedPhoneArtwork())
        assertEquals("portrait.mp4", currents.copy(animatedArtworkUrl = "").expandedPhoneArtwork())
        assertEquals("portrait.mp4", currents.copy(artist = "Other Artist").expandedPhoneArtwork())
    }

    @Test fun fullBleedPrefersThePortraitCover() {
        assertEquals("portrait.mp4", track.copy(animatedArtworkUrl = "square.mp4",
            animatedArtworkVerticalUrl = "portrait.mp4").playerMotionArtwork())
    }

    @Test fun squarePlayerPrefersSquareAndFallsBackToPortrait() {
        assertEquals("square.mp4", track.copy(animatedArtworkUrl = "square.mp4",
            animatedArtworkVerticalUrl = "portrait.mp4").playerMotionArtwork(square = true))
        assertEquals("portrait.mp4", track.copy(animatedArtworkVerticalUrl = "portrait.mp4")
            .playerMotionArtwork(square = true))
        assertEquals("file:///cover.gif", track.copy(animatedArtworkUrl = "file:///cover.gif")
            .playerMotionArtwork(square = true))
    }

    @Test fun offlineGifAndSquareOnlyCoversKeepTheirSource() {
        assertEquals("file:///cover.gif", track.copy(animatedArtworkUrl = "file:///cover.gif").playerMotionArtwork())
        assertEquals("", track.playerMotionArtwork())
    }
}
