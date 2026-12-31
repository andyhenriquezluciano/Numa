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
 * A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Numa. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.sfg.numa.mobile.ui.components

import android.graphics.Bitmap
import android.os.SystemClock
import android.os.Trace
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.withFrameNanos
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import dev.kawarp.KawarpEngine
import dev.sfg.numa.mobile.artwork.highResolutionArtworkUrl
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * Low-bandwidth full-screen artwork motion for the tablet player and the Home backdrop.
 *
 * Kawarp preprocesses a cover at 128x128 once, then draws one AGSL pass. We deliberately drive
 * that pass at 30 fps by default: ambient motion behind a scrim gains nothing from more fill rate.
 * [fullFrameRate] draws every vsync, for backdrops under scrolling content where 30 fps judders.
 */
@Composable
fun KawarpArtworkBackdrop(
    artworkUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    renderScale: Float = 0.5f,
    fullFrameRate: Boolean = false,
    engine: KawarpEngine? = remember { createKawarpArtworkEngine() },
    opacity: (() -> Float)? = null,
    opaqueCoverBounds: (() -> Rect?)? = null,
    reducedFrameRate: Boolean = false,
) {
    val context = LocalContext.current
    val foreground = rememberArtworkForeground()
    if (engine == null || artworkUrl.isBlank()) return

    // A revision starts the draw clock after an asynchronously loaded cover reaches the engine.
    // Without it, a paused player could stop invalidating before a slow network load completes.
    var coverRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(engine, artworkUrl) {
        loadKawarpCover(context, artworkUrl)?.let { cover ->
            Trace.beginSection("NumaArtwork.bindWarpCover")
            try {
                engine.setCover(cover)
            } finally {
                Trace.endSection()
            }
            coverRevision++
        }
    }

    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(engine, coverRevision, isPlaying, fullFrameRate, reducedFrameRate, foreground) {
        if (!foreground) {
            engine.setPlaying(false)
            return@LaunchedEffect
        }
        engine.setPlaying(isPlaying)
        // Keep a short grace period for the background-thread blur and the cover crossfade. Once
        // paused and settled, isAnimating becomes false and the shader consumes no more frames.
        val forceFramesUntil = SystemClock.uptimeMillis() + COVER_SETTLE_GRACE_MS
        val interval = if (reducedFrameRate) WARM_FRAME_INTERVAL_NANOS else FRAME_INTERVAL_NANOS
        var lastDrawNanos = 0L
        while (
            currentCoroutineContext().isActive &&
                (isPlaying || SystemClock.uptimeMillis() < forceFramesUntil || engine.isAnimating)
        ) {
            withFrameNanos { now ->
                if ((fullFrameRate && !reducedFrameRate) || lastDrawNanos == 0L || now - lastDrawNanos >= interval) {
                    lastDrawNanos = now
                    frame++
                }
            }
        }
    }

    Canvas(modifier.downscaled(renderScale, opacity)) {
        frame // Reading the clock invalidates only this draw layer, not the player hierarchy.
        val cover = opaqueCoverBounds?.invoke()
        Trace.beginSection(if (renderScale < 0.5f) "NumaArtwork.drawSmallWarp" else "NumaArtwork.drawWarp")
        try {
            if (cover == null) {
                engine.draw(drawContext.canvas.nativeCanvas, size.width, size.height)
            } else {
                val scale = renderScale.coerceAtMost(1f)
                clipRect(cover.left * scale, cover.top * scale, cover.right * scale, cover.bottom * scale, ClipOp.Difference) {
                    engine.draw(drawContext.canvas.nativeCanvas, size.width, size.height)
                }
            }
        } finally {
            Trace.endSection()
        }
    }
}

internal fun createKawarpArtworkEngine(): KawarpEngine? {
    if (!KawarpEngine.isSupported()) return null
    return runCatching {
        KawarpEngine().apply {
            setAnimationSpeed(2f)
            setWarpIntensity(1f)
            setSaturation(1.5f)
            setBrightness(1f)
            setScale(1f)
            setAutoDarken(0f)
            setTintIntensity(0f)
            setDithering(1f / 255f)
            setTransitionDuration(1_200)
            setPlaybackReactive(true)
        }
    }.getOrNull()
}

/**
 * Shades a [scale]-sized offscreen layer and stretches it to fill the slot. AGSL needs a GPU
 * canvas, so this is the only cheap downscale: fill rate drops by scale squared and the
 * bilinear upscale is invisible on an already-blurred warp.
 */
private fun Modifier.downscaled(scale: Float, opacity: (() -> Float)?): Modifier {
    if (scale >= 1f) return if (opacity == null) this else graphicsLayer { alpha = opacity() }
    return this.layout { measurable, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val inner = measurable.measure(
            Constraints.fixed(
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1),
            )
        )
        layout(width, height) {
            inner.placeWithLayer(0, 0) {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = opacity?.invoke() ?: 1f
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = width / inner.width.toFloat()
                scaleY = height / inner.height.toFloat()
            }
        }
    }
}

private suspend fun loadKawarpCover(
    context: android.content.Context,
    artworkUrl: String,
): Bitmap? {
    resourceArtworkBitmap(context, artworkUrl, KAWARP_SOURCE_SIZE)?.let { return it }
    val loader = SingletonImageLoader.get(context)
    val sizedUrl = highResolutionArtworkUrl(artworkUrl, KAWARP_SOURCE_SIZE)

    suspend fun load(url: String): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(Size(KAWARP_SOURCE_SIZE, KAWARP_SOURCE_SIZE))
            .allowHardware(false)
            .build()
        return loader.execute(request).image?.toBitmap()
    }

    return load(sizedUrl) ?: if (sizedUrl != artworkUrl) load(artworkUrl) else null
}

private const val KAWARP_SOURCE_SIZE = 256
// Slightly below the exact interval so fractional 60/120 Hz timestamps do not accidentally
// turn a nominal 30 fps loop into 20/24 fps by missing every second/fourth vsync by a nanosecond.
private const val FRAME_INTERVAL_NANOS = 32_000_000L
private const val WARM_FRAME_INTERVAL_NANOS = 48_000_000L
private const val COVER_SETTLE_GRACE_MS = 3_000L
