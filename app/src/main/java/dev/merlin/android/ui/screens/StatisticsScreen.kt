package dev.merlin.android.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import dev.merlin.android.R
import dev.merlin.android.stats.LocationSource
import dev.merlin.android.stats.PlaceBody
import dev.merlin.android.stats.StatsReport
import dev.merlin.android.viewmodel.StatisticsViewModel
import dev.merlin.android.viewmodel.StatsRange
import kotlin.math.roundToInt

private class PlaceDraft(val id: Int?, val name: String, val lat: Double, val lon: Double, val radius: Int)

/** Lesestatistik, Gegenstück zu `Statistics.vue` der Web-App. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatisticsScreen(
    onBack: () -> Unit,
    viewModel: StatisticsViewModel = hiltViewModel(),
) {
    val report by viewModel.report.collectAsState()
    val range by viewModel.range.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_statistics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsRange.entries.forEach { option ->
                    FilterChip(
                        selected = option == range,
                        onClick = { viewModel.setRange(option) },
                        label = { Text(stringResource(option.label)) },
                    )
                }
            }
            if (isLoading) CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            report?.let { data -> Report(data, viewModel) }
        }
    }
}

@Composable
private fun Report(data: StatsReport, viewModel: StatisticsViewModel) {
    if (!data.enabled) {
        Section {
            Text(stringResource(R.string.stats_recordingIsSwitchedOffNewActivity))
            OutlinedButton(onClick = { viewModel.setRecording(true) }) { Text(stringResource(R.string.stats_switchOn)) }
        }
    }

    Section {
        Value(R.string.stats_savedArticles, data.totals.saved.toString())
        Value(R.string.stats_opened, data.totals.opened.toString())
        Value(R.string.stats_readToTheEnd, data.totals.finished.toString())
        Value(R.string.stats_measuredReadingTime, duration(data.totals.readSeconds))
        Value(R.string.stats_unarchivedNow, data.pile.open.toString())
        Value(R.string.stats_readingTimeLeft, duration(data.pile.openMinutes * 60))
        Value(R.string.stats_oldestUnarchivedInDays, data.pile.oldestDays.toString())
    }

    if (data.timeline.points.isNotEmpty()) {
        Section(R.string.stats_overTime) {
            Text(stringResource(R.string.stats_savedArticles), style = MaterialTheme.typography.bodySmall)
            Bars(data.timeline.points.map { it.saved })
            Text(stringResource(R.string.stats_unarchivedArticles), style = MaterialTheme.typography.bodySmall)
            Bars(data.timeline.points.map { it.open })
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(data.timeline.points.first().date, style = MaterialTheme.typography.labelSmall)
                Text(data.timeline.points.last().date, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    Websites(data.sites)
    When(data.heatmap)

    Section(R.string.stats_waitingTimesAndDropOff) {
        Value(R.string.stats_daysFromSavingToReadingMedian, number(data.lag.saveToReadDays))
        Value(R.string.stats_daysFromSavingToArchivingMedian, number(data.lag.saveToArchiveDays))
        Value(R.string.stats_ageInDaysWhenSavedMedian, number(data.lag.publishToSaveDays))
        Text(stringResource(R.string.stats_averageReadingProgressByLength), style = MaterialTheme.typography.bodySmall)
        data.dropoff.filter { it.count > 0 }.forEach {
            val label = when (it.length) {
                "short" -> R.string.stats_upTo3Min
                "medium" -> R.string.stats_4To7Min
                "long" -> R.string.stats_8To15Min
                else -> R.string.stats_over15Min
            }
            Value(label, "${(it.progress * 100).roundToInt()} %")
        }
    }

    Counts(stringResource(R.string.navigationMenu_tagsHeader), data.tags)
    Counts(stringResource(R.string.stats_authors), data.authors)
    Counts(stringResource(R.string.stats_savedWith), data.clients)

    Places(data.places, viewModel)
    Privacy(viewModel, data.enabled, data.places.hasLocations)
}

@Composable
private fun Section(title: Int? = null, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            title?.let { Text(stringResource(it), style = MaterialTheme.typography.titleMedium) }
            content()
        }
    }
}

@Composable
private fun Value(label: Int, value: String) = Line(stringResource(label), value)

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun duration(seconds: Int): String =
    stringResource(R.string.stats_nHNMin, (seconds / 3600).toString(), (seconds % 3600 / 60).toString())

private fun number(value: Double?): String = value?.let { "%.1f".format(it) } ?: "–"

@Composable
private fun seriesColor(): Color = if (isSystemInDarkTheme()) Color(0xFF338CED) else Color(0xFF257DE0)

/** Ein Balken je Zeitabschnitt, gemeinsame Grundlinie. */
@Composable
private fun Bars(values: List<Int>) {
    val color = seriesColor()
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(verticalAlignment = Alignment.Top) {
        Text(max.toString(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(32.dp))
        Canvas(Modifier.weight(1f).height(72.dp)) {
            val slot = size.width / values.size.coerceAtLeast(1)
            val bar = (slot - 2.dp.toPx()).coerceAtLeast(1f)
            values.forEachIndexed { index, value ->
                val height = size.height * value / max
                drawRect(color, Offset(index * slot, size.height - height), Size(bar.coerceAtMost(slot), height))
            }
        }
    }
}

private enum class SiteSort(val label: Int, val of: (StatsReport.Site) -> Int) {
    SAVED(R.string.stats_savedArticles, { it.saved }),
    OPENED(R.string.stats_opened, { it.opened }),
    UNREAD(R.string.stats_neverRead, { it.unread }),
    TIME(R.string.stats_readingTime, { it.seconds }),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Websites(sites: List<StatsReport.Site>) {
    var sort by remember { mutableStateOf(SiteSort.SAVED) }
    var showAll by remember { mutableStateOf(false) }
    Section(R.string.stats_websites) {
        if (sites.isEmpty()) {
            Text(stringResource(R.string.stats_nothingRecordedInThisPeriod))
            return@Section
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SiteSort.entries.forEach { option ->
                FilterChip(selected = sort == option, onClick = { sort = option }, label = { Text(stringResource(option.label)) })
            }
        }
        val sorted = sites.sortedByDescending(sort.of)
        (if (showAll) sorted else sorted.take(10)).forEach { site ->
            val value = if (sort == SiteSort.TIME) duration(site.seconds) else sort.of(site).toString()
            Line(site.domain, value)
            val details = listOfNotNull(
                "${stringResource(R.string.stats_opened)}: ${site.opened}",
                "${stringResource(R.string.stats_readToTheEnd)}: ${site.finished}",
                site.paywalled.takeIf { it > 0 }?.let { "${stringResource(R.string.stats_behindPaywall)}: $it" },
                (site.highlights + site.comments).takeIf { it > 0 }
                    ?.let { "${stringResource(R.string.stats_highlightsAndComments)}: $it" },
            ).joinToString(" · ")
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sites.size > 10) {
            TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "−" else "+ ${sites.size - 10}") }
        }
    }
}

