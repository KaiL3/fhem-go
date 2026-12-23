package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.ChartSeries
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * The attributes `title` and `label` of an SVG device are Perl expressions in
 * FHEM. The app evaluates the common form, a quoted string with
 * `$data{<key><n>}` variables (docs/06-charts.md, 6.3); anything else yields null.
 */
object PlotTitle {

    /** A quoted string without variables, e.g. a `label` entry; null for anything else. */
    fun literal(expression: String?): String? {
        val content = quoted(expression) ?: return null
        return content.takeUnless { '$' in it }
    }

    /** Evaluates [expression] with statistics computed from [series] (line n = series n-1). */
    fun evaluate(expression: String?, series: List<ChartSeries>): String? {
        val content = quoted(expression) ?: return null
        var failed = false
        val result = Regex("\\\$data\\{(\\w+?)(\\d+|All)\\}").replace(content) { match ->
            val key = match.groupValues[1]
            val index = match.groupValues[2]
            val value = if (index == "All") all(key, series) else series.getOrNull(index.toInt() - 1)?.let { statistic(key, it) }
            value ?: run {
                failed = true
                ""
            }
        }
        return result.takeUnless { failed || '$' in it }
    }

    private fun quoted(expression: String?): String? {
        val text = expression?.trim() ?: return null
        if (text.length < 2 || text.first() != '"' || text.last() != '"') return null
        val content = text.substring(1, text.length - 1)
        return content.takeUnless { '"' in it }
    }

    private fun all(key: String, series: List<ChartSeries>): String? {
        val values = series.filter { !it.isEmpty }
        if (values.isEmpty()) return null
        return when (key) {
            "min" -> format(values.minOf { it.values.min() })
            "max" -> format(values.maxOf { it.values.max() })
            else -> null
        }
    }

    private fun statistic(key: String, series: ChartSeries): String? {
        if (series.isEmpty) return if (key == "cnt") "0" else null
        val values = series.values
        val minIndex = values.indices.minBy { values[it] }
        val maxIndex = values.indices.maxBy { values[it] }
        return when (key) {
            "min" -> format(values[minIndex])
            "max" -> format(values[maxIndex])
            "mindate" -> date(series.times[minIndex])
            "maxdate" -> date(series.times[maxIndex])
            "avg" -> values.average().let { String.format(Locale.ROOT, "%.${if (kotlin.math.abs(it) <= 1) 3 else if (kotlin.math.abs(it) <= 10) 2 else 1}f", it) }
            "sum" -> format(values.sum())
            "cnt" -> values.size.toString()
            "currval" -> format(values.last())
            "currdate" -> date(series.times.last())
            "firstval" -> format(values.first())
            "firstdate" -> date(series.times.first())
            else -> null
        }
    }

    private fun format(value: Double): String =
        if (value == Math.rint(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()

    private fun date(seconds: Long): String =
        LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC).format(PlotRangeCalculator.FHEM_TIME)
}
