package io.github.kail3.fhemgo.core.model

import kotlinx.serialization.Serializable
import java.time.LocalDateTime

/** A FHEM device as delivered by `jsonlist2`, reduced to what the app needs. */
@Serializable
data class Device(
    val name: String,
    val type: String,
    val alias: String?,
    val rooms: List<String>,
    val groups: List<String>,
    val sortBy: String?,
    val icon: String?,
    /** `STATE` as computed by FHEM, already including `stateFormat` and `eventMap`. */
    val state: String,
    val readings: Map<String, Reading>,
    val attributes: Map<String, String>,
    val internals: Map<String, String>,
    val setCommands: List<SetCommand>,
)

/** A reading value with the FHEM server's local timestamp; [time] is null if FHEM sent none or garbage. */
@Serializable
data class Reading(
    val name: String,
    val value: String,
    @Serializable(with = LocalDateTimeSerializer::class)
    val time: LocalDateTime?,
)

/**
 * One entry of `PossibleSets`, e.g. `pct:slider,0,1,100`.
 *
 * [name] can be empty: a dummy with `setList :slider,0,1,100` offers a value
 * without a command name, which is sent as `set <device> <value>`.
 */
@Serializable
data class SetCommand(
    val name: String,
    val widget: WidgetSpec,
)

/**
 * The fields of a [Device] that lists, rooms and groups are built from
 * (docs/03-architecture.md, 3.9). They change only when the device is
 * defined, deleted or reloaded after an attribute change, never with its state
 * or readings, so lists do not have to be rebuilt for every event.
 */
data class DeviceOutline(
    val name: String,
    val type: String,
    val alias: String?,
    val rooms: List<String>,
    val groups: List<String>,
    val sortBy: String?,
    val icon: String?,
    val attributes: Map<String, String>,
)

fun Device.outline(): DeviceOutline = DeviceOutline(
    name = name,
    type = type,
    alias = alias,
    rooms = rooms,
    groups = groups,
    sortBy = sortBy,
    icon = icon,
    attributes = attributes,
)

/** The name FHEMWEB shows for the device in [room]: `alias_<room>` › `alias` › name (docs/02-fhem-interface.md, 2.8.6). */
fun Device.displayName(room: String?): String = displayName(name, alias, attributes, room)

/** The name FHEMWEB shows for the device in [room]: `alias_<room>` › `alias` › name (docs/02-fhem-interface.md, 2.8.6). */
fun DeviceOutline.displayName(room: String?): String = displayName(name, alias, attributes, room)

private fun displayName(name: String, alias: String?, attributes: Map<String, String>, room: String?): String =
    room?.let { attributes["alias_$it"] } ?: alias ?: name
