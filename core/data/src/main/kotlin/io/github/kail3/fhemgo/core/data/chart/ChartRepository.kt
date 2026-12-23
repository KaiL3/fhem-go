package io.github.kail3.fhemgo.core.data.chart

import io.github.kail3.fhemgo.core.data.device.webInstanceOf
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.fhem.CommandBuilder
import io.github.kail3.fhemgo.core.fhem.FhemException
import io.github.kail3.fhemgo.core.fhem.chart.GplotParser
import io.github.kail3.fhemgo.core.fhem.chart.LogDataParser
import io.github.kail3.fhemgo.core.fhem.chart.PlotRangeCalculator
import io.github.kail3.fhemgo.core.fhem.chart.PlotTitle
import io.github.kail3.fhemgo.core.fhem.session.FhemSession
import io.github.kail3.fhemgo.core.fhem.session.NotConnectedException
import io.github.kail3.fhemgo.core.model.ChartData
import io.github.kail3.fhemgo.core.model.ChartSeries
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.PlotDefinition
import io.github.kail3.fhemgo.core.model.PlotZoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ChartResult {
    data class Success(val data: ChartData) : ChartResult

    /** The plot uses something the app cannot evaluate (docs/06-charts.md, 6.7). */
    data class Unsupported(val reason: String) : ChartResult

    data object NotFound : ChartResult

    data object NotConnected : ChartResult

    data class Failed(val cause: Exception) : ChartResult
}

/** Plots of the active instance (CHT-01…04). */
interface ChartRepository {
    /**
     * Loads the plot [name] for [zoom] (null: the plot's `fixedrange`, else a
     * day) and the paging [offset] (0 = the current period, -1 = the one before).
     */
    suspend fun load(name: String, zoom: PlotZoom?, offset: Int): ChartResult
}

