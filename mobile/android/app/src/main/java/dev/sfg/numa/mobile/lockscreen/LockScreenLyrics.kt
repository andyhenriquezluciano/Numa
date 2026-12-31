package dev.sfg.numa.mobile.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sfg.numa.mobile.NumaGraph
import dev.sfg.numa.mobile.model.LyricLine
import dev.sfg.numa.mobile.model.PlaybackClock
import dev.sfg.numa.mobile.model.PlaybackSnapshot
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.screens.lyricTextStyle
import kotlinx.coroutines.CancellationException

@Composable
internal fun LockScreenLyrics(
    state: PlaybackSnapshot,
    clock: State<PlaybackClock>,
    graph: NumaGraph,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack?.let { if (state.durationMs > 0) it.copy(durationMs = state.durationMs) else it }
    val lines by produceState<List<LyricLine>?>(null, track?.id, track?.durationMs) {
        value = null
        value = if (track == null) emptyList() else try {
            if (track.isLocal) dev.sfg.numa.mobile.local.localPlaybackLyrics(graph, track) else graph.lyrics.lyrics(track)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    val loadingText = uiText("Finding lyrics…", "Buscando letra…")
    val unavailableText = uiText("Lyrics unavailable", "Letra no disponible")
    val lyricState by remember(clock, track?.id, loadingText, unavailableText) {
        derivedStateOf(structuralEqualityPolicy()) {
            val available = lines.orEmpty()
            val position = clock.value.positionMs
            val index = available.indexOfLast { it.startMs?.let { start -> start <= position } == true }
            val current = available.getOrNull(index)
            val expired = current?.endMs?.let { position > it + 1_500L } == true
            val text = when {
                track == null -> ""
                lines == null -> loadingText
                available.isEmpty() -> unavailableText
                available.none { it.startMs != null } -> available.first().text
                current == null || expired -> "♪"
                else -> current.text.ifBlank { "♪" }
            }
            val next = if (index >= 0) available.getOrNull(index + 1)?.text.orEmpty() else ""
            text to next
        }
    }
    val activeStyle = lyricTextStyle().copy(fontSize = 19.sp, lineHeight = 24.sp)
    val nextStyle = lyricTextStyle(adlib = true).copy(
        fontSize = MaterialTheme.typography.bodyMedium.fontSize,
        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
    )
    val (activeHeight, nextHeight) = with(LocalDensity.current) {
        activeStyle.lineHeight.toDp() * 2 to nextStyle.lineHeight.toDp()
    }
    AnimatedContent(
        targetState = lyricState,
        modifier = modifier,
        transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
        label = "LockScreenLyric",
    ) { (line, upcoming) ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().height(activeHeight), contentAlignment = Alignment.Center) {
                Text(line, color = if (line == loadingText || line == unavailableText || line == "♪")
                    Color.White.copy(alpha = 0.76f) else Color.White,
                    style = activeStyle, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(nextHeight), contentAlignment = Alignment.Center) {
                Text(upcoming, color = Color.White.copy(alpha = 0.74f),
                    style = nextStyle, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
