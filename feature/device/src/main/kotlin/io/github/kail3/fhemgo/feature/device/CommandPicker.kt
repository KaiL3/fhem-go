package io.github.kail3.fhemgo.feature.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.device.SendButton
import io.github.kail3.fhemgo.core.designsystem.device.WidgetControl
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec

/**
 * The set commands that take a value, offered as in FHEMWEB's device detail
 * (`set <device> [command] [value]`, docs/05-ui-ux.md 5.3.5): a command is
 * picked from a list, below it the control that fits its widget, filled with
 * the current value. With many commands, typing into the field filters the
 * list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommandPicker(
    device: Device,
    commands: List<SetCommand>,
    enabled: Boolean,
    onSend: (command: String, value: String) -> Unit,
    modifier: Modifier = Modifier,
    pending: DeviceCommand? = null,
) {
    if (commands.isEmpty()) return
    var selectedName by rememberSaveable(device.name) { mutableStateOf(commands.first().name) }
    val selected = commands.firstOrNull { it.name == selectedName } ?: commands.first()
    val filterable = commands.size > FILTER_THRESHOLD
    var expanded by remember { mutableStateOf(false) }
    var query by rememberSaveable(device.name) { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val close = {
        expanded = false
        query = ""
    }

    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (it) expanded = true else close() }) {
                OutlinedTextField(
                    value = if (filterable && expanded) query else commandLabel(selected.name),
                    onValueChange = {
                        query = it
                        expanded = true
                    },
                    readOnly = !filterable,
                    singleLine = true,
                    label = { Text(stringResource(R.string.feature_device_command)) },
                    placeholder = { Text(stringResource(R.string.feature_device_filter)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier
                        .menuAnchor(
                            if (filterable) {
                                ExposedDropdownMenuAnchorType.PrimaryEditable
                            } else {
                                ExposedDropdownMenuAnchorType.PrimaryNotEditable
                            },
                        )
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = close) {
                    for (command in filterCommands(commands, query)) {
                        DropdownMenuItem(
                            text = { Text(commandLabel(command.name)) },
                            onClick = {
                                selectedName = command.name
                                close()
                                focus.clearFocus()
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                        )
                    }
                }
            }
            // A control of its own per command: slider position and typed text do not carry over.
            key(selected.name) {
                val pendingValue = pending?.takeIf { it.name == selected.name }?.arguments?.singleOrNull()
                CommandInput(selected, commandValue(device, selected.name), pendingValue, enabled) {
                    onSend(selected.name, it)
                }
            }
        }
    }
}

/** The control for the value of [command]; single-line text is entered in place, not in a dialog. */
@Composable
private fun CommandInput(
    command: SetCommand,
    value: String?,
    pendingValue: String?,
    enabled: Boolean,
    onSend: (String) -> Unit,
) {
    val spec = command.widget
    if (spec == WidgetSpec.FreeText || spec is WidgetSpec.TextField && !spec.isMultiline) {
        TextInput(value, enabled, onSend)
    } else {
        WidgetControl(
            label = null,
            spec = spec,
            value = value,
            enabled = enabled,
            onSend = onSend,
            pendingValue = pendingValue,
        )
    }
}

@Composable
private fun TextInput(value: String?, enabled: Boolean, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value.orEmpty()) }
    val focus = LocalFocusManager.current
    val send = {
        focus.clearFocus()
        onSend(text.trim())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.feature_device_value)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (enabled) send() }),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        SendButton(onClick = send, enabled = enabled)
    }
}

/** `set <device> <value>` has no command name; the list shows it as `state`, the reading it usually sets. */
internal fun commandLabel(command: String): String = command.ifEmpty { "state" }

/** The commands whose label contains [query], ignoring case; all of them for a blank query. */
internal fun filterCommands(commands: List<SetCommand>, query: String): List<SetCommand> {
    val text = query.trim()
    return if (text.isEmpty()) commands else commands.filter { commandLabel(it.name).contains(text, ignoreCase = true) }
}

/**
 * The current value of a set command, as FHEMWEB's device detail shows it
 * (`ReadingsVal(<device>, <command>, "")`): the reading of the same name, the
 * `state` reading for `set <device> <value>`, otherwise none. Never `STATE`:
 * with `stateFormat` it holds other readings and HTML such as `<br>`.
 */
internal fun commandValue(device: Device, command: String): String? =
    device.readings[command.ifEmpty { "state" }]?.value

/** With more commands than this, the command field filters the list as you type. */
private const val FILTER_THRESHOLD = 12
