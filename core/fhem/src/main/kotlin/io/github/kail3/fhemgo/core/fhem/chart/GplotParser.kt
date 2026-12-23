package io.github.kail3.fhemgo.core.fhem.chart

import io.github.kail3.fhemgo.core.model.AxisTic
import io.github.kail3.fhemgo.core.model.LineStyle
import io.github.kail3.fhemgo.core.model.LineType
import io.github.kail3.fhemgo.core.model.PlotAxis
import io.github.kail3.fhemgo.core.model.PlotDefinition
import io.github.kail3.fhemgo.core.model.PlotLine
import io.github.kail3.fhemgo.core.model.PlotSource

/**
 * Reads a `.gplot` file the way `SVG_readgplotfile` and `SVG_digestConf` in
 * 98_SVG.pm do (docs/06-charts.md, 6.3): `set` statements, the data source
 * lines `#<type or device> <spec>` and the `plot` statement.
 *
 * Like FHEM, the attributes of the plot statement (`axes`, `title`, `with`,
 * `ls`, `lw`) are collected by position over the whole statement: the n-th
 * `with` defines the n-th line, the n-th `axes` its axis, and so on. Lines
 * therefore need not be separated by commas, as in some files shipped with FHEM.
 */
object GplotParser {

    /** What the parser needs to know about the SVG device and the instance. */
    data class Context(
        /** Internal `LOGDEVICE` of the SVG device. */
        val logDevice: String?,
        /** `TYPE` of the log device, e.g. `FileLog` or `DbLog`. */
        val logDeviceType: String?,
        /** Internal `LOGFILE` of the SVG device, e.g. `CURRENT` or `HISTORY`. */
        val logFile: String,
        /** `TYPE` of a device of the instance, null if there is no such device. */
        val typeOf: (String) -> String?,
        /** Attribute `plotReplace` of the SVG device. */
        val plotReplace: String? = null,
        /** Attribute `plotfunction` of the SVG device. */
        val plotFunction: String? = null,
        /** Values for `<L1>`, `<L2>` … from the attribute `label`. */
        val labels: List<String> = emptyList(),
        /** Value for `<TL>`; null leaves the title empty. */
        val title: String? = null,
    )

    sealed interface Result {
        data class Success(val definition: PlotDefinition) : Result

        /** The file uses something the app cannot evaluate, e.g. Perl in `plotReplace`. */
        data class Unsupported(val reason: String) : Result
    }

