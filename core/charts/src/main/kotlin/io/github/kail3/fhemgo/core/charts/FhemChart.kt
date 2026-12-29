package io.github.kail3.fhemgo.core.charts

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.charts.ChartScale.toDateTime
import io.github.kail3.fhemgo.core.charts.ChartScale.toSeconds
import io.github.kail3.fhemgo.core.model.ChartData
import io.github.kail3.fhemgo.core.model.LineStyle
import io.github.kail3.fhemgo.core.model.LineType
import io.github.kail3.fhemgo.core.model.PlotAxis
import io.github.kail3.fhemgo.core.model.PlotDefinition
import io.github.kail3.fhemgo.core.model.PlotLine
import java.text.DecimalFormat
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Visible time window and crosshair of a chart (docs/06-charts.md, 6.6).
 * Times are seconds of the wall clock, see ChartSeries.times.
 */
@Stable
class FhemChartState(val start: Long, val end: Long) {
    var viewStart by mutableLongStateOf(start)
        private set
    var viewEnd by mutableLongStateOf(end)
        private set

    /** Time of the crosshair; null when hidden. */
    var crosshair by mutableStateOf<Long?>(null)

    val isZoomed: Boolean get() = viewStart > start || viewEnd < end

    fun reset() {
        viewStart = start
        viewEnd = end
    }

    /** Zooms by [factor] (> 1 = in) around [focus] and moves by [shift] seconds. */
    fun transform(focus: Long, factor: Float, shift: Long) {
        val span = (viewEnd - viewStart).toDouble()
        val newSpan = (span / factor).coerceIn(MIN_SPAN.toDouble(), (end - start).toDouble().coerceAtLeast(MIN_SPAN.toDouble()))
        val ratio = if (span > 0) (focus - viewStart) / span else 0.5
        var newStart = (focus - ratio * newSpan).roundToLong() - shift
        newStart = newStart.coerceIn(start, (end - newSpan.roundToLong()).coerceAtLeast(start))
        viewStart = newStart
        viewEnd = (newStart + newSpan.roundToLong()).coerceAtMost(end)
    }

    private companion object {
        const val MIN_SPAN = 120L
    }
}

@Composable
fun rememberFhemChartState(data: ChartData): FhemChartState =
    remember(data.name, data.from, data.to) { FhemChartState(data.from.toSeconds(), data.to.toSeconds()) }

/** Geometry shared by all panels, so that their time axes line up. */
private class ChartFrame(val gutter: Float, val endPadding: Float)

/** A y axis and its visible lines. */
internal class AxisLines(val axis: PlotAxis, val lines: List<Int>)

/** A plot area: the axis on the left and, when the second axis shares the area, the one on the right. */
internal class ChartPanelAxes(val left: AxisLines, val right: AxisLines?)

/**
 * The plot areas of [definition] (docs/06-charts.md, 6.5): by default `y1`
 * on the left and `y2` on the right of one area, as FHEM draws them; with
 * [separate], and for any further axis, one panel per axis. An area without
 * visible lines is left out.
 */
internal fun chartPanels(definition: PlotDefinition, hidden: Set<Int>, separate: Boolean): List<ChartPanelAxes> {
    fun linesOf(axis: PlotAxis) = definition.lines.indices.filter { definition.lines[it].axis == axis.id && it !in hidden }
    val second = definition.sharedSecondAxis(separate)
    return definition.axes.mapNotNull { axis ->
        if (axis.id == second?.id) return@mapNotNull null
        val left = AxisLines(axis, linesOf(axis))
        val right = if (second != null && axis.id == FIRST_AXIS) AxisLines(second, linesOf(second)) else null
        ChartPanelAxes(left, right).takeIf { left.lines.isNotEmpty() || right?.lines?.isNotEmpty() == true }
    }
}

/** The axis drawn on the right of `y1`; null when every axis has a panel of its own. */
private fun PlotDefinition.sharedSecondAxis(separate: Boolean): PlotAxis? =
    if (separate || axes.none { it.id == FIRST_AXIS }) null else axes.firstOrNull { it.id == SECOND_AXIS }

/**
 * A plot rendered natively (docs/06-charts.md, 6.5 and 6.6): the second y
 * axis on the right as in FHEM, or with [axisPanels] one panel per y axis,
 * always with a shared time axis; drag for the crosshair, pinch to zoom, two
 * fingers to pan and double tap to reset. Without [interactive] it takes no
 * touches, so that a dashboard tile around it can be tapped and scrolled.
 */
