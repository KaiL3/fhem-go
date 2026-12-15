package de.kail3.fhem.app.feature.device

import de.kail3.fhem.app.core.model.Device
import de.kail3.fhem.app.core.model.Reading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandValueTest {

    /** A device with `stateFormat`: STATE holds several readings and HTML. */
    private val device = Device(
        name = "inverter",
        type = "MQTT2_DEVICE",
        alias = null,
        rooms = emptyList(),
        groups = emptyList(),
        sortBy = null,
        icon = null,
        state = "PV: 0 W<br>Yield: 346 Wh",
        readings = listOf("state" to "online", "limit" to "458").associate { (name, value) -> name to Reading(name, value, null) },
        attributes = emptyMap(),
        internals = emptyMap(),
        setCommands = emptyList(),
    )

    @Test
    fun `a command shows the reading of the same name`() {
        assertEquals("458", commandValue(device, "limit"))
    }

    @Test
    fun `a command without such a reading shows nothing, not STATE`() {
        assertNull(commandValue(device, "attrTemplate"))
    }

    @Test
    fun `set without a command name shows the state reading`() {
        assertEquals("online", commandValue(device, ""))
    }
}
