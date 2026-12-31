package dev.sfg.numa.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import dev.sfg.numa.mobile.ui.components.RoundedControlButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sfg.numa.connect.R
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.theme.currentRosePine
import dev.sfg.numa.mobile.ui.theme.playbackAccent
import dev.sfg.numa.mobile.ui.theme.trackControlInk

@Composable
internal fun PlayerQueueDestination(count: Int, active: Boolean, onClick: () -> Unit) {
    val rose = currentRosePine()
    val accent = playbackAccent()
    Box(Modifier.size(48.dp)) {
        RoundedControlButton(onClick, Modifier.matchParentSize().semantics { selected = active }) {
            Icon(painterResource(R.drawable.ic_desktop_queue),
                uiText("Queue", "Cola"),
                Modifier.size(24.dp), tint = if (rose != null) {
                    if (active) rose.GoldInk else rose.SecondaryText
                } else if (active) accent else Color.White.copy(alpha = 0.75f))
        }
        if (count > 0) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .defaultMinSize(minWidth = 22.dp, minHeight = 20.dp)
                    .background(accent, MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(),
                    color = rose?.OnRose ?: accent.trackControlInk(),
                    fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}
