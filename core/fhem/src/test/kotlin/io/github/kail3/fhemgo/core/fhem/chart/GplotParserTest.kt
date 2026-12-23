package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.AxisTic
import io.github.kail3.fhemgo.core.model.LineStyle
import io.github.kail3.fhemgo.core.model.LineType
import io.github.kail3.fhemgo.core.model.PlotSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GplotParserTest {

    private val types = mapOf("FileLog_Climate" to "FileLog", "logdb" to "DbLog", "Outdoor" to "CUL_WS")

    private fun context(
        logDevice: String = "FileLog_Climate",
        plotReplace: String? = null,
        plotFunction: String? = null,
        labels: List<String> = emptyList(),
        title: String? = "Climate",
    ) = GplotParser.Context(
        logDevice = logDevice,
        logDeviceType = types[logDevice],
        logFile = "CURRENT",
        typeOf = { types[it] },
        plotReplace = plotReplace,
        plotFunction = plotFunction,
        labels = labels,
        title = title,
    )

    private fun parse(text: String, context: GplotParser.Context = context()) =
        assertInstanceOf(GplotParser.Result.Success::class.java, GplotParser.parse(text, context)).definition

    @Test
    fun `reads FHEM's temp4hum4 example`() {
        val definition = parse(TEMP4HUM4, context(labels = listOf("Outdoor")))

        assertEquals("Outdoor", definition.title)
        assertEquals(listOf("y2", "y1"), definition.axes.map { it.id })
        assertEquals("Temperature in C", definition.axes[0].label)
        assertEquals("Humidity (%)", definition.axes[1].label)
        assertEquals(listOf("Measured temperature", "Humidity (%)"), definition.lines.map { it.title })
        assertEquals(listOf("y2", "y1"), definition.lines.map { it.axis })
        assertEquals(listOf(0, 1), definition.lines.map { it.colorSlot })
        assertEquals(
            listOf(PlotSource("FileLog_Climate", "CURRENT", listOf("4:temperature:10:", "4:humidity:50:"), listOf(0, 1))),
            definition.sources,
        )
        // "set grid xtics y2tics": only the temperature panel has grid lines.
        assertEquals(listOf(true, false), definition.axes.map { it.grid })
    }

    @Test
    fun `reads a plot editor file with styles, ranges and two sources`() {
        val definition = parse(
            """
            set terminal png transparent size <SIZE> crop
            set title '<TL>'
            set ytics ("off" 0, "on" 1)
            set y2tics
            set grid y2tics
            set ylabel "Pump"
            set y2label "°C"
            set yrange [-0.2:1.2]
            set y2range [:30]

            #FileLog 4:Outdoor.temperature\x3a::
            #logdb Pump:state::${'$'}fld[2]=~"on"?1:0
            #FileLog 4:Outdoor.humidity\x3a::

            plot "<IN>" using 1:2 axes x1y2 title 'Temperature' ls l1fill lw 1.5 with lines,\
                 "<IN>" using 1:2 axes x1y1 title 'Pump, on/off' ls l3dot with steps,\
                 "<IN>" using 1:2 axes x1y2 notitle ls l8 with points
            """.trimIndent(),
        )

        assertEquals("Climate", definition.title)
        val (temperature, pump, humidity) = definition.lines
        assertEquals(LineType.Lines, temperature.type)
        assertEquals(LineStyle.Filled, temperature.style)
        assertEquals(1.5f, temperature.width)
        assertEquals(1, temperature.colorSlot)
        assertEquals("Pump, on/off", pump.title)
        assertEquals(LineType.Steps, pump.type)
        assertEquals(LineStyle.Dotted, pump.style)
        assertEquals(3, pump.colorSlot)
        assertEquals("", humidity.title)
        assertEquals(8, humidity.colorSlot)
        assertEquals(LineType.Points, humidity.type)

        val (y2, y1) = definition.axes
        assertEquals(null, y2.min)
        assertEquals(30.0, y2.max)
        assertEquals(-0.2, y1.min)
        assertEquals(listOf(AxisTic(0.0, "off"), AxisTic(1.0, "on")), y1.tics)
        assertEquals(
            listOf(
                PlotSource("FileLog_Climate", "CURRENT", listOf("4:Outdoor.temperature\\x3a::", "4:Outdoor.humidity\\x3a::"), listOf(0, 2)),
                PlotSource("logdb", "CURRENT", listOf("Pump:state::\$fld[2]=~\"on\"?1:0"), listOf(1)),
            ),
            definition.sources,
        )
    }

    @Test
    fun `a DbLog source reads the SVG's LOGFILE`() {
        val definition = parse(
            """
            #DbLog Outdoor:temperature
            plot "<IN>" using 1:2 axes x1y1 title 'T' ls l0 lw 1 with lines
            """.trimIndent(),
            context(logDevice = "logdb").copy(logFile = "HISTORY"),
        )
        assertEquals(listOf(PlotSource("logdb", "HISTORY", listOf("Outdoor:temperature"), listOf(0))), definition.sources)
    }

    @Test
    fun `replaces plotReplace, plotfunction and labels`() {
        val definition = parse(
            """
            set ylabel "<L1>"
            #FileLog 4:%DEV%.temp\x3a:<SPEC1>:
            plot "<IN>" using 1:2 axes x1y1 title '%TITLE% <L2>' ls l0 lw 1 with lines
            """.trimIndent(),
            context(plotReplace = "DEV=Outdoor TITLE=\"Outside now\"", plotFunction = "0", labels = listOf("Degrees", "(°C)")),
        )
        assertEquals("Degrees", definition.axes.single().label)
        assertEquals("Outside now (°C)", definition.lines.single().title)
        assertEquals(listOf("4:Outdoor.temp\\x3a:0:"), definition.sources.single().specs)
    }

    @Test
    fun `refuses Perl in plotReplace and files without a known source`() {
        assertInstanceOf(
            GplotParser.Result.Unsupported::class.java,
            GplotParser.parse(
                "#FileLog 4:%DEV%::\nplot \"<IN>\" using 1:2 with lines",
                context(plotReplace = "DEV={ ReadingsVal('x','y','') }"),
            ),
        )
        assertInstanceOf(
            GplotParser.Result.Unsupported::class.java,
            GplotParser.parse("#Unknown 4:temp::\nplot \"<IN>\" using 1:2 with lines", context()),
        )
    }

    @Test
    fun `a device named in a source line is its own source`() {
        val definition = parse("#Outdoor temperature::\nplot \"<IN>\" using 1:2 axes x1y1 title 'T' with lines")
        assertEquals("Outdoor", definition.sources.single().device)
        assertEquals("CURRENT", definition.sources.single().file)
    }

    @Test
    fun `parses plotReplace like parseParams`() {
        assertEquals(
            mapOf("a" to "1", "b" to "two words", "c" to null),
            GplotParser.parsePlotReplace("a=1 b=\"two words\" c={ 1+1 }"),
        )
        assertEquals(null to 5.0, GplotParser.parseRange("[:5]"))
        assertNull(GplotParser.parseRange("auto").first)
    }

    private companion object {
        val TEMP4HUM4 = """
            # Attribute 'small' is useful for gnuplot/-scroll only,
            set readonly
            set terminal png transparent size <SIZE> crop

            set output '<OUT>.png'
            set xdata time
            set timefmt "%Y-%m-%d_%H:%M:%S"
            set xlabel " "
            set ytics nomirror
            set y2tics
            set title '<L1>'
            set grid xtics y2tics

            set y2label "Temperature in C"
            set ylabel "Humidity (%)"

            #FileLog 4:temperature:10:
            #FileLog 4:humidity:50:

            plot \
              "< egrep 'temperature' <IN>"\
                     using 1:4 axes x1y2 title 'Measured temperature' with lines,\
              "< egrep 'humidity' <IN>"\
                    using 1:4 axes x1y1 title 'Humidity (%)' with lines\
        """.trimIndent().replace("\n", "\r\n") + "\r\n"
    }
}
