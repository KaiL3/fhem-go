package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.kail3.fhemgo.core.model.ColorModel
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The controls below the title line of a device row (docs/05-ui-ux.md, 5.6). */
@RunWith(RobolectricTestRunner::class)
class ControlRowsTest {

    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<DeviceCommand>()
    private val on = Control.Button("on", DeviceCommand("Lamp", "on"), isCurrent = true)

    @Test
    fun `a colour stands beside the buttons, without its code, and opens the colour dialog`() {
        show(listOf(on, color("rgb")))

        val button = compose.onNodeWithContentDescription("rgb FFB04F Change")
        val top = compose.onNodeWithText("on").getUnclippedBoundsInRoot().top
        assertEquals(top, button.getUnclippedBoundsInRoot().top)
        compose.onNodeWithText("FFB04F", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("rgb", useUnmergedTree = true).assertDoesNotExist()

        button.performClick()
        compose.onNodeWithText("Send").performClick()
        assertEquals("rgb", sent.single().name)
        assertTrue(sent.single().arguments.single().matches(Regex("[0-9A-F]{6}")))
    }

    @Test
    fun `several colours show their names`() {
        show(listOf(on, color("rgb"), color("rgb2")))

        compose.onNodeWithText("rgb").assertIsDisplayed()
        compose.onNodeWithText("rgb2").assertIsDisplayed()
    }

    @Test
    fun `a fixed colour is a dot that sends its command`() {
        val red = DeviceCommand("Lamp", "rgb", listOf("ff0000"))
        val picker = WidgetSpec.ColorPicker(ColorModel.RGB)
        show(listOf(on, Control.Button("rgb ff0000", red, isCurrent = false, colorSpec = picker)))

        compose.onNodeWithText("rgb ff0000", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("rgb ff0000").performClick()
        assertEquals(red, sent.single())
    }

    private fun show(row: List<Control>) = compose.setContent {
        ControlRows(listOf(row), enabled = true, onCommand = { sent += it })
    }

    private fun color(name: String) =
        Control.Widget(null, "Lamp", name, WidgetSpec.ColorPicker(ColorModel.RGB), "FFB04F")
}
