package dev.sfg.numa.mobile.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitArtworkInsetTest {
    @Test fun detectsCenteredSquareSeamsAcrossDifferentInsetSizes() {
        assertTrue(hasFramedArtworkInset(portraitWithInset(10, 10, 44, 44), WIDTH, HEIGHT))
        assertTrue(hasFramedArtworkInset(portraitWithInset(14, 18, 36, 36), WIDTH, HEIGHT))
    }

    @Test fun keepsPortraitsWithOrdinaryArtworkOrHorizontalBands() {
        val portrait = IntArray(WIDTH * HEIGHT) { i ->
            if (i % WIDTH > 20 && i / WIDTH in 30..41) PALE else DARK
        }
        assertFalse(hasFramedArtworkInset(portrait, WIDTH, HEIGHT))
        assertFalse(hasFramedArtworkInset(portraitWithInset(0, 10, WIDTH, 27), WIDTH, HEIGHT))
        assertFalse(hasFramedArtworkInset(portraitWithInset(10, 10, 44, 22), WIDTH, HEIGHT))
        assertFalse(hasFramedArtworkInset(portraitWithInset(10, 10, 44, 44, textured = false), WIDTH, HEIGHT))
    }

    private fun portraitWithInset(left: Int, top: Int, width: Int, height: Int, textured: Boolean = true): IntArray =
        IntArray(WIDTH * HEIGHT) { i ->
            when {
                i % WIDTH in left until left + width && i / WIDTH in top until top + height -> PALE
                textured && i / WIDTH % 2 == 0 -> TEXTURE
                else -> DARK
            }
        }

    private companion object {
        const val WIDTH = 64
        const val HEIGHT = 96
        const val DARK = 0x25202a
        const val TEXTURE = 0x35303a
        const val PALE = 0xc3a6b8
    }
}
