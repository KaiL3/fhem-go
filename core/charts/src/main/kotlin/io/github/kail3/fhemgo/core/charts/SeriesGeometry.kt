package io.github.kail3.fhemgo.core.charts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import io.github.kail3.fhemgo.core.model.ChartSeries
import io.github.kail3.fhemgo.core.model.LineType
import kotlin.math.floor

/** Index range of the points between [start] and [end], plus one point on each side so lines reach the edges. */
internal fun ChartSeries.visibleRange(start: Long, end: Long): IntRange {
    if (isEmpty) return IntRange.EMPTY
    val first = (lowerBound(times, start) - 1).coerceAtLeast(0)
    val last = (lowerBound(times, end + 1)).coerceAtMost(size - 1)
    return first..last
}

/** The index of the point shown at [time]: the last one before it for steps, else the nearest. */
internal fun ChartSeries.indexAt(time: Long, stepped: Boolean): Int? {
    if (isEmpty) return null
    val next = lowerBound(times, time)
    if (stepped) return if (next < size && times[next] == time) next else (next - 1).takeIf { it >= 0 }
    if (next >= size) return size - 1
    if (next == 0) return 0
    return if (time - times[next - 1] <= times[next] - time) next - 1 else next
}

/** First index whose time is not smaller than [value]. */
private fun lowerBound(times: LongArray, value: Long): Int {
    var low = 0
    var high = times.size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (times[middle] < value) low = middle + 1 else high = middle
    }
    return low
}

/**
 * Points of a series in pixels, reduced to first, lowest, highest and last
 * point per pixel column (an M4 reduction). This keeps peaks and steps exact
 * and works on the arrays without allocating per point, so zooming and
 * panning stay smooth with tens of thousands of points.
 */
internal class PixelPoints(val x: FloatArray, val y: FloatArray, val size: Int)

internal fun reduceToPixels(
    series: ChartSeries,
    range: IntRange,
    xOf: (Long) -> Float,
    yOf: (Double) -> Float,
): PixelPoints {
    val count = range.last - range.first + 1
    if (count <= 0) return PixelPoints(FloatArray(0), FloatArray(0), 0)
    val xs = FloatArray(minOf(count, MAX_RAW) * 4)
    val ys = FloatArray(xs.size)
    var size = 0
    fun add(x: Float, y: Float) {
        if (size < xs.size) {
            xs[size] = x
            ys[size] = y
            size++
        }
    }
    if (count <= MAX_RAW) {
        // Few points: keep them all.
        for (index in range) add(xOf(series.times[index]), yOf(series.values[index]))
        return PixelPoints(xs, ys, size)
    }
    var column = Float.NaN
    var firstY = 0f
    var minY = 0f
    var maxY = 0f
    var lastY = 0f
    var columnX = 0f
    fun flush() {
        if (column.isNaN()) return
        add(columnX, firstY)
        if (minY != firstY) add(columnX, minY)
        if (maxY != minY && maxY != firstY) add(columnX, maxY)
        if (lastY != maxY && lastY != minY) add(columnX, lastY)
    }
    for (index in range) {
        val x = xOf(series.times[index])
        val y = yOf(series.values[index])
        val pixel = floor(x)
        if (pixel != column) {
            flush()
            column = pixel
            columnX = x
            firstY = y
            minY = y
            maxY = y
        } else {
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        lastY = y
    }
    flush()
    return PixelPoints(xs, ys, size)
}

/** The outline of a line in pixels for the gnuplot `with` types (docs/06-charts.md, 6.5). */
internal fun linePath(points: PixelPoints, type: LineType): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    val x = points.x
    val y = points.y
    when (type) {
        LineType.Steps -> {
            path.moveTo(x[0], y[0])
            for (i in 1 until n) {
                path.lineTo(x[i], y[i - 1])
                path.lineTo(x[i], y[i])
            }
        }
        LineType.FSteps -> {
            path.moveTo(x[0], y[0])
            for (i in 1 until n) {
                path.lineTo(x[i - 1], y[i])
                path.lineTo(x[i], y[i])
            }
        }
        LineType.HiSteps -> {
            path.moveTo(x[0], y[0])
            for (i in 1 until n) {
                val middle = (x[i - 1] + x[i]) / 2
                path.lineTo(middle, y[i - 1])
                path.lineTo(middle, y[i])
                path.lineTo(x[i], y[i])
            }
        }
        LineType.HorizontalFrom -> for (i in 0 until n - 1) {
            path.moveTo(x[i], y[i])
            path.lineTo(x[i + 1], y[i])
        }
        LineType.HorizontalTo -> for (i in 1 until n) {
            path.moveTo(x[i - 1], y[i])
            path.lineTo(x[i], y[i])
        }
        LineType.Smooth -> if (n > 2 && n * 2 < (x[n - 1] - x[0])) monotoneCubic(path, x, y, n) else polyline(path, x, y, n)
        else -> polyline(path, x, y, n)
    }
    return path
}

/** The line closed down to [bottom], for `l<n>fill` areas; null for types without an area. */
internal fun areaPath(points: PixelPoints, type: LineType, bottom: Float): Path? {
    if (points.size < 2) return null
    if (type in setOf(LineType.Points, LineType.Needles, LineType.Bars, LineType.HorizontalFrom, LineType.HorizontalTo)) return null
    val path = linePath(points, type)
    path.lineTo(points.x[points.size - 1], bottom)
    path.lineTo(points.x[0], bottom)
    path.close()
    return path
}

internal fun pointOffsets(points: PixelPoints): List<Offset> = List(points.size) { Offset(points.x[it], points.y[it]) }

private fun polyline(path: Path, x: FloatArray, y: FloatArray, n: Int) {
    path.moveTo(x[0], y[0])
    for (i in 1 until n) path.lineTo(x[i], y[i])
}

/** Monotone cubic interpolation (Fritsch–Carlson): smooth without overshooting the data. */
private fun monotoneCubic(path: Path, x: FloatArray, y: FloatArray, n: Int) {
    val slopes = FloatArray(n - 1) { i -> (y[i + 1] - y[i]) / (x[i + 1] - x[i]).coerceAtLeast(MIN_DX) }
    val tangents = FloatArray(n)
    tangents[0] = slopes[0]
    tangents[n - 1] = slopes[n - 2]
    for (i in 1 until n - 1) {
        tangents[i] = if (slopes[i - 1] * slopes[i] <= 0f) 0f else (slopes[i - 1] + slopes[i]) / 2
    }
    for (i in 0 until n - 1) {
        if (slopes[i] == 0f) {
            tangents[i] = 0f
            tangents[i + 1] = 0f
            continue
        }
        val a = tangents[i] / slopes[i]
        val b = tangents[i + 1] / slopes[i]
        val sum = a * a + b * b
        if (sum > 9f) {
            val t = 3f / kotlin.math.sqrt(sum)
            tangents[i] = t * a * slopes[i]
            tangents[i + 1] = t * b * slopes[i]
        }
    }
    path.moveTo(x[0], y[0])
    for (i in 0 until n - 1) {
        val dx = (x[i + 1] - x[i]) / 3
        path.cubicTo(x[i] + dx, y[i] + tangents[i] * dx, x[i + 1] - dx, y[i + 1] - tangents[i + 1] * dx, x[i + 1], y[i + 1])
    }
}

private const val MAX_RAW = 2_000
private const val MIN_DX = 0.001f
