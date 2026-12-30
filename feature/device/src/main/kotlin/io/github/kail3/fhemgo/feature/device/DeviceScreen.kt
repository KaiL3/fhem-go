package io.github.kail3.fhemgo.feature.device

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedbackEffect
import io.github.kail3.fhemgo.core.designsystem.component.ExpandableHeader
import io.github.kail3.fhemgo.core.designsystem.component.LoadingState
import io.github.kail3.fhemgo.core.designsystem.component.PlaceholderScreen
import io.github.kail3.fhemgo.core.designsystem.component.SectionHeader
import io.github.kail3.fhemgo.core.designsystem.device.DeviceRow
import io.github.kail3.fhemgo.core.designsystem.device.ThermostatDial
import io.github.kail3.fhemgo.core.designsystem.device.WidgetControl
import io.github.kail3.fhemgo.core.designsystem.device.readableCommand
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec
import io.github.kail3.fhemgo.core.model.isConnected
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Device detail (DEV-06, docs/05-ui-ux.md 5.3.5): the row as in the room view
 * on top, for a thermostat with a dial for its target below, then the set
 * commands (those without a value as buttons, the others in a
 * [CommandPicker]), the get commands, the live readings with their time and,
 * collapsed, attributes and internals (read-only).
 */
@Composable
fun DeviceScreen(
    name: String,
    room: String?,
    modifier: Modifier = Modifier,
    viewModel: DeviceViewModel = hiltViewModel(),
) {
    val device by remember(name) { viewModel.device(name) }.collectAsStateWithLifecycle(null)
    val presentation by remember(name, room) { viewModel.presentation(name, room) }.collectAsStateWithLifecycle(null)
    val pending by viewModel.pendingCommands.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val enabled = state.isConnected
    var showGets by rememberSaveable(name) { mutableStateOf(false) }
    var showReadings by rememberSaveable(name) { mutableStateOf(true) }
    var showAttributes by rememberSaveable(name) { mutableStateOf(false) }
    var showInternals by rememberSaveable(name) { mutableStateOf(false) }
    var getAnswer by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = rememberCoroutineScope()
    CommandFeedbackEffect(viewModel.feedback)

    val current = device
    if (current == null) {
        if (state.isConnected) {
            PlaceholderScreen(name, stringResource(R.string.feature_device_missing), modifier)
        } else {
            LoadingState(stringResource(R.string.feature_device_loading), modifier)
        }
        return
    }
    // Without the header, the list would start with the commands and keep them at the top once it comes.
    val header = presentation ?: return
    val runGet: (String, String) -> Unit = { command, argument ->
        scope.launch {
            val title = listOf(command, argument).filter { it.isNotEmpty() }.joinToString(" ")
            when (val answer = viewModel.get(name, command, argument)) {
                is GetAnswer.Text -> getAnswer = title to answer.text
                is GetAnswer.Problem -> viewModel.report(answer.feedback)
            }
        }
    }

    LazyColumn(modifier, contentPadding = PaddingValues(16.dp)) {
        item(key = "header") {
            DeviceRow(
                // The dial below shows the target of a thermostat.
                presentation = header.copy(titleControls = header.titleControls - setOfNotNull(header.target)),
                pendingCommand = pending[name],
                enabled = enabled,
                onCommand = viewModel::send,
                onOpen = null,
            )
        }
        header.target?.let { target ->
            item(key = "target") {
                ThermostatDial(
                    target = target,
                    actual = header.actualTemperature,
                    pending = pending[name],
                    enabled = enabled,
                    onCommand = viewModel::send,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
            }
        }

        val sets = current.setCommands.sortedBy { it.name.lowercase() }
        if (sets.isNotEmpty()) {
            item(key = "sets") { SectionHeader(stringResource(R.string.feature_device_commands)) }
            val buttons = sets.filter { it.widget == WidgetSpec.NoArg }
            if (buttons.isNotEmpty()) {
                item(key = "set:buttons") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        for (command in buttons) {
                            OutlinedButton(onClick = { viewModel.send(DeviceCommand(name, command.name)) }, enabled = enabled) {
                                Text(readableCommand(command.name), maxLines = 1)
                            }
                        }
                    }
                }
            }
            val withValue = sets.filter { it.widget != WidgetSpec.NoArg }
            if (withValue.isNotEmpty()) {
                item(key = "set:picker") {
                    CommandPicker(
                        device = current,
                        commands = withValue,
                        enabled = enabled,
                        onSend = { command, value -> viewModel.send(DeviceCommand(name, command, listOf(value))) },
                        modifier = Modifier.padding(bottom = 8.dp),
                        pending = pending[name],
                    )
                }
            }
        }

        item(key = "gets") {
            ExpandableHeader(stringResource(R.string.feature_device_gets), showGets, onToggle = { showGets = !showGets })
        }
        if (showGets) {
            item(key = "getList") { GetCommands(name, enabled, viewModel, runGet) }
        }

        item(key = "readings") {
            ExpandableHeader(
                stringResource(R.string.feature_device_readings, current.readings.size),
                showReadings,
                onToggle = { showReadings = !showReadings },
            )
        }
        if (showReadings) {
            items(current.readings.values.sortedBy { it.name.lowercase() }, key = { "reading:${it.name}" }) { reading ->
                ReadingRow(reading)
            }
        }

        item(key = "attributes") {
            ExpandableHeader(
                stringResource(R.string.feature_device_attributes, current.attributes.size),
                showAttributes,
                onToggle = { showAttributes = !showAttributes },
            )
        }
        if (showAttributes) keyValueItems("attr", current.attributes)

        item(key = "internals") {
            ExpandableHeader(
                stringResource(R.string.feature_device_internals, current.internals.size),
                showInternals,
                onToggle = { showInternals = !showInternals },
            )
        }
        if (showInternals) keyValueItems("internal", current.internals)
    }

    getAnswer?.let { (title, text) -> AnswerDialog(title, text, onDismiss = { getAnswer = null }) }
}

