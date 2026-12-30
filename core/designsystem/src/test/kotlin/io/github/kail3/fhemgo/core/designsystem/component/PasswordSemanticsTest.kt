package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.AnnotatedString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Accessibility services read the text of a node from its `EditableText`; without the mask a
 * secure text field puts the plain password there.
 */
@RunWith(RobolectricTestRunner::class)
class PasswordSemanticsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `hands out bullets instead of a hidden password`() {
        val state = TextFieldState(PASSWORD)
        compose.setContent { PasswordField(state, visible = false) }

        compose.onNodeWithTag(TAG)
            .assert(editableText("\u2022".repeat(PASSWORD.length)))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
    }

    @Test
    fun `follows the length of the password while it changes`() {
        val state = TextFieldState(PASSWORD)
        compose.setContent { PasswordField(state, visible = false) }

        compose.runOnIdle { state.edit { append("42") } }

        compose.onNodeWithTag(TAG).assert(editableText(passwordMask(PASSWORD.length + 2)))
    }

    @Test
    fun `keeps the text of a password shown on screen`() {
        val state = TextFieldState(PASSWORD)
        compose.setContent { PasswordField(state, visible = true) }

        compose.onNodeWithTag(TAG).assert(editableText(PASSWORD))
    }

    @Composable
    private fun PasswordField(state: TextFieldState, visible: Boolean) {
        OutlinedSecureTextField(
            state = state,
            textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            modifier = Modifier
                .testTag(TAG)
                .maskPasswordForAccessibility(state, masked = !visible),
        )
    }

    private fun editableText(text: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

    private companion object {
        const val TAG = "password"
        const val PASSWORD = "not-a-real-secret"
    }
}
