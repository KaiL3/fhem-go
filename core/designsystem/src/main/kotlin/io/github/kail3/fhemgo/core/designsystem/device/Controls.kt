package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.R
import io.github.kail3.fhemgo.core.designsystem.icon.DeviceIcon
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.CommandSymbol
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.WidgetMeaning
import io.github.kail3.fhemgo.core.model.WidgetSpec
import kotlin.math.roundToInt

/**
 * Controls of a device row: buttons, switches and colour pickers flow side by
 * side, other widgets take a line of their own. A caption (`webCmdLabel`) stands before its
 * control, as in FHEMWEB.
 *
 * @param pending the command sent to the device that it has not confirmed yet.
 */
@Composable
fun ControlRows(
    rows: List<List<Control>>,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
    pending: DeviceCommand? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in rows) {
            val (inline, blocks) = row.partition { it !is Control.Widget || it.spec is WidgetSpec.ColorPicker }
            val widgets = blocks.filterIsInstance<Control.Widget>()
            // Two colours, e.g. of a lamp with two rings, need their names.
            val nameColors = inline.count { it is Control.Widget } > 1
            if (inline.any { it !is Control.Gap || it.caption != null }) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    for (control in inline) {
                        val caption = control.caption ?: (control as? Control.Widget)?.setName?.takeIf { nameColors }
                        CaptionedControl(control, caption, pending, enabled, onCommand)
                    }
                }
            }
            for (widget in widgets) {
                WidgetControl(
                    label = widget.caption ?: when (widget.meaning) {
                        WidgetMeaning.Brightness -> stringResource(R.string.designsystem_brightness)
                        WidgetMeaning.Position -> stringResource(R.string.designsystem_position)
                        null -> widget.setName.takeIf { it.isNotEmpty() && it != "state" }
                    },
                    spec = widget.spec,
                    value = widget.value,
                    enabled = enabled,
                    onSend = { onCommand(widget.command(it)) },
                    pendingValue = pending?.takeIf { it.name == widget.setName }?.arguments?.singleOrNull(),
                    isPercent = widget.meaning != null,
                )
            }
        }
    }
}

/** A control with its caption before it; the two stay together when the row wraps. */
@Composable
private fun CaptionedControl(
    control: Control,
    caption: String?,
    pending: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
) {
    if (caption == null) {
        InlineControl(control, pending, enabled, onCommand)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // The control is measured first, so a long caption wraps instead of pushing it out.
        Text(caption, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false))
        InlineControl(control, pending, enabled, onCommand)
    }
}

/**
 * A control that fits into a line, without its caption: button, icon key,
 * switch, target, colour or gap; other widgets are left out.
 */
@Composable
internal fun InlineControl(
    control: Control,
    pending: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (control) {
        is Control.Button -> CommandButton(control, enabled, onCommand, modifier)
        is Control.Toggle -> ToggleSwitch(control, pending, enabled, onCommand, modifier)
        is Control.Stepper -> TargetStepper(control, pending, enabled, onCommand, modifier)
        is Control.Gap -> Spacer(modifier.width(48.dp))
        is Control.Widget -> if (control.spec is WidgetSpec.ColorPicker) {
            ColorButton(control, enabled, onCommand, modifier)
        }
    }
}

/** The current colour as a dot and the button that opens the colour dialog; only TalkBack reads the colour's code. */
@Composable
private fun ColorButton(
    widget: Control.Widget,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val change = stringResource(R.string.designsystem_change)
    val description = listOfNotNull(widget.caption ?: widget.setName, widget.value, change)
        .filter { it.isNotBlank() }.joinToString(" ")
    TileOutlinedButton(
        onClick = { open = true },
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        colorOf(widget.value)?.let {
            Box(Modifier.size(20.dp).background(it, CircleShape))
            Spacer(Modifier.width(8.dp))
        }
        Text(change, maxLines = 1)
    }
    if (open) {
        ColorDialog(widget.value, onDismiss = { open = false }) { color ->
            open = false
            onCommand(widget.command(color))
        }
    }
}

/**
 * The on/off switch of a device (docs/05-ui-ux.md, 5.6). While one of its
 * commands is [pending], it shows the state that command sets; if the
 * command fails, the pending mark ends and the switch shows
 * [Control.Toggle.isOn] again.
 */
