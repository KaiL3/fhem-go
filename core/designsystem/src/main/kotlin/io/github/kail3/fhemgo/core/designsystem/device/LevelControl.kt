package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The level of a dimmer on its 1×1 tile (docs/05-ui-ux.md, 5.4 and 5.5):
 * the fill shows it, dragging horizontally changes it from where it is, and
 * the new level is sent when the finger is lifted.
 *
 * @property position the level from 0 to 1; null if the device does not report one.
 * @property text the level in percent while it is dragged or not confirmed yet; null otherwise.
 * @property modifier fill and gesture, for the content that covers the whole card.
 */
internal class LevelControl(
    val position: Float?,
    val text: String?,
    val modifier: Modifier,
    private val send: ((Float) -> Unit)?,
) {
    /** Lets accessibility services read and change the level. */
    fun semantics(receiver: SemanticsPropertyReceiver) = with(receiver) {
        progressBarRangeInfo = ProgressBarRangeInfo(position ?: 0f, 0f..1f)
        if (send != null) {
            setProgress { target ->
                send.invoke(target.coerceIn(0f, 1f))
                true
            }
        }
    }
}

/** The [LevelControl] of a device; null if it is no dimmer ([DevicePresentation.level]). */
@Composable
internal fun rememberLevelControl(
    presentation: DevicePresentation,
    pendingCommand: DeviceCommand?,
    enabled: Boolean,
    fillColor: Color,
    onCommand: (DeviceCommand) -> Unit,
): LevelControl? {
    val level = presentation.level ?: return null
    val scale = remember(level.spec) { level.spec.valueScale() } ?: return null
    var dragged by remember(presentation.name) { mutableStateOf<Float?>(null) }

    val sent = pendingCommand?.takeIf { it.name == level.setName }?.arguments?.singleOrNull()
        ?.let(::numericValue)?.let(scale::toPosition)
    val reported = if (presentation.isActive) numericValue(level.value)?.let(scale::toPosition) else 0f
    val position = dragged ?: sent ?: reported
    val send = { target: Float -> onCommand(level.command(scale.textAt(target))) }

    // Without a reported level, a light that is on starts at the top.
    val start by rememberUpdatedState(sent ?: reported ?: 1f)
    val currentSend by rememberUpdatedState(send)
    val currentScale by rememberUpdatedState(scale)
    val gesture = if (enabled) {
        Modifier.levelDrag(
            key = presentation.name,
            rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl,
            start = { start },
            onDrag = { dragged = it?.let { to -> currentScale.toPosition(currentScale.toValue(to)) } },
            onRelease = { from, to ->
                if (currentScale.textAt(from) != currentScale.textAt(to)) currentSend(to)
            },
        )
    } else {
        Modifier
    }
    return LevelControl(
        position = position,
        text = (dragged ?: sent)?.let { "${(it * PERCENT).roundToInt()} %" },
        modifier = gesture.levelFill(position ?: 0f, fillColor),
        send = send.takeIf { enabled },
    )
}

private fun Modifier.levelFill(position: Float, color: Color): Modifier = drawBehind {
    val width = size.width * position
    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    drawRect(color, topLeft = Offset(left, 0f), size = Size(width, size.height))
}

/**
 * Changes a level by dragging horizontally; the whole width is the whole
 * range. Only a clearly horizontal movement (less than 30°) counts, so
 * scrolling a list does not dim, and neither does moving after a long press.
 *
 * @param start the level when a drag begins.
 * @param onDrag the level under the finger; null when the drag has ended.
 * @param onRelease runs with the first and the last level when the finger is lifted, not if the gesture is cancelled.
 */
private fun Modifier.levelDrag(
    key: Any,
    rightToLeft: Boolean,
    start: () -> Float,
    onDrag: (Float?) -> Unit,
    onRelease: (from: Float, to: Float) -> Unit,
): Modifier = pointerInput(key, rightToLeft) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var moved = Offset.Zero
        var from: Float? = null
        var to = 0f
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                // Taken by a parent, or cancelled by the system, e.g. for the back gesture.
                if (change.isConsumed) break
                if (change.changedToUpIgnoreConsumed()) {
                    from?.let {
                        change.consume()
                        onRelease(it, to)
                    }
                    break
                }
                moved += change.positionChange()
                if (from == null) {
                    if (change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                    if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                    if (abs(moved.x) < abs(moved.y) * HORIZONTAL_RATIO) break
                    from = start()
                }
                change.consume()
                // The touch slop does not count: the level does not jump, and going back to the start undoes the drag.
                val distance = (abs(moved.x) - viewConfiguration.touchSlop).coerceAtLeast(0f) * sign(moved.x)
                to = (from + distance / size.width * if (rightToLeft) -1 else 1).coerceIn(0f, 1f)
                onDrag(to)
            }
        } finally {
            onDrag(null)
        }
    }
}

/** 1 / tan(30°): how much further a drag has to go sideways than up or down. */
private const val HORIZONTAL_RATIO = 1.73f
private const val PERCENT = 100

/** Opacity of the fill, in the content colour of the tile. */
internal const val LEVEL_FILL_ALPHA = 0.2f
