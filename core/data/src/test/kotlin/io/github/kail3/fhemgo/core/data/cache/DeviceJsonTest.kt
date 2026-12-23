package io.github.kail3.fhemgo.core.data.cache

import io.github.kail3.fhemgo.core.fhem.JsonList2Parser
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.testing.Fixtures
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceJsonTest {

    @Test
    fun `devices of a real installation survive the cache format unchanged`() {
        val devices = JsonList2Parser.parse(Fixtures.read(Fixtures.JSONLIST2_SAMPLE))
        assertTrue(devices.any { device -> device.setCommands.isNotEmpty() && device.readings.values.any { it.time != null } })
        val serializer = ListSerializer(Device.serializer())

        val decoded = Json.decodeFromString(serializer, Json.encodeToString(serializer, devices))

        assertEquals(devices, decoded)
    }
}
