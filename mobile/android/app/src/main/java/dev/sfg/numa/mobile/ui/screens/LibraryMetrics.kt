package dev.sfg.numa.mobile.ui.screens

import dev.sfg.numa.mobile.ui.theme.playbackAccent
import dev.sfg.numa.mobile.ui.theme.currentRosePine

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import dev.sfg.numa.mobile.ui.components.metricsNumber
import dev.sfg.numa.mobile.ui.components.rememberMatching
import dev.sfg.numa.mobile.ui.components.searchFields
import dev.sfg.numa.mobile.ui.glass.GlassBottomSheet
import dev.sfg.numa.mobile.ui.scroll.NumaLazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sfg.numa.mobile.model.LibrarySnapshot
import dev.sfg.numa.mobile.model.ListeningReport
import dev.sfg.numa.mobile.model.Track
import dev.sfg.numa.mobile.model.MetricsPeriod
import dev.sfg.numa.mobile.model.collections
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import dev.sfg.numa.mobile.ui.components.TrackRow
import dev.sfg.numa.mobile.ui.text.uiText
import dev.sfg.numa.mobile.ui.glass.GlassAlertDialog
import dev.sfg.numa.mobile.ui.theme.CanopyColors

internal enum class MetricsSection {
    SONGS, ARTISTS, ALBUMS;

    fun title() = when (this) {
        SONGS -> uiText("Most listened songs", "Canciones más escuchadas")
        ARTISTS -> uiText("Most listened artists", "Artistas más escuchados")
        ALBUMS -> uiText("Most listened albums", "Álbumes más escuchados")
    }
}

private const val METRICS_PREVIEW_COUNT = 5

internal fun LazyListScope.listeningMetrics(
    library: LibrarySnapshot,
    report: ListeningReport,
    songs: List<Track>,
    query: String,
    onPlay: (Track) -> Unit,
    period: MetricsPeriod,
    onPeriod: (MetricsPeriod) -> Unit,
    onOpen: (String) -> Unit,
    onShowMore: (MetricsSection) -> Unit,
    onReset: (() -> Unit)?,
    resetOnAccount: Boolean,
) {
    item {
        val rose = currentRosePine()
        val accent = rose?.InfoInk ?: playbackAccent()
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            MetricsPeriod.entries.forEach { value ->
                FilterChip(selected = period == value, onClick = { onPeriod(value) },
                    shape = MaterialTheme.shapes.small,
                    border = if (dev.sfg.numa.mobile.ui.glass.LocalGlass.current.borders == dev.sfg.numa.mobile.model.GlassBorders.LIMPIO)
                        null else FilterChipDefaults.filterChipBorder(enabled = true, selected = period == value),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = rose?.InfoSurface ?: accent.copy(alpha = 0.18f),
                        selectedLabelColor = accent),
                    label = { Text(when (value) {
                        MetricsPeriod.WEEK -> uiText("7 days", "7 días")
                        MetricsPeriod.MONTH -> uiText("30 days", "30 días")
                        MetricsPeriod.YEAR -> uiText("365 days", "365 días")
                        MetricsPeriod.ALL -> uiText("All time", "Todo")
                    }) }, modifier = Modifier.padding(end = 8.dp))
            }
        }
        MetricsSummary(report)
        if (onReset != null) ResetMetricsAction(resetOnAccount, onReset)
        LibraryLabel(MetricsSection.SONGS.title())
    }
    if (songs.isEmpty()) {
        item { LibraryEmpty(Icons.Rounded.BarChart,
            if (query.isBlank()) uiText("No listens yet", "Aún no hay escuchas") else uiText("No matching songs", "No hay coincidencias"),
            uiText("Songs appear here after you play them.", "Las canciones aparecerán aquí cuando las reproduzcas.")) }
    }
    metricSongs(songs.take(METRICS_PREVIEW_COUNT), report, onPlay)
    metricsMore(MetricsSection.SONGS, songs.size, onShowMore)
    if (query.isBlank()) {
        val artists = report.collections(library, artists = true)
        val albums = report.collections(library, artists = false)
        item { LibraryLabel(MetricsSection.ARTISTS.title()) }
        itemsIndexed(artists.take(METRICS_PREVIEW_COUNT), key = { _, row -> row.key }) { index, row ->
            MetricsCollectionRow(row, index + 1, onOpen)
        }
        metricsMore(MetricsSection.ARTISTS, artists.size, onShowMore)
        item { LibraryLabel(MetricsSection.ALBUMS.title()) }
        itemsIndexed(albums.take(METRICS_PREVIEW_COUNT), key = { _, row -> row.key }) { index, row ->
            MetricsCollectionRow(row, index + 1, onOpen)
        }
        metricsMore(MetricsSection.ALBUMS, albums.size, onShowMore)
    }
}

