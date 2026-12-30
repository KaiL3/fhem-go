package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString

/**
 * Gives accessibility services a masked text for a password field while the password is hidden
 * on screen (docs/04-security.md, 4.2).
 *
 * Compose's secure text fields mark their node as a password, but still put the plain text into
 * it, where every accessibility service can read it. Android's own password fields hand out the
 * masked text instead; this modifier does the same: one bullet per character, so that cursor and
 * selection positions still fit. Put it into the `modifier` of the field: an outer modifier sets
 * the node's text after the field has set its own. With [masked] false the password is visible on
 * screen anyway, and the field's text stays as it is.
 */
fun Modifier.maskPasswordForAccessibility(state: TextFieldState, masked: Boolean): Modifier =
    if (masked) {
        semantics { editableText = AnnotatedString(passwordMask(state.text.length)) }
    } else {
        this
    }

/** The text accessibility services get for a hidden password of [length] characters. */
internal fun passwordMask(length: Int): String = PASSWORD_MASK.toString().repeat(length)

/** The character Compose and Android draw for each character of a hidden password. */
private const val PASSWORD_MASK = '\u2022'
