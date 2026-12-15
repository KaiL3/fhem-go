package de.kail3.fhem.app.feature.device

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
import androidx.compose.material3.OutlinedTextField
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
import de.kail3.fhem.app.core.designsystem.component.CommandFeedbackEffect
import de.kail3.fhem.app.core.designsystem.component.ExpandableHeader
import de.kail3.fhem.app.core.designsystem.component.LoadingState
import de.kail3.fhem.app.core.designsystem.component.PlaceholderScreen
import de.kail3.fhem.app.core.designsystem.component.SectionHeader
import de.kail3.fhem.app.core.designsystem.device.DeviceRow
import de.kail3.fhem.app.core.designsystem.device.WidgetControl
import de.kail3.fhem.app.core.designsystem.device.readableCommand
import de.kail3.fhem.app.core.model.ConnectionState
import de.kail3.fhem.app.core.model.Device
import de.kail3.fhem.app.core.model.DeviceCommand
import de.kail3.fhem.app.core.model.Reading
import de.kail3.fhem.app.core.model.SetCommand
import de.kail3.fhem.app.core.model.WidgetSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Device detail (DEV-06, docs/05-ui-ux.md 5.3.5): the row as in the room view
 * on top, then every set and get command, the live readings with their time
 * and, collapsed, attributes and internals (read-only).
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
    val enabled = state == ConnectionState.Live
    var filter by rememberSaveable(name) { mutableStateOf("") }
    var showGets by rememberSaveable(name) { mutableStateOf(false) }
    var showReadings by rememberSaveable(name) { mutableStateOf(true) }
    var showAttributes by rememberSaveable(name) { mutableStateOf(false) }
    var showInternals by rememberSaveable(name) { mutableStateOf(false) }
    var getAnswer by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = rememberCoroutineScope()
    CommandFeedbackEffect(viewModel.feedback)

    val current = device
    if (current == null) {
        if (state == ConnectionState.Live) {
            PlaceholderScreen(name, stringResource(R.string.feature_device_missing), modifier)
        } else {
            LoadingState(stringResource(R.string.feature_device_loading), modifier)
        }
        return
    }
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
        presentation?.let { header ->
            item(key = "header") {
                DeviceRow(
                    presentation = header,
                    pending = name in pending,
                    enabled = enabled,
                    onCommand = viewModel::send,
                    onOpen = null,
                )
            }
        }

        val sets = current.setCommands.sortedBy { it.name.lowercase() }
        if (sets.isNotEmpty()) {
            item(key = "sets") { SectionHeader(stringResource(R.string.feature_device_commands)) }
            if (sets.size > FILTER_THRESHOLD) {
                item(key = "filter") {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        label = { Text(stringResource(R.string.feature_device_filter)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    )
                }
            }
            val shown = sets.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
            commandItems("set", shown, current, enabled) { command, value ->
                viewModel.send(DeviceCommand(name, command, listOf(value)))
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

/** Commands without arguments as a group of buttons, the others with their widget. */
private fun LazyListScope.commandItems(
    prefix: String,
    commands: List<SetCommand>,
    device: Device,
    enabled: Boolean,
    onSend: (command: String, value: String) -> Unit,
) {
    val buttons = commands.filter { it.widget == WidgetSpec.NoArg }
    if (buttons.isNotEmpty()) {
        item(key = "$prefix:buttons") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                for (command in buttons) {
                    OutlinedButton(onClick = { onSend(command.name, "") }, enabled = enabled) {
                        Text(readableCommand(command.name), maxLines = 1)
                    }
                }
            }
        }
    }
    items(commands.filter { it.widget != WidgetSpec.NoArg }, key = { "$prefix:${it.name}" }) { command ->
        WidgetControl(
            label = command.name.ifEmpty { "state" },
            spec = if (command.widget == WidgetSpec.FreeText) WidgetSpec.TextField(isMultiline = false) else command.widget,
            value = commandValue(device, command.name),
            enabled = enabled,
            onSend = { onSend(command.name, it) },
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

/**
 * The current value of a set command, as FHEMWEB's device detail shows it
 * (`ReadingsVal(<device>, <command>, "")`): the reading of the same name, the
 * `state` reading for `set <device> <value>`, otherwise none. Never `STATE`:
 * with `stateFormat` it holds other readings and HTML such as `<br>`.
 */
internal fun commandValue(device: Device, command: String): String? =
    device.readings[command.ifEmpty { "state" }]?.value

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

private const val FILTER_THRESHOLD = 12
private const val HIGHLIGHT_MS = 1_500L
