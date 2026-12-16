package de.kail3.fhem.go.core.fhem.presentation

import de.kail3.fhem.go.core.fhem.JsonList2Parser
import de.kail3.fhem.go.core.fhem.WidgetSpecParser
import de.kail3.fhem.go.core.model.ColorChannel
import de.kail3.fhem.go.core.model.Control
import de.kail3.fhem.go.core.model.Device
import de.kail3.fhem.go.core.model.DeviceCommand
import de.kail3.fhem.go.core.model.IconAction
import de.kail3.fhem.go.core.model.Reading
import de.kail3.fhem.go.core.model.RoomOutline
import de.kail3.fhem.go.core.model.StateIcon
import de.kail3.fhem.go.core.model.TileType
import de.kail3.fhem.go.core.model.WidgetSpec
import de.kail3.fhem.go.core.model.displayName
import de.kail3.fhem.go.core.model.outline
import de.kail3.fhem.go.core.testing.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PresentationTest {

    private val devices = JsonList2Parser.parse(Fixtures.read(Fixtures.JSONLIST2_SAMPLE)).associateBy { it.name }
    private val web = devices.getValue("WEB")

    private fun resolve(name: String, room: String? = null) =
        DevicePresentationResolver.resolve(devices.getValue(name), room, web)

    private fun synthetic(
        sets: String,
        state: String = "off",
        attributes: Map<String, String> = emptyMap(),
        readings: Map<String, String> = emptyMap(),
    ) = Device(
        name = "Test",
        type = "dummy",
        alias = attributes["alias"],
        rooms = emptyList(),
        groups = emptyList(),
        sortBy = null,
        icon = null,
        state = state,
        readings = readings.mapValues { Reading(it.key, it.value, null) },
        attributes = attributes,
        internals = emptyMap(),
        setCommands = WidgetSpecParser.parsePossibleSets(sets),
    )

    // --- Structure ---

    @Test
    fun `builds rooms like FHEMWEB and hides the room hidden`() {
        val structure = StructureBuilder.build(devices.values.map { it.outline() }, web.outline())
        val names = structure.rooms.map { it.name }

        assertFalse("hidden" in names)
        assertEquals(names.sorted(), names)
        // Outdoor.Temperature is in two rooms.
        assertTrue(structure.room("Outdoor")!!.groups.flatMap { it.devices }.contains("Outdoor.Temperature"))
        assertTrue(structure.room("Heating")!!.groups.flatMap { it.devices }.contains("Outdoor.Temperature"))
    }

    @Test
    fun `leaves out devices of the room hidden unless asked to show them`() {
        val outlines = listOf(
            synthetic("").copy(name = "both", rooms = listOf("hidden", "R")),
            synthetic("").copy(name = "visible", rooms = listOf("R")),
            synthetic("").copy(name = "only", rooms = listOf("hidden")),
        ).map { it.outline() }

        val normal = StructureBuilder.build(outlines, null)
        val all = StructureBuilder.build(outlines, null, showHidden = true)

        assertEquals(listOf("R"), normal.rooms.map { it.name })
        assertEquals(listOf("visible"), normal.room("R")!!.groups.flatMap { it.devices })
        assertEquals(listOf("R", RoomOutline.HIDDEN), all.rooms.map { it.name })
        assertEquals(listOf("both", "visible"), all.room("R")!!.groups.flatMap { it.devices })
        assertEquals(listOf("both", "only"), all.room(RoomOutline.HIDDEN)!!.groups.flatMap { it.devices })
    }

    @Test
    fun `groups devices without group by their type`() {
        val outdoor = StructureBuilder.build(devices.values.map { it.outline() }, web.outline()).room("Outdoor")!!

        assertEquals(listOf("CUL_HM", "SD_WS"), outdoor.groups.map { it.name })
    }

    @Test
    fun `moves technical devices to the system section`() {
        // WEB is in the rooms Central and hidden, as in FHEM's default configuration.
        val outlines = devices.values.map { it.outline() }
        val central = StructureBuilder.build(outlines, web.outline(), showHidden = true).room("Central")!!

        assertEquals(listOf("WEB"), central.system)
        assertFalse(central.groups.any { "WEB" in it.devices })
        assertTrue(StructureBuilder.build(outlines, web.outline()).room("Central")?.system.orEmpty().isEmpty())
    }

    @Test
    fun `respects hiddenroom, hiddengroup and sortRooms of the FHEMWEB instance`() {
        val configured = web.copy(
            attributes = web.attributes + mapOf(
                "hiddenroom" to "Energy,IT",
                "hiddengroup" to "Car",
                "sortRooms" to "Out.* Car",
            ),
        )

        val structure = StructureBuilder.build(devices.values.map { it.outline() }, configured.outline())

        val names = structure.rooms.map { it.name }
        assertFalse("Energy" in names || "IT" in names)
        assertEquals(listOf("Outdoor", "Car"), names.take(2))
        assertTrue(structure.room("Car")!!.groups.none { it.name == "Car" })
    }

    @Test
    fun `sorts devices by sortby, room alias, alias and name`() {
        val outlines = listOf(
            synthetic("").copy(name = "b", alias = "Zeta", rooms = listOf("R")),
            synthetic("").copy(name = "a", rooms = listOf("R"), attributes = mapOf("alias_R" to "Alpha")),
            synthetic("").copy(name = "c", rooms = listOf("R"), sortBy = "0"),
            synthetic("").copy(name = "d", rooms = listOf("R")),
        ).map { it.outline() }

        val room = StructureBuilder.build(outlines, null).room("R")!!

        assertEquals(listOf("c", "a", "d", "b"), room.groups.single().devices)
    }

    @Test
    fun `names a device by room alias, alias and name`() {
        val device = synthetic("", attributes = mapOf("alias" to "Inverter", "alias_Roof" to "PV roof"))

        assertEquals("PV roof", device.displayName("Roof"))
        assertEquals("PV roof", device.outline().displayName("Roof"))
        assertEquals("Inverter", device.displayName("Cellar"))
        assertEquals("Inverter", device.displayName(null))
        assertEquals("Test", synthetic("").displayName("Roof"))
    }

    @Test
    fun `puts devices without room into Unsorted`() {
        val structure = StructureBuilder.build(listOf(synthetic("").outline()), null)

        assertEquals(RoomOutline.UNSORTED, structure.rooms.single().name)
    }

    @Test
    fun `finds the FHEMWEB instance by port`() {
        assertEquals("WEB", StructureBuilder.findWebInstance(devices.values, null, null, 8083)?.name)
        assertEquals("WEB", StructureBuilder.findWebInstance(devices.values, null, "unknown-token", null)?.name)
    }

    // --- Device rows ---

    @Test
    fun `takes icon and command from devStateIcon and buttons from webCmd`() {
        val shutter = resolve("GF.Shutter.Office")

        assertEquals(StateIcon("fts_shutter_100", null), shutter.stateIcon)
        assertEquals(IconAction.Send(DeviceCommand("GF.Shutter.Office", "open")), shutter.iconAction)
        val buttons = shutter.controlRows.single().map { it as Control.Button }
        assertEquals(listOf("open", "stop", "closed"), buttons.map { it.label })
        assertEquals(listOf(false, false, true), buttons.map { it.isCurrent })
        assertEquals(TileType.Shutter, shutter.tileType)
    }

    @Test
    fun `shows multi-line state, alias and the coloured rule icon`() {
        val wallbox = resolve("myGoE", room = "Car")

        assertEquals("Wallbox", wallbox.displayName)
        assertEquals(listOf("not_allowed", "0.00 kW"), wallbox.stateLines)
        assertEquals(StateIcon("ev_car_charger", "white"), wallbox.stateIcon)
        // Without a command in the rule, a tap toggles on/off.
        assertEquals(IconAction.Send(DeviceCommand("myGoE", "on")), wallbox.iconAction)
        // An unknown state such as not_allowed shows the switch as off.
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("myGoE", "on"), DeviceCommand("myGoE", "off"), isOn = false)),
            wallbox.controlRows.single(),
        )
    }

    @Test
    fun `turns webCmd state into the widget of the nameless set command`() {
        val widget = resolve("Radio_Volume").controlRows.single().single() as Control.Widget

        assertEquals("", widget.setName)
        assertEquals(WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false), widget.spec)
        assertEquals("93", widget.value)
        assertEquals(DeviceCommand("Radio_Volume", "", listOf("40")), widget.command("40"))
    }

    @Test
    fun `mixes widgets and buttons and recognises a dimmer`() {
        val star = resolve("HUEDevice7")

        val controls = star.controlRows.single()
        val pct = controls.first() as Control.Widget
        assertEquals("pct", pct.setName)
        assertInstanceOf(WidgetSpec.ColorSlider::class.java, pct.spec)
        assertEquals(ColorChannel.BRIGHTNESS, (pct.spec as WidgetSpec.ColorSlider).channel)
        // webCmd pct:toggle:on:off: toggle, on and off become one switch.
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("HUEDevice7", "on"), DeviceCommand("HUEDevice7", "off"), isOn = true)),
            controls.drop(1),
        )
        assertEquals(TileType.Dimmer, star.tileType)
        assertTrue(star.isActive)
    }

    @Test
    fun `keeps command arguments of webCmd entries`() {
        val pump = resolve("GF.Heating.HotWater.Pump").controlRows.single().map { it as Control.Button }

        assertEquals(DeviceCommand("GF.Heating.HotWater.Pump", "on-for-timer", listOf("600")), pump.first().command)
    }

    @Test
    fun `splits HTML line breaks and ignores an empty webCmd`() {
        val fridge = resolve("MQTT2_Fridge")

        assertEquals("Power: 0.0 W", fridge.stateLines.first())
        assertTrue(fridge.stateLines.size > 1)
        assertTrue(fridge.controlRows.isEmpty())
    }

    @Test
    fun `applies widgetOverride and hideState`() {
        val device = synthetic(
            "pct:noArg on:noArg off:noArg",
            attributes = mapOf("widgetOverride" to "pct:slider,0,5,100 hideState", "webCmd" to "pct"),
            readings = mapOf("pct" to "35"),
        )

        val presentation = DevicePresentationResolver.resolve(device)

        val widget = presentation.controlRows.single().single() as Control.Widget
        assertEquals(WidgetSpec.Slider(0.0, 5.0, 100.0, isFloat = false), widget.spec)
        assertEquals("35", widget.value)
        assertTrue(presentation.stateLines.isEmpty())
    }

    @Test
    fun `uses desired-temp as the default control of a thermostat`() {
        val device = synthetic("desired-temp:slider,5,0.5,30,1", state = "measured-temp: 21.5")

        val presentation = DevicePresentationResolver.resolve(device)

        assertEquals(listOf("21.5 °C"), presentation.stateLines)
        assertEquals("desired-temp", (presentation.controlRows.single().single() as Control.Widget).setName)
        assertEquals(TileType.Thermostat, presentation.tileType)
    }

    @Test
    fun `draws a switch as on only in a state that says so`() {
        fun active(state: String, readings: Map<String, String> = emptyMap()) =
            DevicePresentationResolver.resolve(synthetic("on:noArg off:noArg", state = state, readings = readings)).isActive

        assertTrue(active("on"))
        assertTrue(active("on-for-timer 600"))
        assertFalse(active("off"))
        assertFalse(active("not_allowed\n0.00 kW"))
        // stateFormat shows something else, the state reading still says on.
        assertTrue(active("1250 W", readings = mapOf("state" to "on")))
    }

    @Test
    fun `toggles with the translated on and off of eventMap`() {
        val device = synthetic("on:noArg off:noArg", state = "An", attributes = mapOf("eventMap" to "/on:An/ /off:Aus/"))

        val presentation = DevicePresentationResolver.resolve(device)

        assertEquals(IconAction.Send(DeviceCommand("Test", "Aus")), presentation.iconAction)
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("Test", "An"), DeviceCommand("Test", "Aus"), isOn = true)),
            presentation.controlRows.single(),
        )
        assertTrue(presentation.isActive)
    }

    @Test
    fun `turns on, off and toggle into one switch and keeps other entries`() {
        fun controls(webCmd: String, sets: String = "on:noArg off:noArg toggle:noArg on-for-timer:textField") =
            DevicePresentationResolver.resolve(synthetic(sets, attributes = mapOf("webCmd" to webCmd))).controlRows.single()

        val toggle = Control.Toggle(DeviceCommand("Test", "on"), DeviceCommand("Test", "off"), isOn = false)
        assertEquals(
            listOf(Control.Button("on-for-timer 600", DeviceCommand("Test", "on-for-timer", listOf("600")), false), toggle),
            controls("on-for-timer 600:off:toggle:on"),
        )
        // Upper case commands, as some modules have them.
        val upper = Control.Toggle(DeviceCommand("Test", "ON"), DeviceCommand("Test", "OFF"), isOn = false)
        assertEquals(listOf(upper), controls("ON:OFF:TOGGLE", sets = "ON:noArg OFF:noArg TOGGLE:noArg"))
        // Without both on and off there is nothing to switch: the buttons stay.
        assertEquals(listOf("on", "toggle"), controls("on:toggle").map { (it as Control.Button).label })
    }

    @Test
    fun `shows the switch of a dimmer as on at any level above zero`() {
        fun isOn(state: String) = DevicePresentationResolver.resolve(synthetic("pct:slider,0,1,100 on:noArg off:noArg", state = state))
            .controlRows.single().filterIsInstance<Control.Toggle>().single().isOn

        assertTrue(isOn("dim18%"))
        assertTrue(isOn("on"))
        assertFalse(isOn("off"))
        assertFalse(isOn("0"))
    }

    @Test
    fun `does not act on noFhemwebLink and opens commands for widget links`() {
        val blocked = synthetic("on:noArg off:noArg", attributes = mapOf("devStateIcon" to "off:light_off:noFhemwebLink"))
        val dialog = synthetic("pct:slider,0,1,100", attributes = mapOf("devStateIcon" to ".*:light:pct"))

        assertEquals(IconAction.None, DevicePresentationResolver.resolve(blocked).iconAction)
        assertEquals(IconAction.ShowCommands, DevicePresentationResolver.resolve(dialog).iconAction)
        assertNull(DevicePresentationResolver.resolve(synthetic("")).stateIcon)
    }
}
