package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.PlotZoom
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * The time range of a plot for a zoom level and a paging offset, following
 * `SVG_calcOffsets` in 98_SVG.pm (docs/06-charts.md, 6.4). Times are FHEM's
 * local wall clock.
 */
object PlotRangeCalculator {

    data class Options(
        /** `endPlotNow`: hour, 6 h and day ranges end now instead of at the period end. */
        val endPlotNow: Boolean = false,
        /** `endPlotToday`: week, month and year ranges end today. */
        val endPlotToday: Boolean = false,
        /** `plotWeekStartDay`: 0 = Sunday … 6 = Saturday. */
        val weekStartDay: Int = 0,
        /** `startDate` of the SVG device: the plot shows the range around this day. */
        val startDate: LocalDate? = null,
    )

    data class Range(val from: LocalDateTime, val to: LocalDateTime) {
        val fromText: String get() = from.format(FHEM_TIME)
        val toText: String get() = to.format(FHEM_TIME)
    }

    fun calculate(zoom: PlotZoom, offset: Int, now: LocalDateTime, options: Options = Options()): Range {
        val reference = options.startDate?.atTime(12, 0) ?: now
        // FHEM ignores endPlotNow for hour, qday and day when a startDate is set.
        val endNow = options.endPlotNow && options.startDate == null
        val seconds = reference.toNaiveSeconds()
        return when (zoom.unit) {
            PlotZoom.Unit.Hour -> {
                val extra = zoom.count - 1L
                if (endNow) {
                    val t = floorTo(seconds + (offset - extra - 1) * HOUR, FIVE_MINUTES) + FIVE_MINUTES
                    Range(t.toDateTime(), (t + extra * HOUR + HOUR - 1).toDateTime())
                } else {
                    val t = floorTo(seconds, HOUR) + (offset - extra) * HOUR
                    Range(t.toDateTime(), (t + (extra + 1) * HOUR - 1).toDateTime())
                }
            }
            PlotZoom.Unit.QuarterDay -> {
                if (endNow) {
                    val t = floorTo(seconds, FIVE_MINUTES) + FIVE_MINUTES + (offset - 1L) * QUARTER_DAY
                    Range(t.toDateTime().withSecond(0), (t + QUARTER_DAY - 1).toDateTime().withSecond(59))
                } else {
                    val t = (floorTo(seconds, HOUR) + offset * QUARTER_DAY).toDateTime()
                    val start = t.toLocalDate().atTime(t.hour / 6 * 6, 0)
                    Range(start, start.plusHours(5).withMinute(59).withSecond(59))
                }
            }
            PlotZoom.Unit.Day -> {
                val extra = zoom.count - 1L
                if (endNow) {
                    val t = floorTo(seconds, FIVE_MINUTES) + FIVE_MINUTES + (offset - extra - 1) * DAY
                    Range(t.toDateTime().withSecond(0), (t + (1 + extra) * DAY - 1).toDateTime().withSecond(59))
                } else {
                    val start = reference.toLocalDate().plusDays(offset - extra)
                    Range(start.atStartOfDay(), start.plusDays(extra).atTime(END_OF_DAY))
                }
            }
            PlotZoom.Unit.Week -> {
                val weekday = reference.dayOfWeek.value % 7 // Perl: 0 = Sunday
                var start = if (options.endPlotToday) 6 else weekday - options.weekStartDay
                if (start < 0) start += 7
                val first = reference.toLocalDate().minusDays(start.toLong()).plusWeeks(offset.toLong())
                Range(first.atStartOfDay(), first.plusDays(6).atTime(END_OF_DAY))
            }
            PlotZoom.Unit.Month -> {
                val month = YearMonth.from(reference).plusMonths(offset.toLong())
                if (options.endPlotToday) {
                    // From the day after today one month back; if that day does not
                    // exist in the previous month (FHEM counts February with 29 days),
                    // the whole month.
                    val day = reference.dayOfMonth
                    val previous = month.minusMonths(1)
                    val start = if (day + 1 > FHEM_MONTH_DAYS[previous.monthValue - 1]) month.atDay(1) else previous.atClampedDay(day + 1)
                    Range(start.atStartOfDay(), month.atClampedDay(day).atTime(END_OF_DAY))
                } else {
                    Range(month.atDay(1).atStartOfDay(), month.atEndOfMonth().atTime(END_OF_DAY))
                }
            }
            PlotZoom.Unit.Year -> {
                val extra = zoom.count - 1L
                val year = reference.year + offset.toLong()
                when {
                    options.startDate != null ->
                        Range(LocalDate.of(year.toInt(), 1, 1).atStartOfDay(), LocalDate.of((year + extra).toInt(), 12, 31).atTime(END_OF_DAY))
                    options.endPlotToday -> {
                        val date = reference.toLocalDate()
                        Range(
                            date.inYear(year - 1 - extra).atStartOfDay(),
                            date.inYear(year).atTime(END_OF_DAY),
                        )
                    }
                    options.endPlotNow -> {
                        val time = reference.toLocalTime().withNano(0)
                        val date = reference.toLocalDate()
                        Range(date.inYear(year - 1 - extra).atTime(time), date.inYear(year).atTime(time))
                    }
                    else -> Range(LocalDate.of((year - extra).toInt(), 1, 1).atStartOfDay(), LocalDate.of(year.toInt(), 12, 31).atTime(END_OF_DAY))
                }
            }
        }
    }

