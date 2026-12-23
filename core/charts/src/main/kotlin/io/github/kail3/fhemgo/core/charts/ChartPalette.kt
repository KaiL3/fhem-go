package io.github.kail3.fhemgo.core.charts

import androidx.compose.ui.graphics.Color

/**
 * The fixed chart palette (docs/06-charts.md, 6.5): eight hues in a fixed
 * order, checked for distinctness, stepped separately for light and dark
 * surfaces; slot 8 is the neutral grey of FHEM's `l8`.
 */
class ChartPalette private constructor(private val colors: List<Color>) {

    fun color(slot: Int): Color = colors[slot.coerceIn(0, colors.lastIndex)]

    companion object {
        val LIGHT = ChartPalette(
            listOf(
                Color(0xFF257DE0),
                Color(0xFFF47230),
                Color(0xFF00B894),
                Color(0xFFF2A600),
                Color(0xFFEE7FAC),
                Color(0xFF008A17),
                Color(0xFF6A4CE2),
                Color(0xFFEC4647),
                Color(0xFF7D7D7D),
            ),
        )
        val DARK = ChartPalette(
            listOf(
                Color(0xFF338CED),
                Color(0xFFE76624),
                Color(0xFF00A888),
                Color(0xFFD28E05),
                Color(0xFFE24D8B),
                Color(0xFF0AAC23),
                Color(0xFF9887EF),
                Color(0xFFEB6263),
                Color(0xFF9E9E9E),
            ),
        )
    }
}
