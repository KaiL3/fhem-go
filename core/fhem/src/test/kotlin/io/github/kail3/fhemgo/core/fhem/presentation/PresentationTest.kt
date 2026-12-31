package io.github.kail3.fhemgo.core.fhem.presentation

import io.github.kail3.fhemgo.core.fhem.JsonList2Parser
import io.github.kail3.fhemgo.core.fhem.WidgetSpecParser
import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.ColorModel
import io.github.kail3.fhemgo.core.model.CommandSymbol
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction
import io.github.kail3.fhemgo.core.model.NumberRange
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.StateIcon
import io.github.kail3.fhemgo.core.model.TileType
import io.github.kail3.fhemgo.core.model.WidgetMeaning
import io.github.kail3.fhemgo.core.model.WidgetSpec
import io.github.kail3.fhemgo.core.model.numberRange
import io.github.kail3.fhemgo.core.model.displayName
import io.github.kail3.fhemgo.core.model.outline
import io.github.kail3.fhemgo.core.testing.Fixtures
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
    fun `picks room icons like FHEMWEB, from roomIcons or ico and the room name`() {
        val rules = "GF\\..*:house@orange GF.Basement:scene_cellar Out:wrong Weather: [bad:wrong Heating:sani_heating"
        val configured = web.copy(attributes = web.attributes + ("roomIcons" to rules))

        val structure = StructureBuilder.build(devices.values.map { it.outline() }, configured.outline())

        fun icon(room: String) = structure.room(room)!!.icon
        assertEquals(StateIcon("house", "orange"), icon("GF.LivingRoom"))
        // The last matching rule wins.
        assertEquals(StateIcon("scene_cellar", null), icon("GF.Basement"))
        assertEquals(StateIcon("sani_heating", null), icon("Heating"))
        // Patterns are anchored, an invalid one is skipped.
        assertEquals(StateIcon("icoOutdoor", null), icon("Outdoor"))
        assertEquals(StateIcon("icoUF.LivingRoom", null), icon("UF.LivingRoom"))
        // A rule without icon removes it.
        assertNull(icon("Weather"))
    }

    @Test
    fun `a room name that cannot be an icon name has no icon`() {
        val outlines = listOf(synthetic("").copy(name = "lamp", rooms = listOf("Küche"))).map { it.outline() }

        assertNull(StructureBuilder.build(outlines, null).room("Küche")!!.icon)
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
    fun `takes icon and command from devStateIcon and keys from webCmd and cmdIcon`() {
        val shutter = resolve("GF.Shutter.Office")

        assertEquals(StateIcon("fts_shutter_100", null), shutter.stateIcon)
        assertEquals(IconAction.Send(DeviceCommand("GF.Shutter.Office", "open")), shutter.iconAction)
        // cmdIcon gives the shutter's commands icons: they become shutter keys in the title line.
        val keys = shutter.titleControls.map { it as Control.Button }
        assertEquals(listOf("open", "stop", "closed"), keys.map { it.label })
        assertEquals(listOf(false, false, true), keys.map { it.isCurrent })
        assertEquals(listOf("fts_shutter_up", "fts_shutter_manual", "fts_shutter_down"), keys.map { it.icon?.name })
        assertEquals(listOf(CommandSymbol.Up, CommandSymbol.Stop, CommandSymbol.Down), keys.map { it.symbol })
        // webCmd has no control for the position: the list 0,10,…,100 becomes a slider.
        val position = shutter.controlRows.single().single() as Control.Widget
        assertEquals("pct" to WidgetSpec.Slider(0.0, 10.0, 100.0, isFloat = false), position.setName to position.spec)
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
        assertEquals(listOf("on", "off"), wallbox.controlRows.single().map { (it as Control.Button).label })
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
        assertEquals(listOf("toggle", "on", "off"), controls.drop(1).map { (it as Control.Button).label })
        assertEquals(TileType.Dimmer, star.tileType)
        assertTrue(star.isActive)
    }

    @Test
    fun `keeps command arguments of webCmd entries`() {
        val pump = resolve("GF.Heating.HotWater.Pump").controlRows.single().map { it as Control.Button }

        assertEquals(DeviceCommand("GF.Heating.HotWater.Pump", "on-for-timer", listOf("600")), pump.first().command)
        // webCmdLabel separated by commas is one label for two entries: FHEMWEB ignores it, so does the app.
        assertEquals(listOf("on-for-timer 600", "on-for-timer 1200"), pump.map { it.label })
        assertEquals(listOf(null, null), pump.map { it.caption })
    }

    @Test
    fun `places webCmdLabel before its control as plain text like FHEMWEB`() {
        val device = synthetic(
            "on:noArg off:noArg pct:slider,0,1,100",
            attributes = mapOf(
                "webCmd" to "on-for-timer 600:on-for-timer 1200:pct",
                "webCmdLabel" to "10 <b>minutes</b>:20&nbsp;minutes:Level",
            ),
        )

        val controls = DevicePresentationResolver.resolve(device).controlRows.single()

        val buttons = controls.take(2).map { it as Control.Button }
        // The button keeps the command as its text; the label is the caption before it.
        assertEquals(listOf("on-for-timer 600", "on-for-timer 1200"), buttons.map { it.label })
        assertEquals(listOf("10 minutes", "20 minutes"), buttons.map { it.caption })
        assertEquals(DeviceCommand("Test", "on-for-timer", listOf("1200")), buttons[1].command)
        assertEquals("Level", (controls[2] as Control.Widget).caption)
    }

    @Test
    fun `starts a new row after a webCmdLabel with a line break`() {
        val device = synthetic(
            "on:noArg off:noArg pct:slider,0,1,100",
            attributes = mapOf("webCmd" to "on:off:pct", "webCmdLabel" to "Light: \n:Level"),
        )

        val rows = DevicePresentationResolver.resolve(device).controlRows

        assertEquals(2, rows.size)
        assertEquals(listOf("Light", null), rows[0].map { it.caption })
        assertEquals("Level", (rows[1].single() as Control.Widget).caption)
        // As a switch, on and off move into the title line; no caption stays behind on its own.
        val switch = appStyle(device)
        assertEquals("Light", (switch.titleControls.single() as Control.Toggle).caption)
        assertEquals(listOf(listOf("Level")), switch.controlRows.map { row -> row.map { it.caption } })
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
        assertEquals("desired-temp", presentation.target?.setName)
        assertEquals(listOf(presentation.target), presentation.titleControls)
        assertTrue(presentation.controlRows.isEmpty())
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
        assertEquals(listOf("An", "Aus"), presentation.controlRows.single().map { (it as Control.Button).label })
        assertTrue(presentation.isActive)
    }

    @Test
    fun `shows every STATE line with white space as FHEMWEB's HTML does`() {
        val device = synthetic(
            "",
            state = "Room: 19.7 °C<br> Flow:  32.4 °C<br>&nbsp;Return: 29.6 °C<br>Boiler: 42.4 °C<br>Tank: 44.4 °C ",
        )

        assertEquals(
            listOf("Room: 19.7 °C", "Flow: 32.4 °C", "\u00A0Return: 29.6 °C", "Boiler: 42.4 °C", "Tank: 44.4 °C"),
            DevicePresentationResolver.resolve(device).stateLines,
        )
    }

    // --- Controls by tile type (docs/05-ui-ux.md, 5.4) ---

    @Test
    fun `gives a dimmer a slider for its level unless webCmd has one`() {
        val dimmer = synthetic(
            "on:noArg off:noArg pct:slider,0,1,100 rgb:colorpicker,RGB",
            state = "on",
            readings = mapOf("pct" to "35"),
        )
        fun rows(vararg attributes: Pair<String, String>) =
            DevicePresentationResolver.resolve(dimmer.copy(attributes = mapOf(*attributes))).controlRows
                .map { row -> row.map { (it as? Control.Widget)?.setName ?: (it as Control.Button).label } }

        val level = DevicePresentationResolver.resolve(dimmer).level
        assertEquals("35", level?.value)
        assertEquals(DeviceCommand("Test", "pct", listOf("40")), level?.command("40"))
        // FHEM's own controls stay; the slider goes below them.
        assertEquals(listOf(listOf("on", "off"), listOf("pct")), rows())
        assertEquals(listOf(listOf("on", "off", "rgb"), listOf("pct")), rows("webCmd" to "on:off:rgb"))
        assertEquals(
            listOf(listOf("pct 50"), listOf("pct")),
            rows("webCmd" to "pct 50", "devStateIcon" to "on:light_on"),
        )
        assertEquals(listOf(listOf("pct", "on", "off")), rows("webCmd" to "pct:on:off"))

        assertNull(DevicePresentationResolver.resolve(synthetic("on:noArg off:noArg", state = "on")).level)
    }

    @Test
    fun `takes the level of a dimmer from its state if there is no reading`() {
        fun level(state: String) =
            DevicePresentationResolver.resolve(synthetic("on:noArg off:noArg dim:slider,0,1,99", state = state)).level

        assertEquals("40", level("dim 40")?.value)
        assertEquals("18", level("dim18%")?.value)
        // Other states name no level, but the lamp can still be dimmed.
        assertEquals("dim", level("on")?.setName)
        assertNull(level("on")?.value)
        assertNull(level("on-for-timer 600")?.value)
    }

    @Test
    fun `prefers percent to the raw brightness of a dimmer`() {
        val device = synthetic("on:noArg off:noArg bri:slider,0,1,254 pct:slider,0,1,100")

        assertEquals("pct", DevicePresentationResolver.resolve(device).level?.setName)
    }

    @Test
    fun `gives a shutter keys and a slider for its position`() {
        val sets = "up:noArg down:noArg stop:noArg pct:slider,0,1,100"
        fun shutter(sets: String, vararg attributes: Pair<String, String>) = DevicePresentationResolver.resolve(
            synthetic(sets, state = "40", attributes = mapOf(*attributes), readings = mapOf("pct" to "40")),
        )
        fun DevicePresentation.keys() = titleControls.map { it as Control.Button }.map { it.label to it.symbol }
        fun DevicePresentation.below() =
            controlRows.map { row -> row.map { (it as? Control.Widget)?.setName ?: (it as Control.Button).label } }
        val upStopDown =
            listOf("up" to CommandSymbol.Up, "stop" to CommandSymbol.Stop, "down" to CommandSymbol.Down)

        val plain = shutter(sets)
        assertEquals(upStopDown, plain.keys())
        assertEquals("40", (plain.controlRows.single().single() as Control.Widget).value)
        assertEquals(WidgetMeaning.Position, (plain.controlRows.single().single() as Control.Widget).meaning)
        // Dragging across a 1×1 tile is for dimmers only.
        assertNull(plain.level)
        // With webCmd it looks the same; its other entries stay below.
        val withCommands = shutter("$sets half:noArg", "webCmd" to "up:stop:down:half")
        assertEquals(upStopDown, withCommands.keys())
        assertEquals(listOf(listOf("half"), listOf("pct")), withCommands.below())
        assertEquals(listOf(listOf("pct")), shutter(sets, "webCmd" to "up:stop:down:pct").below())

        val openClose = shutter("open:noArg close:noArg position:slider,0,1,100")
        assertEquals(listOf("open" to CommandSymbol.Up, "close" to CommandSymbol.Down), openClose.keys())
        assertEquals(listOf(listOf("position")), openClose.below())
        val renamed = shutter(sets, "eventMap" to "/up:hoch/down:runter/")
        assertEquals(listOf("hoch", "stop", "runter"), renamed.keys().map { it.first })
    }

    @Test
    fun `turns a longer list of evenly spaced numbers into a slider`() {
        fun control(list: String, vararg attributes: Pair<String, String>) = DevicePresentationResolver.resolve(
            synthetic("value:$list", attributes = mapOf("webCmd" to "value", *attributes)),
        ).controlRows.single().single() as Control.Widget

        assertEquals(WidgetSpec.Slider(0.0, 10.0, 40.0, isFloat = false), control("0,10,20,30,40").spec)
        assertEquals(WidgetSpec.Slider(1.0, 0.5, 3.0, isFloat = true), control("1.0,1.5,2.0,2.5,3.0").spec)
        // The app's own sliders have a readable name, those of webCmd keep FHEM's.
        assertNull(control("0,10,20,30,40").meaning)
        // Few values, other values, uneven steps, or numbers a slider would write differently: as in FHEMWEB.
        for (list in listOf("1,2,3", "off,10,20,30,40", "0,10,20,50,100", "1.00,2.00,3.00,4.00,5.00")) {
            assertTrue(control(list).spec is WidgetSpec.Select, list)
        }
    }

    @Test
    fun `gives a thermostat a target instead of its slider or value list`() {
        val list = "desired-temp:off,on,5.0,5.5,6.0,6.5 mode:auto,manual"
        fun thermostat(sets: String, vararg attributes: Pair<String, String>) = DevicePresentationResolver.resolve(
            synthetic(
                sets,
                attributes = mapOf(*attributes),
                readings = mapOf("desired-temp" to "6.0", "measured-temp" to "20.5"),
            ),
        )

        val target = thermostat(list).target
        assertEquals(NumberRange(5.0, 0.5, 6.5, 1), target?.range)
        assertEquals("6.0", target?.value)
        assertEquals(listOf("off", "on"), target?.others)
        assertEquals(DeviceCommand("Test", "desired-temp", listOf("5.5")), target?.command("5.5"))
        assertEquals("20.5", thermostat(list).actualTemperature)
        // The other controls of webCmd stay.
        val withMode = thermostat(list, "webCmd" to "desired-temp:mode")
        assertEquals(listOf(target), withMode.titleControls)
        assertEquals("mode", (withMode.controlRows.single().single() as Control.Widget).setName)
        assertEquals(NumberRange(5.0, 0.5, 30.0, 1), thermostat("desired-temp:slider,5,0.5,30,1").target?.range)
        // Without numbers to step through, the control stays as FHEM describes it.
        val modes = thermostat("desired-temp:low,high")
        assertNull(modes.target)
        assertEquals("desired-temp", (modes.controlRows.single().single() as Control.Widget).setName)
    }

    @Test
    fun `steps through numbers and accepts only evenly spaced lists`() {
        val range = NumberRange(5.0, 0.5, 30.0, 1)
        assertEquals(listOf("21.5", "20.5"), listOf(true, false).map { range.textOf(range.next(21.0, it)) })
        // From a value between two steps to the neighbouring ones.
        assertEquals(listOf("21.5", "21.0"), listOf(true, false).map { range.textOf(range.next(21.3, it)) })
        assertEquals(listOf(30.0, 5.0), listOf(range.next(30.0, up = true), range.next(5.0, up = false)))

        assertNull(WidgetSpec.Select(listOf("0", "10", "50", "100")).numberRange())
        // FHEM would not accept 5.0 if it lists 5.
        assertNull(WidgetSpec.Select(listOf("5", "5.5", "6")).numberRange())
        assertNull(WidgetSpec.Select(listOf("on", "off")).numberRange())
    }

    // --- App-style controls (docs/05-ui-ux.md, 5.6) ---

    @Test
    fun `keeps on and off as buttons when a stateFormat text cannot tell the switch state`() {
        val inverter = synthetic(
            "on:noArg off:noArg",
            state = "PV: 34.6 W<br>Yield: 245 Wh",
            attributes = mapOf("stateFormat" to "PV: power W<br>Yield: yieldday Wh"),
        )

        val presentation = appStyle(inverter)

        assertTrue(presentation.titleControls.isEmpty())
        assertEquals(listOf("on", "off"), presentation.controlRows.flatten().map { (it as Control.Button).label })
        // With a state reading, or a stateFormat that shows on or off, the switch knows its state.
        val withReading = appStyle(inverter.copy(readings = mapOf("state" to Reading("state", "on", null))))
        assertEquals(true, (withReading.titleControls.single() as Control.Toggle).isOn)
        val sayingOn = appStyle(inverter.copy(state = "on"))
        assertEquals(true, (sayingOn.titleControls.single() as Control.Toggle).isOn)
    }

    private fun appStyle(device: Device, room: String? = null) =
        DevicePresentationResolver.resolve(device, room, web, appStyle = true)

    @Test
    fun `moves the switch of on and off into the title line`() {
        // webCmd on:off; an unknown state such as not_allowed shows the switch as off.
        val wallbox = appStyle(devices.getValue("myGoE"))
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("myGoE", "on"), DeviceCommand("myGoE", "off"), isOn = false)),
            wallbox.titleControls,
        )
        assertTrue(wallbox.controlRows.isEmpty())
        // webCmd pct:toggle:on:off: toggle, on and off become one switch, the slider stays below.
        val star = appStyle(devices.getValue("HUEDevice7"))
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("HUEDevice7", "on"), DeviceCommand("HUEDevice7", "off"), isOn = true)),
            star.titleControls,
        )
        assertEquals("pct", (star.controlRows.single().single() as Control.Widget).setName)
        // The eventMap names of on and off are sent as they are.
        val translated = appStyle(
            synthetic("on:noArg off:noArg", state = "An", attributes = mapOf("eventMap" to "/on:An/ /off:Aus/")),
        )
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("Test", "An"), DeviceCommand("Test", "Aus"), isOn = true)),
            translated.titleControls,
        )
    }

    @Test
    fun `turns on, off and toggle into one switch and keeps other entries`() {
        fun resolve(webCmd: String, sets: String = "on:noArg off:noArg toggle:noArg on-for-timer:textField") =
            appStyle(synthetic(sets, attributes = mapOf("webCmd" to webCmd)))

        val timer = resolve("on-for-timer 600:off:toggle:on")
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("Test", "on"), DeviceCommand("Test", "off"), isOn = false)),
            timer.titleControls,
        )
        assertEquals(
            listOf(Control.Button("on-for-timer 600", DeviceCommand("Test", "on-for-timer", listOf("600")), false)),
            timer.controlRows.single(),
        )
        // Upper case commands, as some modules have them.
        val upper = resolve("ON:OFF:TOGGLE", sets = "ON:noArg OFF:noArg TOGGLE:noArg")
        assertEquals(
            listOf(Control.Toggle(DeviceCommand("Test", "ON"), DeviceCommand("Test", "OFF"), isOn = false)),
            upper.titleControls,
        )
        assertTrue(upper.controlRows.isEmpty())
        // Without both on and off there is nothing to switch: the buttons stay.
        val half = resolve("on:toggle")
        assertTrue(half.titleControls.isEmpty())
        assertEquals(listOf("on", "toggle"), half.controlRows.single().map { (it as Control.Button).label })
    }

    @Test
    fun `shows the switch of a dimmer as on at any level above zero`() {
        fun isOn(state: String): Boolean {
            val device = synthetic("pct:slider,0,1,100 on:noArg off:noArg", state = state)
            return (appStyle(device).titleControls.single() as Control.Toggle).isOn
        }

        assertTrue(isOn("dim18%"))
        assertTrue(isOn("on"))
        assertFalse(isOn("off"))
        assertFalse(isOn("0"))
    }

    @Test
    fun `gives the keys of a shutter icons, also under their eventMap names`() {
        val office = appStyle(devices.getValue("GF.Shutter.Office"))
        val officeKeys = office.titleControls.map { it as Control.Button }
        assertEquals(listOf("open", "stop", "closed"), officeKeys.map { it.label })
        assertEquals(listOf(CommandSymbol.Up, CommandSymbol.Stop, CommandSymbol.Down), officeKeys.map { it.symbol })
        assertEquals(listOf(false, false, true), officeKeys.map { it.isCurrent })
        assertEquals("pct", (office.controlRows.single().single() as Control.Widget).setName)

        val translated = appStyle(
            synthetic(
                "up:noArg down:noArg stop:noArg half:noArg",
                state = "half",
                attributes = mapOf("webCmd" to "hoch:half:stop:runter", "eventMap" to "/up:hoch/ /down:runter/"),
            ),
        )
        val keys = translated.titleControls.map { it as Control.Button }
        assertEquals(listOf("hoch", "stop", "runter"), keys.map { it.label })
        assertEquals(listOf(CommandSymbol.Up, CommandSymbol.Stop, CommandSymbol.Down), keys.map { it.symbol })
        // Other commands of the shutter stay buttons below.
        val rest = translated.controlRows.single().single() as Control.Button
        assertEquals("half", rest.label)
        assertNull(rest.symbol)
        assertTrue(rest.isCurrent)
        // stop of a device that is no shutter keeps its text.
        val player = appStyle(synthetic("play:noArg stop:noArg", attributes = mapOf("webCmd" to "play:stop")))
        assertTrue(player.titleControls.isEmpty())
        assertEquals(listOf(null, null), player.controlRows.single().map { (it as Control.Button).symbol })
    }

    // --- Look set in FHEM (docs/05-ui-ux.md, 5.6) ---

    @Test
    fun `shows the cmdIcon of a command, also with app-style controls`() {
        val device = synthetic(
            "on:noArg off:noArg on-for-timer:textField",
            attributes = mapOf("webCmd" to "on:off:on-for-timer 300", "cmdIcon" to "on:light_on off:light_off@red"),
        )

        for (appStyle in listOf(false, true)) {
            val presentation = DevicePresentationResolver.resolve(device, appStyle = appStyle)
            // FHEM's own look wins: no switch, the icons stay.
            assertTrue(presentation.titleControls.isEmpty())
            val buttons = presentation.controlRows.single().map { it as Control.Button }
            assertEquals(
                listOf(StateIcon("light_on", null), StateIcon("light_off", "red"), null),
                buttons.map { it.icon },
            )
        }
    }

    @Test
    fun `keeps the cmdIcon of shutter keys`() {
        val device = synthetic(
            "up:noArg down:noArg stop:noArg",
            attributes = mapOf(
                "webCmd" to "up:stop:down",
                "cmdIcon" to "up:fts_shutter_up stop:fts_shutter_manual down:fts_shutter_down",
            ),
        )

        val keys = DevicePresentationResolver.resolve(device).titleControls.map { it as Control.Button }

        assertEquals(listOf(CommandSymbol.Up, CommandSymbol.Stop, CommandSymbol.Down), keys.map { it.symbol })
        assertEquals(listOf("fts_shutter_up", "fts_shutter_manual", "fts_shutter_down"), keys.map { it.icon?.name })
    }

    @Test
    fun `turns uzsuToggle into a switch that sends the value alone`() {
        val toggle = mapOf("widgetOverride" to "state:uzsuToggle,off,on")
        val device = synthetic("on:noArg off:noArg", state = "on", attributes = toggle + ("webCmd" to "state"))

        val presentation = DevicePresentationResolver.resolve(device)

        assertEquals(
            listOf(
                Control.Toggle(DeviceCommand("Test", "", listOf("on")), DeviceCommand("Test", "", listOf("off")), true),
            ),
            presentation.titleControls,
        )
        assertTrue(presentation.controlRows.isEmpty())
        // Without webCmd state, FHEMWEB keeps its buttons; so does the app.
        val buttons = DevicePresentationResolver.resolve(device.copy(attributes = toggle))
        assertEquals(listOf("on", "off"), buttons.controlRows.single().map { (it as Control.Button).label })
    }

    @Test
    fun `shows the icon of iconSwitch like FHEMWEB and sends the next value`() {
        fun key(state: String, override: String = "state:iconSwitch,on,light_off,off,light_on@orange") =
            DevicePresentationResolver.resolve(
                synthetic(
                    "on:noArg off:noArg pct:slider,0,1,100",
                    state = state,
                    attributes = mapOf("webCmd" to override.substringBefore(':'), "widgetOverride" to override),
                    readings = mapOf("pct" to "30"),
                ),
            ).controlRows.first().single() as Control.Button

        // As DOIF writes it: each value is followed by the icon of the other state.
        assertEquals(DeviceCommand("Test", "", listOf("off")), key("on").command)
        assertEquals(StateIcon("light_on", "orange"), key("on").icon)
        assertEquals(DeviceCommand("Test", "", listOf("on")), key("off").command)
        assertEquals(StateIcon("light_off", null), key("off").icon)
        // An unknown value sends the first one.
        assertEquals(DeviceCommand("Test", "", listOf("on")), key("unknown").command)
        // Numbers match the first value at least as large: 30 → 50, so 100 comes next.
        val level = key("on", override = "pct:iconSwitch,0,dim0,50,dim50,100,dim100")
        assertEquals(DeviceCommand("Test", "pct", listOf("100")), level.command)
        assertEquals("dim100", level.icon?.name)
    }

    @Test
    fun `turns shutter_v into shutter keys and a position slider`() {
        val device = synthetic(
            "up:noArg down:noArg stop:noArg pct:slider,0,1,100",
            attributes = mapOf("webCmd" to "pct", "widgetOverride" to "pct:shutter_v,pct,position,up,down,stop"),
            readings = mapOf("position" to "40"),
        )

        val presentation = DevicePresentationResolver.resolve(device)

        val keys = presentation.titleControls.map { it as Control.Button }
        assertEquals(listOf("up", "stop", "down"), keys.map { it.command.name })
        assertEquals(listOf(CommandSymbol.Up, CommandSymbol.Stop, CommandSymbol.Down), keys.map { it.symbol })
        val position = presentation.controlRows.single().single() as Control.Widget
        assertEquals(DeviceCommand("Test", "pct", listOf("55")), position.command("55"))
        assertEquals("40", position.value)
    }

    @Test
    fun `does not act on noFhemwebLink and opens commands for widget links`() {
        val blocked = synthetic("on:noArg off:noArg", attributes = mapOf("devStateIcon" to "off:light_off:noFhemwebLink"))
        val dialog = synthetic("pct:slider,0,1,100", attributes = mapOf("devStateIcon" to ".*:light:pct"))

        assertEquals(IconAction.None, DevicePresentationResolver.resolve(blocked).iconAction)
        assertEquals(IconAction.ShowCommands, DevicePresentationResolver.resolve(dialog).iconAction)
        assertNull(DevicePresentationResolver.resolve(synthetic("")).stateIcon)
    }

    @Test
    fun `marks commands that set a fixed colour`() {
        val row = DevicePresentationResolver.resolve(
            synthetic(
                "on:noArg off:noArg rgb:colorpicker,RGB ct:colorpicker,CT,154,1,500",
                attributes = mapOf("webCmd" to "rgb:rgb ff0000:ct 490:rgb random:ct 6500"),
            ),
        ).controlRows.first()

        assertInstanceOf(Control.Widget::class.java, row[0])
        assertEquals(
            listOf(
                WidgetSpec.ColorPicker(ColorModel.RGB),
                WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 154.0, 1.0, 500.0),
                null,
                // Outside the range, the colour would be wrong.
                null,
            ),
            row.drop(1).map { (it as Control.Button).colorSpec },
        )
    }
}
