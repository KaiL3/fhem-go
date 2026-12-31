package io.github.kail3.fhemgo.core.designsystem.component

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Lets the keyboard leave the text typed into the fields of [content] as it
 * is, for FHEM commands. In German, Gboard turns `pct` into `PCT` even in a
 * field without auto-correction and suggestions; only the input type of a
 * visible password keeps it from doing so. That also switches off swiping and
 * dictation, so fields for free text do without it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VerbatimTextInput(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            nextHandler.startInputMethod(
                PlatformTextInputMethodRequest { info: EditorInfo ->
                    request.createInputConnection(info).also {
                        info.inputType = InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
                            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                            (info.inputType and WITHOUT_VARIATION_AND_CORRECTION)
                    }
                },
            )
        },
        content = content,
    )
}

private const val WITHOUT_VARIATION_AND_CORRECTION =
    (InputType.TYPE_MASK_VARIATION or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT).inv()
