package io.github.kail3.fhemgo.core.fhem.chart

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class LogDataParserTest {

    private fun seconds(text: String) = LocalDateTime.parse(text, PlotRangeCalculator.FHEM_TIME).toEpochSecond(ZoneOffset.UTC)

    @Test
    fun `splits the answer into series at the spec lines`() {
        val series = LogDataParser.parse(
            """
            2026-12-14_00:04:12 21.3
            2026-12-14_00:19:12 21.2
            #4:temperature:10:
            2026-12-14_00:04:12 48
            2026-12-14_00:19:12 -1.5e1
            #4:humidity:50:
            #4:pressure::
            """.trimIndent() + "\n",
        )
        assertEquals(3, series.size)
        assertArrayEquals(longArrayOf(seconds("2026-12-14_00:04:12"), seconds("2026-12-14_00:19:12")), series[0].times)
        assertArrayEquals(doubleArrayOf(21.3, 21.2), series[0].values)
        assertArrayEquals(doubleArrayOf(48.0, -15.0), series[1].values)
        assertTrue(series[2].isEmpty)
    }

    @Test
    fun `skips text values and broken lines`() {
        val series = LogDataParser.parse(
            """
            2026-12-14_00:04:12 on
            2026-12-14_00:05:00 1 extra fields
            2026-12-14 00:06:00 2
            2026-13-14_00:07:00 3
            garbage
            #4:state::
            """.trimIndent(),
        )
        assertArrayEquals(doubleArrayOf(1.0), series.single().values)
    }

    @Test
    fun `an unterminated series is dropped`() {
        assertEquals(0, LogDataParser.parse("2026-12-14_00:04:12 1\n").size)
    }

    @Test
    fun `evaluates title expressions with data variables`() {
        val series = LogDataParser.parse("2026-12-14_00:00:00 20\n2026-12-14_01:00:00 22.6\n#a\n2026-12-14_00:00:00 50\n#b\n")
        assertEquals(
            "Outside: 22.6 °C (min 20, max 22.6, avg 21.3), all 20…50",
            PlotTitle.evaluate("\"Outside: \$data{currval1} °C (min \$data{min1}, max \$data{max1}, avg \$data{avg1}), all \$data{minAll}…\$data{maxAll}\"", series),
        )
        assertEquals("2026-12-14_01:00:00", PlotTitle.evaluate("\"\$data{maxdate1}\"", series))
        assertNull(PlotTitle.evaluate("ReadingsVal('x','temperature','')", series))
        assertNull(PlotTitle.evaluate("\"\$data{currval3}\"", series))
        assertNull(PlotTitle.evaluate("\"\$value\"", series))
        assertEquals("Living room", PlotTitle.literal("\"Living room\""))
    }
}
