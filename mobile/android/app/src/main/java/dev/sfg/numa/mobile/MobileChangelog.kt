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

package dev.sfg.numa.mobile

import dev.sfg.numa.connect.BuildConfig

/** Bundled changelog and current release notes for Numa Mobile. */
object MobileChangelog {
    const val CURRENT_VERSION = BuildConfig.VERSION_NAME
    const val CURRENT_CODENAME = BuildConfig.CODENAME

    val CURRENT_RELEASE_NOTES: String
        get() = dev.sfg.numa.mobile.ui.text.uiText(
            """
            ### Android
            - **Downloads queue.** Selecting a song queues the completed downloads in list order and starts with the song you picked.
            - **Artwork while scrolling.** Home and playlist rows appear immediately when you scroll quickly. Thumbnails load at a size suited to the display.
            - **Lighter visuals when your phone warms up.** NÜMA uses a lighter animated cover variant when available and reduces background rendering work.
            - **More reliable playback.** Standard crossfade waits for the next song to be ready, and audio gets priority when it needs to buffer. Track changes and artwork swipes are also smoother in lock mode.
            - **Playback source.** The player shows the source playlist name and displays “Descargas” when the app is set to Spanish.
            """.trimIndent(),
            """
            ### Android
            - **Cola de Descargas.** Al elegir una canción, la cola incluye las descargas completadas en el orden de la lista y empieza en la que elegiste.
            - **Carátulas al desplazarte.** Las filas de Inicio y de las listas aparecen enseguida al deslizar rápido. Las miniaturas se cargan al tamaño adecuado para la pantalla.
            - **Menor carga visual cuando el teléfono se calienta.** NÜMA adapta la calidad de las carátulas animadas cuando hay una variante más ligera y reduce el trabajo del fondo.
            - **Reproducción más estable.** El fundido estándar espera a que la siguiente canción esté lista y el audio tiene prioridad cuando necesita cargar más datos. También mejoró la fluidez al cambiar de canción o deslizar la carátula en modo bloqueo.
            - **Origen de reproducción.** El reproductor muestra el nombre de la lista de origen y «Descargas» cuando la aplicación está en español.
            """.trimIndent(),
        )
}
