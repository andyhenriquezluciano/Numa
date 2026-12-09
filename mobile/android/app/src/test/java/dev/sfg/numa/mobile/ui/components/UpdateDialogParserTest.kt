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

package dev.sfg.numa.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDialogParserTest {

    @Test
    fun parsesMultiSectionMarkdown() {
        val markdown = """
            ## Numa Mobile 1.1.0 "Praise Perceived"

            ### New & improved
            - Smart Crossfade low-frequency bass handoff
            - Added persistent text scale slider
            - Support for `video-bound` playback

            ### Fixed
            - Restored direct YouTube Music playback
            - Fixed crash when resuming playback

            ### Changed
            - Removed legacy setup guide
        """.trimIndent()

        val sections = parseReleaseNoteSections(markdown)

        assertEquals(3, sections.size)
        assertEquals("New & improved", sections[0].title)
        assertEquals(ReleaseNoteCategory.NEW, sections[0].category)
        assertEquals(3, sections[0].items.size)
        assertEquals("Smart Crossfade low-frequency bass handoff", sections[0].items[0])
        assertEquals("Support for `video-bound` playback", sections[0].items[2])

        assertEquals("Fixed", sections[1].title)
        assertEquals(ReleaseNoteCategory.FIXED, sections[1].category)
        assertEquals(2, sections[1].items.size)
        assertEquals("Restored direct YouTube Music playback", sections[1].items[0])

        assertEquals("Changed", sections[2].title)
        assertEquals(ReleaseNoteCategory.CHANGED, sections[2].category)
        assertEquals(1, sections[2].items.size)
    }

    @Test
    fun parsesBoldSectionHeaders() {
        val markdown = """
            **New & improved**
            - Feature A
            - Feature B

            **Fixed:**
            - Bug fix 1
        """.trimIndent()

        val sections = parseReleaseNoteSections(markdown)

        assertEquals(2, sections.size)
        assertEquals("New & improved", sections[0].title)
        assertEquals(2, sections[0].items.size)
        assertEquals("Fixed", sections[1].title)
        assertEquals(1, sections[1].items.size)
    }

    @Test
    fun parsesUnsectionedBulletList() {
        val markdown = """
            - Added age-gated stream support
            - Added playlist creation
            - Added song sharing
        """.trimIndent()

        val sections = parseReleaseNoteSections(markdown)

        assertEquals(1, sections.size)
        assertEquals("What's new", sections[0].title)
        assertEquals(3, sections[0].items.size)
        assertEquals("Added age-gated stream support", sections[0].items[0])
    }

    @Test
    fun keepsOnlyAndroidNotesFromCombinedRelease() {
        val sections = androidReleaseNoteSections(
            """
            [Descargar Setup para Windows](https://example.com/Numa.exe) · [Descargar APK para Android](https://example.com/Numa.apk)

            ## Windows
            - Cambio del instalador

            ## Android
            - Mejora del reproductor
            - Ajuste de la cola
            """.trimIndent(),
        )

        assertEquals(listOf("Android"), sections.map { it.title })
        assertEquals(listOf("Mejora del reproductor", "Ajuste de la cola"), sections.single().items)
    }

    @Test
    fun keepsLegacyAndroidBulletsWithoutAGenericHeading() {
        val sections = androidReleaseNoteSections(
            """
            [Descargar APK para Android](https://example.com/Numa.apk)

            - Mejora del reproductor
            """.trimIndent(),
        )

        assertEquals(listOf("Mejora del reproductor"), sections.single().items)
        assertTrue(isGenericReleaseNoteTitle(sections.single().title))
        assertTrue(isGenericReleaseNoteTitle("Novedades"))
    }

    @Test
    fun doesNotShowWindowsOnlyChangesOrTheDownloadPreamble() {
        val markdown = """
            [Descargar APK](https://example.com/Numa.apk)

            ## Windows
            - Mejora del instalador
        """.trimIndent()

        assertTrue(androidReleaseNoteSections(markdown).isEmpty())
    }

    @Test
    fun categorizesSecurityAndOtherSections() {
        assertEquals(ReleaseNoteCategory.SECURITY, categorizeSection("Security Updates"))
        assertEquals(ReleaseNoteCategory.NEW, categorizeSection("Added features"))
        assertEquals(ReleaseNoteCategory.FIXED, categorizeSection("Bug Fixes & Patches"))
        assertEquals(ReleaseNoteCategory.CHANGED, categorizeSection("Maintenance"))
        assertEquals(ReleaseNoteCategory.OTHER, categorizeSection("Notes"))
    }

    @Test
    fun formatsMarkdownInlineText() {
        val annotated = formatMarkdownInline("Support for **bold words** and `code span` items")
        assertTrue(annotated.text.contains("Support for bold words and code span items"))
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun parsesActualMobileReleaseNotes() {
        val previous = java.util.Locale.getDefault()
        try {
            for (language in listOf("en", "es")) {
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(language))
                val sections = parseReleaseNoteSections(dev.sfg.numa.mobile.MobileChangelog.CURRENT_RELEASE_NOTES)
                assertEquals(1, sections.size)
                assertEquals("Android", sections[0].title)
                assertTrue(sections[0].items.isNotEmpty())
                assertTrue(sections[0].items.all { it.isNotBlank() })
            }
        } finally { java.util.Locale.setDefault(previous) }
    }

    @Test
    fun handlesEmptyOrBlankReleaseNotes() {
        assertTrue(parseReleaseNoteSections("").isEmpty())
        assertTrue(parseReleaseNoteSections("   \n\n  ").isEmpty())
        assertTrue(formatMarkdownInline("").text.isEmpty())
    }
}