    /**
     * Reads the attribute `fixedrange`: a zoom level with an optional offset
     * (`day`, `week -1`, `2day`) or two dates (`2024-01-01 2024-12-31`).
     */
    fun parseFixedRange(text: String?): FixedRange? {
        val parts = text?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        if (parts.isEmpty() || parts[0].startsWith("{")) return null
        PlotZoom.parse(parts[0])?.let { zoom ->
            return FixedRange.Zoom(zoom, parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }
        val from = parseDate(parts[0]) ?: return null
        val to = parts.getOrNull(1)?.let { parseDate(it, endOfDay = true) } ?: return null
        return FixedRange.Dates(Range(from, to))
    }

    sealed interface FixedRange {
        data class Zoom(val zoom: PlotZoom, val offset: Int) : FixedRange

        data class Dates(val range: Range) : FixedRange
    }

    private fun parseDate(text: String, endOfDay: Boolean = false): LocalDateTime? {
        val match = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:_(\\d{2}):(\\d{2})(?::(\\d{2}))?)?$").find(text) ?: return null
        val (year, month, day, hour, minute, second) = match.destructured
        return runCatching {
            val date = LocalDate.of(year.toInt(), month.toInt(), day.toInt())
            when {
                hour.isNotEmpty() -> date.atTime(hour.toInt(), minute.toInt(), second.ifEmpty { "0" }.toInt())
                endOfDay -> date.atTime(END_OF_DAY)
                else -> date.atStartOfDay()
            }
        }.getOrNull()
    }

    /** The day of the month, or the month's last day if it has fewer days (as SVG_tspec corrects). */
    private fun YearMonth.atClampedDay(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

    private fun LocalDate.inYear(year: Long): LocalDate = YearMonth.of(year.toInt(), monthValue).atClampedDay(dayOfMonth)

    private fun floorTo(value: Long, step: Long): Long = Math.floorDiv(value, step) * step

    private fun LocalDateTime.toNaiveSeconds(): Long = toEpochSecond(java.time.ZoneOffset.UTC)

    private fun Long.toDateTime(): LocalDateTime = LocalDateTime.ofEpochSecond(this, 0, java.time.ZoneOffset.UTC)

    private const val FIVE_MINUTES = 300L
    private const val HOUR = 3_600L
    private const val QUARTER_DAY = 21_600L
    private const val DAY = 86_400L
    private val END_OF_DAY: LocalTime = LocalTime.of(23, 59, 59)

    /** Month lengths as SVG_calcOffsets uses them, February always with 29 days. */
    private val FHEM_MONTH_DAYS = intArrayOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

    /** FHEM's timestamp format, e.g. `2026-12-14_21:30:00`. */
    val FHEM_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm:ss")
}