@Composable
fun ToggleSwitch(
    toggle: Control.Toggle,
    pending: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val checked = when (pending) {
        toggle.on -> true
        toggle.off -> false
        else -> toggle.isOn
    }
    Switch(
        checked = checked,
        onCheckedChange = { onCommand(if (it) toggle.on else toggle.off) },
        enabled = enabled,
        modifier = modifier,
        colors = tileSwitchColors(),
    )
}

@Composable
private fun CommandButton(
    button: Control.Button,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = readableCommand(button.label)
    val onClick = { onCommand(button.command) }
    when {
        button.icon != null || button.symbol != null -> IconKey(button, label, enabled, onClick, modifier)
        button.colorSpec != null -> ColorKey(fixedColor(button), label, enabled, onClick, modifier)
        button.isCurrent -> FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            colors = selectedButtonColors(),
        ) { Text(label, maxLines = 1) }
        else -> TileOutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(label, maxLines = 1) }
    }
}

/** The colour a command such as `rgb ff0000` or `ct 370` sets, the latter as on the track of its slider. */
private fun fixedColor(button: Control.Button): Color? {
    val value = button.command.arguments.singleOrNull()
    return when (val spec = button.colorSpec) {
        is WidgetSpec.ColorPicker -> colorOf(value)
        is WidgetSpec.ColorSlider -> value?.toDoubleOrNull()?.let { trackColorAt(spec, it) }
        else -> null
    }
}

/** A round key with a dot in the fixed colour it sets; [description] is read by TalkBack. */
@Composable
private fun ColorKey(
    color: Color?,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = description },
        border = outlinedButtonBorder(enabled),
    ) {
        val dot = color ?: Color.Transparent
        Box(
            Modifier.size(24.dp)
                .background(if (enabled) dot else dot.copy(alpha = DISABLED_DOT_ALPHA), CircleShape),
        )
    }
}

/**
 * A round key with the FHEM icon of the command (`cmdIcon`, `iconSwitch`) or
 * the shutter symbol; [description] is read by TalkBack.
 */
@Composable
private fun IconKey(
    button: Control.Button,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = iconKeyColors(selected = button.isCurrent)
    val fallback = button.symbol?.icon() ?: FhemSymbols.Device
    // The light parts of a FHEM icon take the colour behind them.
    val behind = LocalTileColors.current?.container ?: MaterialTheme.colorScheme.surfaceContainer
    FilledIconButton(onClick = onClick, enabled = enabled, modifier = modifier, colors = colors) {
        val icon = button.icon
        if (icon == null) {
            Icon(fallback, contentDescription = description)
        } else {
            DeviceIcon(
                name = icon.name,
                colorName = icon.color,
                fallback = fallback,
                contentDescription = description,
                modifier = Modifier.size(24.dp),
                background = colors.containerColor.compositeOver(behind),
            )
        }
    }
}

private fun CommandSymbol.icon() = when (this) {
    CommandSymbol.Up -> FhemSymbols.ArrowUp
    CommandSymbol.Stop -> FhemSymbols.Stop
    CommandSymbol.Down -> FhemSymbols.ArrowDown
}

/** `on-for-timer 600` → `on ⏱ 10 min`: the SetExtensions timers read better (docs/05-ui-ux.md, 5.6). */
fun readableCommand(command: String): String {
    val match = Regex("^(on|off)-for-timer\\s+(\\d+)$").find(command.trim()) ?: return command
    val seconds = match.groupValues[2].toLong()
    val duration = when {
        seconds % 3600 == 0L -> "${seconds / 3600} h"
        seconds % 60 == 0L -> "${seconds / 60} min"
        else -> "$seconds s"
    }
    return "${match.groupValues[1]} ⏱ $duration"
}

/**
 * The control for one widget specification (docs/05-ui-ux.md, 5.6).
 * [onSend] gets the value to send; [value] is the current value.
 *
 * @param pendingValue the value sent that the device has not confirmed yet; a slider stays there.
 * @param isPercent shows the value of a slider in percent of its range.
 */