@Singleton
class SessionChartRepository @Inject constructor(
    private val sessions: SessionManager,
) : ChartRepository {

    /** `.gplot` files by instance and name; they rarely change (docs/06-charts.md, 6.3). */
    private val gplotCache = ConcurrentHashMap<String, Pair<Long, String>>()

    override suspend fun load(name: String, zoom: PlotZoom?, offset: Int): ChartResult {
        val session = sessions.session.value ?: return ChartResult.NotConnected
        val svg = session.devices.device(name)?.value ?: return ChartResult.NotFound
        if (svg.type != "SVG") return ChartResult.NotFound
        return try {
            loadPlot(session, svg, zoom, offset)
        } catch (e: NotConnectedException) {
            ChartResult.NotConnected
        } catch (e: IOException) {
            ChartResult.Failed(e)
        } catch (e: FhemException) {
            ChartResult.Failed(e)
        } catch (e: IllegalArgumentException) {
            // CommandBuilder refused a value from the plot definition.
            ChartResult.Unsupported(e.message.orEmpty())
        }
    }

    private suspend fun loadPlot(session: FhemSession, svg: Device, zoom: PlotZoom?, offset: Int): ChartResult {
        val structure = session.devices.structure.value
        val web = webInstanceOf(session, structure, sessions.activeInstance.value?.fhemWebName)

        // As SVG_Attr: the SVG device first, then the FHEMWEB instance.
        fun attribute(key: String): String? = svg.attributes[key] ?: web?.attributes?.get(key)

        val gplotName = svg.internals["GPLOTFILE"] ?: return ChartResult.Unsupported("no GPLOTFILE")
        val logDevice = svg.internals["LOGDEVICE"]
        val gplot = gplot(session, gplotName) ?: return ChartResult.Unsupported("$gplotName.gplot not found")

        val labels = svg.attributes["label"]?.split("::").orEmpty()
        val context = GplotParser.Context(
            logDevice = logDevice,
            logDeviceType = logDevice?.let { structure[it]?.type },
            logFile = svg.internals["LOGFILE"] ?: "CURRENT",
            typeOf = { structure[it]?.type },
            plotReplace = svg.attributes["plotReplace"],
            plotFunction = svg.attributes["plotfunction"],
            labels = labels.indices.map(::labelMarker),
            title = TITLE_MARKER,
        )
        val definition = when (val parsed = withContext(Dispatchers.Default) { GplotParser.parse(gplot, context) }) {
            is GplotParser.Result.Unsupported -> return ChartResult.Unsupported(parsed.reason)
            is GplotParser.Result.Success -> parsed.definition
        }

        val fixed = PlotRangeCalculator.parseFixedRange(svg.attributes["fixedrange"])
        val fixedZoom = fixed as? PlotRangeCalculator.FixedRange.Zoom
        val fixedOffset = svg.attributes["fixedoffset"]?.trim()?.toIntOrNull() ?: 0
        val options = PlotRangeCalculator.Options(
            endPlotNow = attribute("endPlotNow") == "1",
            endPlotToday = attribute("endPlotToday") == "1",
            weekStartDay = attribute("plotWeekStartDay")?.toIntOrNull()?.coerceIn(0, MAX_WEEKDAY) ?: 0,
            startDate = svg.attributes["startDate"]?.let { runCatching { LocalDate.parse(it.trim().take(DATE_LENGTH)) }.getOrNull() },
        )
        val effectiveZoom = zoom ?: fixedZoom?.zoom ?: PlotZoom.DAY
        val baseOffset = if (zoom == null) fixedZoom?.offset ?: 0 else 0
        val range = (fixed as? PlotRangeCalculator.FixedRange.Dates)?.range
            ?: PlotRangeCalculator.calculate(effectiveZoom, baseOffset + fixedOffset + offset, LocalDateTime.now(), options)

        val series = loadSeries(session, definition, range)
        return ChartResult.Success(
            ChartData(
                name = svg.name,
                title = resolveTitle(definition, svg, labels, series),
                definition = resolveMarkers(definition, labels, series),
                zoom = effectiveZoom,
                offset = offset,
                isFixed = fixed is PlotRangeCalculator.FixedRange.Dates,
                from = range.from,
                to = range.to,
                series = series,
            ),
        )
    }

    /** One request per source, in parallel; the n-th spec of a source fills its n-th line. */
    private suspend fun loadSeries(session: FhemSession, definition: PlotDefinition, range: PlotRangeCalculator.Range): List<ChartSeries> =
        coroutineScope {
            val parts = definition.sources.map { source ->
                async {
                    val command = CommandBuilder.getLogData(source.device, source.file, range.fromText, range.toText, source.specs)
                    val text = session.withConnection { it.logData(command) }
                    // FHEM answers errors (unknown device, wrong spec) as plain text without series.
                    if (text.isNotBlank() && '#' !in text) throw QueryException(text.trim().take(MAX_MESSAGE))
                    source to withContext(Dispatchers.Default) { LogDataParser.parse(text) }
                }
            }.awaitAll()
            val result = MutableList(definition.lines.size) { ChartSeries.EMPTY }
            for ((source, parsed) in parts) {
                source.lines.forEachIndexed { index, line ->
                    if (line < result.size) result[line] = parsed.getOrElse(index) { ChartSeries.EMPTY }
                }
            }
            result
        }

    private suspend fun gplot(session: FhemSession, name: String): String? {
        val key = "${sessions.activeInstance.value?.id?.value}/$name"
        val now = System.currentTimeMillis()
        gplotCache[key]?.let { (time, text) -> if (now - time < GPLOT_TTL_MS) return text }
        // FHEM falls back to template.gplot when the file is missing.
        val text = session.withConnection { it.gplot(name) ?: it.gplot("template") } ?: return null
        gplotCache[key] = now to text
        return text
    }

    private fun resolveTitle(definition: PlotDefinition, svg: Device, labels: List<String>, series: List<ChartSeries>): String {
        val fallback = svg.alias ?: svg.name
        val template = definition.title ?: return fallback
        val title = svg.attributes["title"]?.let { PlotTitle.evaluate(it, series) }
        return replaceMarkers(template.replace(TITLE_MARKER, title.orEmpty()), labels, series).trim().ifEmpty { fallback }
    }

    private fun resolveMarkers(definition: PlotDefinition, labels: List<String>, series: List<ChartSeries>): PlotDefinition =
        definition.copy(
            axes = definition.axes.map { axis -> axis.copy(label = axis.label?.let { replaceMarkers(it, labels, series).ifBlank { null } }) },
            lines = definition.lines.map { line -> line.copy(title = replaceMarkers(line.title, labels, series)) },
        )

    private fun replaceMarkers(text: String, labels: List<String>, series: List<ChartSeries>): String {
        var result = text.replace(TITLE_MARKER, "")
        labels.forEachIndexed { index, expression ->
            val marker = labelMarker(index)
            if (marker in result) result = result.replace(marker, PlotTitle.evaluate(expression, series).orEmpty())
        }
        return result
    }

    private fun labelMarker(index: Int) = "$index"

    /** FHEM answered a log query with an error text. */
    private class QueryException(message: String) : IOException(message)

    private companion object {
        /** Private-use characters stand for `<TL>` and `<Ln>` until the data is loaded. */
        const val TITLE_MARKER = ""
        const val GPLOT_TTL_MS = 10 * 60 * 1000L
        const val MAX_MESSAGE = 300
        const val DATE_LENGTH = 10
        const val MAX_WEEKDAY = 6
    }
}
