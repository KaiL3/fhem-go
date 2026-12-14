package de.kail3.fhem.app.core.charts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LttbTest {

    private val series = (0 until 1_000).map { ChartPoint(it.toDouble(), (it % 50).toDouble()) }

    @Test
    fun returnsInputWhenThresholdIsNotSmaller() {
        assertSame(series, downsampleLttb(series, 1_000))
        assertSame(series, downsampleLttb(series, 5_000))
    }

    @Test
    fun reducesToThresholdAndKeepsEnds() {
        val result = downsampleLttb(series, 100)

        assertEquals(100, result.size)
        assertEquals(series.first(), result.first())
        assertEquals(series.last(), result.last())
    }

    @Test
    fun keepsASinglePeak() {
        val flat = (0 until 500).map { ChartPoint(it.toDouble(), if (it == 250) 100.0 else 0.0) }

        val result = downsampleLttb(flat, 20)

        assertTrue(result.any { it.y == 100.0 })
    }
}
