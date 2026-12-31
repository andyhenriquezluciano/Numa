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

package dev.sfg.numa.mobile.artwork

import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.ArtworkSource
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkRepositoryTest {
    private val repository = ArtworkRepository(OkHttpClient())
    private val espresso = Track("id", "Espresso", "Sabrina Carpenter", "Short n' Sweet")

    @Test
    fun m8tecResponseAcceptsCompatibleDeluxeAlbumName() {
        val result = repository.normalizeResponse(
            "m8tec",
            JSONObject()
                .put("artist", "Sabrina Carpenter")
                .put("album", "Short n' Sweet (Deluxe)")
                .put("url", "https://example.test/artwork.m3u8")
                .put("url_tall", "https://example.test/artwork_tall.m3u8"),
            espresso,
        )

        assertEquals("https://example.test/artwork.m3u8", result?.videoUrl)
        assertEquals("https://example.test/artwork_tall.m3u8", result?.videoUrlVertical)
        assertEquals("https://example.test/artwork_tall.m3u8", result?.preferredVideoUrl)
    }

    @Test
    fun m8tecResponseRejectsSequelAlbum() {
        val result = repository.normalizeResponse(
            "m8tec",
            JSONObject()
                .put("artist", "Sabrina Carpenter")
                .put("album", "Short n' Sweet 2")
                .put("url", "https://example.test/wrong.m3u8"),
            espresso,
        )

        assertNull(result)
    }

    @Test
    fun genericProviderAcceptsEditionButRejectsDifferentSong() {
        val edition = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Espresso (Remastered)")
                .put("artist", "Sabrina Carpenter")
                .put("animated", "https://example.test/artwork.m3u8"),
            espresso,
        )
        val wrongSong = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Espresso Reprise")
                .put("artist", "Sabrina Carpenter")
                .put("animated", "https://example.test/wrong.m3u8"),
            espresso,
        )

        assertEquals("https://example.test/artwork.m3u8", edition?.videoUrl)
        assertNull(wrongSong)
    }

    @Test
    fun genericProviderKeepsAccentedLettersSignificant() {
        val result = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Beyonc")
                .put("artist", "Beyoncé")
                .put("animated", "https://example.test/wrong.m3u8"),
            Track("id", "Beyoncé", "Beyoncé", ""),
        )

        assertNull(result)
    }

    @Test
    fun boiduResponseRejectsWrongAlbumId() = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.host) {
                "artwork.boidu.dev" -> """{"name":"Espresso","artist":"Sabrina Carpenter","albumId":"42","animated":"https://example.test/wrong.m3u8"}"""
                "itunes.apple.com" -> """{"results":[{"collectionName":"Short n' Sweet 2"}]}"""
                else -> "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(if (request.url.host in setOf("artwork.boidu.dev", "itunes.apple.com")) 200 else 404)
                .message("Test response")
                .body(body.toResponseBody())
                .build()
        }.build()

        assertNull(ArtworkRepository(http).artwork(espresso))
    }

    @Test
    fun genericProviderRejectsArtworkForDifferentTitle() {
        val result = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Please Please Please")
                .put("artist", "Sabrina Carpenter")
                .put("videoUrl", "https://example.test/wrong.mp4"),
            espresso,
        )

        assertNull(result)
    }

    @Test
    fun genericProviderPreservesStaticAndAnimatedUrls() {
        val result = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Espresso")
                .put("artist", "Sabrina Carpenter")
                .put("static", "https://example.test/poster.jpg")
                .put("animated", "https://example.test/master.m3u8")
                .put("animatedVertical", "https://example.test/master_tall.m3u8"),
            espresso,
        )

        assertEquals("https://example.test/poster.jpg", result?.staticUrl)
        assertEquals("https://example.test/master.m3u8", result?.videoUrl)
        assertEquals("https://example.test/master_tall.m3u8", result?.videoUrlVertical)
    }

    @Test
    fun genericProviderAcceptsAlbumNameMatch() {
        val result = repository.normalizeResponse(
            "boidu",
            JSONObject().put("name", "Short n' Sweet")
                .put("artist", "Sabrina Carpenter")
                .put("animated", "https://example.test/album_master.m3u8"),
            Track("id", "Taste", "Sabrina Carpenter", "Short n' Sweet"),
        )

        assertEquals("https://example.test/album_master.m3u8", result?.videoUrl)
    }

    @Test
    fun sourceOrderSelectsPreferredMotionAndInvalidatesCachedChoice() = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.host) {
                "artwork.m8tec.top" -> """{"artist":"Sabrina Carpenter","album":"Short n' Sweet","url":"https://example.test/m8tec.m3u8"}"""
                "artwork.boidu.dev" -> """{"name":"Espresso","artist":"Sabrina Carpenter","animated":"https://example.test/boidu.m3u8"}"""
                else -> "{}"
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("Test response").body(body.toResponseBody()).build()
        }.build()
        var order = listOf(ArtworkSource.BOIDU, ArtworkSource.M8TEC, ArtworkSource.SPOTIFY)
        val ordered = ArtworkRepository(http, sourceOrder = { order })

        assertEquals("https://example.test/boidu.m3u8", ordered.artwork(espresso)?.videoUrl)
        order = listOf(ArtworkSource.M8TEC, ArtworkSource.BOIDU, ArtworkSource.SPOTIFY)
        assertEquals("https://example.test/m8tec.m3u8", ordered.artwork(espresso)?.videoUrl)
    }

    @Test
    fun stillOnlyResultIsRetriedAfterReconnect() = runBlocking {
        val still = "https://example.test/artwork.jpg"
        val animated = "https://example.test/artwork.m3u8"
        var connection: Long? = 1L
        var providerVideo = ""
        val requests = java.util.concurrent.atomic.AtomicInteger()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            requests.incrementAndGet()
            val body = if (chain.request().url.host == "artwork.boidu.dev") {
                JSONObject().put("name", espresso.title).put("artist", espresso.artist)
                    .put("static", still).put("animated", providerVideo).toString()
            } else "{}"
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("Test response").body(body.toResponseBody()).build()
        }.build()
        val repository = ArtworkRepository(http, validatedConnection = { connection })

        assertEquals(still, repository.artwork(espresso)?.staticUrl)
        assertEquals(false, repository.cachedMotionArtwork(espresso))
        val callsBeforeDisconnect = requests.get()
        connection = null
        assertNull(repository.artwork(espresso))
        assertEquals(callsBeforeDisconnect, requests.get())

        connection = 2L
        providerVideo = animated
        assertNull(repository.cachedMotionArtwork(espresso))
        assertEquals(animated, repository.artwork(espresso)?.videoUrl)
        assertEquals(true, repository.cachedMotionArtwork(espresso))
    }

    @Test
    fun staticCoverUrlsKeepProviderOrderAndSkipMotionOnlyResults() = runBlocking {
        val m8tecCover = "https://example.test/m8tec.jpg"
        val boiduCover = "https://example.test/boidu.jpg"
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.host) {
                "artwork.m8tec.top" ->
                    """{"artist":"Sabrina Carpenter","album":"Short n' Sweet","static":"$m8tecCover"}"""
                "artwork.boidu.dev" -> if (request.url.queryParameter("s") == espresso.title) {
                    """{"name":"Espresso","artist":"Sabrina Carpenter","animated":"https://example.test/boidu.m3u8"}"""
                } else {
                    """{"name":"Taste","artist":"Sabrina Carpenter","static":"$boiduCover"}"""
                }
                else -> "{}"
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("Test response").body(body.toResponseBody()).build()
        }.build()
        var order = listOf(ArtworkSource.SPOTIFY, ArtworkSource.BOIDU, ArtworkSource.M8TEC)
        val ordered = ArtworkRepository(http, sourceOrder = { order })
        val taste = espresso.copy(id = "taste", title = "Taste")

        assertEquals(listOf(m8tecCover), ordered.staticCoverUrls(espresso))
        assertEquals(listOf(boiduCover, m8tecCover), ordered.staticCoverUrls(taste))
        order = listOf(ArtworkSource.M8TEC, ArtworkSource.BOIDU, ArtworkSource.SPOTIFY)
        assertEquals(listOf(m8tecCover, boiduCover), ordered.staticCoverUrls(taste))
    }
}