@Composable
fun WidgetControl(
    label: String?,
    spec: WidgetSpec,
    value: String?,
    enabled: Boolean,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    pendingValue: String? = null,
    isPercent: Boolean = false,
) {
    when (spec) {
        is WidgetSpec.Slider, is WidgetSpec.SelectNumbers, is WidgetSpec.Knob ->
            NumberSlider(label, value, spec.valueScale(), enabled, onSend, modifier, pendingValue, isPercent)
        is WidgetSpec.ColorSlider -> NumberSlider(
            label, value, spec.valueScale(), enabled, onSend, modifier, pendingValue, isPercent,
            trackColors = trackColors(spec),
            unit = when (spec.channel) {
                ColorChannel.COLOR_TEMPERATURE -> if (spec.max < 1000) " mired" else " K"
                ColorChannel.BRIGHTNESS -> ""
                ColorChannel.HUE -> "°"
            },
            // Some modules count the hue in their own steps, such as 0 to 65535 of Hue lamps.
            shownMax = FULL_CIRCLE.takeIf { spec.channel == ColorChannel.HUE && spec.max > FULL_CIRCLE },
        )
        is WidgetSpec.Select -> SelectControl(label, spec.options, value, enabled, onSend, modifier)
        is WidgetSpec.Toggle -> ToggleControl(label, spec, value, enabled, onSend, modifier)
        is WidgetSpec.IconSwitch -> SelectControl(label, spec.states.map { it.value }, value, enabled, onSend, modifier)
        is WidgetSpec.Shutter -> NumberSlider(
            label, value, ValueScale(0.0, 1.0, 100.0, 0), enabled, onSend, modifier, pendingValue, isPercent,
        )
        WidgetSpec.NoArg -> TileOutlinedButton(onClick = { onSend("") }, enabled = enabled, modifier = modifier) {
            Text(label ?: stringResource(R.string.designsystem_send))
        }
        else -> DialogControl(label, spec, value, enabled, onSend, modifier)
    }
}

/** `uzsuToggle` outside a device row: the label and a switch between its two values. */
@Composable
private fun ToggleControl(
    label: String?,
    spec: WidgetSpec.Toggle,
    value: String?,
    enabled: Boolean,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label ?: value.orEmpty(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = value?.split(',')?.any { it.trim() == spec.on } == true,
            onCheckedChange = { onSend(if (it) spec.on else spec.off) },
            enabled = enabled,
            colors = tileSwitchColors(),
        )
    }
}

