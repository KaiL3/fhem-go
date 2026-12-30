package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.kail3.fhemgo.core.designsystem.R
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import kotlinx.coroutines.delay

/** − and + around the target temperature (docs/05-ui-ux.md, 5.4); several taps become one command. */
@Composable
internal fun TargetStepper(
    target: Control.Stepper,
    pending: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberTargetState(target, pending, onCommand)
    val text = state.text.orEmpty()
    val description = stringResource(R.string.designsystem_target_value, text)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TargetKey(state, up = false, enabled = enabled)
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 52.dp).semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        )
        TargetKey(state, up = true, enabled = enabled)
    }
}

@Composable
internal fun TargetKey(state: TargetState, up: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val symbol: ImageVector = if (up) FhemSymbols.Add else FhemSymbols.Remove
    val description = stringResource(if (up) R.string.designsystem_target_raise else R.string.designsystem_target_lower)
    FilledIconButton(
        onClick = { state.step(up) },
        enabled = enabled && state.canStep(up),
        modifier = modifier,
        colors = iconKeyColors(selected = false),
    ) { Icon(symbol, contentDescription = description) }
}

/**
 * The target the user is choosing. It is sent [SEND_DELAY_MS] after the last
 * tap, or at once when the control or the screen goes away, so that a tap is
 * never lost.
 */
@Stable
internal class TargetState {
    internal lateinit var target: Control.Stepper
    internal var reported by mutableStateOf<String?>(null)
    internal var onCommand: (DeviceCommand) -> Unit = {}

    /** Shown instead of the reported value until the command is on its way. */
    internal var chosen by mutableStateOf<String?>(null)
    internal var isUnsent = false

    /** Counts the choices; each one restarts the delay. */
    internal var choices by mutableIntStateOf(0)

    val text: String? get() = chosen ?: reported

    /** The number of [text]; null for a value such as `off`. */
    val number: Double? get() = text?.trim()?.toDoubleOrNull()

    /** Where a change starts; for a thermostat that is off, a usual room temperature. */
    val start: Double get() = number ?: DEFAULT_TARGET.coerceIn(target.range.min, target.range.max)

    fun canStep(up: Boolean): Boolean = number?.let { if (up) it < target.range.max else it > target.range.min } ?: true

    fun step(up: Boolean) = choose(target.range.textOf(if (number == null) start else target.range.next(start, up)))

    fun choose(value: String, now: Boolean = false) {
        chosen = value
        isUnsent = true
        choices++
        if (now) send()
    }

    fun send() {
        val value = chosen
        if (!isUnsent || value == null) return
        isUnsent = false
        // Tapped back to where it was: nothing to send.
        if (value != reported) onCommand(target.command(value))
    }
}

@Composable
internal fun rememberTargetState(
    target: Control.Stepper,
    pending: DeviceCommand?,
    onCommand: (DeviceCommand) -> Unit,
): TargetState {
    val state = remember(target.device, target.setName) { TargetState() }
    state.target = target
    state.onCommand = onCommand
    state.reported = pending.valueFor(target) ?: target.value
    LaunchedEffect(state, state.choices) {
        if (state.isUnsent) {
            delay(SEND_DELAY_MS)
            state.send()
        }
        // The command is marked pending a moment after it is sent; until then the chosen value stays.
        delay(SEND_DELAY_MS)
        state.chosen = null
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(state, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) state.send() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            state.send()
        }
    }
    return state
}

/** The value this command sets [target] to; null if it is another command. */
internal fun DeviceCommand?.valueFor(target: Control.Stepper): String? =
    this?.takeIf { it.name == target.setName }?.arguments?.singleOrNull()

internal const val SEND_DELAY_MS = 1_000L
private const val DEFAULT_TARGET = 20.0
