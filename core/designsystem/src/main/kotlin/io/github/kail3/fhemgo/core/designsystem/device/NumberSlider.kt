package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.WidgetSpec
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The slider of a numeric widget (docs/05-ui-ux.md, 5.5). The value is sent
 * when the finger is lifted. Until the device confirms it, the handle stays
 * at the new value and pulses, and a thin mark shows the confirmed one.
 *
 * @param shownValue turns a value into the one shown, if the device counts in another unit; the sent value stays.
 * @param trackColors the colours the values stand for, along the track; null for a plain track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NumberSlider(
    label: String?,
    value: String?,
    scale: ValueScale?,
    enabled: Boolean,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    pendingValue: String? = null,
    isPercent: Boolean = false,
    unit: String = "",
    shownValue: ((Double) -> Int)? = null,
    trackColors: List<Color>? = null,
) {
    if (scale == null) return
    val confirmed = scale.toPosition(numericValue(value) ?: scale.min)
    // While the finger is on the slider, incoming values are not shown.
    var dragged by remember { mutableStateOf<Float?>(null) }
    // The command is marked pending a moment after it is sent; until then the slider remembers it.
    var sent by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(sent) {
        if (sent != null) {
            delay(SENT_MS)
            sent = null
        }
    }
    LaunchedEffect(pendingValue) { if (pendingValue != null) sent = null }
    val waiting = numericValue(pendingValue)?.let(scale::toPosition) ?: sent
    val position = dragged ?: waiting ?: confirmed
    val isWaiting = dragged == null && waiting != null

    val shownUnit = if (isPercent) " %" else unit
    val shown = when {
        isPercent && scale.max != PERCENT -> (position * PERCENT).roundToInt()
        isPercent -> null
        else -> shownValue?.invoke(scale.toValue(position))
    }
    val text = (shown?.toString() ?: scale.textAt(position)) + shownUnit
    val stepCount = if (scale.step > 0 && !scale.logarithmic) {
        ((scale.max - scale.min) / scale.step).roundToInt() - 1
    } else {
        0
    }
    val hasTicks = stepCount in 1 until MAX_TICKED_STEPS
    val haptics = LocalHapticFeedback.current
    val colors = if (hasTicks) tileSliderColors() else tileSliderColors().withoutTicks()
    val steps = if (stepCount in 1..MAX_SNAPPED_STEPS) stepCount else 0
    val state = remember(steps) { SliderState(position, steps) }
    SideEffect { if (state.value != position) state.value = position }
    val interactions = remember { MutableInteractionSource() }
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val markColor = LocalContentColor.current

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label.orEmpty(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            // Scaled, not set in a larger style, so that the row keeps its height.
            val textScale by animateFloatAsState(if (dragged != null) DRAGGED_TEXT_SCALE else 1f, label = "value")
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.graphicsLayer {
                    scaleX = textScale
                    scaleY = textScale
                    transformOrigin = TransformOrigin(if (rightToLeft) 0f else 1f, 0.5f)
                },
            )
        }
        Slider(
            state = state,
            onValueChange = { next ->
                if (scale.toValue(next) != scale.toValue(position)) {
                    when {
                        next <= 0f || next >= 1f ->
                            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        // With fine steps the phone would hum all the time.
                        hasTicks -> haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                dragged = next
            },
            onValueChangeFinished = {
                dragged?.let {
                    sent = it
                    onSend(scale.textAt(it))
                }
                dragged = null
            },
            enabled = enabled,
            colors = colors,
            interactionSource = interactions,
            thumb = {
                Box(if (isWaiting) Modifier.pulse(markColor) else Modifier) {
                    if (trackColors == null) {
                        SliderDefaults.Thumb(interactionSource = interactions, colors = colors, enabled = enabled)
                    } else {
                        ColorThumb()
                    }
                }
            },
            track = {
                if (trackColors == null) {
                    SliderDefaults.Track(sliderState = it, colors = colors, enabled = enabled)
                } else {
                    ColorTrack(if (rightToLeft) trackColors.reversed() else trackColors, enabled)
                }
            },
            modifier = Modifier
                .drawWithContent {
                    drawContent()
                    if (isWaiting) {
                        val x = size.width * if (rightToLeft) 1 - confirmed else confirmed
                        val height = MARK_HEIGHT.toPx()
                        drawLine(
                            color = markColor.copy(alpha = MARK_ALPHA),
                            start = Offset(x, (size.height - height) / 2),
                            end = Offset(x, (size.height + height) / 2),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
                .semantics { contentDescription = listOfNotNull(label, text).joinToString(" ") },
        )
    }
}

/** A halo around the handle that comes and goes while the device has not confirmed the value. */
@Composable
private fun Modifier.pulse(color: Color): Modifier {
    val alpha by rememberInfiniteTransition(label = "pending").animateFloat(
        initialValue = 0.1f,
        targetValue = 0.4f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pendingHandle",
    )
    return drawBehind {
        val margin = 4.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(-margin, -margin),
            size = Size(size.width + 2 * margin, size.height + 2 * margin),
            cornerRadius = CornerRadius(size.width / 2 + margin),
        )
    }
}

/** White with a dark edge: visible on every colour of the track. */
@Composable
private fun ColorThumb() {
    Box(
        Modifier
            .size(width = 12.dp, height = 36.dp)
            .background(Color.White, CircleShape)
            .border(2.dp, Color.Black, CircleShape),
    )
}

@Composable
private fun ColorTrack(colors: List<Color>, enabled: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(16.dp).alpha(if (enabled) 1f else DISABLED_TRACK_ALPHA)) {
        drawRoundRect(Brush.horizontalGradient(colors), cornerRadius = CornerRadius(size.height / 2))
    }
}

/** The colours of a `colorpicker` slider from its lowest to its highest value; null for the brightness. */
internal fun trackColors(spec: WidgetSpec.ColorSlider): List<Color>? = when (spec.channel) {
    // Mired count the other way round than kelvin: low values are cold.
    ColorChannel.COLOR_TEMPERATURE -> if (spec.isMired) WARM_TO_COLD.reversed() else WARM_TO_COLD
    ColorChannel.HUE -> HUES
    ColorChannel.BRIGHTNESS -> null
}

/**
 * How a value of a `colorpicker` slider is shown if the device counts in a unit
 * few people know: mired in kelvin, the steps of a hue in degrees. Null if it is shown as it is.
 */
internal fun shownValue(spec: WidgetSpec.ColorSlider): ((Double) -> Int)? = when {
    // Rounded to tens: one mired is between 4 and 40 kelvin.
    spec.isMired -> { mired -> (KELVIN_TIMES_MIRED / mired.coerceAtLeast(1.0) / 10).roundToInt() * 10 }
    // Hue lamps count from 0 to 65535.
    spec.channel == ColorChannel.HUE && spec.max > FULL_CIRCLE -> { hue -> (hue / spec.max * FULL_CIRCLE).roundToInt() }
    else -> null
}

private val WidgetSpec.ColorSlider.isMired: Boolean
    get() = channel == ColorChannel.COLOR_TEMPERATURE && max < MAX_MIRED

/** The colour of the track at [value]; null for a plain track. */
internal fun trackColorAt(spec: WidgetSpec.ColorSlider, value: Double): Color? {
    val colors = trackColors(spec) ?: return null
    val position = (spec.valueScale() ?: return null).toPosition(value) * colors.lastIndex
    val index = position.toInt().coerceAtMost(colors.lastIndex - 1)
    return lerp(colors[index], colors[index + 1], position - index)
}

private val WARM_TO_COLD =
    listOf(Color(0xFFFF9A3C), Color(0xFFFFD9A8), Color(0xFFFFF3E2), Color(0xFFDFE9FF), Color(0xFFB9D2FF))
private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/** Up to this many steps a slider shows tick marks and vibrates at each; more would merge into a line. */
private const val MAX_TICKED_STEPS = 20
private const val MAX_SNAPPED_STEPS = 100
private const val MAX_MIRED = 1000
/** Kelvin = 1,000,000 / mired, and the other way round. */
private const val KELVIN_TIMES_MIRED = 1_000_000.0
private const val FULL_CIRCLE = 360.0
private const val PERCENT = 100.0
private const val SENT_MS = 1_000L
private const val DRAGGED_TEXT_SCALE = 1.5f
private const val DISABLED_TRACK_ALPHA = 0.38f
private const val MARK_ALPHA = 0.6f
private val MARK_HEIGHT = 32.dp
