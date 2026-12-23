package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.ChartSeries
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Reads the answer of `get <log> <file> - <from> <to> <specs…>`
 * (docs/06-charts.md, 6.4): value lines `<timestamp> <value>`, each series
 * terminated by a line `#<spec>`. Non-numeric values are skipped, as FHEM's
 * own SVG renderer does.
 */
object LogDataParser {

    /** One series per `#` line, in the order of the specs. */
    fun parse(text: String): List<ChartSeries> {
        val series = ArrayList<ChartSeries>()
        var times = LongBuilder()
        var values = DoubleBuilder()
        for (line in text.lineSequence()) {
            if (line.startsWith("#")) {
                series += ChartSeries(times.toArray(), values.toArray())
                times = LongBuilder()
                values = DoubleBuilder()
                continue
            }
            val space = line.indexOf(' ')
            if (space < TIMESTAMP_LENGTH) continue
            val time = parseTime(line, space) ?: continue
            val rest = line.substring(space + 1).trim()
            val value = rest.substringBefore(' ').toDoubleOrNull() ?: continue
            if (value.isNaN() || value.isInfinite()) continue
            times.add(time)
            values.add(value)
        }
        // Text after the last terminator is incomplete; FHEM always ends a series with '#'.
        return series
    }

    /** `2026-12-14_21:30:00` as seconds of the wall clock, see [ChartSeries.times]. */
    internal fun parseTime(line: String, end: Int): Long? {
        if (end != TIMESTAMP_LENGTH || line[4] != '-' || line[7] != '-' || line[10] != '_' || line[13] != ':' || line[16] != ':') return null
        return try {
            LocalDateTime.of(
                number(line, 0, 4),
                number(line, 5, 7),
                number(line, 8, 10),
                number(line, 11, 13),
                number(line, 14, 16),
                number(line, 17, 19),
            ).toEpochSecond(ZoneOffset.UTC)
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun number(text: String, from: Int, to: Int): Int {
        var result = 0
        for (index in from until to) {
            val digit = text[index] - '0'
            if (digit !in 0..9) throw NumberFormatException(text)
            result = result * 10 + digit
        }
        return result
    }

    private const val TIMESTAMP_LENGTH = 19

    private class LongBuilder {
        private var data = LongArray(INITIAL)
        private var size = 0

        fun add(value: Long) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = value
        }

        fun toArray(): LongArray = data.copyOf(size)
    }

    private class DoubleBuilder {
        private var data = DoubleArray(INITIAL)
        private var size = 0

        fun add(value: Double) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = value
        }

        fun toArray(): DoubleArray = data.copyOf(size)
    }

    private const val INITIAL = 256
}