@Composable
fun FhemChart(
    data: ChartData,
    hidden: Set<Int>,
    state: FhemChartState,
    modifier: Modifier = Modifier,
    axisPanels: Boolean = false,
    panelHeight: Dp = 180.dp,
    interactive: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val palette = if (colors.surface.luminance() < 0.5f) ChartPalette.DARK else ChartPalette.LIGHT
    val density = LocalDensity.current
    // Taken from the definition, not from the visible lines: hiding a line must not move the time axis.
    val rightAxis = data.definition.sharedSecondAxis(axisPanels) != null
    val frame = remember(density, rightAxis) {
        with(density) { ChartFrame(gutter = AXIS_GUTTER.toPx(), endPadding = (if (rightAxis) AXIS_GUTTER else END_PADDING).toPx()) }
    }
    val panels = remember(data, hidden, axisPanels) { chartPanels(data.definition, hidden, axisPanels) }
    val measurer = rememberTextMeasurer()
    val summary = chartSummary(data, hidden)
    Column(
        modifier
            .semantics { contentDescription = summary }
            .then(if (interactive) Modifier.chartGestures(state, frame) else Modifier),
    ) {
        val height = if (panels.size <= 1) panelHeight else (panelHeight * 0.8f).coerceAtLeast(120.dp)
        for (panel in panels) {
            PanelHeader(data, panel, state, palette)
            ChartPanel(data, panel, state, frame, palette, measurer, Modifier.fillMaxWidth().height(height))
        }
        TimeAxis(state, frame, measurer, Modifier.fillMaxWidth().height(32.dp))
    }
}

private fun Modifier.chartGestures(state: FhemChartState, frame: ChartFrame): Modifier = this
    .pointerInput(state, frame) {
        fun timeAt(x: Float): Long {
            val width = (size.width - frame.gutter - frame.endPadding).coerceAtLeast(1f)
            val ratio = ((x - frame.gutter) / width).coerceIn(0f, 1f)
            return state.viewStart + ((state.viewEnd - state.viewStart) * ratio).roundToLong()
        }
        detectTapGestures(
            onTap = { state.crosshair = if (state.crosshair == null) timeAt(it.x) else null },
            onDoubleTap = {
                state.reset()
                state.crosshair = null
            },
        )
    }
    .pointerInput(state, frame) {
        val slop = viewConfiguration.touchSlop
        fun timeAt(x: Float): Long {
            val width = (size.width - frame.gutter - frame.endPadding).coerceAtLeast(1f)
            val ratio = ((x - frame.gutter) / width).coerceIn(0f, 1f)
            return state.viewStart + ((state.viewEnd - state.viewStart) * ratio).roundToLong()
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var crosshair = false
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size >= 2) {
                    // Two fingers: zoom around the centroid and pan.
                    val width = (size.width - frame.gutter - frame.endPadding).coerceAtLeast(1f)
                    val secondsPerPixel = (state.viewEnd - state.viewStart) / width
                    state.transform(
                        focus = timeAt(event.calculateCentroid().x),
                        factor = event.calculateZoom(),
                        shift = (event.calculatePan().x * secondsPerPixel).roundToLong(),
                    )
                    event.changes.forEach { it.consume() }
                    crosshair = false
                    continue
                }
                val change = pressed.first()
                if (crosshair) {
                    state.crosshair = timeAt(change.position.x)
                    change.consume()
                } else {
                    val delta = change.position - down.position
                    if (abs(delta.x) > slop && abs(delta.x) > abs(delta.y)) {
                        crosshair = true
                        state.crosshair = timeAt(change.position.x)
                        change.consume()
                    } else if (abs(delta.y) > slop) {
                        // A vertical drag scrolls the screen.
                        break
                    }
                }
            }
        }
    }

@Composable
private fun PanelHeader(data: ChartData, panel: ChartPanelAxes, state: FhemChartState, palette: ChartPalette) {
    val crosshair = state.crosshair
    val right = panel.right
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = if (right == null) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (right == null) {
            AxisTitle(panel.left, TextAlign.Start, Modifier.weight(1f, fill = false))
            Spacer(Modifier.weight(0.01f))
            CrosshairValues(data, panel.left, crosshair, palette, Alignment.End)
        } else {
            // Title and crosshair values of each axis stay on the side of its scale.
            Column(Modifier.weight(1f)) {
                AxisTitle(panel.left, TextAlign.Start)
                CrosshairValues(data, panel.left, crosshair, palette, Alignment.Start)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                AxisTitle(right, TextAlign.End)
                CrosshairValues(data, right, crosshair, palette, Alignment.End)
            }
        }
    }
}

