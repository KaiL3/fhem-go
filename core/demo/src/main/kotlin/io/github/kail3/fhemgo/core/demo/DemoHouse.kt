package io.github.kail3.fhemgo.core.demo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The simulated FHEM of the demo: devices with readings, the commands
 * `jsonlist2`, `set` and `get` (log data), and the events they cause.
 *
 * Devices store what they are set to, like FHEM's `dummy`; some behave like
 * the real thing (dimmers, shutters that move, a thermostat that heats). The
 * simulation advances in [tick], which the open event streams call while
 * they wait, so nothing runs while the demo is not shown.
 *
 * All methods are thread-safe.
 */
internal class DemoHouse(
    definitions: List<DeviceDefinition>,
    private val clock: Clock,
    private val random: Random,
    private val csrfToken: String,
) {
    private val lock = Any()
    private val devices = LinkedHashMap<String, DemoDevice>()
    private val streams = mutableListOf<EventStream>()
    private var lastFastTick: Instant = clock.instant()
    private var lastSlowTick: Instant = clock.instant()

    init {
        val now = now()
        definitions.forEachIndexed { index, definition ->
            val device = DemoDevice(definition, number = index + 1)
            for ((reading, value) in definition.readings) device.readings[reading] = Reading(value, timeText(now))
            for ((reading, curve) in definition.curves) {
                DemoCurves.text(curve, now)?.let { device.readings[reading] = Reading(it, timeText(now)) }
            }
            device.state = device.computeState()
            device.changedAt = clock.instant().epochSecond
            devices[definition.name] = device
        }
    }

    /** An open event stream: the lines of every notification for its devices, in order. */
    inner class EventStream(private val filter: List<Regex>) {
        val queue = LinkedBlockingQueue<List<String>>()

        @Volatile
        var isClosed = false
            private set

        fun matches(device: String): Boolean = filter.any { it.matches(device) }

        /** Unregisters the stream; a reader waiting for the next lines stops. */
        fun close() {
            isClosed = true
            synchronized(lock) { streams -= this }
        }
    }

    /** Number of open event streams, for tests. */
    val openStreams: Int get() = synchronized(lock) { streams.size }

    /**
     * Opens an event stream like `inform=type=status;filter=<filter>;since=<since>`:
     * it first gets the state of every matching device changed since [since]
     * (Unix seconds), then the events from now on.
     */
    fun openStream(filter: String, since: Long?): EventStream = synchronized(lock) {
        val patterns = filter.split(',').mapNotNull { runCatching { Regex(it) }.getOrNull() }
        val stream = EventStream(patterns)
        if (since != null) {
            val lines = devices.values.filter { it.changedAt >= since && stream.matches(it.name) }.map { it.stateLine() }
            if (lines.isNotEmpty()) stream.queue.put(lines)
        }
        streams += stream
        stream
    }

    /**
     * Executes a line of FHEM commands, separated by `;`, and returns FHEM's
     * answers; empty means success. `;;` is a semicolon within a value.
     */
    fun execute(line: String, language: String): String = line.replace(";;", ESCAPED_SEMICOLON)
        .split(';')
        .map { it.replace(ESCAPED_SEMICOLON, ";").trim() }
        .filter { it.isNotEmpty() }
        .map { executeCommand(it, language) }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

    private fun executeCommand(command: String, language: String): String {
        val parts = command.split(Regex("\\s+"))
        return when (parts[0]) {
            "jsonlist2" -> jsonList2(parts.getOrNull(1), language)
            "set" -> if (parts.size < 2) {
                "Usage: set <name> <type-dependent-options>"
            } else {
                parts[1].split(',').mapNotNull { set(it, parts.drop(2)) }.joinToString("\n")
            }
            "get" -> if (parts.size < 2) "Usage: get <name> <type-dependent-options>" else get(parts[1], parts.drop(2))
            else -> "Unknown command ${parts[0]}, try help."
        }
    }

    /** The answer to `jsonlist2` or `jsonlist2 <name>`. */
    fun jsonList2(name: String?, language: String): String = synchronized(lock) {
        tick()
        val selected = if (name == null) devices.values.toList() else listOfNotNull(devices[name])
        JsonObject(
            mapOf(
                "Arg" to JsonPrimitive(name.orEmpty()),
                "Results" to JsonArray(selected.map { it.toJson(language) }),
                "totalResultsReturned" to JsonPrimitive(selected.size),
            ),
        ).toString()
    }

    /**
     * `set <name> <arguments>`.
     *
     * @return null on success, otherwise FHEM's message.
     */
    fun set(name: String, arguments: List<String>): String? = synchronized(lock) {
        val device = devices[name] ?: return "Please define $name first"
        val command = arguments.firstOrNull() ?: return "$name: no set value specified"
        if (!device.accepts(command)) return "Unknown argument $command, choose one of ${device.possibleSets}"
        val value = arguments.drop(1).joinToString(" ")
        when (device.definition.behaviour) {
            "dimmer" -> setDimmer(device, command, value)
            "shutter" -> setShutter(device, device.definition.shutter ?: return null, command, value)
            "scene" -> {
                device.update(listOf("state" to command))
                device.definition.commands[command].orEmpty().forEach { line ->
                    val parts = line.split(' ')
                    set(parts[0], parts.drop(1))
                }
            }
            else -> setPlain(device, command, value, arguments)
        }
        null
    }

    /** `get <name> <arguments>`: log data of a `FileLog`, nothing else. */
    fun get(name: String, arguments: List<String>): String = synchronized(lock) {
        val device = devices[name] ?: return "Please define $name first"
        // get <log> <file> - <from> <to> <spec>…
        if (device.definition.type == "FileLog" && arguments.size >= LOG_QUERY_MIN_ARGUMENTS && arguments[1] == "-") {
            return logData(arguments[2], arguments[3], arguments.drop(LOG_QUERY_SPECS_FROM))
        }
        "Unknown argument ${arguments.firstOrNull().orEmpty()}, choose one of "
    }

    /** Advances the simulation to the current time; cheap if nothing is due. */
    fun tick() = synchronized(lock) {
        val now = clock.instant()
        val fast = Duration.between(lastFastTick, now)
        if (fast >= FAST_TICK) {
            lastFastTick = now
            moveShutters(fast.toMillis() / MILLIS_PER_SECOND)
        }
        val slow = Duration.between(lastSlowTick, now)
        if (slow >= SLOW_TICK) {
            lastSlowTick = now
            updateMeasurements(slow.toMillis() / MILLIS_PER_SECOND)
        }
    }

    // ---------------------------------------------------------------- set

    private fun setPlain(device: DemoDevice, command: String, value: String, arguments: List<String>) {
        when {
            command in device.readingList -> device.update(listOf(command to value))
            command == "toggle" -> device.update(listOf("state" to if (device.reading("state") == "on") "off" else "on"))
            command !in device.setNames -> device.update(listOf("state" to arguments.joinToString(" ")))
            else -> device.update(listOf("state" to "$command $value".trim()))
        }
    }

    private fun setDimmer(device: DemoDevice, command: String, value: String) {
        val level = device.reading("pct")?.toIntOrNull() ?: 0
        when (command) {
            "on" -> device.update(listOfNotNull("state" to "on", ("pct" to "100").takeIf { level == 0 }))
            "off" -> device.update(listOf("state" to "off"))
            "toggle" -> setDimmer(device, if (device.reading("state") == "on") "off" else "on", "")
            "pct" -> {
                val target = value.toDoubleOrNull()?.roundToInt()?.coerceIn(0, MAX_PERCENT) ?: return
                device.update(listOf("pct" to target.toString(), "state" to if (target > 0) "on" else "off"))
            }
            else -> setPlain(device, command, value, listOf(command, value))
        }
    }

    private fun setShutter(device: DemoDevice, shutter: ShutterSpec, command: String, value: String) {
        val position = device.position(shutter)
        val target = when (command) {
            shutter.up -> shutter.openPosition
            shutter.down -> shutter.closedPosition
            shutter.stop -> {
                device.target = null
                device.update(listOf("state" to restingState(shutter, position)))
                return
            }
            shutter.positionReading -> value.toDoubleOrNull()?.roundToInt()?.coerceIn(0, ShutterSpec.MAX_POSITION) ?: return
            else -> return setPlain(device, command, value, listOf(command, value))
        }
        if (target == position) {
            device.update(listOf("state" to restingState(shutter, position)))
            return
        }
        device.target = target
        device.update(listOf("state" to directionTowards(shutter, position, target)))
    }

    private fun directionTowards(shutter: ShutterSpec, position: Int, target: Int): String =
        if (abs(target - shutter.openPosition) < abs(position - shutter.openPosition)) shutter.up else shutter.down

    private fun restingState(shutter: ShutterSpec, position: Int): String = when (position) {
        shutter.openPosition -> "open"
        shutter.closedPosition -> "closed"
        else -> position.toString()
    }

    // ---------------------------------------------------------------- simulation

    private fun moveShutters(seconds: Long) {
        for (device in devices.values) {
            val shutter = device.definition.shutter ?: continue
            val target = device.target ?: continue
            val position = device.position(shutter)
            val step = min(abs(target - position).toLong(), seconds * SHUTTER_SPEED_PER_SECOND).toInt()
            val next = if (target > position) position + step else position - step
            if (next == target) {
                device.target = null
                device.update(listOf(shutter.positionReading to next.toString(), "state" to restingState(shutter, next)))
            } else {
                device.update(listOf(shutter.positionReading to next.toString()))
            }
        }
    }

    private fun updateMeasurements(seconds: Long) {
        val now = now()
        for (device in devices.values) {
            val changes = mutableListOf<Pair<String, String>>()
            for ((reading, curve) in device.definition.curves) {
                // The thermostat's own readings follow the user, not the schedule.
                if (device.definition.behaviour == "thermostat") continue
                DemoCurves.text(curve, now)?.let { changes += reading to it }
            }
            when (device.definition.behaviour) {
                "thermostat" -> heat(device, seconds)?.let { changes += it }
                "socket" -> changes += consume(device, seconds)
            }
            if (changes.isNotEmpty()) device.update(changes)
        }
    }

    /** The room temperature approaches `desired-temp`, by a tenth of the gap per minute. */
    private fun heat(device: DemoDevice, seconds: Long): Pair<String, String>? {
        val measured = device.reading("measured-temp")?.toDoubleOrNull() ?: return null
        val desired = device.reading("desired-temp")?.toDoubleOrNull() ?: return null
        val share = min(1.0, HEATING_SHARE_PER_MINUTE * seconds / SECONDS_PER_MINUTE)
        val next = measured + (desired - measured) * share + random.nextDouble(-HEATING_NOISE, HEATING_NOISE)
        return "measured-temp" to DemoCurves.format(next, 1)
    }

    /** A coffee maker draws about 1.2 kW while it is on. */
    private fun consume(device: DemoDevice, seconds: Long): List<Pair<String, String>> {
        val on = device.reading("state") == "on"
        val power = if (on) COFFEE_POWER_WATTS + random.nextDouble(-COFFEE_POWER_SPREAD, COFFEE_POWER_SPREAD) else STANDBY_WATTS
        val energy = (device.reading("energy")?.toDoubleOrNull() ?: 0.0) + power * seconds / SECONDS_PER_HOUR / WATTS_PER_KILOWATT
        return listOf("power" to DemoCurves.format(power, 1), "energy" to DemoCurves.format(energy, 2))
    }

    // ---------------------------------------------------------------- log data

    /**
     * Lines `<timestamp> <value>` for every spec, each closed by `#<spec>`,
     * as `get <FileLog> … - <from> <to> <specs>` answers. A spec selects a
     * curve through its regular expression, e.g. `4:Garden_Weather.temperature\x3a::`
     * matches `Garden_Weather temperature:`, the way FileLog writes the reading.
     */
    private fun logData(fromText: String, toText: String, specs: List<String>): String {
        val from = parseLogTime(fromText) ?: return "Invalid time $fromText"
        val to = parseLogTime(toText) ?: return "Invalid time $toText"
        val end = minOf(to, now())
        val stepMinutes = logStepMinutes(Duration.between(from, to))
        val answer = StringBuilder()
        for (spec in specs) {
            val curve = curveFor(spec)
            if (curve != null) {
                var time = from.withSecond(0).withNano(0).let { start ->
                    val minute = (start.hour * MINUTES_PER_HOUR + start.minute + stepMinutes - 1) / stepMinutes * stepMinutes
                    start.withHour(0).withMinute(0).plusMinutes(minute)
                }
                while (!time.isAfter(end)) {
                    answer.append(time.format(LOG_TIME)).append(' ').append(DemoCurves.text(curve, time)).append('\n')
                    time = time.plusMinutes(stepMinutes)
                }
            }
            answer.append('#').append(spec).append('\n')
        }
        return answer.toString()
    }

    private fun curveFor(spec: String): String? {
        val pattern = spec.split(':').getOrNull(1)?.replace("\\x3a", ":") ?: return null
        val regex = runCatching { Regex(pattern) }.getOrNull() ?: return null
        for (device in devices.values) {
            for ((reading, curve) in device.definition.curves) {
                if (regex.containsMatchIn("${device.name} $reading:")) return curve
            }
        }
        return null
    }

    private fun logStepMinutes(range: Duration): Long = when {
        range <= Duration.ofDays(SHORT_RANGE_DAYS) -> SHORT_STEP_MINUTES
        range <= Duration.ofDays(MEDIUM_RANGE_DAYS) -> MEDIUM_STEP_MINUTES
        else -> LONG_STEP_MINUTES
    }

    private fun parseLogTime(text: String): LocalDateTime? = try {
        LocalDateTime.parse(text, LOG_TIME)
    } catch (e: DateTimeParseException) {
        null
    }

    // ---------------------------------------------------------------- devices

    private fun now(): LocalDateTime = LocalDateTime.now(clock)

    private fun timeText(time: LocalDateTime): String = time.format(READING_TIME)

    private inner class DemoDevice(val definition: DeviceDefinition, private val number: Int) {
        val name: String get() = definition.name
        val readings = LinkedHashMap<String, Reading>()
        var state: String = ""
        var changedAt: Long = 0

        /** Where a moving shutter is heading; null while it rests. */
        var target: Int? = null

        val possibleSets: String = definition.attributes["setList"]?.resolve("").orEmpty()
        val setNames: Set<String> = possibleSets.split(' ').filter { it.isNotEmpty() }.map { it.substringBefore(':') }.toSet()
        val readingList: Set<String> = definition.attributes["readingList"]?.resolve("").orEmpty().split(' ').toSet()
        private val stateFormat: String? = definition.attributes["stateFormat"]?.resolve("")

        /** A named set command, or anything if the device has a command without a name (`:slider,…`). */
        fun accepts(command: String): Boolean = command in setNames || "" in setNames

        fun reading(name: String): String? = readings[name]?.value

        fun position(shutter: ShutterSpec): Int = reading(shutter.positionReading)?.toIntOrNull() ?: shutter.openPosition

        /**
         * Sets readings and sends their events, as `readingsBulkUpdate` would:
         * the state line first if `STATE` changed, then each reading with its time.
         */
        fun update(changes: List<Pair<String, String>>) {
            val time = timeText(now())
            val lines = mutableListOf<String>()
            for ((reading, value) in changes) {
                readings[reading] = Reading(value, time)
                lines += eventLine("$name-$reading", value, value)
                lines += eventLine("$name-$reading-ts", time, time)
            }
            val newState = computeState()
            if (newState != state) {
                state = newState
                lines.add(0, stateLine())
            }
            changedAt = clock.instant().epochSecond
            for (stream in streams) if (stream.matches(name)) stream.queue.put(lines)
        }

        /** `stateFormat` with reading names replaced by their values, otherwise the reading `state`. */
        fun computeState(): String {
            val format = stateFormat ?: return reading("state").orEmpty()
            return READING_NAME.replace(format) { match -> readings[match.value]?.value ?: match.value }
        }

        fun stateLine(): String = eventLine(name, state, state)

        fun toJson(language: String): JsonObject {
            val internals = linkedMapOf("NAME" to name, "NR" to number.toString(), "STATE" to state, "TYPE" to definition.type)
            internals += definition.internals
            when (definition.type) {
                "FHEMWEB" -> internals["CSRFTOKEN"] = csrfToken
                "FileLog" -> definition.internals["logfile"]?.let {
                    internals["currentlogfile"] = it.replace("%Y", now().year.toString())
                }
            }
            return JsonObject(
                mapOf(
                    "Name" to JsonPrimitive(name),
                    "PossibleSets" to JsonPrimitive(possibleSets),
                    "PossibleAttrs" to JsonPrimitive(POSSIBLE_ATTRIBUTES),
                    "Internals" to JsonObject(internals.toSortedMap().mapValues { JsonPrimitive(it.value) }),
                    "Readings" to JsonObject(
                        readings.toSortedMap().mapValues { (_, reading) ->
                            JsonObject(mapOf("Value" to JsonPrimitive(reading.value), "Time" to JsonPrimitive(reading.time)))
                        },
                    ),
                    "Attributes" to JsonObject(
                        definition.attributes.toSortedMap().mapValues { JsonPrimitive(it.value.resolve(language)) },
                    ),
                ),
            )
        }
    }

    private data class Reading(val value: String, val time: String)

    private companion object {
        val READING_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val LOG_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm:ss")
        val READING_NAME = Regex("[A-Za-z0-9._-]+")
        const val POSSIBLE_ATTRIBUTES = "alias comment devStateIcon group icon room setList sortby stateFormat webCmd widgetOverride"

        val FAST_TICK: Duration = Duration.ofSeconds(1)
        val SLOW_TICK: Duration = Duration.ofSeconds(30)
        /** Stands for `;;` while a line of commands is split. */
        const val ESCAPED_SEMICOLON = "\u0000"
        const val MILLIS_PER_SECOND = 1000L
        const val SECONDS_PER_MINUTE = 60.0
        const val SECONDS_PER_HOUR = 3600.0
        const val MINUTES_PER_HOUR = 60
        const val WATTS_PER_KILOWATT = 1000.0
        const val MAX_PERCENT = 100

        /** A shutter takes ten seconds from open to closed. */
        const val SHUTTER_SPEED_PER_SECOND = 10L
        const val HEATING_SHARE_PER_MINUTE = 0.1
        const val HEATING_NOISE = 0.05
        const val COFFEE_POWER_WATTS = 1200.0
        const val COFFEE_POWER_SPREAD = 50.0
        const val STANDBY_WATTS = 0.4

        const val LOG_QUERY_MIN_ARGUMENTS = 5
        const val LOG_QUERY_SPECS_FROM = 4
        const val SHORT_RANGE_DAYS = 8L
        const val MEDIUM_RANGE_DAYS = 62L
        const val SHORT_STEP_MINUTES = 10L
        const val MEDIUM_STEP_MINUTES = 60L
        const val LONG_STEP_MINUTES = 6 * 60L

        /** One line of the event stream: `[key, value, html]` as JSON. */
        fun eventLine(key: String, value: String, html: String): String =
            JsonArray(listOf(JsonPrimitive(key), JsonPrimitive(value), JsonPrimitive(html))).toString()
    }
}
