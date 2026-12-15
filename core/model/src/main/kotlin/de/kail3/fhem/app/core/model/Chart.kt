package de.kail3.fhem.app.core.model

import java.time.LocalDateTime

/** An SVG plot of the instance as listed in the chart overview (CHT-01). */
data class ChartEntry(
    val name: String,
    val displayName: String,
    val rooms: List<String>,
)

/**
 * Time range unit of a plot, as FHEMWEB's zoom levels (`hour`, `qday`, `day`,
 * `week`, `month`, `year`); [count] is the `<n>` of `<n>hour`, `<n>day` and
 * `<n>year`.
 */
data class PlotZoom(val unit: Unit, val count: Int = 1) {
    enum class Unit(val key: String) {
        Hour("hour"),
        QuarterDay("qday"),
        Day("day"),
        Week("week"),
        Month("month"),
        Year("year"),
    }

    /** FHEM's spelling, e.g. `day` or `3day`. */
    val key: String get() = if (count > 1) "$count${unit.key}" else unit.key

    companion object {
        val DAY = PlotZoom(Unit.Day)

        /** The zoom levels offered as chips (CHT-02). */
        val CHOICES = listOf(
            PlotZoom(Unit.Hour),
            PlotZoom(Unit.QuarterDay),
            DAY,
            PlotZoom(Unit.Week),
            PlotZoom(Unit.Month),
            PlotZoom(Unit.Year),
        )

        /** Parses `hour`, `3hour`, `qday`, `day`, `2day`, `week`, `month`, `year`, `2year`. */
        fun parse(text: String): PlotZoom? {
            val match = Regex("^(\\d+)?(hour|qday|day|week|month|year)$").find(text.trim()) ?: return null
            val unit = Unit.entries.first { it.key == match.groupValues[2] }
            val count = match.groupValues[1].toIntOrNull() ?: 1
            // FHEM accepts a count only for hour, day and year.
            if (count != 1 && unit !in setOf(Unit.Hour, Unit.Day, Unit.Year)) return null
            return PlotZoom(unit, count.coerceIn(1, MAX_COUNT))
        }

        private const val MAX_COUNT = 1000
    }
}

/** A plot definition read from a `.gplot` file (docs/06-charts.md, 6.3). */
data class PlotDefinition(
    /** Title from `set title`, placeholders already replaced where possible. */
    val title: String?,
    /** One panel per y axis, in the order of the first line using it. */
    val axes: List<PlotAxis>,
    val lines: List<PlotLine>,
    /** Data requests, one per source device. */
    val sources: List<PlotSource>,
)

data class PlotAxis(
    /** `y1`, `y2`, … as in `axes x1y2`. */
    val id: String,
    val label: String?,
    val min: Double?,
    val max: Double?,
    /** Text labels from e.g. `set ytics ("off" 0, "on" 1)`; empty for numeric labels. */
    val tics: List<AxisTic>,
    val grid: Boolean,
)

data class AxisTic(val value: Double, val label: String)

data class PlotLine(
    val title: String,
    /** Id of the [PlotAxis] the line belongs to. */
    val axis: String,
    val type: LineType,
    /** Colour slot 0…7 of the chart palette, or 8 for neutral grey. */
    val colorSlot: Int,
    val style: LineStyle,
    /** Stroke width from `lw`; null means the default. */
    val width: Float?,
)

enum class LineType {
    Lines,
    Smooth,
    Steps,
    FSteps,
    HiSteps,
    Bars,
    Needles,
    Points,
    HorizontalFrom,
    HorizontalTo,
}

enum class LineStyle {
    Solid,
    Dotted,

    /** Area below the line in the line colour. */
    Filled,
}

/** `get <device> <file> - <from> <to> <specs…>` for one data source. */
data class PlotSource(
    val device: String,
    val file: String,
    val specs: List<String>,
    /** Index of the [PlotLine] for each spec. */
    val lines: List<Int>,
)

/** A loaded plot: definition, time range and one series per line (CHT-01…04). */
data class ChartData(
    val name: String,
    val title: String,
    val definition: PlotDefinition,
    val zoom: PlotZoom,
    val offset: Int,
    /** `fixedrange` with two dates: zoom levels and paging do not apply. */
    val isFixed: Boolean,
    val from: LocalDateTime,
    val to: LocalDateTime,
    val series: List<ChartSeries>,
)

/**
 * Points of one line. [times] are seconds of FHEM's local time counted as if
 * it were UTC: the server's wall clock without time zone conversion.
 */
class ChartSeries(
    val times: LongArray,
    val values: DoubleArray,
) {
    val size: Int get() = times.size

    val isEmpty: Boolean get() = times.isEmpty()

    companion object {
        val EMPTY = ChartSeries(LongArray(0), DoubleArray(0))
    }
}
