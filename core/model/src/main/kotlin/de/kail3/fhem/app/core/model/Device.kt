package de.kail3.fhem.app.core.model

import java.time.LocalDateTime

/** A FHEM device as delivered by `jsonlist2`, reduced to what the app needs. */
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
data class Reading(
    val name: String,
    val value: String,
    val time: LocalDateTime?,
)

/**
 * One entry of `PossibleSets`, e.g. `pct:slider,0,1,100`.
 *
 * [name] can be empty: a dummy with `setList :slider,0,1,100` offers a value
 * without a command name, which is sent as `set <device> <value>`.
 */
data class SetCommand(
    val name: String,
    val widget: WidgetSpec,
)
