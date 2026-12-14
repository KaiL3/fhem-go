package de.kail3.fhem.app.core.fhem

import de.kail3.fhem.app.core.model.Device
import de.kail3.fhem.app.core.model.Reading
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Parses the response of `jsonlist2` (docs/02-fhem-interface.md, section 2.5).
 *
 * `PossibleAttrs` is skipped: it is large, identical for every device of a
 * module and not needed by the app. A device entry that cannot be read is
 * skipped instead of failing the whole list, so one broken module does not
 * take down the room view.
 */
object JsonList2Parser {

    private val readingTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * Parses a complete `jsonlist2` response.
     *
     * @throws IllegalArgumentException if [response] is not JSON or has no `Results` array.
     */
    fun parse(response: String): List<Device> {
        val root = try {
            Json.parseToJsonElement(response)
        } catch (e: SerializationException) {
            throw IllegalArgumentException("jsonlist2 response is not valid JSON", e)
        }
        val results = ((root as? JsonObject)?.get("Results") as? JsonArray)
            ?: throw IllegalArgumentException("jsonlist2 response has no Results array")
        return results.mapNotNull { (it as? JsonObject)?.let(::parseDevice) }
    }

    /** Parses one entry of `Results`; null if it has no name. */
    fun parseDevice(entry: JsonObject): Device? {
        val name = entry.string("Name")?.takeIf { it.isNotEmpty() } ?: return null
        val internals = entry.stringMap("Internals")
        val attributes = entry.stringMap("Attributes")
        return Device(
            name = name,
            type = internals["TYPE"].orEmpty(),
            alias = attributes["alias"]?.takeIf { it.isNotBlank() },
            rooms = attributes["room"].splitList(),
            groups = attributes["group"].splitList(),
            sortBy = attributes["sortby"]?.takeIf { it.isNotBlank() },
            icon = attributes["icon"]?.takeIf { it.isNotBlank() },
            state = internals["STATE"].orEmpty(),
            readings = parseReadings(entry["Readings"]),
            attributes = attributes,
            internals = internals,
            setCommands = WidgetSpecParser.parsePossibleSets(entry.string("PossibleSets").orEmpty()),
        )
    }

    private fun parseReadings(element: JsonElement?): Map<String, Reading> {
        val readings = element as? JsonObject ?: return emptyMap()
        return buildMap {
            for ((name, value) in readings) {
                val reading = value as? JsonObject ?: continue
                put(name, Reading(name, reading.string("Value").orEmpty(), parseTime(reading.string("Time"))))
            }
        }
    }

    private fun parseTime(text: String?): LocalDateTime? {
        if (text.isNullOrEmpty()) return null
        return try {
            LocalDateTime.parse(text, readingTimeFormat)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** FHEM lists like `room` and `group` are comma-separated; blanks around entries are dropped. */
    private fun String?.splitList(): List<String> =
        this?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

    /** Reads a flat object of strings; numbers are kept as their text, nested values are dropped. */
    private fun JsonObject.stringMap(key: String): Map<String, String> {
        val map = get(key) as? JsonObject ?: return emptyMap()
        return buildMap {
            for ((name, value) in map) {
                (value as? JsonPrimitive)?.contentOrNull?.let { put(name, it) }
            }
        }
    }
}
