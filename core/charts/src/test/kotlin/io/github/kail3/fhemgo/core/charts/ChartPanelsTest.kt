package io.github.kail3.fhemgo.core.charts

import io.github.kail3.fhemgo.core.model.LineStyle
import io.github.kail3.fhemgo.core.model.LineType
import io.github.kail3.fhemgo.core.model.PlotAxis
import io.github.kail3.fhemgo.core.model.PlotDefinition
import io.github.kail3.fhemgo.core.model.PlotLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartPanelsTest {

    /** Lines on y2, y1, y2 and y3, in this order; y2 is used first, as in many gplot files. */
    private val definition = PlotDefinition(
        title = null,
        axes = listOf(axis("y2"), axis("y1"), axis("y3")),
        lines = listOf(line("y2"), line("y1"), line("y2"), line("y3")),
        sources = emptyList(),
    )

    @Test
    fun `y1 and y2 share one area, y1 on the left`() {
        val panels = chartPanels(definition, hidden = emptySet(), separate = false)

        assertEquals(listOf("y1", "y3"), panels.map { it.left.axis.id })
        assertEquals(listOf(1), panels[0].left.lines)
        assertEquals("y2", panels[0].right?.axis?.id)
        assertEquals(listOf(0, 2), panels[0].right?.lines)
        assertNull(panels[1].right)
    }

    @Test
    fun `separate panels follow the order of the axes`() {
        val panels = chartPanels(definition, hidden = emptySet(), separate = true)

        assertEquals(listOf("y2", "y1", "y3"), panels.map { it.left.axis.id })
        assertEquals(listOf(null, null, null), panels.map { it.right })
    }

    @Test
    fun `the shared area stays while one of its axes has visible lines`() {
        val panels = chartPanels(definition, hidden = setOf(1), separate = false)

        assertEquals(emptyList<Int>(), panels[0].left.lines)
        assertEquals(listOf(0, 2), panels[0].right?.lines)

        assertEquals(listOf("y3"), chartPanels(definition, hidden = setOf(0, 1, 2), separate = false).map { it.left.axis.id })
    }

    @Test
    fun `a plot using only y2 gets a single panel`() {
        val onlyY2 = definition.copy(axes = listOf(axis("y2")), lines = listOf(line("y2"), line("y2")))

        val panels = chartPanels(onlyY2, hidden = emptySet(), separate = false)

        assertEquals(listOf("y2"), panels.map { it.left.axis.id })
        assertNull(panels.single().right)
    }

    private fun axis(id: String) = PlotAxis(id, label = null, min = null, max = null, tics = emptyList(), grid = true)

    private fun line(axis: String) = PlotLine("", axis, LineType.Lines, colorSlot = 0, style = LineStyle.Solid, width = null)
}
