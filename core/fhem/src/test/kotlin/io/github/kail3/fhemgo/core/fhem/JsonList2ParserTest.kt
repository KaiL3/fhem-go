package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.ColorModel
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec
import io.github.kail3.fhemgo.core.testing.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

class JsonList2ParserTest {

    private val devices: Map<String, Device> by lazy {
        JsonList2Parser.parse(Fixtures.read(Fixtures.JSONLIST2_SAMPLE)).associateBy { it.name }
    }

    private fun device(name: String) = requireNotNull(devices[name]) { "Device $name missing in fixture" }

    private fun Device.command(name: String) = setCommands.single { it.name == name }.widget

    @Test
    fun `reads all devices of the recorded installation`() {
        val all = JsonList2Parser.parse(Fixtures.read(Fixtures.JSONLIST2_SAMPLE))

        assertEquals(18, all.size)
        assertEquals("HUEDevice7", all.first().name)
        assertEquals("WEB", all.last().name)
    }

    @Test
    fun `maps identity, structure and readings`() {
        val lamp = device("HUEDevice7")

        assertEquals("HUEDevice", lamp.type)
        assertEquals("Star", lamp.alias)
        assertEquals(listOf("GF.LivingRoom"), lamp.rooms)
        assertEquals(listOf("GF.LivingRoom"), lamp.groups)
        assertEquals("dim18%", lamp.state)
        assertEquals("18", lamp.readings.getValue("pct").value)
        assertEquals(LocalDateTime.of(2026, 12, 14, 18, 17, 6), lamp.readings.getValue("pct").time)
        assertEquals("pct:toggle:on:off", lamp.attributes["webCmd"])
        assertEquals("deCONZ", lamp.internals["IODev"])
    }

    @Test
    fun `hue light offers brightness and colour sliders`() {
        val light = device("HUEDevice6")

        assertEquals(WidgetSpec.ColorSlider(ColorChannel.BRIGHTNESS, 0.0, 1.0, 100.0), light.command("pct"))
        assertEquals(WidgetSpec.ColorPicker(ColorModel.RGB), light.command("rgb"))
        assertEquals(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 154.0, 1.0, 500.0), light.command("ct"))
        assertEquals(WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 2000.0, 1.0, 6500.0), light.command("color"))
        assertEquals(WidgetSpec.FreeText, light.command("xy"))
        assertEquals("?", (light.command("attrTemplate") as WidgetSpec.Select).options.first())
    }

    @Test
    fun `shutter possible sets start with a space`() {
        val shutter = device("GF.Shutter.Office")

        assertEquals("up", shutter.setCommands.first().name)
        assertEquals(
            WidgetSpec.Select(listOf("0", "10", "20", "30", "40", "50", "60", "70", "80", "90", "100")),
            shutter.command("pct"),
        )
        assertEquals(WidgetSpec.TextField(isMultiline = false), shutter.command("drive"))
    }

    @Test
    fun `thermostat with hidden room and value list`() {
        val thermostat = device("HM_1A0004_Clima")

        assertEquals(listOf("GF.Bathroom", "hidden"), thermostat.rooms)
        assertEquals("sani_heating", thermostat.icon)
        assertEquals("Towel radiator", thermostat.alias)
        val desired = thermostat.command("desired-temp") as WidgetSpec.Select
        assertEquals(listOf("on", "off", "5.0", "5.5"), desired.options.take(4))
        assertEquals("30.0", desired.options.last())
        assertEquals(WidgetSpec.Select(listOf("off", "noArg", "on")), thermostat.command("inhibit"))
    }

    @Test
    fun `dummy with an unnamed slider command`() {
        assertEquals(
            listOf(SetCommand("", WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false))),
            device("Radio_Volume").setCommands,
        )
    }

    @Test
    fun `sensors without set commands and with several rooms`() {
        val sensor = device("Outdoor.Temperature")

        assertTrue(sensor.setCommands.isEmpty())
        assertEquals(listOf("Outdoor", "Heating"), sensor.rooms)
        assertNull(sensor.alias)
    }

    @Test
    fun `state can span several lines or contain html`() {
        assertEquals("not_allowed\n0.00 kW", device("myGoE").state)
        assertTrue("<br>" in device("MQTT2_Fridge").state)
    }

    @Test
    fun `charger widgets`() {
        val charger = device("myGoE")

        assertEquals(WidgetSpec.NoArg, charger.command("on"))
        assertEquals(WidgetSpec.Slider(6.0, 1.0, 16.0, isFloat = false), charger.command("amp_current"))
        assertEquals(WidgetSpec.ColorPicker(ColorModel.RGB), charger.command("led_color_chg"))
        assertEquals(WidgetSpec.Select(listOf("0", "1")), charger.command("allow_charging"))
    }

    @Test
    fun `reading names may contain dots`() {
        assertEquals("119", device("MyObis").readings.getValue("1.0.81.7.1.255").value)
    }

    @Test
    fun `possible attrs are not kept`() {
        assertFalse(devices.values.any { device -> device.attributes.containsKey("PossibleAttrs") })
    }

    @Test
    fun `tolerates broken entries`() {
        val response = """
            {"Arg":"","Results":[
              {"Name":"ok","Internals":{"TYPE":"dummy","STATE":"on","NR":7},
               "Readings":{"state":{"Value":"on","Time":"<BINARY>"},"broken":"x"},
               "Attributes":{"room":" A , ,B "}},
              {"PossibleSets":"on off"},
              "not an object"
            ],"totalResultsReturned":3}
        """.trimIndent()

        val result = JsonList2Parser.parse(response)

        assertEquals(1, result.size)
        val device = result.single()
        assertEquals(listOf("A", "B"), device.rooms)
        assertEquals("7", device.internals["NR"])
        assertNull(device.readings.getValue("state").time)
        assertFalse("broken" in device.readings)
        assertTrue(device.setCommands.isEmpty())
    }

    @Test
    fun `rejects responses that are not a jsonlist2 result`() {
        assertThrows<IllegalArgumentException> { JsonList2Parser.parse("Unknown command jsonlist2") }
        assertThrows<IllegalArgumentException> { JsonList2Parser.parse("""{"Arg":""}""") }
    }
}
