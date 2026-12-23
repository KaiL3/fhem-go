package io.github.kail3.fhemgo.core.fhem

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses messages of the FHEMWEB event stream.
 *
 * A message contains one or more lines, each a JSON array `[key, value, html]`.
 * Device names cannot contain `-` (fhem.pl `goodDeviceName`), so the first `-`
 * separates the device from the rest of the key. See
 * docs/02-fhem-interface.md, section 2.6.2.
 */
object EventLineParser {

    private const val GLOBAL_DEVICE = "global"
    private const val ATTRIBUTE_PREFIX = "a-"
    private const val TIMESTAMP_SUFFIX = "-ts"
    private const val BROWSER_SCRIPT_PREFIX = "#FHEMWEB:"
    private const val MODIFIED = "MODIFIED"

    /** Reading names may end in `-ts` themselves; only this value marks a timestamp line. */
    private val timestampPattern = Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$""")

    /** Parses a whole message; malformed lines are skipped. */
    fun parseMessage(message: String): List<FhemEvent> =
        message.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { parseLine(it) }
            .toList()

    /**
     * Parses a single line, or returns null if it is not a valid event line or
     * carries nothing the app uses (the timestamp of an attribute change).
     */
    fun parseLine(line: String): FhemEvent? {
        val fields = parseFields(line) ?: return null
        if (fields.size == 1) return FhemEvent.AsyncOutput(fields[0])
        if (fields.size < 2) return null

        val key = fields[0]
        val value = fields[1]
        val html = fields.getOrElse(2) { "" }

        if (key.startsWith("#")) {
            return if (key.startsWith(BROWSER_SCRIPT_PREFIX)) {
                FhemEvent.BrowserScript(key.removePrefix(BROWSER_SCRIPT_PREFIX))
            } else {
                null
            }
        }

        val dash = key.indexOf('-')
        if (dash < 0) return FhemEvent.StateChanged(device = key, state = value, html = html)

        val device = key.substring(0, dash)
        val rest = key.substring(dash + 1)
        if (rest.isEmpty()) return null

        val isTimestamp = rest.endsWith(TIMESTAMP_SUFFIX) && rest.length > TIMESTAMP_SUFFIX.length &&
            timestampPattern.matches(value)

        return when {
            // FW_Notify turns `global` ATTR events into `<dev>-a-<attr>` plus a `-ts` line.
            rest.startsWith(ATTRIBUTE_PREFIX) && isTimestamp -> null

            rest.startsWith(ATTRIBUTE_PREFIX) && rest.length > ATTRIBUTE_PREFIX.length ->
                FhemEvent.AttributeChanged(device, rest.removePrefix(ATTRIBUTE_PREFIX), value)

            // FW_Notify sends `global` MODIFIED events as `<dev>-MODIFIED` with the device as value.
            rest == MODIFIED && value == device ->
                FhemEvent.GlobalEvent(type = MODIFIED, argument = device)

            device == GLOBAL_DEVICE ->
                FhemEvent.GlobalEvent(type = rest, argument = value)

            isTimestamp ->
                FhemEvent.ReadingTimestamp(device, rest.removeSuffix(TIMESTAMP_SUFFIX), value)

            else ->
                FhemEvent.ReadingChanged(device, rest, value)
        }
    }

    private fun parseFields(line: String): List<String>? {
        val array = runCatching { Json.parseToJsonElement(line) }.getOrNull() as? JsonArray ?: return null
        return array.map { element -> (element as? JsonPrimitive)?.content ?: return null }
    }
}
