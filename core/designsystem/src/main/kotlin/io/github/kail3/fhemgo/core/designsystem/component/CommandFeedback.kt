package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.kail3.fhemgo.core.designsystem.R
import kotlinx.coroutines.flow.Flow

/** What the user learns about a command that did not simply succeed. */
sealed interface CommandFeedback {
    /** FHEM answered with text, e.g. an error message or the result of a `get`. */
    data class Message(val text: String) : CommandFeedback

    data object NotConnected : CommandFeedback

    data object Failed : CommandFeedback
}

/** The app's snackbar host; null in previews and tests. */
val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }

/** Shows each [feedback] as a snackbar of the app's host. */
@Composable
fun CommandFeedbackEffect(feedback: Flow<CommandFeedback>) {
    val host = LocalSnackbarHostState.current ?: return
    val notConnected = stringResource(R.string.designsystem_not_connected)
    val failed = stringResource(R.string.designsystem_command_failed)
    LaunchedEffect(feedback, host) {
        feedback.collect { item ->
            val text = when (item) {
                is CommandFeedback.Message -> item.text.trim().take(MAX_MESSAGE_LENGTH)
                CommandFeedback.NotConnected -> notConnected
                CommandFeedback.Failed -> failed
            }
            host.showSnackbar(
                message = text,
                withDismissAction = true,
                duration = if (text.length > LONG_MESSAGE) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }
}

private const val MAX_MESSAGE_LENGTH = 400
private const val LONG_MESSAGE = 60
