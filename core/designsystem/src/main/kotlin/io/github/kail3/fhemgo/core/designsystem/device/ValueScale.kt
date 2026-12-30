package io.github.kail3.fhemgo.core.designsystem.device

import io.github.kail3.fhemgo.core.model.WidgetSpec
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The values of a slider and their place on its track, from 0 to 1
 * (docs/05-ui-ux.md, 5.5): values snap to [step] and are sent with
 * [decimals]. Logarithmic scales spread the low values.
 */
internal data class ValueScale(
    val min: Double,
    val step: Double,
    val max: Double,
    val decimals: Int,
    val logarithmic: Boolean = false,
) {
    private val isLogarithmic = logarithmic && min > 0

    fun toPosition(value: Double): Float {
        val inRange = value.coerceIn(min, max)
        return if (isLogarithmic) {
            ((log10(inRange) - log10(min)) / (log10(max) - log10(min))).toFloat()
        } else {
            ((inRange - min) / (max - min)).toFloat()
        }
    }

    fun toValue(position: Float): Double {
        val raw = if (isLogarithmic) {
            10.0.pow(log10(min) + position * (log10(max) - log10(min)))
        } else {
            min + position * (max - min)
        }
        val snapped = if (step > 0) min + ((raw - min) / step).roundToInt() * step else raw
        return snapped.coerceIn(min, max)
    }

    /** The value at [position] as it is sent to FHEM. */
    fun textAt(position: Float): String {
        val value = toValue(position)
        return if (decimals == 0) value.roundToInt().toString() else "%.${decimals}f".format(Locale.ROOT, value)
    }
}

/** The scale of a numeric widget; null for other widgets and for an empty range. */
internal fun WidgetSpec.valueScale(): ValueScale? = when (this) {
    is WidgetSpec.Slider -> ValueScale(min, step, max, decimals(step, isFloat))
    is WidgetSpec.SelectNumbers -> ValueScale(min, step, max, decimals, isLogarithmic)
    is WidgetSpec.Knob -> ValueScale(min, step, max, decimals(step, false))
    is WidgetSpec.ColorSlider -> ValueScale(min, step, max, decimals(step, false))
    else -> null
}?.takeIf { it.max > it.min }

private fun decimals(step: Double, isFloat: Boolean): Int {
    if (!isFloat && step == step.roundToInt().toDouble()) return 0
    val text = step.toBigDecimal().stripTrailingZeros().toPlainString()
    return text.substringAfter('.', "").length.coerceIn(if (isFloat) 1 else 0, 3)
}
