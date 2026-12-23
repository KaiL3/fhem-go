package io.github.kail3.fhemgo.feature.charts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.charts.ChartLegend
import io.github.kail3.fhemgo.core.charts.ChartStatistics
import io.github.kail3.fhemgo.core.charts.FhemChart
import io.github.kail3.fhemgo.core.charts.rememberFhemChartState
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.designsystem.component.LoadingState
import io.github.kail3.fhemgo.core.designsystem.component.PlaceholderScreen
import io.github.kail3.fhemgo.core.designsystem.component.SectionHeader
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.ChartData
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.PlotZoom
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.isConnected
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** All plots of the instance, grouped by room (CHT-01). */
@Composable
fun ChartsScreen(
    onOpenChart: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChartsViewModel = hiltViewModel(),
) {
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val groups = overview.orEmpty()
    when {
        groups.isEmpty() && !state.isConnected -> LoadingState(stringResource(R.string.feature_charts_loading), modifier)
        groups.isEmpty() -> PlaceholderScreen(
            title = stringResource(R.string.feature_charts_empty_title),
            description = stringResource(R.string.feature_charts_empty_description),
            modifier = modifier,
        )
        else -> LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            for (group in groups) {
                item(key = "room:${group.room}") {
                    SectionHeader(if (group.room == RoomOutline.UNSORTED) stringResource(R.string.feature_charts_unsorted) else group.room)
                }
                items(group.charts, key = { "${group.room}/${it.name}" }) { chart ->
                    ListItem(
                        onClick = { onOpenChart(chart.name) },
                        leadingContent = { Icon(FhemSymbols.Chart, contentDescription = null) },
                        trailingContent = { Icon(FhemSymbols.ChevronRight, contentDescription = null) },
                        supportingContent = if (chart.displayName != chart.name) {
                            { Text(chart.name) }
                        } else {
                            null
                        },
                    ) { Text(chart.displayName) }
                }
            }
        }
    }
}

/** A plot with time range chips, paging, legend and statistics (CHT-02…04). */
@Composable
fun ChartScreen(
    name: String,
    modifier: Modifier = Modifier,
    viewModel: ChartsViewModel = hiltViewModel(),
) {
    val uiState by remember(name) { viewModel.state(name) }.collectAsStateWithLifecycle()
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val axisPanels by viewModel.axisPanels.collectAsStateWithLifecycle()
    var opened by rememberSaveable(name) { mutableStateOf(false) }
    LaunchedEffect(name) {
        if (!opened) viewModel.open(name) else viewModel.load(name)
        opened = true
    }
    // In manual mode, each new load of the devices loads the plot again as well.
    var reloadWhenLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(connection) {
        val missing = uiState.result !is ChartResult.Success && !uiState.loading
        if ((connection == ConnectionState.Manual && reloadWhenLoaded) || (connection.isConnected && missing)) {
            viewModel.load(name, force = true)
        }
        reloadWhenLoaded = !connection.isConnected
    }
    // A progress indicator only for requests taking longer than 500 ms (docs/06-charts.md, 6.4).
    var showProgress by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.loading) {
        showProgress = false
        if (uiState.loading) {
            delay(PROGRESS_DELAY_MS)
            showProgress = true
        }
    }

    val result = uiState.result
    val data = (result as? ChartResult.Success)?.data
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        if (data != null) {
            Text(data.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        }
        ZoomChips(
            selected = data?.zoom ?: uiState.zoom,
            enabled = data?.isFixed != true,
            onSelect = { viewModel.setZoom(name, it) },
        )
        if (data != null && !data.isFixed) {
            Paging(data, onPage = { viewModel.page(name, it) })
        }
        Box(Modifier.fillMaxWidth()) {
            when {
                data != null -> ChartContent(
                    data = data,
                    hidden = uiState.hidden,
                    axisPanels = axisPanels,
                    onToggle = { viewModel.toggleLine(name, it) },
                    onSolo = { viewModel.soloLine(name, it) },
                    modifier = Modifier.graphicsLayer { alpha = if (uiState.loading) 0.5f else 1f },
                )
                result == null || uiState.loading -> Box(Modifier.fillMaxWidth().padding(48.dp))
                else -> ChartProblem(result, onRetry = { viewModel.load(name, force = true) })
            }
            if (showProgress) CircularProgressIndicator(Modifier.align(Alignment.Center).padding(48.dp))
        }
    }
}

