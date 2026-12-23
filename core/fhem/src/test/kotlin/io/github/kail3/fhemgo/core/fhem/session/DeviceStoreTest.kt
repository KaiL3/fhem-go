package io.github.kail3.fhemgo.core.fhem.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class DeviceStoreTest {

    private val store = DeviceStore()

    @Test
    fun `keeps the flow of a device across snapshots`() {
        store.replaceAll(listOf(testDevice("Lamp", state = "off"), testDevice("Pump", state = "on")))
        val lamp = store.device("Lamp")!!

        store.replaceAll(listOf(testDevice("Lamp", state = "on")))

        assertEquals("on", lamp.value.state)
        assertNull(store.device("Pump"))
        assertEquals(setOf("Lamp"), store.structure.value.keys)
    }

    @Test
    fun `changes the structure only for structural changes`() {
        store.replaceAll(listOf(testDevice("Lamp", state = "off", rooms = listOf("Kitchen"))))
        val structure = store.structure.value

        store.updateState("Lamp", "on")
        store.updateReading("Lamp", "pct", "40", null)
        assertSame(structure, store.structure.value)

        store.put(testDevice("Lamp", state = "on", rooms = listOf("Garden")))
        assertEquals(listOf("Garden"), store.structure.value.getValue("Lamp").rooms)
    }

    @Test
    fun `keeps the previous timestamp when an update brings none`() {
        store.replaceAll(listOf(testDevice("Thermo", readings = listOf(reading("temperature", "20.0", "2026-12-14 10:00:00")))))

        store.updateReading("Thermo", "temperature", "20.5", null)

        assertEquals(reading("temperature", "20.5", "2026-12-14 10:00:00"), store.device("Thermo")!!.value.readings["temperature"])
    }

    @Test
    fun `ignores updates for unknown devices`() {
        store.updateState("Ghost", "on")
        store.updateReading("Ghost", "pct", "1", null)

        assertNull(store.device("Ghost"))
        assertEquals(emptyMap<String, Any>(), store.snapshot())
    }
}
