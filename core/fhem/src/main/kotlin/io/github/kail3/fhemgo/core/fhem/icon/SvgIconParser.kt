package io.github.kail3.fhemgo.core.fhem.icon

import io.github.kail3.fhemgo.core.model.FhemIconImage
import io.github.kail3.fhemgo.core.model.VectorPath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Reads the subset of SVG that FHEM's icons use (`fhemSVG`, `openautomation`):
 * `path`, `rect`, `circle`, `ellipse`, `polygon`, `polyline` and `line` inside
 * nested `g` elements with `transform`, `fill`, `stroke` and `style`.
 *
 * Server data is untrusted (docs/04-security.md, 4.1): the parser only scans
 * tags and numbers, never resolves entities, references or scripts, and
 * gives up on oversized input.
 */
object SvgIconParser {

    private const val MAX_LENGTH = 512 * 1024
    private const val MAX_PATHS = 2000
    private const val BLACK = 0xFF000000.toInt()

    private val TAG = Regex("<(/?)([A-Za-z][A-Za-z0-9:_-]*)([^>]*?)(/?)>", RegexOption.DOT_MATCHES_ALL)
    private val ATTRIBUTE = Regex("""([A-Za-z_:][A-Za-z0-9_:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val SKIPPED_CONTAINERS = setOf("defs", "metadata", "clipPath", "mask", "symbol", "pattern", "style", "script", "title", "desc", "text", "linearGradient", "radialGradient", "marker")

    /** @return null if [svg] is not an SVG or contains nothing drawable. */
    fun parse(svg: String): FhemIconImage.Vector? {
        if (svg.length > MAX_LENGTH) return null
        val text = svg.replace(COMMENT, "")
        val stack = ArrayDeque<Context>()
        var root: Context? = null
        var viewport: Pair<Float, Float>? = null
        var skipDepth = 0
        val paths = mutableListOf<VectorPath>()

        for (match in TAG.findAll(text)) {
            val closing = match.groupValues[1] == "/"
            val name = match.groupValues[2].substringAfter(':')
            val selfClosing = match.groupValues[4] == "/"
            if (closing) {
                if (skipDepth > 0) {
                    if (name in SKIPPED_CONTAINERS) skipDepth--
                } else if (name == "g" || name == "svg" || name == "a") {
                    stack.removeLastOrNull()
                }
                continue
            }
            if (skipDepth > 0) {
                if (name in SKIPPED_CONTAINERS && !selfClosing) skipDepth++
                continue
            }
            if (name in SKIPPED_CONTAINERS) {
                if (!selfClosing) skipDepth++
                continue
            }
            val attributes = attributes(match.groupValues[3])
            val parent = stack.lastOrNull() ?: Context.ROOT
            when (name) {
                "svg" -> {
                    if (root == null) {
                        val (context, size) = rootContext(attributes)
                        root = context
                        viewport = size
                        if (!selfClosing) stack.addLast(context)
                    }
                }
                "g", "a" -> if (!selfClosing) stack.addLast(parent.child(attributes))
                else -> {
                    if (root == null) continue
                    val context = parent.child(attributes)
                    val data = shapePath(name, attributes) ?: continue
                    val transformed = PathData.transform(data, context.matrix) ?: continue
                    val fill = context.fill
                    val stroke = context.stroke
                    if (fill == null && stroke == null) continue
                    paths += VectorPath(
                        pathData = transformed,
                        fill = fill,
                        stroke = stroke,
                        strokeWidth = context.strokeWidth * context.matrix.scale(),
                        evenOdd = context.evenOdd,
                    )
                    if (paths.size > MAX_PATHS) return null
                }
            }
        }
        val (width, height) = viewport ?: return null
        return if (paths.isEmpty()) null else FhemIconImage.Vector(width, height, paths)
    }

    /** Inherited presentation attributes and the accumulated transformation. */
    private data class Context(
        val matrix: Matrix,
        val fill: Int?,
        val stroke: Int?,
        val strokeWidth: Float,
        val evenOdd: Boolean,
        val opacity: Float,
    ) {
        fun child(attributes: Map<String, String>): Context {
            val style = styleOf(attributes)
            val transform = attributes["transform"]?.let(Matrix::parse) ?: Matrix.IDENTITY
            val opacity = opacity * (style["opacity"]?.toFloatOrNull() ?: 1f)
            return Context(
                matrix = matrix.times(transform),
                // "none" sets no colour; only a missing attribute inherits.
                fill = if ("fill" in style) colorOf(style.getValue("fill"), fill) else fill,
                stroke = if ("stroke" in style) colorOf(style.getValue("stroke"), stroke) else stroke,
                strokeWidth = style["stroke-width"]?.let(::number) ?: strokeWidth,
                evenOdd = style["fill-rule"]?.let { it == "evenodd" } ?: evenOdd,
                opacity = opacity,
            ).let { context ->
                // Fully transparent shapes are not drawn.
                if (opacity <= 0.01f || style["display"] == "none" || style["visibility"] == "hidden") {
                    context.copy(fill = null, stroke = null)
                } else {
                    context
                }
            }
        }

        companion object {
            /** SVG defaults: black fill, no stroke. */
            val ROOT = Context(Matrix.IDENTITY, BLACK, null, 1f, evenOdd = false, opacity = 1f)
        }
    }

    private fun rootContext(attributes: Map<String, String>): Pair<Context, Pair<Float, Float>> {
        val viewBox = attributes["viewBox"]?.let(::numbers)?.takeIf { it.size == 4 && it[2] > 0 && it[3] > 0 }
        val width = attributes["width"]?.let(::number)
        val height = attributes["height"]?.let(::number)
        val size = when {
            viewBox != null -> viewBox[2] to viewBox[3]
            width != null && height != null && width > 0 && height > 0 -> width to height
            else -> 24f to 24f
        }
        val shift = if (viewBox != null) Matrix(1f, 0f, 0f, 1f, -viewBox[0], -viewBox[1]) else Matrix.IDENTITY
        val context = Context.ROOT.child(attributes - "transform").copy(matrix = shift)
        return context to size
    }

    private fun shapePath(name: String, a: Map<String, String>): String? {
        fun n(key: String) = a[key]?.let(::number) ?: 0f
        return when (name) {
            "path" -> a["d"]
            "rect" -> {
                val (x, y, w, h) = listOf(n("x"), n("y"), n("width"), n("height"))
                if (w <= 0f || h <= 0f) null else "M$x $y h$w v$h h${-w} z"
            }
            "circle" -> ellipse(n("cx"), n("cy"), n("r"), n("r"))
            "ellipse" -> ellipse(n("cx"), n("cy"), n("rx"), n("ry"))
            "line" -> "M${n("x1")} ${n("y1")} L${n("x2")} ${n("y2")}"
            "polygon", "polyline" -> {
                val points = a["points"]?.let(::numbers) ?: return null
                if (points.size < 4) return null
                buildString {
                    append("M${points[0]} ${points[1]}")
                    for (i in 2 until points.size - 1 step 2) append(" L${points[i]} ${points[i + 1]}")
                    if (name == "polygon") append(" z")
                }
            }
            else -> null
        }
    }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float): String? =
        if (rx <= 0f || ry <= 0f) null
        else "M${cx - rx} $cy A$rx $ry 0 1 0 ${cx + rx} $cy A$rx $ry 0 1 0 ${cx - rx} $cy z"

    private fun attributes(text: String): Map<String, String> =
        ATTRIBUTE.findAll(text).associate { m -> m.groupValues[1] to (m.groups[2]?.value ?: m.groupValues[3]) }

    /** `style="fill:none;stroke:#000"` wins over the attributes of the same name. */
    private fun styleOf(attributes: Map<String, String>): Map<String, String> {
        val result = HashMap<String, String>()
        for (key in listOf("fill", "stroke", "stroke-width", "fill-rule", "opacity", "display", "visibility")) {
            attributes[key]?.let { result[key] = it.trim() }
        }
        attributes["style"]?.split(';')?.forEach { declaration ->
            val key = declaration.substringBefore(':').trim()
            val value = declaration.substringAfter(':', "").trim()
            if (key.isNotEmpty() && value.isNotEmpty()) result[key] = value
        }
        return result
    }

    /** null for `none`; gradients and unknown values count as black, `currentColor` keeps [inherited]. */
    private fun colorOf(value: String, inherited: Int?): Int? {
        val v = value.trim().lowercase()
        return when {
            v == "none" || v == "transparent" -> null
            v == "currentcolor" || v == "inherit" -> inherited ?: BLACK
            v.startsWith("#") -> hexColor(v.substring(1)) ?: BLACK
            v.startsWith("rgb(") -> {
                val parts = v.removePrefix("rgb(").removeSuffix(")").split(',').map { it.trim() }
                val channels = parts.map { part ->
                    if (part.endsWith("%")) (part.removeSuffix("%").toFloatOrNull() ?: 0f) * 2.55f else part.toFloatOrNull() ?: 0f
                }.map { it.toInt().coerceIn(0, 255) }
                if (channels.size == 3) argb(channels[0], channels[1], channels[2]) else BLACK
            }
            else -> NAMED_COLORS[v] ?: BLACK
        }
    }

    private fun hexColor(hex: String): Int? = when (hex.length) {
        3 -> hex.toIntOrNull(16)?.let { argb((it shr 8 and 0xF) * 17, (it shr 4 and 0xF) * 17, (it and 0xF) * 17) }
        6 -> hex.toIntOrNull(16)?.let { (0xFF shl 24) or it }
        else -> null
    }

    private fun argb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private val NAMED_COLORS = mapOf(
        "black" to argb(0, 0, 0), "white" to argb(255, 255, 255), "red" to argb(255, 0, 0),
        "green" to argb(0, 128, 0), "blue" to argb(0, 0, 255), "yellow" to argb(255, 255, 0),
        "orange" to argb(255, 165, 0), "gray" to argb(128, 128, 128), "grey" to argb(128, 128, 128),
    )

    private val NUMBER = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")

    private fun numbers(text: String): List<Float> = NUMBER.findAll(text).mapNotNull { it.value.toFloatOrNull() }.toList()

    /** A length such as `468pt` or `24px`; units are ignored, as only proportions matter. */
    private fun number(text: String): Float? = NUMBER.find(text)?.value?.toFloatOrNull()

    /** Affine transformation `[a c e; b d f; 0 0 1]`. */
    internal data class Matrix(val a: Float, val b: Float, val c: Float, val d: Float, val e: Float, val f: Float) {

        operator fun times(o: Matrix) = Matrix(
            a * o.a + c * o.b, b * o.a + d * o.b,
            a * o.c + c * o.d, b * o.c + d * o.d,
            a * o.e + c * o.f + e, b * o.e + d * o.f + f,
        )

        fun x(px: Float, py: Float) = a * px + c * py + e
        fun y(px: Float, py: Float) = b * px + d * py + f

        /** Mean scale factor, for stroke widths. */
        fun scale(): Float = sqrt(abs(a * d - b * c))

        companion object {
            val IDENTITY = Matrix(1f, 0f, 0f, 1f, 0f, 0f)
            private val FUNCTION = Regex("(matrix|translate|scale|rotate|skewX|skewY)\\s*\\(([^)]*)\\)")

            fun parse(text: String): Matrix = FUNCTION.findAll(text).fold(IDENTITY) { acc, m ->
                val v = numbers(m.groupValues[2])
                acc * when (m.groupValues[1]) {
                    "matrix" -> if (v.size >= 6) Matrix(v[0], v[1], v[2], v[3], v[4], v[5]) else IDENTITY
                    "translate" -> Matrix(1f, 0f, 0f, 1f, v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f })
                    "scale" -> v.getOrElse(0) { 1f }.let { sx -> Matrix(sx, 0f, 0f, v.getOrElse(1) { sx }, 0f, 0f) }
                    "rotate" -> {
                        val angle = v.getOrElse(0) { 0f } * PI.toFloat() / 180f
                        val rotation = Matrix(cos(angle), sin(angle), -sin(angle), cos(angle), 0f, 0f)
                        if (v.size >= 3) {
                            Matrix(1f, 0f, 0f, 1f, v[1], v[2]) * rotation * Matrix(1f, 0f, 0f, 1f, -v[1], -v[2])
                        } else {
                            rotation
                        }
                    }
                    "skewX" -> Matrix(1f, 0f, tan(v.getOrElse(0) { 0f } * PI.toFloat() / 180f), 1f, 0f, 0f)
                    "skewY" -> Matrix(1f, tan(v.getOrElse(0) { 0f } * PI.toFloat() / 180f), 0f, 1f, 0f, 0f)
                    else -> IDENTITY
                }
            }
        }
    }

    /** Path data: parse, make absolute, turn arcs into curves, transform, write. */
    internal object PathData {

        private const val MAX_SEGMENTS = 20_000

        fun transform(data: String, matrix: Matrix): String? {
            val tokens = Tokenizer(data)
            val out = StringBuilder()
            var command = ' '
            var x = 0f
            var y = 0f
            var startX = 0f
            var startY = 0f
            var lastControlX = 0f
            var lastControlY = 0f
            var lastWasCubic = false
            var lastWasQuad = false
            var segments = 0

            fun point(px: Float, py: Float) {
                out.append(fmt(matrix.x(px, py))).append(' ').append(fmt(matrix.y(px, py))).append(' ')
            }

            while (true) {
                if (++segments > MAX_SEGMENTS) return null
                val next = tokens.command()
                if (next != null) {
                    command = next
                } else if (!tokens.hasNumber()) {
                    break
                } else if (command == 'M') {
                    command = 'L'
                } else if (command == 'm') {
                    command = 'l'
                }
                if (command == ' ') return null
                val relative = command.isLowerCase()
                val ox = if (relative) x else 0f
                val oy = if (relative) y else 0f
                var cubic = false
                var quad = false
                when (command.uppercaseChar()) {
                    'M' -> {
                        x = ox + (tokens.number() ?: return null); y = oy + (tokens.number() ?: return null)
                        startX = x; startY = y
                        out.append('M'); point(x, y)
                    }
                    'L' -> {
                        x = ox + (tokens.number() ?: return null); y = oy + (tokens.number() ?: return null)
                        out.append('L'); point(x, y)
                    }
                    'H' -> {
                        x = ox + (tokens.number() ?: return null)
                        out.append('L'); point(x, y)
                    }
                    'V' -> {
                        y = oy + (tokens.number() ?: return null)
                        out.append('L'); point(x, y)
                    }
                    'C', 'S' -> {
                        val (x1, y1) = if (command.uppercaseChar() == 'C') {
                            (ox + (tokens.number() ?: return null)) to (oy + (tokens.number() ?: return null))
                        } else if (lastWasCubic) {
                            (2 * x - lastControlX) to (2 * y - lastControlY)
                        } else {
                            x to y
                        }
                        val x2 = ox + (tokens.number() ?: return null)
                        val y2 = oy + (tokens.number() ?: return null)
                        x = ox + (tokens.number() ?: return null); y = oy + (tokens.number() ?: return null)
                        out.append('C'); point(x1, y1); point(x2, y2); point(x, y)
                        lastControlX = x2; lastControlY = y2; cubic = true
                    }
                    'Q', 'T' -> {
                        val (x1, y1) = if (command.uppercaseChar() == 'Q') {
                            (ox + (tokens.number() ?: return null)) to (oy + (tokens.number() ?: return null))
                        } else if (lastWasQuad) {
                            (2 * x - lastControlX) to (2 * y - lastControlY)
                        } else {
                            x to y
                        }
                        x = ox + (tokens.number() ?: return null); y = oy + (tokens.number() ?: return null)
                        out.append('Q'); point(x1, y1); point(x, y)
                        lastControlX = x1; lastControlY = y1; quad = true
                    }
                    'A' -> {
                        val rx = tokens.number() ?: return null
                        val ry = tokens.number() ?: return null
                        val rotation = tokens.number() ?: return null
                        val largeArc = tokens.flag() ?: return null
                        val sweep = tokens.flag() ?: return null
                        val ex = ox + (tokens.number() ?: return null)
                        val ey = oy + (tokens.number() ?: return null)
                        for (curve in arcToCubics(x, y, rx, ry, rotation, largeArc, sweep, ex, ey)) {
                            out.append('C'); point(curve[0], curve[1]); point(curve[2], curve[3]); point(curve[4], curve[5])
                        }
                        x = ex; y = ey
                    }
                    'Z' -> {
                        out.append("Z ")
                        x = startX; y = startY
                    }
                    else -> return null
                }
                lastWasCubic = cubic
                lastWasQuad = quad
            }
            return out.toString().trim().ifEmpty { null }
        }

        private fun fmt(value: Float): String {
            val rounded = Math.round(value * 1000f) / 1000f
            return if (rounded == rounded.toLong().toFloat()) rounded.toLong().toString() else rounded.toString()
        }

        /** Endpoint parameterisation to centre form, then one cubic per quarter turn (SVG spec, F.6). */
        private fun arcToCubics(
            x1: Float, y1: Float, rxIn: Float, ryIn: Float, angle: Float,
            largeArc: Boolean, sweep: Boolean, x2: Float, y2: Float,
        ): List<FloatArray> {
            var rx = abs(rxIn.toDouble())
            var ry = abs(ryIn.toDouble())
            if (rx == 0.0 || ry == 0.0 || (x1 == x2 && y1 == y2)) {
                return listOf(floatArrayOf(x1, y1, x2, y2, x2, y2))
            }
            val phi = angle * PI / 180
            val cosPhi = cos(phi)
            val sinPhi = sin(phi)
            val dx = (x1 - x2) / 2.0
            val dy = (y1 - y2) / 2.0
            val x1p = cosPhi * dx + sinPhi * dy
            val y1p = -sinPhi * dx + cosPhi * dy
            val lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
            if (lambda > 1) {
                rx *= sqrt(lambda)
                ry *= sqrt(lambda)
            }
            val numerator = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
            val denominator = rx * rx * y1p * y1p + ry * ry * x1p * x1p
            var factor = sqrt((numerator / denominator).coerceAtLeast(0.0))
            if (largeArc == sweep) factor = -factor
            val cxp = factor * rx * y1p / ry
            val cyp = -factor * ry * x1p / rx
            val cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0
            val cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0

            fun angleOf(ux: Double, uy: Double, vx: Double, vy: Double): Double =
                atan2(ux * vy - uy * vx, ux * vx + uy * vy)

            val theta1 = angleOf(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
            var delta = angleOf((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
            if (!sweep && delta > 0) delta -= 2 * PI
            if (sweep && delta < 0) delta += 2 * PI

            val count = ceil(abs(delta) / (PI / 2)).toInt().coerceAtLeast(1)
            val step = delta / count
            val k = 4.0 / 3.0 * tan(step / 4)
            val curves = ArrayList<FloatArray>(count)
            var t = theta1
            repeat(count) {
                val cos1 = cos(t)
                val sin1 = sin(t)
                val cos2 = cos(t + step)
                val sin2 = sin(t + step)
                // Points on the unit circle, then scaled, rotated and moved onto the ellipse.
                fun px(ux: Double, uy: Double) = (cx + rx * ux * cosPhi - ry * uy * sinPhi).toFloat()
                fun py(ux: Double, uy: Double) = (cy + rx * ux * sinPhi + ry * uy * cosPhi).toFloat()
                val c1x = cos1 - k * sin1
                val c1y = sin1 + k * cos1
                val c2x = cos2 + k * sin2
                val c2y = sin2 - k * cos2
                curves += floatArrayOf(px(c1x, c1y), py(c1x, c1y), px(c2x, c2y), py(c2x, c2y), px(cos2, sin2), py(cos2, sin2))
                t += step
            }
            // The last point is exactly the arc's end, without rounding drift.
            curves.last()[4] = x2
            curves.last()[5] = y2
            return curves
        }
    }

    /** Splits path data into commands and numbers; arc flags may be written without separators. */
    private class Tokenizer(private val text: String) {
        private var position = 0

        private fun skipSeparators() {
            while (position < text.length && (text[position].isWhitespace() || text[position] == ',')) position++
        }

        fun command(): Char? {
            skipSeparators()
            val c = text.getOrNull(position) ?: return null
            return if (c.isLetter() && c != 'e' && c != 'E') {
                position++
                c
            } else {
                null
            }
        }

        fun hasNumber(): Boolean {
            skipSeparators()
            val c = text.getOrNull(position) ?: return false
            return c.isDigit() || c == '-' || c == '+' || c == '.'
        }

        fun number(): Float? {
            skipSeparators()
            val match = NUMBER.matchAt(text, position) ?: return null
            position = match.range.last + 1
            return match.value.toFloatOrNull()
        }

        fun flag(): Boolean? {
            skipSeparators()
            return when (text.getOrNull(position)) {
                '0' -> false.also { position++ }
                '1' -> true.also { position++ }
                else -> null
            }
        }
    }
}