@Composable
private fun ChartContent(
    data: ChartData,
    hidden: Set<Int>,
    axisPanels: Boolean,
    onToggle: (Int) -> Unit,
    onSolo: (Int) -> Unit,
    modifier: Modifier,
) {
    val chartState = rememberFhemChartState(data)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FhemChart(data, hidden, chartState, axisPanels = axisPanels)
        if (chartState.isZoomed) {
            TextButton(onClick = chartState::reset) { Text(stringResource(R.string.feature_charts_reset_zoom)) }
        }
        ChartLegend(data, hidden, onToggle, onSolo)
        ChartStatistics(data, hidden, chartState, Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun ZoomChips(selected: PlotZoom?, enabled: Boolean, onSelect: (PlotZoom) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (zoom in PlotZoom.CHOICES) {
            FilterChip(
                selected = selected?.unit == zoom.unit,
                onClick = { onSelect(zoom) },
                enabled = enabled,
                label = { Text(zoomLabel(zoom)) },
            )
        }
    }
}

@Composable
private fun zoomLabel(zoom: PlotZoom): String = stringResource(
    when (zoom.unit) {
        PlotZoom.Unit.Hour -> R.string.feature_charts_zoom_hour
        PlotZoom.Unit.QuarterDay -> R.string.feature_charts_zoom_qday
        PlotZoom.Unit.Day -> R.string.feature_charts_zoom_day
        PlotZoom.Unit.Week -> R.string.feature_charts_zoom_week
        PlotZoom.Unit.Month -> R.string.feature_charts_zoom_month
        PlotZoom.Unit.Year -> R.string.feature_charts_zoom_year
    },
)

@Composable
private fun Paging(data: ChartData, onPage: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onPage(-1) }) {
            Icon(FhemSymbols.ChevronRight, stringResource(R.string.feature_charts_previous), Modifier.graphicsLayer { rotationZ = 180f })
        }
        Text(
            rangeText(data.from, data.to),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onPage(1) }, enabled = data.offset < 0) {
            Icon(FhemSymbols.ChevronRight, stringResource(R.string.feature_charts_next))
        }
    }
}

private fun rangeText(from: LocalDateTime, to: LocalDateTime): String {
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    val wholeDays = from.toLocalTime().toSecondOfDay() == 0 && to.toLocalTime().toSecondOfDay() >= LAST_SECOND - 60
    return when {
        from.toLocalDate() == to.toLocalDate() && wholeDays -> from.format(date)
        from.toLocalDate() == to.toLocalDate() -> "${from.format(dateTime)} – ${to.format(time)}"
        wholeDays -> "${from.format(date)} – ${to.format(date)}"
        else -> "${from.format(dateTime)} – ${to.format(dateTime)}"
    }
}

@Composable
private fun ChartProblem(result: ChartResult, onRetry: () -> Unit) {
    val text = when (result) {
        is ChartResult.Unsupported -> stringResource(R.string.feature_charts_unsupported, result.reason)
        ChartResult.NotFound -> stringResource(R.string.feature_charts_not_found)
        ChartResult.NotConnected -> stringResource(R.string.feature_charts_not_connected)
        is ChartResult.Failed -> stringResource(R.string.feature_charts_failed, result.cause.message.orEmpty())
        is ChartResult.Success -> ""
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (result !is ChartResult.Unsupported && result != ChartResult.NotFound) {
            OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) { Text(stringResource(R.string.feature_charts_retry)) }
        }
    }
}

private const val PROGRESS_DELAY_MS = 500L
private const val LAST_SECOND = 86_399