    fun parse(text: String, context: Context): Result {
        val replacements = parsePlotReplace(context.plotReplace)
        val perlKeys = replacements.filterValues { it == null }.keys
        val settings = LinkedHashMap<String, String>()
        val specs = ArrayList<Pair<String, String>>()
        val plot = StringBuilder()

        for (raw in text.split('\n')) {
            var line = raw.replace("\r", "")
            for (key in perlKeys) {
                if ("%$key%" in line || "<$key>" in line) return Result.Unsupported("plotReplace $key is a Perl expression")
            }
            for ((key, value) in replacements) {
                if (value != null) line = line.replace("%$key%", value).replace("<$key>", value)
            }
            val source = Regex("^#(\\S*) (.*)$").find(line)
            when {
                source != null -> {
                    val (type, spec) = source.destructured
                    val device = when {
                        type == context.logDeviceType && context.logDevice != null -> context.logDevice
                        type.isNotEmpty() && context.typeOf(type) != null -> type
                        else -> null
                    }
                    if (device != null) specs += device to applyPlotFunction(spec.trim(), context.plotFunction)
                }
                line.startsWith("plot") || plot.isNotEmpty() -> plot.append(line).append('\n')
                else -> Regex("^set\\s+(\\S+)\\s*(.*)$").find(line.trim())?.let { match ->
                    settings[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
                }
            }
        }
        if (plot.isEmpty()) return Result.Unsupported("no plot statement")
        if (specs.isEmpty()) return Result.Unsupported("no known data source")

        val lines = parseLines(substitute(plot.toString(), context))
        if (lines.isEmpty()) return Result.Unsupported("empty plot statement")

        val axisOrder = lines.map { it.axis }.distinct()
        val grid = settings["grid"].orEmpty()
        val axes = axisOrder.map { id ->
            val prefix = if (id == "y1") "y" else id
            val (min, max) = parseRange(settings["${prefix}range"])
            PlotAxis(
                id = id,
                label = settings["${prefix}label"]?.let { unquote(substitute(it, context)) }?.takeIf { it.isNotBlank() },
                min = min,
                max = max,
                tics = parseTics(settings["${prefix}tics"]),
                grid = grid.isEmpty() || Regex("\\b${prefix}tics\\b").containsMatchIn(grid),
            )
        }
        return Result.Success(
            PlotDefinition(
                title = settings["title"]?.let { substitute(it, context).replace("'", "").let(::unquote) }?.takeIf { it.isNotBlank() },
                axes = axes,
                lines = lines,
                sources = groupSources(specs, context),
            ),
        )
    }

    /** Combines the specs of each source into one request; the n-th spec belongs to the n-th line. */
    private fun groupSources(specs: List<Pair<String, String>>, context: Context): List<PlotSource> {
        val byDevice = LinkedHashMap<String, MutableList<IndexedValue<String>>>()
        specs.forEachIndexed { index, (device, spec) -> byDevice.getOrPut(device) { ArrayList() } += IndexedValue(index, spec) }
        return byDevice.map { (device, entries) ->
            // As SVG_getData: the log device and DbLog sources read the SVG's LOGFILE.
            val file = if (device == context.logDevice || context.typeOf(device) == "DbLog") context.logFile else "CURRENT"
            PlotSource(device, file, entries.map { it.value }, entries.map { it.index })
        }
    }

    private fun applyPlotFunction(spec: String, plotFunction: String?): String {
        if (plotFunction.isNullOrBlank()) return spec
        var result = spec
        plotFunction.trim().split(Regex("\\s+")).forEachIndexed { index, value ->
            result = result.replace("<SPEC${index + 1}>", value)
        }
        return result
    }

    private fun substitute(text: String, context: Context): String {
        var result = text.replace("<TL>", context.title.orEmpty())
        context.labels.forEachIndexed { index, label -> result = result.replace("<L${index + 1}>", label) }
        return result
    }

    /** As SVG_digestConf: each attribute by its position in the statement. */
    private fun parseLines(plot: String): List<PlotLine> {
        fun all(pattern: String) = Regex(pattern).findAll(plot).toList()
        val types = all(" with ([\\w+:.]+)").map { it.groupValues[1] }
        val axes = all(" axes x1(y\\d)\\b").map { it.groupValues[1] }
        val titles = all(" (no)?title(?: '([^']*)'| \"([^\"]*)\")?").map { it.groupValues[2].ifEmpty { it.groupValues[3] } }
        val styles = all(" ls (\\w+)").map { it.groupValues[1] }
        val widths = all(" lw ([\\w.]+)").map { it.groupValues[1].toFloatOrNull() }
        return types.mapIndexed { index, type ->
            val style = styles.getOrNull(index) ?: "l$index"
            val styleMatch = Regex("^l(\\d+)(\\w*)$").find(style)
            val slot = styleMatch?.groupValues?.get(1)?.toIntOrNull()?.let { if (it == GREY_SLOT) GREY_SLOT else it % PALETTE_SIZE }
                ?: (index % PALETTE_SIZE)
            val variant = styleMatch?.groupValues?.get(2).orEmpty()
            PlotLine(
                title = titles.getOrNull(index).orEmpty(),
                // FHEM's default when a line names no axis.
                axis = axes.getOrNull(index) ?: "y2",
                type = lineType(type),
                colorSlot = slot,
                style = when {
                    variant.startsWith("fill") -> LineStyle.Filled
                    variant.startsWith("dot") -> LineStyle.Dotted
                    else -> LineStyle.Solid
                },
                width = widths.getOrNull(index)?.takeIf { it > 0f && it <= MAX_WIDTH },
            )
        }
    }

    private fun lineType(with: String): LineType = when (with.substringBefore(':').lowercase()) {
        "steps" -> LineType.Steps
        "fsteps" -> LineType.FSteps
        "histeps" -> LineType.HiSteps
        "bars", "ibars" -> LineType.Bars
        "needles", "impulses" -> LineType.Needles
        "points" -> LineType.Points
        "cubic", "quadratic", "quadraticsmooth" -> LineType.Smooth
        "horizontallinefrom" -> LineType.HorizontalFrom
        "horizontallineto" -> LineType.HorizontalTo
        else -> LineType.Lines
    }

    /** `[10:30]`, `[:100]`, `[0:]`; anything else means automatic. */
    internal fun parseRange(text: String?): Pair<Double?, Double?> {
        val match = Regex("^\\[\\s*([^:\\]]*)\\s*:\\s*([^\\]]*)\\s*]").find(text?.trim().orEmpty()) ?: return null to null
        return match.groupValues[1].trim().toDoubleOrNull() to match.groupValues[2].trim().toDoubleOrNull()
    }

    /** `("off" 0, "on" 1)` → text labels; `nomirror` and the like → numeric labels. */
    internal fun parseTics(text: String?): List<AxisTic> {
        val list = Regex("\\((.*)\\)").find(text.orEmpty())?.groupValues?.get(1) ?: return emptyList()
        return Regex("[\"']([^\"']*)[\"']\\s+([-+]?[\\d.]+(?:[eE][-+]?\\d+)?)").findAll(list).mapNotNull { match ->
            match.groupValues[2].toDoubleOrNull()?.let { AxisTic(it, match.groupValues[1]) }
        }.toList()
    }

    /**
     * `plotReplace` as `parseParams` reads it: `key=value` pairs separated by
     * spaces, values quoted or in braces. A null value marks a Perl expression.
     */
    internal fun parsePlotReplace(text: String?): Map<String, String?> {
        if (text.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String?>()
        var position = 0
        while (position < text.length) {
            while (position < text.length && text[position].isWhitespace()) position++
            val equals = text.indexOf('=', position)
            if (equals < 0) break
            val key = text.substring(position, equals).trim()
            var end = equals + 1
            val value: String?
            when (text.getOrNull(end)) {
                '"' -> {
                    val close = text.indexOf('"', end + 1).let { if (it < 0) text.length else it }
                    value = text.substring(end + 1, close)
                    end = close + 1
                }
                '{' -> {
                    var depth = 0
                    while (end < text.length) {
                        if (text[end] == '{') depth++
                        if (text[end] == '}' && --depth == 0) break
                        end++
                    }
                    value = null
                    end++
                }
                else -> {
                    while (end < text.length && !text[end].isWhitespace()) end++
                    value = text.substring(equals + 1, end)
                }
            }
            if (key.isNotEmpty() && !key.any { it.isWhitespace() }) result[key] = value
            position = end
        }
        return result
    }

    private fun unquote(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.length >= 2 && (trimmed.first() == '"' || trimmed.first() == '\'') && trimmed.last() == trimmed.first()) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    private const val PALETTE_SIZE = 8
    private const val GREY_SLOT = 8
    private const val MAX_WIDTH = 10f
}