@Composable
private fun ResetMetricsAction(resetOnAccount: Boolean, onReset: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val cancel = { confirming = false }
    SettingsPill(
        label = uiText("Reset listening stats", "Reiniciar estadísticas"),
        onClick = { confirming = true },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
    )
    if (confirming) GlassAlertDialog(
        onDismissRequest = cancel,
        title = { Text(uiText("Reset listening stats?", "¿Reiniciar las estadísticas?")) },
        text = { Text(if (resetOnAccount) uiText(
            "Stats will reset on all devices using this NÜMA account when they sync. Your playlists and listening history are kept.",
            "Las estadísticas se reiniciarán al sincronizar los dispositivos que usen esta cuenta de NÜMA. Se conservarán tus listas y tu historial.",
        ) else uiText(
            "Stats will start at zero with new listens on this phone. Your history and synced library are kept.",
            "Las estadísticas empezarán en cero y contarán las escuchas nuevas de este teléfono. Se conservarán tu historial y tu biblioteca sincronizada.",
        )) },
        dismissButton = {
            TextButton(onClick = cancel) { Text(uiText("Cancel", "Cancelar")) }
        },
        confirmButton = {
            TextButton(onClick = { cancel(); onReset() }) {
                Text(uiText("Reset", "Reiniciar"), color = CanopyColors.Danger)
            }
        },
    )
}

private fun LazyListScope.metricSongs(songs: List<Track>, report: ListeningReport, onPlay: (Track) -> Unit) {
    val ranks = report.tracks.mapIndexed { index, track -> track.id to index + 1 }.toMap()
    itemsIndexed(songs, key = { _, track -> "metrics:${track.id}" }) { _, track ->
        Row(Modifier.padding(horizontal = 12.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) {
            MetricsRank(ranks.getValue(track.id))
            TrackRow(track, onPlay = { onPlay(track) }, modifier = Modifier.weight(1f),
                listenCount = report.counts[track.id] ?: 0)
        }
    }
}

private fun LazyListScope.metricsMore(section: MetricsSection, count: Int, onShowMore: (MetricsSection) -> Unit) {
    if (count <= METRICS_PREVIEW_COUNT) return
    item(key = "metrics-more:$section") {
        SettingsPill(
            label = uiText("Show more", "Mostrar más"),
            onClick = { onShowMore(section) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MetricsRankingSheet(
    section: MetricsSection,
    library: LibrarySnapshot,
    report: ListeningReport,
    songs: List<Track>,
    onPlay: (Track) -> Unit,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember(section) { mutableStateOf("") }
    val collections = remember(section, report, library) {
        if (section == MetricsSection.SONGS) emptyList()
        else report.collections(library, artists = section == MetricsSection.ARTISTS)
    }
    val filteredSongs = rememberMatching(songs, query, Track::searchFields)
    val filteredCollections = rememberMatching(collections, query) { listOf(it.name, it.performer) }
    val ranks = remember(collections) { collections.mapIndexed { index, row -> row.key to index + 1 }.toMap() }
    val total = if (section == MetricsSection.SONGS) songs.size else collections.size
    val displayed = if (section == MetricsSection.SONGS) filteredSongs.size else filteredCollections.size
    GlassBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
            Text(section.title(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val count = metricsNumber(total.toLong())
            Text(uiText("$count items", "$count elementos"), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium)
        }
        LibraryFilterField(query, uiText("Search in ranking", "Buscar en la clasificación")) { query = it }
        if (displayed == 0) {
            Text(uiText("No matches", "No hay coincidencias"), Modifier.padding(20.dp))
        }
        NumaLazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp)) {
            if (section == MetricsSection.SONGS) {
                metricSongs(filteredSongs, report) {
                    onPlay(it)
                    onDismiss()
                }
            } else {
                itemsIndexed(filteredCollections, key = { _, row -> row.key }) { _, row ->
                    MetricsCollectionRow(row, ranks.getValue(row.key)) {
                        onDismiss()
                        onOpen(it)
                    }
                }
            }
        }
    }
}
