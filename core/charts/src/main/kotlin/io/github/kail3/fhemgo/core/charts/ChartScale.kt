package io.github.kail3.fhemgo.core.charts

import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Axis divisions: "nice" value steps (1-2-5) and calendar-aligned time steps (docs/06-charts.md, 6.5). */
object ChartScale {

    data class ValueTicks(val min: Double, val max: Double, val values: List<Double>)

    /**
     * Ticks for [min]…[max]; the range is widened to whole steps unless a
     * side is fixed by the plot's `yrange`.
     */
    fun valueTicks(min: Double, max: Double, fixedMin: Double? = null, fixedMax: Double? = null, target: Int = 5): ValueTicks {
        var low = fixedMin ?: min
        var high = fixedMax ?: max
        if (!low.isFinite() || !high.isFinite()) return ValueTicks(0.0, 1.0, listOf(0.0, 1.0))
        if (high < low) high = low.also { low = high }
        if (high - low < EPSILON) {
            val pad = if (abs(low) < EPSILON) 1.0 else abs(low) * 0.1
            if (fixedMin == null) low -= pad
            if (fixedMax == null) high += pad
        }
        val step = niceStep((high - low) / (target - 1).coerceAtLeast(1))
        val niceMin = fixedMin ?: (floor(low / step) * step)
        val niceMax = fixedMax ?: (ceil(high / step) * step)
        val values = ArrayList<Double>()
        var value = ceil(niceMin / step - EPSILON) * step
        while (value <= niceMax + step * EPSILON && values.size < MAX_TICKS) {
            values += if (abs(value) < step * EPSILON) 0.0 else value
            value += step
        }
        return ValueTicks(niceMin, niceMax, values)
    }

    private fun niceStep(rough: Double): Double {
        if (rough <= 0 || !rough.isFinite()) return 1.0
        val magnitude = 10.0.pow(floor(log10(rough)))
        val residual = rough / magnitude
        val nice = when {
            residual <= 1 -> 1.0
            residual <= 2 -> 2.0
            residual <= 5 -> 5.0
            else -> 10.0
        }
        return nice * magnitude
    }

    enum class TimeUnit { Minute, Hour, Day, Week, Month, Year }

    data class TimeTicks(val values: List<Long>, val unit: TimeUnit, val step: Long)

    /**
     * Ticks between [start] and [end] (seconds of the wall clock, see
     * ChartSeries.times), at most [maxTicks], aligned to the calendar.
     */
    fun timeTicks(start: Long, end: Long, maxTicks: Int): TimeTicks {
        val span = (end - start).coerceAtLeast(1)
        val limit = maxTicks.coerceAtLeast(2)
        val fixed = FIXED_STEPS.firstOrNull { span / it.second <= limit }
        if (fixed != null) {
            val (unit, step) = fixed
            // Weeks start on Monday: the epoch day 0 was a Thursday.
            val shift = if (unit == TimeUnit.Week) MONDAY_SHIFT else 0L
            var value = Math.floorDiv(start - shift, step) * step + shift
            if (value < start) value += step
            val values = ArrayList<Long>()
            while (value <= end && values.size < MAX_TICKS) {
                values += value
                value += step
            }
            return TimeTicks(values, unit, step)
        }
        val months = MONTH_STEPS.firstOrNull { span / (it * AVERAGE_MONTH) <= limit }
        if (months != null) {
            val first = start.toDateTime().toLocalDate().withDayOfMonth(1)
            var date = first.withMonth(((first.monthValue - 1) / months) * months + 1)
            val values = ArrayList<Long>()
            while (values.size < MAX_TICKS) {
                val seconds = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
                if (seconds > end) break
                if (seconds >= start) values += seconds
                date = date.plusMonths(months.toLong())
            }
            return TimeTicks(values, TimeUnit.Month, months * AVERAGE_MONTH)
        }
        val years = generateSequence(1L) { it * 2 }.first { span / (it * YEAR) <= limit }
        var year = (start.toDateTime().year / years) * years
        val values = ArrayList<Long>()
        while (values.size < MAX_TICKS) {
            val seconds = LocalDateTime.of(year.toInt(), 1, 1, 0, 0).toEpochSecond(ZoneOffset.UTC)
            if (seconds > end) break
            if (seconds >= start) values += seconds
            year += years
        }
        return TimeTicks(values, TimeUnit.Year, years * YEAR)
    }

    fun Long.toDateTime(): LocalDateTime = LocalDateTime.ofEpochSecond(this, 0, ZoneOffset.UTC)

    fun LocalDateTime.toSeconds(): Long = toEpochSecond(ZoneOffset.UTC)

    private const val EPSILON = 1e-9
    private const val MAX_TICKS = 200
    private const val MINUTE = 60L
    private const val HOUR = 3_600L
    private const val DAY = 86_400L
    private const val WEEK = 7 * DAY
    private const val AVERAGE_MONTH = 2_629_746L
    private const val YEAR = 31_556_952L
    private const val MONDAY_SHIFT = 4 * DAY

    private val FIXED_STEPS = listOf(
        TimeUnit.Minute to MINUTE,
        TimeUnit.Minute to 5 * MINUTE,
        TimeUnit.Minute to 10 * MINUTE,
        TimeUnit.Minute to 15 * MINUTE,
        TimeUnit.Minute to 30 * MINUTE,
        TimeUnit.Hour to HOUR,
        TimeUnit.Hour to 2 * HOUR,
        TimeUnit.Hour to 3 * HOUR,
        TimeUnit.Hour to 6 * HOUR,
        TimeUnit.Hour to 12 * HOUR,
        TimeUnit.Day to DAY,
        TimeUnit.Day to 2 * DAY,
        TimeUnit.Week to WEEK,
    )
    private val MONTH_STEPS = listOf(1, 2, 3, 6)
}
