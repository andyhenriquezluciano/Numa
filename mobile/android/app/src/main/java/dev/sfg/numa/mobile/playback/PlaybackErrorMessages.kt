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

import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import dev.sfg.numa.mobile.ui.text.uiText

/**
 * Turns a playback failure into something worth showing someone.
 *
 * The player wraps every resolver failure in a generic source error, so the useful
 * part is always somewhere down the cause chain. The chain is walked outermost first
 * so the most specific explanation wins over the retry and backoff notes stacked on
 * top of it.
 */
internal fun playbackErrorMessage(error: Throwable, online: Boolean = true): String {
    if (isMalformedPlaybackContainer(error)) {
        return uiText(
            "Could not read the audio for this track.",
            "No se pudo leer el audio de esta canción.",
        )
    }
    if (generateSequence(error) { it.cause }.any(::isPlaybackNetworkFailure)) {
        return if (online) {
            uiText("Could not connect to the music service. Try again.",
                "No se pudo conectar con el servicio de música. Inténtalo de nuevo.")
        } else {
            uiText("You're offline. Connect to the internet to play this song.",
                "Sin conexión. Conéctate a internet para reproducir esta canción.")
        }
    }
    var current: Throwable? = error
    while (current != null) {
        val msg = current.message.orEmpty()
        if (msg.startsWith(UNPLAYABLE_PREFIX)) {
            val reason = msg.removePrefix(UNPLAYABLE_PREFIX).trim()
            return if (reason.isNotBlank()) reason else "This track is unavailable."
        }
        if (msg.contains("inappropriate for some users", ignoreCase = true)) {
            return "This video may be inappropriate for some users."
        }
        if (msg.contains("confirm your age", ignoreCase = true)) {
            return "This track requires age verification on YouTube."
        }
        if (msg.contains("age-restricted", ignoreCase = true)) {
            return "This track is age-restricted on YouTube."
        }
        if (msg.contains("not a bot", ignoreCase = true)) {
            return "YouTube bot check: sign in to play this track."
        }
        if (msg.contains("refused this track", ignoreCase = true)) {
            return "YouTube refused this track."
        }
        current = current.cause
    }
    val fallback = error.cause?.message ?: error.message
    return fallback?.takeIf { it.isNotBlank() } ?: "Playback failed."
}

private fun isPlaybackNetworkFailure(error: Throwable): Boolean =
    error is java.net.UnknownHostException ||
        error is java.net.SocketTimeoutException ||
        error is java.net.ConnectException ||
        error is java.net.NoRouteToHostException ||
        (error is PlaybackException && (
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        )) ||
        error.message.orEmpty().contains("Unable to resolve host", ignoreCase = true)

internal fun isMalformedPlaybackContainer(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.any {
        when (it) {
            is PlaybackException -> it.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
            is ParserException -> it.contentIsMalformed && it.dataType == C.DATA_TYPE_MEDIA
            else -> false
        }
    }

/** Finds the CDN response code Media3 nests below its top-level playback exception. */
@UnstableApi
internal fun playbackHttpResponseCode(error: Throwable): Int? =
    findCause(error, HttpDataSource.InvalidResponseCodeException::class.java)?.responseCode

/** Cause chains are routinely two or three wrappers deep in Media3 source failures. */
internal fun <T : Throwable> findCause(error: Throwable, type: Class<T>): T? {
    var current: Throwable? = error
    while (current != null) {
        if (type.isInstance(current)) return type.cast(current)
        current = current.cause
    }
    return null
}

private const val UNPLAYABLE_PREFIX = "YouTube could not play this track: "
