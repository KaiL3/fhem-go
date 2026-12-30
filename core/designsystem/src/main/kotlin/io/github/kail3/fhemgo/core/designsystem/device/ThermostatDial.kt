package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.R
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.NumberRange
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The target of a thermostat as a circular slider with − and + below it
 * (docs/05-ui-ux.md, 5.3.5): the handle is the target, the mark outside the
 * ring the [actual] value. Only the handle can be dragged, so scrolling past
 * the ring changes nothing; the target is sent when the finger is lifted.
 */
@Composable
fun ThermostatDial(
    target: Control.Stepper,
    actual: String?,
    pending: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberTargetState(target, pending, onCommand)
    val range = target.range
    var dragged by remember(target.device) { mutableStateOf<Double?>(null) }
    val number = dragged ?: state.number
    val fraction = range.fractionOf(number ?: state.start)
    val text = dragged?.let(range::textOf) ?: state.text.orEmpty()

    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.designsystem_target)
    val currentFraction by rememberUpdatedState(fraction)
    val currentRange by rememberUpdatedState(range)
    val gesture = if (enabled) {
        Modifier.pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val center = Offset(size.width / 2f, size.width / 2f)
                val handle = center + ringOffset(currentFraction, ringRadius(size.width.toFloat()))
                if ((down.position - handle).getDistance() > HANDLE_REACH.toPx()) return@awaitEachGesture
                down.consume()
                var position = currentFraction
                var angle = (down.position - center).angle()
                try {
                    val isReleased = drag(down.id) { change ->
                        val next = (change.position - center).angle()
                        // The short way round, also across the point where the angle starts again.
                        val turn = (next - angle + 540f) % 360f - 180f
                        angle = next
                        position += turn / SWEEP
                        val chosen = position.coerceIn(0f, 1f)
                        dragged = currentRange.snap(currentRange.min + chosen * (currentRange.max - currentRange.min))
                        change.consume()
                    }
                    dragged?.takeIf { isReleased }?.let { state.choose(currentRange.textOf(it), now = true) }
                } finally {
                    dragged = null
                }
            }
        }
    } else {
        Modifier
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(DIAL_SIZE, DIAL_HEIGHT)
                .then(gesture)
                .semantics {
                    contentDescription = label
                    stateDescription = text
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = (number ?: state.start).toFloat(),
                        range = range.min.toFloat()..range.max.toFloat(),
                    )
                    if (enabled) {
                        setProgress { value ->
                            state.choose(range.textOf(range.snap(value.toDouble())), now = true)
                            true
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = ringRadius(size.width)
                val center = Offset(size.width / 2, size.width / 2)
                val topLeft = center - Offset(radius, radius)
                val arc = Size(radius * 2, radius * 2)
                val stroke = Stroke(RING_WIDTH.toPx(), cap = StrokeCap.Round)
                drawArc(colors.secondaryContainer, START_ANGLE, SWEEP, useCenter = false, topLeft, arc, style = stroke)
                val active = if (enabled) colors.primary else colors.outline
                if (number != null) {
                    drawArc(active, START_ANGLE, SWEEP * fraction, useCenter = false, topLeft, arc, style = stroke)
                }
                val handle = center + ringOffset(fraction, radius)
                drawCircle(colors.surface, HANDLE_RADIUS.toPx() + 4.dp.toPx(), handle)
                drawCircle(active, HANDLE_RADIUS.toPx(), handle)
                actual?.toDoubleOrNull()?.let {
                    val at = range.fractionOf(it)
                    val inner = radius + RING_WIDTH.toPx() / 2 + 6.dp.toPx()
                    drawLine(
                        color = colors.onSurface,
                        start = center + ringOffset(at, inner),
                        end = center + ringOffset(at, inner + 9.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Column(
                modifier = Modifier.offset(y = (DIAL_SIZE - DIAL_HEIGHT) / 2),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The ring already says both to TalkBack.
                Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clearAndSetSemantics {})
                Text(
                    if (number != null) "$text°" else text,
                    style = MaterialTheme.typography.displayMedium,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                actual?.let {
                    Text(
                        stringResource(R.string.designsystem_actual_value, it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            TargetKey(state, up = false, enabled = enabled, modifier = Modifier.size(56.dp))
            TargetKey(state, up = true, enabled = enabled, modifier = Modifier.size(56.dp))
        }
        if (target.others.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                for (value in target.others) {
                    val choose = { state.choose(value, now = true) }
                    if (value.equals(state.text, ignoreCase = true)) {
                        FilledTonalButton(onClick = choose, enabled = enabled) { Text(value, maxLines = 1) }
                    } else {
                        OutlinedButton(onClick = choose, enabled = enabled) { Text(value, maxLines = 1) }
                    }
                }
            }
        }
    }
}

private fun NumberRange.fractionOf(value: Double): Float =
    ((value.coerceIn(min, max) - min) / (max - min)).toFloat()

/** Leaves room for the mark of the actual value outside the ring. */
private fun Density.ringRadius(width: Float): Float = width / 2 - RING_WIDTH.toPx() / 2 - 16.dp.toPx()

/** The point of the ring at [fraction] of the range, from its centre. */
internal fun ringOffset(fraction: Float, radius: Float): Offset {
    val radians = (START_ANGLE + SWEEP * fraction) * PI.toFloat() / 180f
    return Offset(cos(radians) * radius, sin(radians) * radius)
}

private fun Offset.angle(): Float = atan2(y, x) * 180f / PI.toFloat()

/** The ring is open at the bottom: it starts at the lower left and runs clockwise. */
private const val START_ANGLE = 135f
private const val SWEEP = 270f
private val DIAL_SIZE = 264.dp

/** Without the open part below the ring. */
private val DIAL_HEIGHT = 224.dp
private val RING_WIDTH = 18.dp
private val HANDLE_RADIUS = 13.dp

/** How far from the centre of the handle a finger still takes it. */
private val HANDLE_REACH = 32.dp
