package io.github.kail3.fhemgo.core.demo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A text of the demo house in several languages, e.g. a room name; a plain
 * text is the same in every language.
 */
internal class LocalizedText(private val values: Map<String, String>) {

    /** The text in [language] (ISO 639 code), otherwise in English. */
    fun resolve(language: String): String = values[language] ?: values[DEFAULT_LANGUAGE] ?: values.values.first()

    private companion object {
        const val DEFAULT_LANGUAGE = "en"
    }
}

/** How a shutter moves: the reading with its position, the position "open" and its commands. */
internal data class ShutterSpec(
    val positionReading: String,
    val openPosition: Int,
    val up: String,
    val down: String,
    val stop: String,
) {
    val closedPosition: Int get() = if (openPosition == 0) MAX_POSITION else 0

    companion object {
        const val MAX_POSITION = 100
    }
}

/** One device of `demo/house.json`, as it is before anything happened. */
internal data class DeviceDefinition(
    val name: String,
    val type: String,
    /** `dimmer`, `shutter`, `thermostat`, `socket`, `scene` or null for a device that only stores what it is set to. */
    val behaviour: String?,
    val internals: Map<String, String>,
    val attributes: Map<String, LocalizedText>,
    val readings: Map<String, String>,
    /** Readings that follow a curve of [DemoCurves]: reading name to curve name. */
    val curves: Map<String, String>,
    /** For a scene: the commands `<device> <arguments>` each of its own commands runs. */
    val commands: Map<String, List<String>>,
    val shutter: ShutterSpec?,
)

/** Reads the demo house from the resource `demo/house.json`. */
internal object DemoDefinition {

    private const val HOUSE = "/demo/house.json"

    fun load(): List<DeviceDefinition> = parse(resource(HOUSE) ?: error("$HOUSE is missing"))

    /** A file below `demo/` of the resources, e.g. `gplot/demo_climate.gplot`; null if there is none. */
    fun file(path: String): String? = resource("/demo/$path")

    fun parse(text: String): List<DeviceDefinition> =
        Json.parseToJsonElement(text).jsonObject.getValue("devices").jsonArray.map { parseDevice(it.jsonObject) }

    private fun resource(path: String): String? =
        DemoDefinition::class.java.getResourceAsStream(path)?.use { it.readBytes().decodeToString() }

    private fun parseDevice(entry: JsonObject): DeviceDefinition = DeviceDefinition(
        name = entry.string("name"),
        type = entry.string("type"),
        behaviour = entry["behaviour"]?.jsonPrimitive?.contentOrNull,
        internals = entry.objectOf("internals").mapValues { it.value.jsonPrimitive.content },
        attributes = entry.objectOf("attributes").mapValues { localized(it.value) },
        readings = entry.objectOf("readings").mapValues { it.value.jsonPrimitive.content },
        curves = entry.objectOf("curves").mapValues { it.value.jsonPrimitive.content },
        commands = entry.objectOf("commands").mapValues { (_, list) -> list.jsonArray.map { it.jsonPrimitive.content } },
        shutter = (entry["shutter"] as? JsonObject)?.let { shutter ->
            ShutterSpec(
                positionReading = shutter.string("position"),
                openPosition = shutter["open"]?.jsonPrimitive?.intOrNull ?: 0,
                up = shutter.string("up"),
                down = shutter.string("down"),
                stop = shutter.string("stop"),
            )
        },
    )

    private fun localized(element: JsonElement): LocalizedText = when (element) {
        is JsonObject -> LocalizedText(element.mapValues { it.value.jsonPrimitive.content })
        is JsonPrimitive -> LocalizedText(mapOf("" to element.content))
        is JsonArray -> error("A text must be a string or an object of languages")
    }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content

    private fun JsonObject.objectOf(key: String): JsonObject = this[key] as? JsonObject ?: JsonObject(emptyMap())
}
