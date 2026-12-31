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

package dev.sfg.numa.mobile.ui.screens




import dev.sfg.numa.mobile.ui.text.uiText

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.model.LoadState
import dev.sfg.numa.mobile.model.LyricLine
import dev.sfg.numa.mobile.ui.components.LocalPlayerClock
import dev.sfg.numa.mobile.ui.components.LoadingSkeleton
import dev.sfg.numa.mobile.ui.components.SkeletonLayout

/**
 * The line being sung, under the cover. Tapping it opens the full lyrics. Recomposes per line,
 * never per tick: the index is derived from the clock and only changes when the line does.
 */
@Composable
internal fun LyricPeek(
    lyrics: LoadState<List<LyricLine>>,
    songId: String,
    accent: Color,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lyrics == LoadState.Loading) {
        val lineHeight = MaterialTheme.typography.bodyLarge.lineHeight
        Box(
            modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            LoadingSkeleton(
                layout = SkeletonLayout.LyricPeek,
                message = uiText("Loading lyrics…", "Cargando letra…"),
                lyricLineHeight = with(LocalDensity.current) { lineHeight.toDp() },
            )
        }
        return
    }
    val lines = (lyrics as? LoadState.Content)?.value ?: return
    val synced = remember(lines) { lines.any { it.startMs != null } }
    if (!synced) return
    val clock = LocalPlayerClock.current
    val playing by remember(clock) { derivedStateOf { clock.playing } }
    val tick = dev.sfg.numa.mobile.ui.components.rememberPlayheadTick(playing, 32L)
    val lineStarts = remember(lines) { lines.map(::lyricHighlightStartMs) }
    val text by remember(songId, lines, clock, tick) {
        derivedStateOf {
            tick.value
            val position = lyricVisualPositionMs(clock.projected().positionMs, clock.playing)
            val index = lineStarts.indexOfLast { start -> start != null && start <= position }
            val line = lines.getOrNull(index)
            val lapsed = line?.endMs?.let { position > it + INSTRUMENTAL_GRACE_MS } ?: false
            line?.text?.takeIf { it.isNotBlank() && !lapsed } ?: INSTRUMENTAL
        }
    }

    Box(
        modifier = modifier

            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = uiText("Show lyrics", "Mostrar letras"), onClick = onOpen)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = text,
            contentAlignment = Alignment.Center,
            transitionSpec = {
                (fadeIn(tween(100), initialAlpha = 0.75f) + slideInVertically(tween(130)) { it / 4 })
                    .togetherWith(fadeOut(tween(100)) + slideOutVertically(tween(130)) { -it / 4 })
            },
            label = "LyricPeekLine",
        ) { line ->
            Text(
                text = line,
                color = if (line == INSTRUMENTAL) Color.White.copy(alpha = 0.40f) else accent,
                style = lyricTextStyle().copy(
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                    fontWeight = FontWeight.Normal,
                ),
                textAlign = TextAlign.Center,
                maxLines = LYRIC_PEEK_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal const val LYRIC_PEEK_MAX_LINES = 2

// The universal lyric for "the drummer is having a moment".
private const val INSTRUMENTAL = "♪"

/** A line outlives its end stamp this long before the peek falls back to the note. */
private const val INSTRUMENTAL_GRACE_MS = 1_500L
