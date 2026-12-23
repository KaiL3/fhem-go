package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.Reading
import java.time.LocalDateTime

/** A device as `jsonlist2` would deliver it, with only the fields a test needs. */
internal fun testDevice(
    name: String,
    state: String = "",
    rooms: List<String> = emptyList(),
    readings: List<Reading> = emptyList(),
) = Device(
    name = name,
    type = "dummy",
    alias = null,
    rooms = rooms,
    groups = emptyList(),
    sortBy = null,
    icon = null,
    state = state,
    readings = readings.associateBy { it.name },
    attributes = if (rooms.isEmpty()) emptyMap() else mapOf("room" to rooms.joinToString(",")),
    internals = mapOf("TYPE" to "dummy", "STATE" to state),
    setCommands = emptyList(),
)

internal fun reading(name: String, value: String, time: String) =
    Reading(name, value, LocalDateTime.parse(time.replace(' ', 'T')))
