package dev.sfg.numa.mobile.ui.screens

import dev.sfg.numa.mobile.ui.theme.playbackAccent
import androidx.compose.foundation.layout.*
import dev.sfg.numa.mobile.ui.glass.GlassTone
import dev.sfg.numa.mobile.ui.glass.LocalGlassScene
import dev.sfg.numa.mobile.ui.glass.glassPane
import androidx.compose.material3.Icon
import dev.sfg.numa.mobile.ui.components.RoundedControlButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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

@Composable
internal fun PlayerQueueDestination(count: Int, active: Boolean, onClick: () -> Unit) {
    val rose = currentRosePine()
    Box(Modifier.size(48.dp)) {
        RoundedControlButton(onClick, Modifier.matchParentSize().semantics { selected = active }) {
            Icon(painterResource(R.drawable.ic_desktop_queue),
                uiText("Queue", "Cola"),
                Modifier.size(24.dp), tint = if (rose != null) {
                    if (active) rose.GoldInk else rose.SecondaryText
                } else if (active) playbackAccent() else Color.White.copy(alpha = 0.75f))
        }
        if (count > 0) {
            // The badge sits over the already softened player background. Its
            // translucent finish can tint that background directly.
            CompositionLocalProvider(LocalGlassScene provides null) {
                Box(
                    Modifier.align(Alignment.TopEnd).defaultMinSize(minWidth = 22.dp, minHeight = 20.dp)
                        .glassPane(MaterialTheme.shapes.extraSmall, GlassTone.CONTROL).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (count > 99) "99+" else count.toString(),
                        color = rose?.Text ?: MaterialTheme.colorScheme.onSurface,
                        fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}