/** Wochentag × Uhrzeit, je dunkler, desto mehr. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun When(heatmap: StatsReport.Heatmap) {
    var kind by remember { mutableStateOf(0) }
    val kinds = listOf(
        R.string.stats_savedArticles to heatmap.save,
        R.string.stats_opened to heatmap.read,
        R.string.articleList_filter_archive to heatmap.archive,
    )
    val grid = kinds[kind].second
    if (grid.isEmpty()) return
    val color = seriesColor()
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val max = (grid.maxOfOrNull { row -> row.maxOrNull() ?: 0 } ?: 0).coerceAtLeast(1)
    // java.time gibt es erst ab API 26; DateFormatSymbols zählt ab Sonntag = 1.
    val weekdays = java.text.DateFormatSymbols.getInstance().shortWeekdays
    Section(R.string.stats_when) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEachIndexed { index, item ->
                FilterChip(selected = kind == index, onClick = { kind = index }, label = { Text(stringResource(item.first)) })
            }
        }
        grid.forEachIndexed { day, hours ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    weekdays[(day + 1) % 7 + 1],
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(32.dp),
                )
                Canvas(Modifier.weight(1f).height(14.dp)) {
                    val slot = size.width / 24
                    hours.forEachIndexed { hour, count ->
                        val fill = if (count == 0) empty else color.copy(alpha = 0.25f + 0.75f * count / max)
                        drawRect(fill, Offset(hour * slot, 0f), Size(slot - 1.dp.toPx(), size.height))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 32.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "6", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun Counts(title: String, counts: List<StatsReport.Count>) {
    if (counts.isEmpty()) return
    Section {
        Text(title, style = MaterialTheme.typography.titleMedium)
        counts.take(10).forEach { Line(it.name, it.count.toString()) }
    }
}

@Composable
private fun Places(places: StatsReport.Places, viewModel: StatisticsViewModel) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf<PlaceDraft?>(null) }

    Section(R.string.stats_places) {
        if (places.list.isEmpty()) Text(stringResource(R.string.stats_noPlacesRecordedInThisPeriod))
        if (places.list.isNotEmpty() || places.named.isNotEmpty()) {
            StatsMap(
                StatsMapData(
                    spots = places.list.map { spot ->
                        val counts = stringResource(
                            R.string.stats_savedNReadNArchivedN,
                            spot.save.toString(),
                            spot.read.toString(),
                            spot.archive.toString(),
                        )
                        StatsMapData.Spot(
                            lat = spot.lat,
                            lon = spot.lon,
                            total = spot.save + spot.read + spot.archive,
                            title = spot.name ?: "%.5f, %.5f".format(java.util.Locale.US, spot.lat, spot.lon),
                            detail = (listOf(counts) + spot.sites.take(3).map { it.name }).joinToString(" · "),
                        )
                    },
                    named = places.named.map { StatsMapData.Named(it.lat, it.lon, it.radius, it.name) },
                ),
            )
        }
        places.list.forEach { spot ->
            val position = "%.5f, %.5f".format(java.util.Locale.US, spot.lat, spot.lon)
            Text(spot.name ?: position, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(
                    R.string.stats_savedNReadNArchivedN,
                    spot.save.toString(),
                    spot.read.toString(),
                    spot.archive.toString(),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            if (spot.sites.isNotEmpty()) {
                Text(
                    spot.sites.take(3).joinToString(" · ") { "${it.name} (${it.count})" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                TextButton(onClick = {
                    val uri = "geo:0,0?q=${"%.6f,%.6f".format(java.util.Locale.US, spot.lat, spot.lon)}".toUri()
                    val web = "https://www.openstreetmap.org/?mlat=${spot.lat}&mlon=${spot.lon}#map=18/${spot.lat}/${spot.lon}".toUri()
                    // Karten-App, sonst OpenStreetMap im Browser.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, web)) } }
                }) { Text(stringResource(R.string.stats_showOnOpenStreetMap)) }
                if (spot.placeId == null) {
                    TextButton(onClick = { draft = PlaceDraft(null, "", spot.lat, spot.lon, 150) }) {
                        Text(stringResource(R.string.stats_nameThisPlace))
                    }
                }
            }
        }
        if (places.named.isNotEmpty()) {
            Text(stringResource(R.string.stats_yourPlaces), style = MaterialTheme.typography.titleSmall)
            places.named.forEach { place ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${place.name} · ${place.radius} m", modifier = Modifier.weight(1f))
                    TextButton(onClick = { draft = PlaceDraft(place.id, place.name, place.lat, place.lon, place.radius) }) {
                        Text(stringResource(R.string.common_edit))
                    }
                    TextButton(onClick = { viewModel.deletePlace(place.id) }) { Text(stringResource(R.string.common_delete)) }
                }
            }
        }
    }

    draft?.let { current ->
        var name by remember(current) { mutableStateOf(current.name) }
        var radius by remember(current) { mutableStateOf(current.radius.toString()) }
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text(stringResource(R.string.stats_nameThisPlace)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.stats_placeName)) }, singleLine = true)
                    OutlinedTextField(
                        radius,
                        { radius = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.stats_radiusInMetres)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val metres = (radius.toIntOrNull() ?: 150).coerceIn(20, 50_000)
                        viewModel.savePlace(current.id, PlaceBody(name.trim(), current.lat, current.lon, metres))
                        draft = null
                    },
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = { TextButton(onClick = { draft = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun Privacy(viewModel: StatisticsViewModel, recording: Boolean, hasLocations: Boolean) {
    val recordPlaces by viewModel.recordPlaces.collectAsState(initial = false)
    var confirm by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.setRecordPlaces(true)
    }

    Section(R.string.stats_recordingAndPrivacy) {
        Text(stringResource(R.string.stats_statisticsAreStoredOnlyOnYour), style = MaterialTheme.typography.bodySmall)
        Toggle(R.string.stats_recordStatistics, recording) { viewModel.setRecording(it) }
        Toggle(R.string.stats_recordPlacesOnThisDevice, recordPlaces) { enabled ->
            // Der Dialog meldet sich sofort, wenn die Berechtigung schon erteilt ist.
            if (enabled) permission.launch(LocationSource.PERMISSIONS) else viewModel.setRecordPlaces(false)
        }
        if (hasLocations) {
            OutlinedButton(onClick = { confirm = "locations" }) { Text(stringResource(R.string.stats_deleteAllPlaces)) }
        }
        OutlinedButton(onClick = { confirm = "all" }) { Text(stringResource(R.string.stats_deleteStatistics)) }
    }

    confirm?.let { what ->
        val message = if (what == "all") {
            R.string.stats_deleteAllStatisticsAndPlacesThis
        } else {
            R.string.stats_deleteAllRecordedPlacesThisCannot
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            text = { Text(stringResource(message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(what)
                    confirm = null
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun Toggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
