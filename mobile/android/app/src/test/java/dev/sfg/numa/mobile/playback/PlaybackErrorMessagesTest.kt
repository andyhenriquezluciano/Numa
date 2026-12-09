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

package dev.sfg.numa.mobile.playback

import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import java.io.IOException
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class PlaybackErrorMessagesTest {
    @Test
    fun `finds a matching exception nested below Media3 wrappers`() {
        val expected = CdnFailure()
        val playbackError = IllegalStateException("Source error", IOException(expected))

        assertSame(expected, findCause(playbackError, CdnFailure::class.java))
    }

    @Test
    fun `returns null when the failure did not reach the CDN`() {
        val resolverError = IllegalStateException("No direct audio format was returned")

        assertNull(playbackHttpResponseCode(resolverError))
    }

    @Test
    fun `recognizes rejected stream bytes through wrapper exceptions`() {
        val malformed = ParserException.createForMalformedContainer("Invalid integer size: 79", null)
        val wrapped = IllegalStateException("Source error", IOException(malformed))

        assertTrue(isMalformedPlaybackContainer(wrapped))
        assertFalse(playbackErrorMessage(wrapped).contains("Invalid integer size"))
    }

    @Test
    fun `shows localized network errors even when the resolver flattened the DNS exception`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es"))
            val resolverFailure = IOException("Unable to resolve host \"music.youtube.com\": No address associated with hostname")
            val wrapped = PlaybackException("Source error", resolverFailure, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
            assertEquals(
                "Sin conexión. Conéctate a internet para reproducir esta canción.",
                playbackErrorMessage(wrapped, online = false),
            )
            assertEquals(
                "No se pudo conectar con el servicio de música. Inténtalo de nuevo.",
                playbackErrorMessage(wrapped, online = true),
            )
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `does not discard cached audio for manifest errors or network failures`() {
        assertFalse(isMalformedPlaybackContainer(ParserException.createForMalformedManifest("Invalid manifest", null)))
        assertFalse(isMalformedPlaybackContainer(IOException("Network failure")))
        assertTrue(isMalformedPlaybackContainer(PlaybackException(
            "Source error", null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        )))
    }

    private class CdnFailure : IOException()
}
