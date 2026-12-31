package dev.sfg.numa.mobile.ui.screens

import dev.sfg.numa.mobile.model.PlaybackSnapshot
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayingFromLabelTest {
    @Test fun restoredDownloadsQueueUsesTheCurrentInterfaceLanguage() {
        val previous = Locale.getDefault()
        val playback = PlaybackSnapshot(contextTitle = "Downloads")
        try {
            Locale.setDefault(Locale.forLanguageTag("es"))
            assertEquals("Descargas", playback.playingFromLabel())
            Locale.setDefault(Locale.ENGLISH)
            assertEquals("Downloads", playback.playingFromLabel())
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun sourcePlaylistKeepsItsNameEvenWhenItMatchesInterfaceCopy() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es"))
            val playback = PlaybackSnapshot(sourcePlaylistId = "test-playlist", contextTitle = "Downloads")
            assertEquals("Downloads", playback.playingFromLabel())
            assertEquals("Friday Plays", playback.copy(contextTitle = "Friday Plays").playingFromLabel())
        } finally {
            Locale.setDefault(previous)
        }
    }
}
