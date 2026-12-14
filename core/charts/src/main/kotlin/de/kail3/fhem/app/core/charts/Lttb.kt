package de.kail3.fhem.app.core.charts

import kotlin.math.abs

/** One sample of a series; [x] is time (e.g. epoch milliseconds), [y] the value. */
data class ChartPoint(val x: Double, val y: Double)

/**
 * Largest-Triangle-Three-Buckets downsampling (Steinarsson, 2013).
 *
 * Reduces [points] (sorted by x) to [threshold] points while keeping the
 * visual shape, including peaks. The chart renderer reduces every series to
 * about two points per pixel before drawing (docs/06-charts.md, section 6.5).
 */
fun downsampleLttb(points: List<ChartPoint>, threshold: Int): List<ChartPoint> {
    if (threshold >= points.size || threshold < 3) return points

    val sampled = ArrayList<ChartPoint>(threshold)
    // First and last point are always kept; the rest is split into buckets.
    val bucketSize = (points.size - 2).toDouble() / (threshold - 2)
    var previous = 0
    sampled += points.first()

    for (bucket in 0 until threshold - 2) {
        // The average of the next bucket is the third corner of the triangle.
        val nextStart = ((bucket + 1) * bucketSize).toInt() + 1
        val nextEnd = minOf(((bucket + 2) * bucketSize).toInt() + 1, points.size)
        var avgX = 0.0
        var avgY = 0.0
        for (j in nextStart until nextEnd) {
            avgX += points[j].x
            avgY += points[j].y
        }
        val count = nextEnd - nextStart
        avgX /= count
        avgY /= count

        // Pick the point of the current bucket that spans the largest triangle.
        val start = (bucket * bucketSize).toInt() + 1
        val end = ((bucket + 1) * bucketSize).toInt() + 1
        val anchor = points[previous]
        var maxArea = -1.0
        var selected = start
        for (j in start until end) {
            val area = abs(
                (anchor.x - avgX) * (points[j].y - anchor.y) -
                    (anchor.x - points[j].x) * (avgY - anchor.y),
            )
            if (area > maxArea) {
                maxArea = area
                selected = j
            }
        }
        sampled += points[selected]
        previous = selected
    }

    sampled += points.last()
    return sampled
}
