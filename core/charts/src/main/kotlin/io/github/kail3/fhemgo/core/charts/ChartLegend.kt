package io.github.kail3.fhemgo.core.charts

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.ChartData
import io.github.kail3.fhemgo.core.model.ChartSeries

/** The palette for the current theme. */
@Composable
fun chartPalette(): ChartPalette =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) ChartPalette.DARK else ChartPalette.LIGHT

/** Line names as chips: tap shows or hides a line, long press shows only this one (CHT-03). */
@Composable
fun ChartLegend(
    data: ChartData,
    hidden: Set<Int>,
    onToggle: (Int) -> Unit,
    onSolo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = chartPalette()
    val colors = MaterialTheme.colorScheme
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        data.definition.lines.forEachIndexed { index, line ->
            val visible = index !in hidden
            Row(
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .border(1.dp, if (visible) colors.outline else colors.outlineVariant, MaterialTheme.shapes.small)
                    .combinedClickable(role = Role.Checkbox, onClick = { onToggle(index) }, onLongClick = { onSolo(index) })
                    .semantics { selected = visible }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineSwatch(
                    line,
                    if (visible) palette.color(line.colorSlot) else colors.outlineVariant,
                    Modifier.size(width = 18.dp, height = 10.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    lineTitle(data, index),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (visible) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Line names with their samples and nothing to tap, for a chart on a dashboard tile. */
@Composable
fun ChartKey(data: ChartData, modifier: Modifier = Modifier) {
    val palette = chartPalette()
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        data.definition.lines.forEachIndexed { index, line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LineSwatch(line, palette.color(line.colorSlot), Modifier.size(width = 16.dp, height = 8.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    lineTitle(data, index),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Minimum, maximum, average and last value of each visible line in the visible window. */
@Composable
fun ChartStatistics(
    data: ChartData,
    hidden: Set<Int>,
    state: FhemChartState,
    modifier: Modifier = Modifier,
) {
    val palette = chartPalette()
    val start = state.viewStart
    val end = state.viewEnd
    val rows = remember(data, hidden, start, end) {
        data.definition.lines.indices.filter { it !in hidden }.mapNotNull { index ->
            statistics(data.series[index], start, end)?.let { index to it }
        }
    }
    if (rows.isEmpty()) return
    val headerStyle = MaterialTheme.typography.labelMedium
    val cellStyle = MaterialTheme.typography.bodySmall
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Spacer(Modifier.weight(1.6f))
            for (label in listOf(R.string.charts_min, R.string.charts_max, R.string.charts_average, R.string.charts_last)) {
                Text(
                    stringResource(label),
                    style = headerStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for ((index, stats) in rows) {
            val line = data.definition.lines[index]
            val axis = data.definition.axes.firstOrNull { it.id == line.axis }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.6f), verticalAlignment = Alignment.CenterVertically) {
                    LineSwatch(line, palette.color(line.colorSlot), Modifier.size(width = 16.dp, height = 8.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(lineTitle(data, index), style = cellStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                for (value in listOf(stats.min, stats.max, stats.average, stats.last)) {
                    Text(formatValue(value, axis), style = cellStyle, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun lineTitle(data: ChartData, index: Int): String =
    data.definition.lines[index].title.ifBlank { stringResource(R.string.charts_line, index + 1) }

internal data class SeriesStatistics(val min: Double, val max: Double, val average: Double, val last: Double)

internal fun statistics(series: ChartSeries, start: Long, end: Long): SeriesStatistics? {
    var min = Double.POSITIVE_INFINITY
    var max = Double.NEGATIVE_INFINITY
    var sum = 0.0
    var count = 0
    var last = Double.NaN
    for (i in 0 until series.size) {
        val time = series.times[i]
        if (time < start || time > end) continue
        val value = series.values[i]
        if (value < min) min = value
        if (value > max) max = value
        sum += value
        count++
        last = value
    }
    return if (count == 0) null else SeriesStatistics(min, max, sum / count, last)
}

/** Text alternative of the chart (docs/06-charts.md, 6.6). */
@Composable
internal fun chartSummary(data: ChartData, hidden: Set<Int>): String {
    val parts = data.definition.lines.indices.filter { it !in hidden }.mapNotNull { index ->
        val stats = statistics(data.series[index], Long.MIN_VALUE, Long.MAX_VALUE) ?: return@mapNotNull null
        val axis = data.definition.axes.firstOrNull { it.id == data.definition.lines[index].axis }
        stringResource(
            R.string.charts_summary_line,
            lineTitle(data, index),
            formatValue(stats.min, axis),
            formatValue(stats.max, axis),
            formatValue(stats.last, axis),
        )
    }
    return (listOf(data.title) + parts.ifEmpty { listOf(stringResource(R.string.charts_no_data)) }).joinToString(". ")
}
