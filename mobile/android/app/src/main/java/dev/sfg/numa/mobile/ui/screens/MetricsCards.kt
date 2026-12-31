package dev.sfg.numa.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import dev.sfg.numa.mobile.model.Artist
import dev.sfg.numa.mobile.ui.components.ArtistPortrait
import kotlinx.coroutines.launch
import dev.sfg.numa.mobile.NumaGraph
import dev.sfg.numa.mobile.model.ListeningReport
import dev.sfg.numa.mobile.model.MetricsCollection
import dev.sfg.numa.mobile.ui.components.metricsNumber
import dev.sfg.numa.mobile.ui.components.ListeningCountBadge
import dev.sfg.numa.mobile.ui.components.RemoteArtwork
import dev.sfg.numa.mobile.ui.glass.glassPane
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.theme.LocalAccent

@Composable
internal fun MetricsSummary(report: ListeningReport) {
    val seconds = report.heardMs / 1_000
    val time = when {
        seconds < 60 -> "$seconds s"
        seconds < 3_600 -> "${seconds / 60} min"
        else -> "${seconds / 3_600} h ${(seconds % 3_600) / 60} min"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SummaryCell(Icons.Rounded.Headphones, metricsNumber(report.counts.values.sumOf { it.toLong() }),
            uiText("Listens", "Escuchas"), Modifier.weight(1f))
        SummaryCell(Icons.Rounded.Schedule, time, uiText("Listening time", "Tiempo"), Modifier.weight(1f))
        SummaryCell(Icons.Rounded.MusicNote, metricsNumber(report.tracks.size.toLong()), uiText("Songs", "Canciones"), Modifier.weight(1f))
    }
}

@Composable
private fun SummaryCell(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    Column(modifier.glassPane(RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = LocalAccent.current, modifier = Modifier.size(20.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelMedium, color = SettingsStyle.Description,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MetricsRank(number: Int) {
    val accent = LocalAccent.current
    Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
        Text(
            text = metricsNumber(number.toLong()),
            modifier = Modifier
                .background(accent.copy(alpha = if (number <= 3) 0.18f else 0.08f), RoundedCornerShape(8.dp))
                .widthIn(min = 26.dp).padding(horizontal = 4.dp, vertical = 4.dp),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (number <= 3) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MetricsCollectionRow(row: MetricsCollection, rank: Int, onOpen: (String) -> Unit) {
    val graph = NumaGraph.from(LocalContext.current)
    val credit = remember(row) { Artist(row.browseId, row.name, row.artworkUrl) }
    val scope = rememberCoroutineScope()
    var opening by remember(row.key) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp)
        .glassPane(RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
        .clickable(enabled = !opening && (row.artist || row.browseId.isNotBlank())) {
            if (row.browseId.isNotBlank()) onOpen(row.browseId)
            else {
                opening = true
                scope.launch {
                    val id = graph.catalog.artistBrowseId(credit)
                    opening = false
                    if (id.isNotBlank()) onOpen(id)
                    else graph.postWarning(uiText("Artist profile unavailable", "Perfil del artista no disponible"))
                }
            }
        }
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricsRank(rank)
        if (row.artist) {
            ArtistPortrait(credit, size = 54.dp)
        } else {
            val url by produceState(row.artworkUrl, row.key, row.artworkUrl, row.browseId) {
                value = MetricsArtwork.resolve(row, graph.catalog)
            }
            val shape = RoundedCornerShape(12.dp)
            if (url.isNotBlank()) RemoteArtwork(url, row.name, Modifier.size(54.dp).clip(shape))
            else Box(Modifier.size(54.dp).clip(shape).background(LocalAccent.current.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Album, null, tint = LocalAccent.current, modifier = Modifier.size(28.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val songCount = metricsNumber(row.songCount.toLong())
            Text(if (row.songCount == 1) uiText("1 song", "1 canción") else uiText("$songCount songs", "$songCount canciones"),
                color = SettingsStyle.Description, style = MaterialTheme.typography.bodySmall)
        }
        ListeningCountBadge(row.listens)
    }
}
