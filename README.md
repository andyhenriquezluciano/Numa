<div align="center">

<img src="app/qml/assets/numa-logo.png" width="104" alt="Logotipo de NÜMA">

# NÜMA

### Reproductor de música para Android y Windows

Un reproductor para **Android y Windows**, con biblioteca de YouTube Music,
letras sincronizadas, escucha sin conexión y Salas Compartidas.

[![Android](https://img.shields.io/badge/Android-12%2B-a6da95?style=flat-square&logo=android&logoColor=white)](#android)
[![Windows](https://img.shields.io/badge/Windows-x64-c4a7e7?style=flat-square)](#windows)
[![Licencia](https://img.shields.io/badge/Licencia-AGPL--3.0-blue?style=flat-square)](LICENSE)

**[Descargar](https://github.com/andyhenriquezluciano/Numa/releases/latest)** ·
**[Windows](#windows)** · **[Android](#android)** · **[Sincronización](#sincronización-entre-pc-y-android)** ·
**[Reportar un problema](https://github.com/andyhenriquezluciano/Numa/issues/new/choose)**

<div>

<p align="center">
  <a href="#android"><img src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 12+"></a>
  <a href="#windows"><img src="https://img.shields.io/badge/Windows-x64-0078D4?style=flat-square&amp;logo=windows&amp;logoColor=white" alt="Windows x64"></a>
  <a href="#android"><img src="https://img.shields.io/badge/Kotlin-Android-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin Android"></a>
  <a href="#windows"><img src="https://img.shields.io/badge/Qt%2FQML-Windows-41CD52?style=flat-square&amp;logo=qt&amp;logoColor=white" alt="Qt/QML Windows"></a>
  <a href="#windows"><img src="https://img.shields.io/badge/C%2B%2B-Desktop-00599C?style=flat-square&amp;logo=cplusplus&amp;logoColor=white" alt="C++ Desktop"></a>
  <a href="#sincronización-entre-pc-y-android"><img src="https://img.shields.io/badge/Cloudflare-Workers-F38020?style=flat-square&amp;logo=cloudflare&amp;logoColor=white" alt="Cloudflare Workers"></a>
</p>

</div>

## Funciones

| Apartado | Qué puedes hacer |
| --- | --- |
| **Biblioteca y listas** | Guarda canciones, artistas y álbumes. Organiza tus listas y elige sus carátulas. |
| **Letras y traducción** | Sigue la letra mientras suena y tradúcela al español o al inglés. |
| **Audio y mezclas** | Ajusta el ecualizador, el fundido cruzado y la mezcla adaptativa. Usa Mejor mezcla para ordenar la cola. |
| **Descargas y archivos locales** | Guarda música para escuchar sin conexión o añade tus propios archivos. |
| **Vídeos y carátulas** | Abre vídeos musicales y disfruta de carátulas animadas cuando estén disponibles. |
| **Personalización** | Elige entre Cristal y Rosé Pine, configura los bordes y adapta el reproductor. |
| **Métricas** | Consulta lo que más escuchas, el tiempo de reproducción y tus artistas y álbumes favoritos. |
| **Salas y sincronización** | Escucha en compañía y conserva tu biblioteca en PC y Android con tu cuenta NÜMA. |

## Windows

### Funciones de escritorio

- Biblioteca de YouTube Music con canciones, artistas, álbumes y listas.
- Archivos locales integrados en la biblioteca.
- Reproductor a pantalla completa, letras sincronizadas y traducción según disponibilidad.
- Vídeos musicales con controles de reproducción y selección de calidad.
- Carátulas animadas, fondos y personalización con temas Cristal y Rosé Pine.
- Salas Compartidas con Android, para escuchar en compañía.

### Inicio y biblioteca

<img src="docs/media/desktop-home.png" width="100%" alt="Inicio de NÜMA para Windows: recomendaciones, biblioteca y reproductor">

<table>
  <tr>
    <td width="50%"><img src="docs/media/desktop-library.png" alt="Biblioteca de NÜMA con canciones, listas y archivos locales"></td>
    <td width="50%"><img src="docs/media/desktop-playlist.png" alt="Lista Música que te gusta con controles de reproducción y descarga"></td>
  </tr>
  <tr>
    <td align="center">Biblioteca</td>
    <td align="center">Tus listas</td>
  </tr>
  <tr>
    <td><img src="docs/media/desktop-lyrics.png" alt="Reproductor a pantalla completa con letras en su idioma original"></td>
    <td><img src="docs/media/desktop-translation.png" alt="Letras traducidas junto al texto original"></td>
  </tr>
  <tr>
    <td align="center">Letras sincronizadas</td>
    <td align="center">Traducción de letras</td>
  </tr>
</table>

### Carátulas animadas en Windows

<img src="docs/media/desktop-animated-covers.gif" width="100%" alt="Demostración real de una carátula animada en el reproductor de NÜMA">

Las carátulas animadas y los fondos acompañan la reproducción cuando el contenido está disponible.

### Vídeo en Windows

Vídeos musicales en la interfaz de escritorio, con controles y selección de calidad
según la disponibilidad del contenido.

<img src="docs/media/desktop-video.png" width="100%" alt="Modo vídeo de NÜMA en Windows">

### Reproductor compacto

<table>
  <tr>
    <td width="33%"><img src="docs/media/desktop-compact.png" alt="Modo compacto con la cola de reproducción"></td>
    <td width="33%"><img src="docs/media/desktop-compact-expanded.png" alt="Vista amplia del reproductor compacto"></td>
    <td width="33%"><img src="docs/media/desktop-compact-lyrics.png" alt="Reproductor compacto con letras sincronizadas"></td>
  </tr>
</table>

## Android

### Funciones móviles

- Navegación por Inicio, Biblioteca, Salas y Ajustes.
- Canciones sin conexión y notificación del progreso de descarga.
- Listas con carátulas personalizadas o automáticas y opción Mejor mezcla.
- Letras sincronizadas y traducción según disponibilidad.
- Ecualizador, transiciones, temas y estilos de bordes.
- Vídeos musicales en horizontal y acceso a Chromecast.
- Pantalla de bloqueo con controles, letras y carátulas animadas.
- Salas Compartidas con Windows, para escuchar en compañía.

### Reproductor, listas y letras

Biblioteca, listas con carátulas automáticas y letras sincronizadas con traducción.

<img src="docs/media/android-home.jpg" width="40%" alt="Inicio de NÜMA en Android">

Inicio de NÜMA en Android.

<table>
  <tr>
    <td width="25%"><img src="docs/media/android-library.png" alt="Biblioteca de Android"></td>
    <td width="25%"><img src="docs/media/android-playlist.png" alt="Tus listas en Android"></td>
    <td width="25%"><img src="docs/media/android-lyrics.png" alt="Letras sincronizadas en Android"></td>
    <td width="25%"><img src="docs/media/android-translation.png" alt="Letras traducidas en Android"></td>
  </tr>
  <tr><td align="center">Biblioteca</td><td align="center">Tus listas</td><td align="center">Letras sincronizadas</td><td align="center">Letras traducidas</td></tr>
</table>

### Carátulas animadas en Android

<table>
  <tr>
    <td width="50%" align="center"><img src="docs/media/android-cover-normal.gif" width="300" alt="Carátula animada en tamaño normal"></td>
    <td width="50%" align="center"><img src="docs/media/android-cover-full.gif" width="300" alt="Carátula animada completa"></td>
  </tr>
  <tr><td align="center">Tamaño normal</td><td align="center">Completa</td></tr>
</table>

### Vídeo en Android

Reproducción en horizontal con controles y selección de calidad según la disponibilidad
del contenido.

<img src="docs/media/android-video.jpg" width="100%" alt="Modo vídeo de NÜMA en Android horizontal">

### Pantalla de bloqueo en Android

Controles de reproducción, letras y carátulas animadas sin salir de la pantalla de bloqueo.

<table>
  <tr>
    <td width="50%" align="center"><img src="docs/media/android-lockscreen-normal.gif" width="300" alt="Pantalla de bloqueo con carátula animada en tamaño normal"></td>
    <td width="50%" align="center"><img src="docs/media/android-lockscreen-full.gif" width="300" alt="Pantalla de bloqueo con carátula animada completa"></td>
  </tr>
  <tr><td align="center">Tamaño normal</td><td align="center">Carátula completa</td></tr>
</table>

## Sincronización entre PC y Android

Tu biblioteca va contigo. Entra con la **misma cuenta NÜMA de Google** en ambos dispositivos y tus listas, carátulas, favoritos, artistas, álbumes y métricas se mantendrán sincronizados.

Los cambios se sincronizan automáticamente. Si quieres comprobarlos al momento, pulsa **Sincronizar ahora** en Ajustes.

Las canciones descargadas se quedan en cada dispositivo. La cuenta NÜMA es independiente de la sesión de YouTube Music.

## Salas Compartidas

Crea una sala y comparte su código para escuchar con otras personas desde PC o Android. El anfitrión puede cambiar de canción y ceder el control.

Cada participante usa su propia conexión y sesión de YouTube Music. La latencia de reproducción depende de la red y de la salida de audio de cada dispositivo.

## Descargar

Los instalables están en [GitHub Releases](https://github.com/andyhenriquezluciano/Numa/releases).

| Plataforma | Descarga | Requisitos |
| --- | --- | --- |
| **Android 2.9** | [Numa-2.9.apk](https://github.com/andyhenriquezluciano/Numa/releases/download/v2.9/Numa-2.9.apk) | Android 12 o posterior, ARM64 |
| **Windows 2.9.2** | [Numa-Setup-2.9.2-Windows.exe](https://github.com/andyhenriquezluciano/Numa/releases/download/v2.9.2/Numa-Setup-2.9.2-Windows.exe) | Windows x64 |

## Licencia

[AGPL-3.0](LICENSE), [excepciones](LICENSE-EXCEPTION.md), [condiciones adicionales](LICENSE-OOL) y [avisos de terceros](THIRD_PARTY_NOTICES.md).

## Origen y créditos

NÜMA comenzó a partir de [Orchard](https://github.com/SFG5453/Orchard), un proyecto de código abierto.
Desde esa base, he desarrollado y ampliado el reproductor con una gran cantidad de cambios y funciones
propias para darle una identidad y una experiencia distintas. Se reconoce a Orchard como punto de partida;
los créditos y avisos de terceros aplicables se detallan en [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

NÜMA es independiente de los proveedores de contenido. Las marcas, letras y carátulas de las capturas pertenecen a sus titulares.
