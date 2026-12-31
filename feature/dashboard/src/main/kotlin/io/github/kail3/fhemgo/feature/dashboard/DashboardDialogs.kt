package io.github.kail3.fhemgo.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.component.VerbatimTextInput
import io.github.kail3.fhemgo.core.data.device.isSetCommandLine
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.designsystem.R as DesignR

/**
 * Asks for the name of a dashboard, for a new one or to rename one. [initial]
 * is selected, so that typing replaces it.
 */
@Composable
internal fun DashboardNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val name = dashboardName(text.text)
    val confirm = { if (name != null) onConfirm(name) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.text.length <= MAX_DASHBOARD_NAME_LENGTH) text = it },
                label = { Text(stringResource(R.string.feature_dashboard_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { confirm() }, enabled = name != null) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(DesignR.string.designsystem_cancel)) }
        },
    )
}

/** Asks before a dashboard is deleted with its tiles; the devices in FHEM stay as they are. */
@Composable
internal fun DeleteDashboardDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_dashboard_delete_title)) },
        text = { Text(stringResource(R.string.feature_dashboard_delete_text, name)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.feature_dashboard_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(DesignR.string.designsystem_cancel)) }
        },
    )
}

/**
 * Asks for the `set` commands of a command tile (DSH-01) and, if the user wants one, its name, for a
 * new one or, with [initial], to change one.
 */
@Composable
internal fun CommandTileDialog(
    initial: TileContent.Command?,
    onConfirm: (TileContent.Command) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by rememberSaveable { mutableStateOf(initial?.label.orEmpty()) }
    var command by rememberSaveable { mutableStateOf(initial?.command.orEmpty()) }
    var confirm by rememberSaveable { mutableStateOf(initial?.confirm ?: false) }
    val content = commandContent(label, command, confirm)
    val invalid = command.isNotBlank() && !isSetCommandLine(command)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val isNew = initial == null
            Text(
                stringResource(
                    if (isNew) R.string.feature_dashboard_new_command else R.string.feature_dashboard_edit_command,
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= MAX_DASHBOARD_NAME_LENGTH) label = it },
                    label = { Text(stringResource(R.string.feature_dashboard_name)) },
                    supportingText = { Text(stringResource(R.string.feature_dashboard_command_name_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                VerbatimTextInput {
                    OutlinedTextField(
                        value = command,
                        // Pasted lines become one: FHEM separates commands by semicolons only.
                        onValueChange = { command = it.replace('\n', ' ') },
                        label = { Text(stringResource(R.string.feature_dashboard_command)) },
                        placeholder = { Text(stringResource(R.string.feature_dashboard_command_example)) },
                        supportingText = { Text(stringResource(R.string.feature_dashboard_command_hint)) },
                        isError = invalid,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = confirm, role = Role.Checkbox) { confirm = it },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = confirm, onCheckedChange = null)
                    Text(stringResource(R.string.feature_dashboard_command_confirm))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { content?.let(onConfirm) }, enabled = content != null) {
                Text(stringResource(R.string.feature_dashboard_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(DesignR.string.designsystem_cancel)) }
        },
    )
}

/** The command tile as entered, with or without a name; null if [command] is not a line of `set` commands. */
internal fun commandContent(label: String, command: String, confirm: Boolean): TileContent.Command? =
    if (isSetCommandLine(command)) TileContent.Command(label.trim(), command.trim(), confirm) else null

/** The name as entered, without spaces around it; null if nothing is left. */
internal fun dashboardName(input: String): String? = input.trim().takeIf { it.isNotEmpty() }

/** Enough for a name that still fits on a chip. */
internal const val MAX_DASHBOARD_NAME_LENGTH = 40
