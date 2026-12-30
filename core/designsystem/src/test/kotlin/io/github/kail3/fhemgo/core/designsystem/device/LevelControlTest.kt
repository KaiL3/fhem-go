package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction
import io.github.kail3.fhemgo.core.model.TileType
import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Dimming on a 1×1 tile (docs/05-ui-ux.md, 5.4 and 5.5). */
@RunWith(RobolectricTestRunner::class)
class LevelControlTest {

    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<DeviceCommand>()
    private var opened = 0
    private var pending by mutableStateOf<DeviceCommand?>(null)

    @Test
    fun `dragging sends one command when the finger is lifted`() {
        showTile(dimmer("40"))

        drag { moveBy(Offset(width * 0.3f, 0f)) }
        assertTrue(sent.isEmpty())
        node().performTouchInput { up() }

        val level = sent.single().arguments.single().toInt()
        assertEquals("pct", sent.single().name)
        assertTrue("$level", level in 60..70)
    }

    @Test
    fun `shows the level under the finger and the sent one until it is confirmed`() {
        showTile(dimmer("40"))

        drag { moveBy(Offset(width.toFloat(), 0f)) }
        compose.onNodeWithText("100 %", useUnmergedTree = true).assertIsDisplayed()
        node().performTouchInput { up() }

        compose.runOnIdle { pending = DeviceCommand("Lamp", "pct", listOf("80")) }
        compose.onNodeWithText("80 %", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { pending = null }
        compose.onNodeWithText("on", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `a vertical or slanted movement, a cancelled one and one that ends where it began send nothing`() {
        showTile(dimmer("40"))

        drag { moveBy(Offset(0f, height.toFloat())) }
        node().performTouchInput { up() }
        node().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(20f, 20f)) }
            up()
        }
        drag { moveBy(Offset(width * 0.3f, 0f)) }
        node().performTouchInput { cancel() }
        drag {
            moveBy(Offset(width * 0.3f, 0f))
            moveBy(Offset(-width * 0.3f, 0f))
        }
        node().performTouchInput { up() }

        assertEquals(emptyList<DeviceCommand>(), sent)
    }

    @Test
    fun `tap and long press keep working, and moving after a long press does not dim`() {
        showTile(dimmer("40"))

        node().performTouchInput { click() }
        assertEquals(listOf(DeviceCommand("Lamp", "off")), sent)
        sent.clear()
        node().performTouchInput { longClick() }
        assertEquals(1, opened)
        node().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
            repeat(5) { moveBy(Offset(width * 0.05f, 0f)) }
            up()
        }

        assertEquals(emptyList<DeviceCommand>(), sent)
    }

    @Test
    fun `a lamp that is off starts at zero`() {
        showTile(dimmer("40").copy(isActive = false, stateLines = listOf("off")))

        node().assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..1f))
        drag { moveBy(Offset(width * 0.2f, 0f)) }
        node().performTouchInput { up() }

        assertTrue("$sent", sent.single().arguments.single().toInt() in 10..20)
    }

    @Test
    fun `without a connection nothing can be dimmed`() {
        showTile(dimmer("40"), enabled = false)

        drag { moveBy(Offset(width * 0.3f, 0f)) }
        node().performTouchInput { up() }

        assertEquals(emptyList<DeviceCommand>(), sent)
        node().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
    }

    @Test
    fun `accessibility services can read and set the level`() {
        showTile(dimmer("40"))

        node().assertRangeInfoEquals(ProgressBarRangeInfo(0.4f, 0f..1f))
        node().performSemanticsAction(SemanticsActions.SetProgress) { setLevel -> assertTrue(setLevel(0.55f)) }

        assertEquals(listOf(DeviceCommand("Lamp", "pct", listOf("55"))), sent)
    }

    @Test
    fun `dims from right to left in such languages`() {
        showTile(dimmer("40"), direction = LayoutDirection.Rtl)

        drag { moveBy(Offset(-width * 0.3f, 0f)) }
        node().performTouchInput { up() }

        assertTrue("$sent", sent.single().arguments.single().toInt() in 60..70)
    }

    private fun node() = compose.onNodeWithTag(TAG)

    /** Presses in the middle and runs [gesture]; the finger stays down. */
    private fun drag(gesture: TouchInjectionScope.() -> Unit) = node().performTouchInput {
        down(center)
        gesture()
    }

    private fun showTile(
        presentation: DevicePresentation,
        enabled: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            DeviceTile(
                presentation = presentation,
                room = null,
                pendingCommand = pending,
                enabled = enabled,
                onCommand = { sent += it },
                onOpen = { opened++ },
                modifier = Modifier.width(300.dp).testTag(TAG),
            )
        }
    }

    private fun dimmer(level: String?) = DevicePresentation(
        name = "Lamp",
        displayName = "Lamp",
        type = "dummy",
        tileType = TileType.Dimmer,
        stateLines = listOf("on"),
        stateIcon = null,
        iconAction = IconAction.Send(DeviceCommand("Lamp", "off")),
        titleControls = emptyList(),
        controlRows = emptyList(),
        isActive = true,
        level = Control.Widget(null, "Lamp", "pct", WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false), level),
    )

    private companion object {
        const val TAG = "device"
    }
}
