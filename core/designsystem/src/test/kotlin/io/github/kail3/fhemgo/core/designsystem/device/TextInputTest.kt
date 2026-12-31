package io.github.kail3.fhemgo.core.designsystem.device

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import io.github.kail3.fhemgo.core.designsystem.component.VerbatimTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Fields for commands (docs/05-ui-ux.md, 5.6). */
@RunWith(RobolectricTestRunner::class)
class TextInputTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the keyboard leaves the words of a command alone`() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            VerbatimTextInput { BasicTextField("set Lamp ", onValueChange = {}) }
        }
        compose.onNode(hasSetTextAction()).performClick()

        val info = EditorInfo()
        compose.runOnIdle { view.onCreateInputConnection(info) }
        // Gboard leaves words alone only in a field for a visible password.
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        assertEquals(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, variation)
        assertEquals(0, info.inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
    }
}