@Composable
private fun AxisTitle(axis: AxisLines, align: TextAlign, modifier: Modifier = Modifier) {
    val label = axis.axis.label?.takeIf { axis.lines.isNotEmpty() } ?: return
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = modifier,
    )
}

@Composable
private fun CrosshairValues(data: ChartData, axis: AxisLines, crosshair: Long?, palette: ChartPalette, alignment: Alignment.Horizontal) {
    if (crosshair == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, alignment)) {
        for (index in axis.lines) {
            val line = data.definition.lines[index]
            val series = data.series[index]
            val point = series.indexAt(crosshair, line.type.isStepped()) ?: continue
            Row(verticalAlignment = Alignment.CenterVertically) {
                LineSwatch(line, palette.color(line.colorSlot), Modifier.size(width = 14.dp, height = 8.dp))
                Spacer(Modifier.width(4.dp))
                Text(formatValue(series.values[point], axis.axis), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The value scale of one axis over the visible points of its lines. */
private class AxisScale(val axis: PlotAxis, val lines: List<Int>, val ticks: ChartScale.ValueTicks, val hasData: Boolean) {
    private val range = (ticks.max - ticks.min).takeIf { it > 0 } ?: 1.0

    fun y(value: Double, top: Float, bottom: Float): Float = (bottom - (value - ticks.min) / range * (bottom - top)).toFloat()

    /** The values to label: the text tics of the axis, else the nice steps. */
    fun labels(): List<Pair<Double, String>> = if (axis.tics.isNotEmpty()) {
        axis.tics.filter { it.value in ticks.min..ticks.max }.map { it.value to it.label }
    } else {
        ticks.values.map { it to formatValue(it, axis) }
    }
}

/** Null for an axis whose lines are all hidden: it gets no scale. */
private fun axisScale(data: ChartData, axis: AxisLines, start: Long, end: Long): AxisScale? {
    if (axis.lines.isEmpty()) return null
    var min = Double.POSITIVE_INFINITY
    var max = Double.NEGATIVE_INFINITY
    for (index in axis.lines) {
        val series = data.series[index]
        for (i in series.visibleRange(start, end)) {
            val v = series.values[i]
            if (v < min) min = v
            if (v > max) max = v
        }
    }
    axis.axis.tics.forEach {
        if (it.value < min) min = it.value
        if (it.value > max) max = it.value
    }
    val hasData = min <= max
    val ticks = ChartScale.valueTicks(if (hasData) min else 0.0, if (hasData) max else 1.0, axis.axis.min, axis.axis.max)
    return AxisScale(axis.axis, axis.lines, ticks, hasData)
}

@Composable
private fun ChartPanel(
    data: ChartData,
    panel: ChartPanelAxes,
    state: FhemChartState,
    frame: ChartFrame,
    palette: ChartPalette,
    measurer: TextMeasurer,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val gridColor = colors.outlineVariant.copy(alpha = 0.5f)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val crosshairColor = colors.onSurface.copy(alpha = 0.6f)
    val noData = androidx.compose.ui.res.stringResource(R.string.charts_no_data)
    val density = LocalDensity.current
    Box(modifier) {
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val start = state.viewStart
                    val end = state.viewEnd
                    val plotLeft = frame.gutter
                    val plotRight = size.width - frame.endPadding
                    val top = 4.dp.toPx()
                    val bottom = size.height - 2.dp.toPx()
                    val width = (plotRight - plotLeft).coerceAtLeast(1f)
                    val span = (end - start).coerceAtLeast(1).toFloat()
                    val xOf = { time: Long -> plotLeft + (time - start) / span * width }

                    val leftScale = axisScale(data, panel.left, start, end)
                    val rightScale = panel.right?.let { axisScale(data, it, start, end) }
                    val scales = listOfNotNull(leftScale, rightScale)
                    fun labelsOf(scale: AxisScale?): List<Pair<Float, TextLayoutResult>> =
                        scale?.labels()?.map { (value, label) -> scale.y(value, top, bottom) to measurer.measure(label, labelStyle, maxLines = 1) }.orEmpty()
                    val leftLabels = labelsOf(leftScale)
                    val rightLabels = labelsOf(rightScale)
                    // One grid only, from the first axis that asks for it: two would not line up.
                    val gridScale = scales.firstOrNull { it.axis.grid }
                    val gridLines = gridScale?.labels()?.map { gridScale.y(it.first, top, bottom) }.orEmpty()

                    val timeTicks = ChartScale.timeTicks(start, end, (width / 80.dp.toPx()).toInt().coerceAtLeast(2))
                    val geometries = scales.flatMap { scale ->
                        scale.lines.map { index ->
                            val line = data.definition.lines[index]
                            val series = data.series[index]
                            val points = reduceToPixels(series, series.visibleRange(start, end), xOf) { scale.y(it, top, bottom) }
                            Triple(line, points, palette.color(line.colorSlot))
                        }
                    }
                    val noDataLayout = if (scales.any { it.hasData }) null else measurer.measure(noData, labelStyle)

                    onDrawBehind {
                        // Grid: hairlines, recessive.
                        for (y in gridLines) drawLine(gridColor, Offset(plotLeft, y), Offset(plotRight, y), strokeWidth = 1f)
                        for (time in timeTicks.values) {
                            val x = xOf(time)
                            drawLine(gridColor, Offset(x, top), Offset(x, bottom), strokeWidth = 1f)
                        }
                        val gap = 6.dp.toPx()
                        fun labelTop(y: Float, layout: TextLayoutResult) = (y - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)
                        for ((y, layout) in leftLabels) {
                            drawText(layout, topLeft = Offset(plotLeft - layout.size.width - gap, labelTop(y, layout)))
                        }
                        for ((y, layout) in rightLabels) {
                            val x = (plotRight + gap).coerceAtMost(size.width - layout.size.width)
                            drawText(layout, topLeft = Offset(x, labelTop(y, layout)))
                        }
                        clipRect(plotLeft, 0f, plotRight, size.height) {
                            for ((line, points, color) in geometries) drawLine(line, points, color, bottom, density.density)
                        }
                        noDataLayout?.let {
                            drawText(it, topLeft = Offset(plotLeft + (width - it.size.width) / 2, (top + bottom - it.size.height) / 2))
                        }
                    }
                },
        )
        // The crosshair is a layer of its own, so moving it does not rebuild the lines.
        Canvas(Modifier.fillMaxSize()) {
            val time = state.crosshair ?: return@Canvas
            if (time < state.viewStart || time > state.viewEnd) return@Canvas
            val width = size.width - frame.gutter - frame.endPadding
            val x = frame.gutter + (time - state.viewStart).toFloat() / (state.viewEnd - state.viewStart).coerceAtLeast(1) * width
            drawLine(crosshairColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLine(
    line: PlotLine,
    points: PixelPoints,
    color: Color,
    bottom: Float,
    density: Float,
) {
    if (points.size == 0) return
    val strokeWidth = line.strokeWidthDp() * density
    when (line.type) {
        LineType.Points -> drawPoints(pointOffsets(points), PointMode.Points, color, strokeWidth = 5f * density, cap = StrokeCap.Round)
        LineType.Needles -> for (i in 0 until points.size) {
            drawLine(color, Offset(points.x[i], bottom), Offset(points.x[i], points.y[i]), strokeWidth = strokeWidth)
        }
        LineType.Bars -> {
            val spacing = if (points.size > 1) (points.x[points.size - 1] - points.x[0]) / (points.size - 1) else 12f * density
            val barWidth = (spacing * 0.7f).coerceIn(1f, 24f * density)
            for (i in 0 until points.size) {
                drawRect(
                    color.copy(alpha = 0.8f),
                    topLeft = Offset(points.x[i] - barWidth / 2, minOf(points.y[i], bottom)),
                    size = Size(barWidth, abs(bottom - points.y[i])),
                )
            }
        }
        else -> {
            if (line.style == LineStyle.Filled) {
                areaPath(points, line.type, bottom)?.let { drawPath(it, color.copy(alpha = FILL_ALPHA)) }
            }
            drawPath(
                linePath(points, line.type),
                color,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (line.style == LineStyle.Dotted) dotPattern(density) else null,
                ),
            )
        }
    }
}

@Composable
private fun TimeAxis(state: FhemChartState, frame: ChartFrame, measurer: TextMeasurer, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val markerStyle = MaterialTheme.typography.labelSmall.copy(color = colors.inverseOnSurface)
    val markerColor = colors.inverseSurface
    val locale = LocalConfiguration.current.locales[0]
    val formats = remember(locale) { TimeFormats(locale) }
    Spacer(
        modifier.drawWithCache {
            val start = state.viewStart
            val end = state.viewEnd
            val left = frame.gutter
            val width = (size.width - frame.gutter - frame.endPadding).coerceAtLeast(1f)
            val span = (end - start).coerceAtLeast(1).toFloat()
            val ticks = ChartScale.timeTicks(start, end, (width / 80.dp.toPx()).toInt().coerceAtLeast(2))
            val labels = ticks.values.map { time ->
                val x = left + (time - start) / span * width
                x to measurer.measure(formats.tick(time, ticks), labelStyle, maxLines = 1)
            }
            onDrawBehind {
                var lastEnd = Float.NEGATIVE_INFINITY
                for ((x, layout) in labels) {
                    val labelLeft = (x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                    if (labelLeft < lastEnd + 4.dp.toPx()) continue
                    drawText(layout, topLeft = Offset(labelLeft, 4.dp.toPx()))
                    lastEnd = labelLeft + layout.size.width
                }
                val crosshair = state.crosshair
                if (crosshair != null && crosshair in start..end) {
                    // The time of the crosshair sits on the axis, where the finger does not hide it.
                    val x = left + (crosshair - start) / span * width
                    val layout = measurer.measure(formats.crosshair(crosshair), markerStyle, maxLines = 1)
                    val padding = 6.dp.toPx()
                    val boxWidth = layout.size.width + 2 * padding
                    val boxLeft = (x - boxWidth / 2).coerceIn(0f, size.width - boxWidth)
                    drawRoundRect(
                        markerColor,
                        topLeft = Offset(boxLeft, 2.dp.toPx()),
                        size = Size(boxWidth, layout.size.height + 4.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                    )
                    drawText(layout, topLeft = Offset(boxLeft + padding, 4.dp.toPx()))
                }
            }
        },
    )
}

/** Date and time labels in the device language. */
private class TimeFormats(locale: Locale) {
    private val time = pattern(locale, "Hm")
    private val weekdayDay = pattern(locale, "EEEd")
    private val dayMonth = pattern(locale, "dMMM")
    private val month = pattern(locale, "MMM")
    private val monthYear = pattern(locale, "MMMyy")
    private val year = pattern(locale, "y")
    private val full = pattern(locale, "EEEdMMMHm")

    fun tick(seconds: Long, ticks: ChartScale.TimeTicks): String {
        val dateTime = seconds.toDateTime()
        return when (ticks.unit) {
            ChartScale.TimeUnit.Minute, ChartScale.TimeUnit.Hour ->
                if (dateTime.hour == 0 && dateTime.minute == 0) dateTime.format(weekdayDay) else dateTime.format(time)
            ChartScale.TimeUnit.Day -> dateTime.format(weekdayDay)
            ChartScale.TimeUnit.Week -> dateTime.format(dayMonth)
            ChartScale.TimeUnit.Month -> dateTime.format(if (dateTime.monthValue == 1) monthYear else month)
            ChartScale.TimeUnit.Year -> dateTime.format(year)
        }
    }

    fun crosshair(seconds: Long): String = seconds.toDateTime().format(full)

    private fun pattern(locale: Locale, skeleton: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
}

internal fun LineType.isStepped(): Boolean =
    this == LineType.Steps || this == LineType.FSteps || this == LineType.HiSteps ||
        this == LineType.HorizontalFrom || this == LineType.HorizontalTo || this == LineType.Bars

/** A value as text: a text tic label if the axis defines one for it, else a short number. */
fun formatValue(value: Double, axis: PlotAxis? = null): String {
    axis?.tics?.firstOrNull { abs(it.value - value) < 1e-9 }?.let { return it.label }
    val decimals = when {
        abs(value) >= 1000 -> 0
        abs(value) >= 100 -> 1
        else -> 2
    }
    val format = DecimalFormat.getInstance(Locale.getDefault()) as DecimalFormat
    format.maximumFractionDigits = decimals
    format.minimumFractionDigits = 0
    format.isGroupingUsed = abs(value) >= 10_000
    return format.format(value)
}

/** Stroke width of the line in dp: FHEM's `lw`, scaled for phone screens. */
internal fun PlotLine.strokeWidthDp(): Float = ((width ?: DEFAULT_LW) * LW_SCALE).coerceIn(1f, 6f)

/** The dash pattern of dotted lines (`l0dot` …), [density] in pixels per dp. */
internal fun dotPattern(density: Float): PathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * density, 4f * density))

private const val DEFAULT_LW = 1.33f
private const val LW_SCALE = 1.5f
internal const val FILL_ALPHA = 0.12f
private const val FIRST_AXIS = "y1"
private const val SECOND_AXIS = "y2"
private val AXIS_GUTTER = 48.dp
private val END_PADDING = 12.dp
