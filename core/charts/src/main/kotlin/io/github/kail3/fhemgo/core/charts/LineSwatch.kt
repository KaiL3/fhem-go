package io.github.kail3.fhemgo.core.charts

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.LineStyle
import io.github.kail3.fhemgo.core.model.LineType
import io.github.kail3.fhemgo.core.model.PlotLine

/**
 * A short sample of [line] as the chart draws it: colour, dots, width, fill
 * or marks. Two lines of the same colour, such as `l0` and `l0dot`, stay apart
 * in the legend and the table (docs/06-charts.md, 6.5). Decorative: the line
 * title always stands next to it.
 */
@Composable
internal fun LineSwatch(line: PlotLine, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        // Never thinner than 2 dp, so that dots stay visible; thicker lines stay thicker.
        val stroke = line.strokeWidthDp().coerceAtLeast(2f).dp.toPx()
        val middle = size.height / 2
        when (line.type) {
            LineType.Points -> for (i in 0 until 3) {
                drawCircle(color, radius = stroke, center = Offset(size.width * (2 * i + 1) / 6, middle))
            }
            LineType.Bars -> {
                val barWidth = size.width / 4
                drawRect(color, topLeft = Offset(barWidth / 2, middle), size = Size(barWidth, size.height - middle))
                drawRect(color, topLeft = Offset(barWidth * 2.5f, 0f), size = Size(barWidth, size.height))
            }
            LineType.Needles -> for (i in 0 until 3) {
                val x = size.width * (2 * i + 1) / 6
                val height = size.height * (if (i == 1) 1f else 0.6f)
                drawLine(color, Offset(x, size.height), Offset(x, size.height - height), strokeWidth = stroke)
            }
            else -> {
                if (line.style == LineStyle.Filled) {
                    drawRect(color.copy(alpha = FILL_ALPHA * 2), topLeft = Offset(0f, middle), size = Size(size.width, size.height - middle))
                }
                drawLine(
                    color,
                    Offset(stroke / 2, middle),
                    Offset(size.width - stroke / 2, middle),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                    pathEffect = if (line.style == LineStyle.Dotted) dotPattern(density) else null,
                )
            }
        }
    }
}
