package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.WidgetMeaning
import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The slider of a numeric widget (docs/05-ui-ux.md, 5.5). */
@RunWith(RobolectricTestRunner::class)
class NumberSliderTest {

    @get:Rule
    val compose = createComposeRule()

    private val percent = WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false)
    private val sent = mutableListOf<DeviceCommand>()
    private var value by mutableStateOf("40")
    private var pending by mutableStateOf<DeviceCommand?>(null)

    @Test
    fun `stays at the sent value until the device confirms it`() {
        // The handle pulses without end while waiting; the test moves the clock itself.
        compose.mainClock.autoAdvance = false
        show(percent)
        compose.mainClock.advanceTimeByFrame()

        setTo(0.7f)
        advance(100)
        assertEquals(DeviceCommand("Lamp", "pct", listOf("70")), sent.single())
        compose.onNodeWithText("70").assertIsDisplayed()

        compose.runOnUiThread { pending = sent.single() }
        advance(5_000)
        compose.onNodeWithText("70").assertIsDisplayed()

        compose.runOnUiThread {
            value = "65"
            pending = null
        }
        advance(100)
        compose.onNodeWithText("65").assertIsDisplayed()
    }

    @Test
    fun `goes back if the command fails`() {
        compose.mainClock.autoAdvance = false
        show(percent)
        compose.mainClock.advanceTimeByFrame()

        setTo(0.7f)
        advance(100)
        compose.onNodeWithText("70").assertIsDisplayed()
        advance(2_000)

        compose.onNodeWithText("40").assertIsDisplayed()
    }

    @Test
    fun `names the sliders of the app and shows them in percent`() {
        value = "127"
        show(WidgetSpec.Slider(0.0, 1.0, 254.0, isFloat = false), WidgetMeaning.Brightness)

        compose.onNodeWithText("Brightness").assertIsDisplayed()
        compose.onNodeWithText("50 %").assertIsDisplayed()
    }

    @Test
    fun `shows the hue in degrees, however the device counts it`() {
        value = "8256"
        show(WidgetSpec.ColorSlider(ColorChannel.HUE, 0.0, 1.0, 65535.0))

        compose.onNodeWithText("45°").assertIsDisplayed()
        setTo(0.5f)
        // The device still gets its own steps.
        assertEquals("32768", sent.single().arguments.single())
    }

    @Test
    fun `shows the colour temperature in kelvin, however the device counts it`() {
        value = "366"
        show(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 153.0, 1.0, 500.0))

        compose.onNodeWithText("2730 K").assertIsDisplayed()
        setTo(1f)
        compose.onNodeWithText("2000 K").assertIsDisplayed()
        // The device still gets mired.
        assertEquals("500", sent.single().arguments.single())
    }

    @Test
    fun `leaves a colour temperature in kelvin as it is`() {
        value = "2725"
        show(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 2000.0, 1.0, 6500.0))

        compose.onNodeWithText("2725 K").assertIsDisplayed()
    }

    @Test
    fun `colours the track from the lowest to the highest value`() {
        val kelvin = trackColors(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 2000.0, 10.0, 6500.0))
        val mired = trackColors(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 154.0, 1.0, 500.0))

        assertEquals(kelvin, mired?.reversed())
        assertNull(trackColors(WidgetSpec.ColorSlider(ColorChannel.BRIGHTNESS, 0.0, 1.0, 100.0)))
    }

    @Test
    fun `gives a fixed value the colour it has on the track`() {
        val mired = WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 154.0, 1.0, 500.0)
        val hue = WidgetSpec.ColorSlider(ColorChannel.HUE, 0.0, 1.0, 360.0)

        assertEquals(trackColors(mired)?.first(), trackColorAt(mired, 154.0))
        assertEquals(trackColors(mired)?.last(), trackColorAt(mired, 500.0))
        assertEquals(Color.Green, trackColorAt(hue, 120.0))
    }

    /** Applies the changes, which nothing else does while the clock stands still, and draws them. */
    private fun advance(millis: Long) {
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun setTo(position: Float) {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(position) }
    }

    private fun show(spec: WidgetSpec, meaning: WidgetMeaning? = null) = compose.setContent {
        ControlRows(
            rows = listOf(listOf(Control.Widget(null, "Lamp", "pct", spec, value, meaning))),
            enabled = true,
            onCommand = { sent += it },
            pending = pending,
        )
    }
}
