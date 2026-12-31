package dev.sfg.numa.mobile.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateMapOf
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.expandedPhoneArtwork
import dev.sfg.numa.mobile.model.hasSeparateArtworkRenditions
import dev.sfg.numa.mobile.model.usesSquareExpandedPhoneArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val MAX_CHECKED_RENDITIONS = 128
private const val MAX_FRAMES_PER_RENDITION = 3
private const val INSET_FOUND = -1
private val inspectionResults = mutableStateMapOf<String, Int>()
private val inspectionOrder = ArrayDeque<String>()

internal fun Track.expandedPhoneArtworkUrl(): String =
    expandedPhoneArtwork(inspectionResults[animatedArtworkVerticalUrl] == INSET_FOUND)

internal fun Track.usesSquareArtworkInExpandedPhone(): Boolean =
    usesSquareExpandedPhoneArtwork(inspectionResults[animatedArtworkVerticalUrl] == INSET_FOUND)

/** Inspect the thumbnail already read for the palette. No additional decoder or readback. */
internal suspend fun inspectPortraitArtwork(track: Track, videoUrl: String, frame: Bitmap) {
    if (videoUrl != track.animatedArtworkVerticalUrl || !track.hasSeparateArtworkRenditions() ||
        track.usesSquareArtworkInExpandedPhone()
    ) return

    val attempts = inspectionResults[videoUrl] ?: 0
    if (attempts >= MAX_FRAMES_PER_RENDITION) return
    val hasInset = withContext(Dispatchers.Default) {
        val pixels = IntArray(frame.width * frame.height)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        hasFramedArtworkInset(pixels, frame.width, frame.height)
    }
    if (videoUrl !in inspectionResults) {
        if (inspectionOrder.size >= MAX_CHECKED_RENDITIONS) {
            inspectionResults.remove(inspectionOrder.removeFirst())
        }
        inspectionOrder.addLast(videoUrl)
    }
    inspectionResults[videoUrl] = if (hasInset) INSET_FOUND else attempts + 1
}

/**
 * An inset cover creates four long, aligned seams around a nearly square image.
 * Compare each seam with its immediate neighbours so ordinary texture or illustration
 * lines alone cannot trigger the fallback. Inputs are texture thumbnails in display aspect.
 */
internal fun hasFramedArtworkInset(pixels: IntArray, width: Int, height: Int): Boolean {
    if (width !in 32..128 || height <= width || height > width * 3) return false

    val verticalEdges = prominentArtworkEdges(pixels, width, height, 1, width)
    val horizontalEdges = prominentArtworkEdges(pixels, height, width, width, 1)
    val cornerPadding = (width / 22).coerceAtLeast(2)
    val tolerance = (width / 16).coerceAtLeast(2)
    for (left in maxOf(4, width / 12)..width / 3) {
        for (right in width - left - 2..width - left) {
            val side = right - left
            for (top in height / 18..height / 4) {
                for (bottom in top + side - tolerance..top + side + tolerance) {
                    if (bottom >= height - 2) break
                    if (hasArtworkSeam(verticalEdges[left], top, bottom, cornerPadding) &&
                        hasArtworkSeam(verticalEdges[right], top, bottom, cornerPadding) &&
                        hasArtworkSeam(horizontalEdges[top], left, right, cornerPadding) &&
                        hasArtworkSeam(horizontalEdges[bottom], left, right, cornerPadding) &&
                        (hasExteriorArtwork(pixels, width, left - 3, top, bottom) ||
                            hasExteriorArtwork(pixels, width, right + 3, top, bottom))
                    ) return true
                }
            }
        }
    }
    return false
}

private fun prominentArtworkEdges(
    positions: Int,
    span: Int,
    differences: (position: Int, sample: Int) -> Int,
): Array<BooleanArray> {
    val edges = Array(positions) { BooleanArray(span) }
    val deltas = IntArray(positions - 1)
    for (sample in 0 until span) {
        for (position in deltas.indices) deltas[position] = differences(position, sample)
        for (position in 2 until deltas.size - 2) {
            val a = deltas[position - 2]
            val b = deltas[position - 1]
            val c = deltas[position + 1]
            val d = deltas[position + 2]
            val median = (a + b + c + d - minOf(a, b, c, d) - maxOf(a, b, c, d)) / 2
            val contrast = deltas[position]
            edges[position][sample] = contrast >= 36 && contrast * 100 >= 155 * median + 1200
        }
    }
    return edges
}

private fun prominentArtworkEdges(
    pixels: IntArray, positions: Int, span: Int, across: Int, along: Int,
): Array<BooleanArray> = prominentArtworkEdges(positions, span) { position, sample ->
    val offset = position * across + sample * along
    artworkContrast(pixels[offset], pixels[offset + across])
}

// A solid mat around a framed illustration can be intentional editorial artwork.
private fun hasExteriorArtwork(pixels: IntArray, width: Int, column: Int, top: Int, bottom: Int): Boolean {
    var textured = 0
    for (row in top until bottom) {
        val offset = row * width + column
        if (artworkContrast(pixels[offset], pixels[offset + width]) >= 24) textured++
    }
    return textured * 100 >= 18 * (bottom - top)
}

private fun artworkContrast(first: Int, second: Int): Int =
    abs((first shr 16 and 255) - (second shr 16 and 255)) +
        abs((first shr 8 and 255) - (second shr 8 and 255)) +
        abs((first and 255) - (second and 255))

private fun hasArtworkSeam(samples: BooleanArray, start: Int, end: Int, padding: Int): Boolean {
    val first = start + padding
    val last = end - padding
    var hits = 0
    for (sample in first until last) if (samples[sample]) hits++
    return last > first && hits * 100 >= 48 * (last - first)
}
