package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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

/**
 * Shows each [feedback] as a snackbar of the app's host. Where the message was
 * shortened, its button opens the list of allowed commands.
 */
@Composable
fun CommandFeedbackEffect(feedback: Flow<CommandFeedback>) {
    val host = LocalSnackbarHostState.current ?: return
    val notConnected = stringResource(R.string.designsystem_not_connected)
    val failed = stringResource(R.string.designsystem_command_failed)
    val showCommands = stringResource(R.string.designsystem_show_commands)
    var commands by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(feedback, host) {
        feedback.collect { item ->
            val message = when (item) {
                is CommandFeedback.Message -> commandMessage(item.text)
                CommandFeedback.NotConnected -> CommandMessage(notConnected, null)
                CommandFeedback.Failed -> CommandMessage(failed, null)
            }
            val long = message.details != null || message.summary.length > LONG_MESSAGE
            val result = host.showSnackbar(
                message = message.summary,
                actionLabel = showCommands.takeIf { message.details != null },
                withDismissAction = true,
                duration = if (long) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) commands = message.details
        }
    }
    commands?.let { AllowedCommandsDialog(it, onDismiss = { commands = null }) }
}

@Composable
private fun AllowedCommandsDialog(commands: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.designsystem_allowed_commands)) },
        text = {
            SelectionContainer {
                Text(
                    commands,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.designsystem_close)) } },
    )
}
