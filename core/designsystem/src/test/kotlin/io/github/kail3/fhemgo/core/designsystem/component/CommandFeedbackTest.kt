package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The snackbar of a command and the list behind its button. */
@RunWith(RobolectricTestRunner::class)
class CommandFeedbackTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `opens the allowed commands on request`() {
        show("Unknown argument opened, choose one of on:noArg off:noArg pct:slider,0,1,100 rgb:colorpicker,RGB")

        compose.onNodeWithText("Unknown argument opened").assertIsDisplayed()
        compose.onNodeWithText("Allowed commands").assertDoesNotExist()

        compose.onNodeWithText("Commands").performClick()
        compose.onNodeWithText("Allowed commands").assertIsDisplayed()
        compose.onNodeWithText("on\noff\npct\nrgb").assertIsDisplayed()

        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Allowed commands").assertDoesNotExist()
    }

    @Test
    fun `shows other messages without a button`() {
        show("Please define Lamp first")

        compose.onNodeWithText("Please define Lamp first").assertIsDisplayed()
        compose.onNodeWithText("Commands").assertDoesNotExist()
    }

    private fun show(answer: String) {
        val host = SnackbarHostState()
        val feedback = flowOf<CommandFeedback>(CommandFeedback.Message(answer))
        compose.setContent {
            CompositionLocalProvider(LocalSnackbarHostState provides host) {
                CommandFeedbackEffect(feedback)
                SnackbarHost(host)
            }
        }
    }
}
