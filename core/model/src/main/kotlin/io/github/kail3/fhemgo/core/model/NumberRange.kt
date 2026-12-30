package io.github.kail3.fhemgo.core.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The numbers a set command takes: [min] to [max] in steps of [step], sent with [decimals]. */
data class NumberRange(
    val min: Double,
    val step: Double,
    val max: Double,
    val decimals: Int,
) {
    /** [value] as it is sent to FHEM. */
    fun textOf(value: Double): String =
        if (decimals == 0) value.roundToInt().toString() else "%.${decimals}f".format(Locale.ROOT, value)

    /** The step nearest to [value]. */
    fun snap(value: Double): Double = (min + ((value - min) / step).roundToInt() * step).coerceIn(min, max)

    /** The next step above or below [value], which need not be a step itself. */
    fun next(value: Double, up: Boolean): Double {
        val steps = (value - min) / step
        val next = if (up) floor(steps + TOLERANCE) + 1 else ceil(steps - TOLERANCE) - 1
        return (min + next * step).coerceIn(min, max)
    }
}

/**
 * The range of a linear numeric widget or of a value list such as
 * `off,on,5.0,5.5,…,30.0` with evenly spaced numbers; null for other widgets.
 */
fun WidgetSpec.numberRange(): NumberRange? = when (this) {
    is WidgetSpec.Slider -> NumberRange(min, step, max, decimalsOf(step, isFloat))
    is WidgetSpec.SelectNumbers -> if (isLogarithmic) null else NumberRange(min, step, max, decimals)
    is WidgetSpec.Knob -> NumberRange(min, step, max, decimalsOf(step, isFloat = false))
    is WidgetSpec.Select -> listRange(options)
    else -> null
}?.takeIf { it.max > it.min && it.step > 0 }

private fun listRange(options: List<String>): NumberRange? {
    val texts = options.filter { it.toDoubleOrNull() != null }
    if (texts.size < MIN_LIST_NUMBERS) return null
    val numbers = texts.map { it.toDouble() }
    val step = numbers[1] - numbers[0]
    val range = NumberRange(numbers.first(), step, numbers.last(), texts.first().substringAfter('.', "").length)
    // Only values that are in the list may be sent, written as FHEM lists them.
    val isEven = numbers.zipWithNext().all { (a, b) -> abs(b - a - step) < TOLERANCE }
    return range.takeIf { isEven && texts.zip(numbers).all { (text, number) -> range.textOf(number) == text } }
}

/** The decimals of a slider's values as in `fhemweb.js`: those of [step], at least one with [isFloat]. */
fun decimalsOf(step: Double, isFloat: Boolean): Int {
    if (!isFloat && step == step.roundToInt().toDouble()) return 0
    val text = step.toBigDecimal().stripTrailingZeros().toPlainString()
    return text.substringAfter('.', "").length.coerceIn(if (isFloat) 1 else 0, MAX_DECIMALS)
}

private const val TOLERANCE = 1e-6
private const val MIN_LIST_NUMBERS = 3
private const val MAX_DECIMALS = 3
