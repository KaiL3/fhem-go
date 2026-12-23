package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.PlotZoom
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

class PlotRangeCalculatorTest {

    /**
     * The reference file was produced by running FHEM's own SVG_calcOffsets
     * for 900 combinations of time, zoom, offset and attributes.
     */
    @Test
    fun `matches FHEM's SVG_calcOffsets`() {
        val lines = javaClass.getResource("/chart/svg-calc-offsets.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
        var corrected = 0
        val mismatches = lines.mapNotNull { line ->
            val fields = line.split('|')
            val options = fields[3].split(',').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to it.substringAfter('=') }
            val range = PlotRangeCalculator.calculate(
                zoom = PlotZoom.parse(fields[1])!!,
                offset = fields[2].toInt(),
                now = LocalDateTime.parse(fields[0], PlotRangeCalculator.FHEM_TIME),
                options = PlotRangeCalculator.Options(
                    endPlotNow = options["endPlotNow"] == "1",
                    endPlotToday = options["endPlotToday"] == "1",
                    weekStartDay = options["plotWeekStartDay"]?.toInt() ?: 0,
                ),
            )
            when {
                range.fromText == fields[4] && range.toText == fields[5] -> null
                // FHEM produces dates such as month 13 or February 31 when paging past
                // a year or month end; the app uses the valid date FHEM meant instead.
                !isValid(fields[4]) || !isValid(fields[5]) -> {
                    corrected++
                    assertTrue(range.from <= range.to)
                    null
                }
                else -> "$line -> ${range.fromText}|${range.toText}"
            }
        }
        assertEquals(emptyList<String>(), mismatches)
        assertTrue(corrected < 10, "$corrected corrected")
    }

    @Test
    fun `pages past the end of a year`() {
        val range = PlotRangeCalculator.calculate(PlotZoom(PlotZoom.Unit.Month), 1, LocalDateTime.of(2026, 12, 14, 15, 0))
        assertEquals("2027-01-01_00:00:00", range.fromText)
        assertEquals("2027-01-31_23:59:59", range.toText)
    }

    @Test
    fun `reads fixedrange`() {
        assertEquals(
            PlotRangeCalculator.FixedRange.Zoom(PlotZoom(PlotZoom.Unit.Week), -1),
            PlotRangeCalculator.parseFixedRange("week -1"),
        )
        assertEquals(
            PlotRangeCalculator.FixedRange.Zoom(PlotZoom(PlotZoom.Unit.Day, 2), 0),
            PlotRangeCalculator.parseFixedRange("2day"),
        )
        val dates = PlotRangeCalculator.parseFixedRange("2024-01-01 2024-06-30") as PlotRangeCalculator.FixedRange.Dates
        assertEquals("2024-01-01_00:00:00", dates.range.fromText)
        assertEquals("2024-06-30_23:59:59", dates.range.toText)
        assertNull(PlotRangeCalculator.parseFixedRange("{ ReadingsVal('x','y','') }"))
        assertNull(PlotRangeCalculator.parseFixedRange("weekly"))
    }

    @Test
    fun `startDate centres the range on that day`() {
        val range = PlotRangeCalculator.calculate(
            PlotZoom.DAY,
            0,
            LocalDateTime.of(2026, 12, 14, 15, 0),
            PlotRangeCalculator.Options(endPlotNow = true, startDate = LocalDate.of(2025, 6, 1)),
        )
        assertEquals("2025-06-01_00:00:00", range.fromText)
        assertEquals("2025-06-01_23:59:59", range.toText)
    }

    private fun isValid(text: String): Boolean =
        runCatching { LocalDateTime.parse(text, STRICT) }.isSuccess

    private companion object {
        val STRICT: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)
    }
}