/** The `get` commands, loaded when the section is opened. */
@Composable
private fun GetCommands(
    device: String,
    enabled: Boolean,
    viewModel: DeviceViewModel,
    onGet: (String, String) -> Unit,
) {
    var gets by remember(device) { mutableStateOf<List<SetCommand>?>(null) }
    LaunchedEffect(device, enabled) {
        if (enabled && gets == null) gets = viewModel.getCommands(device).sortedBy { it.name.lowercase() }
    }
    val list = gets
    when {
        list == null && enabled -> CircularProgressIndicator(Modifier.padding(8.dp))
        list.isNullOrEmpty() -> Text(
            stringResource(R.string.feature_device_no_gets),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (command in list.filter { it.widget == WidgetSpec.NoArg || it.widget == WidgetSpec.FreeText }) {
                    OutlinedButton(onClick = { onGet(command.name, "") }, enabled = enabled) { Text(command.name, maxLines = 1) }
                }
            }
            for (command in list.filter { it.widget != WidgetSpec.NoArg && it.widget != WidgetSpec.FreeText }) {
                WidgetControl(
                    label = command.name,
                    spec = command.widget,
                    value = null,
                    enabled = enabled,
                    onSend = { onGet(command.name, it) },
                )
            }
        }
    }
}

/** A reading with its value and time; the row lights up briefly when the value changes. */
@Composable
private fun ReadingRow(reading: Reading) {
    var previous by remember { mutableStateOf(reading.value) }
    var highlight by remember { mutableStateOf(false) }
    LaunchedEffect(reading.value, reading.time) {
        if (reading.value != previous) {
            previous = reading.value
            highlight = true
            delay(HIGHLIGHT_MS)
            highlight = false
        }
    }
    val background by animateColorAsState(
        if (highlight) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
        animationSpec = tween(400),
        label = "readingHighlight",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(background, MaterialTheme.shapes.small)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            reading.name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(0.6f)) {
            Text(reading.value, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            reading.time?.let {
                Text(formatTime(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun LazyListScope.keyValueItems(prefix: String, values: Map<String, String>) {
    items(values.entries.sortedBy { it.key.lowercase() }, key = { "$prefix:${it.key}" }) { (key, value) ->
        Row(Modifier.padding(vertical = 4.dp)) {
            Text(
                key,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.4f),
            )
            Spacer(Modifier.width(8.dp))
            SelectionContainer(Modifier.weight(0.6f)) {
                Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 8, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AnswerDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SelectionContainer {
                Text(
                    text.ifBlank { stringResource(R.string.feature_device_empty_answer) },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_device_close)) } },
    )
}

private fun formatTime(time: LocalDateTime): String =
    if (time.toLocalDate() == LocalDate.now()) {
        time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM))
    } else {
        time.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.MEDIUM))
    }

private const val HIGHLIGHT_MS = 1_500L
