package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.NumberRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The target of a thermostat with − and + and as a dial (docs/05-ui-ux.md, 5.4). */
@RunWith(RobolectricTestRunner::class)
class TargetControlTest {

    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<DeviceCommand>()
    private var isShown by mutableStateOf(true)

    @Test
    fun `several taps become one command`() {
        showStepper("21.0")

        repeat(3) { tap(RAISE) }
        compose.onNodeWithText("22.5").assertIsDisplayed()
        assertEquals(emptyList<DeviceCommand>(), sent)

        compose.mainClock.advanceTimeBy(SEND_DELAY_MS + 100)
        assertEquals(listOf(command("22.5")), sent)
    }

    @Test
    fun `tapping back to the current value sends nothing`() {
        showStepper("21.0")

        tap(RAISE)
        tap(LOWER)
        compose.mainClock.advanceTimeBy(SEND_DELAY_MS * 3)

        assertEquals(emptyList<DeviceCommand>(), sent)
    }

    @Test
    fun `leaving the screen sends the chosen value at once`() {
        showStepper("21.0")

        tap(LOWER)
        compose.runOnUiThread { isShown = false }
        redraw()

        assertEquals(listOf(command("20.5")), sent)
    }

    @Test
    fun `stops at the limits`() {
        showStepper("30.0")
        compose.onNodeWithContentDescription(RAISE).assertIsNotEnabled()
    }

    @Test
    fun `starts at a room temperature when off`() {
        showStepper("off")

        compose.onNodeWithText("off").assertIsDisplayed()
        tap(RAISE)
        compose.onNodeWithText("20.0").assertIsDisplayed()
    }

    @Test
    fun `dragging the handle of the dial changes the target, dragging elsewhere does not`() {
        showDial("17.5")
        val dial = compose.onNodeWithContentDescription("Target")

        // 17.5 is the middle of the range: the handle is at the top.
        dial.performTouchInput {
            down(Offset(centerX, height * 0.9f))
            repeat(5) { moveBy(Offset(0f, -20f)) }
            up()
        }
        assertEquals(emptyList<DeviceCommand>(), sent)

        dial.performTouchInput {
            val middle = Offset(centerX, centerX)
            down(middle + ringOffset(0.5f, width * 0.4f))
            for (step in 1..10) moveTo(middle + ringOffset(0.5f + step * 0.02f, width * 0.4f))
            up()
        }
        assertTrue("$sent", sent.single().arguments.single().toDouble() in 22.0..23.0)
    }

    @Test
    fun `the dial offers the other values and an accessible target`() {
        showDial("21.0")

        compose.onNodeWithText("off").performClick()
        assertEquals(command("off"), sent.single())
        compose.onNodeWithContentDescription("Target")
            .performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(19.3f)) }
        assertEquals(command("19.5"), sent.last())
        compose.onNodeWithText("Actual 20.5°").assertIsDisplayed()
    }

    private fun showStepper(value: String) {
        compose.setContent {
            if (isShown) TargetStepper(target(value), pending = null, enabled = true, onCommand = { sent += it })
        }
        // The delay before sending must not run while the test taps.
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun tap(key: String) {
        compose.onNodeWithContentDescription(key).performClick()
        redraw()
    }

    /** Draws the changes while the clock stands still. */
    private fun redraw() = repeat(3) {
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun showDial(value: String) = compose.setContent {
        ThermostatDial(target(value), actual = "20.5", pending = null, enabled = true, onCommand = { sent += it })
    }

    private fun target(value: String) =
        Control.Stepper("Heating", "desired-temp", NumberRange(5.0, 0.5, 30.0, 1), value, listOf("off", "on"))

    private fun command(value: String) = DeviceCommand("Heating", "desired-temp", listOf(value))

    private companion object {
        const val RAISE = "Raise the target"
        const val LOWER = "Lower the target"
    }
}
