package io.github.kail3.fhemgo.core.designsystem.device

import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValueScaleTest {

    @Test
    fun `snaps to the step and stays in the range`() {
        val scale = WidgetSpec.Slider(0.0, 5.0, 100.0, isFloat = false).valueScale()!!

        assertEquals("45", scale.textAt(0.46f))
        assertEquals("0", scale.textAt(0f))
        assertEquals("100", scale.textAt(1f))
        assertEquals(0.45f, scale.toPosition(45.0), 0.001f)
        assertEquals(1f, scale.toPosition(180.0), 0.001f)
    }

    @Test
    fun `keeps the decimals of the step`() {
        val scale = WidgetSpec.Slider(5.0, 0.5, 30.0, isFloat = true).valueScale()!!

        assertEquals("17.5", scale.textAt(0.5f))
        assertEquals("5.0", scale.textAt(0f))
    }

    @Test
    fun `spreads the low values of a logarithmic scale`() {
        val scale = ValueScale(1.0, 1.0, 100.0, 0, logarithmic = true)

        assertEquals("10", scale.textAt(0.5f))
        assertEquals(0.5f, scale.toPosition(10.0), 0.001f)
    }

    @Test
    fun `has no scale without a range or a number`() {
        assertNull(WidgetSpec.Slider(10.0, 1.0, 10.0, isFloat = false).valueScale())
        assertNull(WidgetSpec.NoArg.valueScale())
    }
}
