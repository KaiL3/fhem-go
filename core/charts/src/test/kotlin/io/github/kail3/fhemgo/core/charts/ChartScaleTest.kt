package io.github.kail3.fhemgo.core.charts

import io.github.kail3.fhemgo.core.charts.ChartScale.toDateTime
import io.github.kail3.fhemgo.core.charts.ChartScale.toSeconds
import io.github.kail3.fhemgo.core.model.ChartSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class ChartScaleTest {

    @Test
    fun `value ticks use a 1-2-5 grid and cover the data`() {
        val ticks = ChartScale.valueTicks(18.3, 23.9)
        assertEquals(listOf(18.0, 20.0, 22.0, 24.0), ticks.values)
        assertEquals(18.0, ticks.min, 0.0)
        assertEquals(24.0, ticks.max, 0.0)
    }

    @Test
    fun `a fixed yrange is kept`() {
        val ticks = ChartScale.valueTicks(3.0, 4.0, fixedMin = 0.0, fixedMax = 10.0)
        assertEquals(0.0, ticks.min, 0.0)
        assertEquals(10.0, ticks.max, 0.0)
        assertEquals(listOf(0.0, 5.0, 10.0), ticks.values.filter { it % 5 == 0.0 })
    }

    @Test
    fun `a constant series gets a visible range`() {
        val ticks = ChartScale.valueTicks(0.0, 0.0)
        assertTrue(ticks.min < 0.0 && ticks.max > 0.0)
    }

    @Test
    fun `time ticks of a day fall on full hours`() {
        val start = LocalDateTime.of(2026, 12, 14, 0, 0).toSeconds()
        val ticks = ChartScale.timeTicks(start, start + 86_399, maxTicks = 6)
        assertEquals(ChartScale.TimeUnit.Hour, ticks.unit)
        assertEquals(listOf(0, 6, 12, 18), ticks.values.map { it.toDateTime().hour })
    }

    @Test
    fun `week ticks start on Monday and month ticks on the first`() {
        val start = LocalDateTime.of(2026, 1, 1, 0, 0).toSeconds()
        val weeks = ChartScale.timeTicks(start, start + 60L * 86_400, maxTicks = 9)
        assertEquals(ChartScale.TimeUnit.Week, weeks.unit)
        assertTrue(weeks.values.all { it.toDateTime().dayOfWeek == DayOfWeek.MONDAY })
        val months = ChartScale.timeTicks(start, LocalDateTime.of(2026, 12, 31, 23, 59).toSeconds(), maxTicks = 12)
        assertEquals(ChartScale.TimeUnit.Month, months.unit)
        assertEquals((1..12).toList(), months.values.map { it.toDateTime().monthValue })
    }

    @Test
    fun `finds the point at a time`() {
        val series = ChartSeries(longArrayOf(100, 200, 300), doubleArrayOf(1.0, 2.0, 3.0))
        assertEquals(1, series.indexAt(240, stepped = false))
        assertEquals(2, series.indexAt(260, stepped = false))
        assertEquals(1, series.indexAt(299, stepped = true))
        assertEquals(2, series.indexAt(300, stepped = true))
        assertNull(series.indexAt(50, stepped = true))
        assertEquals(0..2, series.visibleRange(150, 250))
    }

    @Test
    fun `statistics cover the visible window only`() {
        val series = ChartSeries(longArrayOf(100, 200, 300, 400), doubleArrayOf(5.0, 1.0, 3.0, 9.0))
        val stats = statistics(series, 150, 350)!!
        assertEquals(1.0, stats.min, 0.0)
        assertEquals(3.0, stats.max, 0.0)
        assertEquals(2.0, stats.average, 0.0)
        assertEquals(3.0, stats.last, 0.0)
    }
}