/** The numeric part of a value, as FHEMWEB does: everything but digits, sign and point is removed. */
fun numericValue(value: String?): Double? =
    value?.let { Regex("-?\\d+(?:[.,]\\d+)?").find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectControl(
    label: String?,
    options: List<String>,
    value: String?,
    enabled: Boolean,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    // In select options, '#' stands for a space (docs/02-fhem-interface.md, 2.8.1).
    val shown = options.map { it.replace('#', ' ') }
    Column(modifier.fillMaxWidth()) {
        label?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        if (options.size <= 4 && shown.all { it.length <= 12 }) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                shown.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option.equals(value, ignoreCase = true),
                        onClick = { onSend(option) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index, shown.size),
                        colors = segmentedColors(),
                    ) { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        } else {
            var expanded by remember { mutableStateOf(false) }
            Box {
                TileOutlinedButton(onClick = { expanded = true }, enabled = enabled) {
                    Text(value?.takeIf { it.isNotBlank() } ?: stringResource(R.string.designsystem_choose), maxLines = 1)
                    Icon(FhemSymbols.ExpandMore, null, Modifier.size(18.dp))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    shown.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                expanded = false
                                onSend(option)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Widgets that need more room open a dialog: text, time, colour, multiple choice. */
@Composable
private fun DialogControl(
    label: String?,
    spec: WidgetSpec,
    value: String?,
    enabled: Boolean,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            label?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            value?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (spec is WidgetSpec.ColorPicker) {
            colorOf(value)?.let { Box(Modifier.size(24.dp).background(it, CircleShape)) }
            Spacer(Modifier.width(8.dp))
        }
        TileOutlinedButton(onClick = { open = true }, enabled = enabled) { Text(stringResource(R.string.designsystem_change)) }
    }
    if (open) {
        val close = { open = false }
        val send = { text: String ->
            open = false
            onSend(text)
        }
        when (spec) {
            WidgetSpec.Time -> TimeDialog(value, close, send)
            is WidgetSpec.ColorPicker -> ColorDialog(value, close, send)
            is WidgetSpec.MultipleChoice -> MultipleChoiceDialog(label, spec.options, value, close, send)
            else -> TextDialog(label, value, spec is WidgetSpec.TextField && spec.isMultiline, close, send)
        }
    }
}

@Composable
private fun TextDialog(label: String?, value: String?, multiline: Boolean, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = label?.let { { Text(it) } },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = !multiline,
                minLines = if (multiline) 4 else 1,
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = if (multiline) ImeAction.Default else ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { onSend(text) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSend(text) }) { Text(stringResource(R.string.designsystem_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.designsystem_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(value: String?, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val parts = value?.let { Regex("(\\d{1,2}):(\\d{2})").find(it)?.groupValues }
    val state = rememberTimePickerState(
        initialHour = parts?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 0,
        initialMinute = parts?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton(onClick = { onSend("%02d:%02d".format(state.hour, state.minute)) }) {
                Text(stringResource(R.string.designsystem_send))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.designsystem_cancel)) } },
    )
}

@Composable
private fun MultipleChoiceDialog(
    label: String?,
    options: List<String>,
    value: String?,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
) {
    val initial = value?.split(',')?.map { it.trim() }?.toSet().orEmpty()
    var selected by rememberSaveable { mutableStateOf(options.filter { it.replace('#', ' ') in initial }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = label?.let { { Text(it) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = option in selected,
                            onCheckedChange = { checked -> selected = if (checked) selected + option else selected - option },
                        )
                        Text(option.replace('#', ' '))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(options.filter { it in selected }.joinToString(",") { it.replace('#', ' ') }) }) {
                Text(stringResource(R.string.designsystem_send))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.designsystem_cancel)) } },
    )
}

/** Hue, saturation and brightness sliders; FHEM expects the colour as hex `RRGGBB`. */
@Composable
private fun ColorDialog(value: String?, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val start = colorOf(value) ?: Color.White
    val hsv = FloatArray(3).also {
        android.graphics.Color.colorToHSV(
            android.graphics.Color.rgb((start.red * 255).roundToInt(), (start.green * 255).roundToInt(), (start.blue * 255).roundToInt()),
            it,
        )
    }
    var hue by rememberSaveable { mutableFloatStateOf(hsv[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(hsv[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(hsv[2]) }
    val rgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    val hex = "%06X".format(rgb and 0xFFFFFF)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Color(rgb), MaterialTheme.shapes.medium),
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.designsystem_hue))
                FhemSlider(hue, { hue = it }, valueRange = 0f..360f)
                Text(stringResource(R.string.designsystem_saturation))
                FhemSlider(saturation, { saturation = it })
                Text(stringResource(R.string.designsystem_brightness))
                FhemSlider(brightness, { brightness = it })
                Text(hex, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSend(hex) }) { Text(stringResource(R.string.designsystem_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.designsystem_cancel)) } },
    )
}

private fun colorOf(value: String?): Color? =
    value?.let { Regex("[0-9A-Fa-f]{6}").find(it)?.value }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }

/** A primary button, e.g. "Send" next to a free-text command in the device detail. */
@Composable
fun SendButton(onClick: () -> Unit, enabled: Boolean) {
    Button(onClick = onClick, enabled = enabled) { Text(stringResource(R.string.designsystem_send)) }
}

private const val FULL_CIRCLE = 360.0
private const val DISABLED_DOT_ALPHA = 0.38f

/** An outlined button that keeps its contrast on an active tile (see [TileColors]). */
@Composable
private fun TileOutlinedButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = outlinedButtonColors(),
        border = outlinedButtonBorder(enabled),
        content = content,
    )
}

/** Material slider driven by a plain value, on top of the [SliderState] API. */
@Composable
fun FhemSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
) {
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    SideEffect { if (state.value != value) state.value = value }
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
    )
}
