package io.github.kail3.fhemgo.core.fhem.presentation

import io.github.kail3.fhemgo.core.fhem.WidgetSpecParser
import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.CommandSymbol
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.StateIcon
import io.github.kail3.fhemgo.core.model.TileType
import io.github.kail3.fhemgo.core.model.WidgetMeaning
import io.github.kail3.fhemgo.core.model.WidgetSpec
import io.github.kail3.fhemgo.core.model.displayName
import io.github.kail3.fhemgo.core.model.numberRange
import java.time.format.DateTimeFormatter

/**
 * Computes how a device appears in a room row, following FHEMWEB
 * (`FW_makeDeviceLine`, `FW_devState`, `FW_dev2image`, `FW_widgetOverride`;
 * docs/02-fhem-interface.md, 2.8, and docs/05-ui-ux.md, 5.6).
 *
 * Perl in `devStateIcon`, `sortby` or `eventMap` is not evaluated; the
 * defaults apply instead.
 */
object DevicePresentationResolver {

    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val HEX_COLOR = Regex("[0-9A-Fa-f]{6}")
    private val INACTIVE_STATES = setOf("off", "unreachable", "disconnected", "absent", "closed", "unknown", "")

    /**
     * @param room the room the row is shown in, for `alias_<room>`.
     * @param web the app's FHEMWEB instance, for its `widgetOverride`.
     * @param appStyle app-style controls: `on` and `off` as a switch in the
     *   title line; false (the default, as after a new installation) keeps
     *   FHEMWEB's buttons.
     */
    fun resolve(
        device: Device,
        room: String? = null,
        web: Device? = null,
        appStyle: Boolean = false,
    ): DevicePresentation {
        val sets = setCommands(device, web)
        val setNames = sets.mapTo(HashSet()) { it.name }
        val eventMap = EventMap.parse(device.attributes["eventMap"])
        val hasOnOff = setNames.any { it.equals("on", true) } && setNames.any { it.equals("off", true) }
        val upperCase = "ON" in setNames && "OFF" in setNames
        val onText = eventMap.toDisplay(if (upperCase) "ON" else "on")
        val offText = eventMap.toDisplay(if (upperCase) "OFF" else "off")
        val toggleText = eventMap.toDisplay(if (upperCase) "TOGGLE" else "toggle")

        val tileType = tileType(device, sets)
        var commandList = device.attributeOrInternal("webCmd")
        if (commandList.isNullOrEmpty() && tileType == TileType.Shutter) {
            commandList = shutterCommands(setNames, eventMap)
        }
        val hasOwnDisplay = listOf("stateFormat", "webCmd", "devStateIcon").any { !device.attributes[it].isNullOrEmpty() } ||
            !device.internals["webCmd"].isNullOrEmpty() || !device.internals["devStateIcon"].isNullOrEmpty()

        // FHEMWEB shows STATE as HTML: runs of white space collapse, at the start and end of a line they vanish.
        var stateLines = stripHtml(device.state).split('\n')
            .map { it.replace(HTML_WHITE_SPACE, " ").trim(' ') }
            .filter { it.isNotEmpty() }
        var icon: StateIcon? = null
        var action: IconAction = IconAction.None

        when {
            device.attributes["showtime"].isTruthy() -> {
                device.readings["state"]?.time?.let { stateLines = listOf(it.format(TIME_FORMAT)) }
            }

            !hasOwnDisplay && "desired-temp" in setNames -> {
                stateLines = stateLines.map { line ->
                    line.removePrefix("measured-temp: ").let { if (it != line) "$it °C" else line }
                }
                if (commandList.isNullOrEmpty()) commandList = "desired-temp"
            }

            !hasOwnDisplay && "desiredTemperature" in setNames -> {
                device.readings["temperature"]?.value?.substringBefore(' ')?.let { stateLines = listOf("$it °C") }
                if (commandList.isNullOrEmpty()) commandList = "desiredTemperature"
            }

            else -> {
                val firstLine = stateLines.firstOrNull().orEmpty()
                val (ruleIcon, link) = stateIcon(device, firstLine)
                icon = ruleIcon
                action = when {
                    link == "noFhemwebLink" -> IconAction.None
                    link != null && link.isNotBlank() -> linkAction(device, link, sets)
                    hasOnOff -> IconAction.Send(
                        DeviceCommand(device.name, if (firstLine == onText) offText else onText),
                    )
                    else -> IconAction.None
                }
                if (commandList.isNullOrEmpty() && hasOnOff) commandList = "$onText:$offText"
            }
        }
        if (icon == null) {
            device.attributeOrInternal("icon")?.takeIf { it.isNotBlank() }?.let { icon = parseIcon(it) }
        }
        if (device.attributes["widgetOverride"]?.contains(Regex("\\bhideState\\b")) == true) {
            stateLines = emptyList()
        }

        val firstState = device.state.substringBefore('\n').trim()
        // The state reading keeps the plain value when stateFormat changes what STATE shows.
        val plainState = device.readings["state"]?.value?.trim()?.takeIf { it.isNotEmpty() } ?: firstState
        // Like FHEMWEB, the commands of the list count as set commands, so that widgetOverride reaches them.
        val controlSets = setCommands(device, web, commandNames(commandList))
        var rows = controls(device, commandList, controlSets, firstState)
            .map { row -> row.flatMap { fromWidget(device, it) } }
        if (appStyle && hasSwitchState(device, tileType, plainState, onText, offText)) {
            // The switch of a dimmer is on at any level above zero, like its tile.
            val switchType = if (tileType == TileType.Dimmer) tileType else TileType.Switch
            val isOn = isActive(switchType, plainState, onText, offText)
            rows = rows.map { withToggle(it, OnOffTexts(onText, offText, toggleText), isOn) }
        }
        if (tileType == TileType.Shutter) rows = rows.map { withSymbols(it, eventMap) }
        val target = if (tileType == TileType.Thermostat) target(device, sets) else null
        if (target != null) {
            rows = rows.map { row -> row.filterNot { it is Control.Widget && it.setName == target.setName } }
                .filter { it.isNotEmpty() }
        }
        val title = if (target != null) listOf(target) else titleControls(rows)
        if (title.isNotEmpty()) {
            rows = rows.map { row -> row.filter { control -> title.none { it === control } } }
                .filter { it.isNotEmpty() }
        }
        val level = when (tileType) {
            TileType.Dimmer -> level(device, sets, plainState, LEVEL_SETS, WidgetMeaning.Brightness)
            TileType.Shutter -> level(device, sets, plainState, POSITION_SETS, WidgetMeaning.Position)
            else -> null
        }
        if (level != null && rows.none { row -> row.any { it.isLevelControl() } }) rows = rows + listOf(listOf(level))
        return DevicePresentation(
            name = device.name,
            displayName = device.displayName(room),
            type = device.type,
            tileType = tileType,
            stateLines = stateLines,
            stateIcon = icon,
            iconAction = action,
            titleControls = title,
            controlRows = rows,
            isActive = isActive(tileType, plainState, onText, offText),
            level = level.takeIf { tileType == TileType.Dimmer },
            target = target,
            actualTemperature = if (target != null) actualTemperature(device) else null,
        )
    }

    /**
     * The slider for the level of a dimmer or the position of a shutter
     * (docs/05-ui-ux.md, 5.4): the first command of [names] with a numeric
     * widget or, as some shutter modules have it, a list of numbers. The value
     * is the reading of the same name, otherwise a state such as `dim 40` or `40 %`.
     */
    private fun level(
        device: Device,
        sets: List<SetCommand>,
        state: String,
        names: List<String>,
        meaning: WidgetMeaning,
    ): Control.Widget? {
        val command = names.firstNotNullOfOrNull { name ->
            sets.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?.let { set -> set.widget.asSlider()?.let { SetCommand(set.name, it) } }
        } ?: return null
        val value = device.readings[command.name]?.value ?: LEVEL_STATE.matchEntire(state)?.groupValues?.get(1)
        return Control.Widget(caption = null, device.name, command.name, command.widget, value, meaning)
    }

    /** A numeric widget as it is, a list of nothing but evenly spaced numbers as a slider; null for others. */
    private fun WidgetSpec.asSlider(): WidgetSpec? = when {
        isNumeric() -> this
        this is WidgetSpec.Select && options.all { it.toDoubleOrNull() != null } -> numberRange()?.let { range ->
            // The slider must send exactly the listed values.
            WidgetSpec.Slider(range.min, range.step, range.max, range.decimals > 0).takeIf { it.numberRange() == range }
        }
        else -> null
    }

    /** Whether `webCmd` already brings a control for the level or position, whichever of the commands it uses. */
    private fun Control.isLevelControl(): Boolean = this is Control.Widget &&
        (setName.lowercase() in LEVEL_SETS || setName.lowercase() in POSITION_SETS)

    /** The target temperature of a thermostat, as a slider or as a list of values (docs/05-ui-ux.md, 5.4). */
    private fun target(device: Device, sets: List<SetCommand>): Control.Stepper? {
        val command = TARGET_SETS.firstNotNullOfOrNull { name ->
            sets.firstOrNull { it.name.equals(name, ignoreCase = true) }
        }
        val range = command?.widget?.numberRange() ?: return null
        val others = (command.widget as? WidgetSpec.Select)?.options.orEmpty()
            .filter { it.isNotBlank() && it.toDoubleOrNull() == null }
            .map { it.replace('#', ' ') }
        return Control.Stepper(device.name, command.name, range, device.readings[command.name]?.value, others)
    }

    private fun actualTemperature(device: Device): String? = ACTUAL_READINGS.firstNotNullOfOrNull { name ->
        device.readings[name]?.value?.trim()?.substringBefore(' ')?.takeIf { it.toDoubleOrNull() != null }
    }

    /** The keys of a shutter without `webCmd`: up, stop and down, whatever the device calls them. */
    private fun shutterCommands(setNames: Set<String>, eventMap: EventMap): String? {
        val (up, down) = SHUTTER_DIRECTIONS.firstOrNull { (up, down) -> up in setNames && down in setNames }
            ?: return null
        return listOfNotNull(up, "stop".takeIf { it in setNames }, down).joinToString(":") { eventMap.toDisplay(it) }
    }

    /**
     * `PossibleSets` with `widgetOverride` of the FHEMWEB instance first, then
     * of the device; entries for `get` and `attr` are skipped. [extraNames]
     * are added as commands without a widget unless they are already listed.
     */
    fun setCommands(device: Device, web: Device?, extraNames: List<String> = emptyList()): List<SetCommand> {
        val overrides = listOfNotNull(web?.attributes?.get("widgetOverride"), device.attributes["widgetOverride"])
            .flatMap { it.trim().split(Regex("\\s+")) }
            .filter { it.isNotEmpty() }
            .mapNotNull { entry ->
                val typed = Regex("^([^:]*)@(set|get|attr):(.*)$").find(entry)
                val plain = if (typed != null) {
                    if (typed.groupValues[2] != "set") return@mapNotNull null
                    "${typed.groupValues[1]}:${typed.groupValues[3]}"
                } else {
                    entry
                }
                val name = plain.substringBefore(':')
                val spec = plain.substringAfter(':', "")
                if (spec.isEmpty()) null else name to spec
            }
        val extra = extraNames.filter { it.isNotEmpty() }.map { SetCommand(it, WidgetSpec.NoArg) }
        val distinct = (device.setCommands + extra).distinctBy { it.name }
        if (overrides.isEmpty()) return distinct
        return distinct.map { command ->
            val spec = overrides.lastOrNull { it.first == command.name }?.second
            if (spec == null) command else SetCommand(command.name, WidgetSpecParser.parse(spec))
        }
    }

    /** The rule of `devStateIcon` for [stateLine]: icon (null for plain text) and command. */
    private fun stateIcon(device: Device, stateLine: String): Pair<StateIcon?, String?> {
        val rules = device.attributeOrInternal("devStateIcon")?.trim()
        if (rules.isNullOrEmpty() || rules.equals("none", true) || rules.startsWith("{")) return null to null
        for (rule in rules.split(Regex("\\s+"))) {
            val parts = rule.split(':', limit = 3)
            val pattern = try {
                Regex("^(?:${parts[0]})$")
            } catch (e: IllegalArgumentException) {
                continue
            }
            if (!pattern.matches(stateLine)) continue
            val iconName = parts.getOrNull(1)
            val link = parts.getOrNull(2)
            return (if (iconName.isNullOrEmpty()) null else parseIcon(iconName)) to link
        }
        return null to null
    }

    /** `name@fill@stroke` → name and fill colour. */
    private fun parseIcon(text: String): StateIcon {
        val parts = text.split('@')
        return StateIcon(parts[0], parts.getOrNull(1)?.takeIf { it.isNotEmpty() })
    }

    /** Commands with a real widget open the commands of the device; others are sent directly. */
    private fun linkAction(device: Device, link: String, sets: List<SetCommand>): IconAction {
        val commands = link.split(':').map { it.trim() }.filter { it.isNotEmpty() }
        val needsWidget = commands.any { command ->
            val first = command.substringBefore(' ')
            sets.firstOrNull { it.name == first }?.widget?.isRealWidget() == true && ' ' !in command
        }
        if (needsWidget || commands.size > 1) return IconAction.ShowCommands
        val words = commands.single().split(Regex("\\s+"))
        return IconAction.Send(DeviceCommand(device.name, words.first(), words.drop(1)))
    }

    /**
     * Controls from the command list (`webCmd` or its default). As in
     * FHEMWEB, each `webCmdLabel` entry is the caption before its control,
     * and a label with a line break ends the row.
     */
    private fun controls(device: Device, commandList: String?, sets: List<SetCommand>, state: String): List<List<Control>> {
        if (commandList.isNullOrEmpty()) return emptyList()
        val entries = commandList.perlSplit(':')
        if (entries.isEmpty()) return emptyList()
        val labels = device.attributeOrInternal("webCmdLabel")?.perlSplit(':')?.takeIf { it.size == entries.size }
        // cmdIcon: pairs of command and icon. FHEMWEB splits at ':' and spaces,
        // so only commands of one word can have an icon.
        val icons = device.attributeOrInternal("cmdIcon")?.trim()?.split(Regex("[:\\s]+"))
            ?.chunked(2)?.filter { it.size == 2 }?.associate { it[0] to parseIcon(it[1]) }.orEmpty()

        val rows = mutableListOf<List<Control>>()
        var row = mutableListOf<Control>()
        entries.forEachIndexed { index, entry ->
            val label = labels?.get(index)
            row += control(device, entry, label?.let(::caption), sets, state, icons)
            if (label != null && '\n' in label) {
                rows += row
                row = mutableListOf()
            }
        }
        if (row.isNotEmpty()) rows += row
        return rows
    }

    /** The first words of the command list's entries. */
    private fun commandNames(commandList: String?): List<String> =
        commandList?.perlSplit(':')?.map { it.trim().substringBefore(' ') }?.filter { it.isNotEmpty() }.orEmpty()

    /**
     * FHEMWEB widgets that set the look themselves (docs/05-ui-ux.md, 5.6):
     * `uzsuToggle` becomes a switch, `iconSwitch` an icon key, `shutter_v`
     * and `shutter_h` the shutter keys and a position slider. A longer list
     * of evenly spaced numbers becomes a slider too.
     */
    private fun fromWidget(device: Device, control: Control): List<Control> {
        if (control !is Control.Widget) return listOf(control)
        return when (val spec = control.spec) {
            is WidgetSpec.Toggle -> listOf(
                Control.Toggle(
                    on = control.command(spec.on),
                    off = control.command(spec.off),
                    isOn = control.value.orEmpty().split(',').any { it.trim() == spec.on },
                    caption = control.caption,
                ),
            )
            is WidgetSpec.IconSwitch -> listOfNotNull(iconSwitch(control, spec))
            is WidgetSpec.Shutter -> shutter(device, control, spec)
            // A few values stay buttons side by side.
            is WidgetSpec.Select -> listOf(
                if (spec.options.size > MAX_OPTION_BUTTONS) control.copy(spec = spec.asSlider() ?: spec) else control,
            )
            else -> listOf(control)
        }
    }

    /**
     * The key of an `iconSwitch`, as `fhemweb_iconSwitch.js` draws it: it
     * finds the current value (numbers match the first value at least as
     * large), shows the icon of the value after it and sends that value.
     * Without a match it sends the first value.
     */
    private fun iconSwitch(widget: Control.Widget, spec: WidgetSpec.IconSwitch): Control? {
        if (spec.states.isEmpty()) return null
        val current = widget.value.orEmpty()
        val number = leadingNumber(current)
        val index = spec.states.indexOfFirst { state ->
            val limit = leadingNumber(state.value)
            if (limit == null) current == state.value else number != null && number <= limit
        }
        val next = spec.states[if (index < 0) 0 else (index + 1) % spec.states.size]
        val icon = next.icon?.let { StateIcon(it, next.color) }
        return Control.Button(
            label = if (icon != null) current.ifEmpty { next.value } else next.value,
            command = widget.command(next.value),
            isCurrent = false,
            icon = icon,
            caption = widget.caption,
        )
    }

    /** JavaScript's `parseFloat`: the number at the start of [text], if any. */
    private fun leadingNumber(text: String): Double? =
        Regex("""^\s*[-+]?(\d+\.?\d*|\.\d+)""").find(text)?.value?.trim()?.toDoubleOrNull()

    /** Keys ▲ ■ ▼ and a position slider from 0 to 100, with the commands of `shutter_v`/`shutter_h`. */
    private fun shutter(device: Device, widget: Control.Widget, spec: WidgetSpec.Shutter): List<Control> {
        fun key(command: String, symbol: CommandSymbol): Control.Button {
            val words = command.trim().split(Regex("\\s+"))
            return Control.Button(command, DeviceCommand(device.name, words.first(), words.drop(1)), false, symbol)
        }
        val position = Control.Widget(
            caption = widget.caption,
            device = device.name,
            setName = spec.setCommand,
            spec = WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false),
            value = device.readings[spec.positionReading]?.value,
        )
        return listOf(
            key(spec.up, CommandSymbol.Up),
            key(spec.stop, CommandSymbol.Stop),
            key(spec.down, CommandSymbol.Down),
            position,
        )
    }

    /** The texts of `on`, `off` and `toggle` as `webCmd` shows them, after `eventMap`. */
    private class OnOffTexts(val on: String, val off: String, val toggle: String)

    /**
     * Turns the `on` and `off` buttons of a row, and a `toggle` button, into
     * one [Control.Toggle] at the place of the first of them, with the
     * caption of `on` or `off` (docs/05-ui-ux.md, 5.6). A row without both
     * stays as it is; entries with arguments such as `on-for-timer 600` stay
     * buttons, and so do entries with a `cmdIcon`: FHEM's own look wins.
     */
    private fun withToggle(row: List<Control>, texts: OnOffTexts, isOn: Boolean): List<Control> {
        fun Control.isCommand(vararg names: String): Boolean = this is Control.Button && icon == null &&
            command.arguments.isEmpty() && names.any { command.name.equals(it, ignoreCase = true) }

        val on = row.indexOfFirst { it.isCommand(texts.on, "on") }
        val off = row.indexOfFirst { it.isCommand(texts.off, "off") }
        if (on < 0 || off < 0) return row
        val first = minOf(on, off)
        val toggle = Control.Toggle(
            on = (row[on] as Control.Button).command,
            off = (row[off] as Control.Button).command,
            isOn = isOn,
            caption = row[first].caption ?: row[maxOf(on, off)].caption,
        )
        return row.mapIndexedNotNull { index, control ->
            when {
                index == first -> toggle
                index == on || index == off || control.isCommand(texts.toggle, "toggle") -> null
                else -> control
            }
        }
    }

    /**
     * The up, stop and down commands of a shutter become shutter keys
     * (docs/05-ui-ux.md, 5.6); `eventMap` names count too.
     */
    private fun withSymbols(row: List<Control>, eventMap: EventMap): List<Control> =
        row.map { control -> if (control is Control.Button) withSymbol(control, eventMap) else control }

    private fun withSymbol(control: Control.Button, eventMap: EventMap): Control.Button {
        if (control.command.arguments.isNotEmpty()) return control
        val name = control.command.name
        val symbol = SHUTTER_SYMBOLS.entries.firstOrNull { (command, _) ->
            name.equals(command, ignoreCase = true) || name.equals(eventMap.toDisplay(command), ignoreCase = true)
        }?.value
        return if (symbol == null) control else control.copy(symbol = symbol)
    }

    /** What moves up into the title line: the first switch, otherwise the shutter keys of the first row with any. */
    private fun titleControls(rows: List<List<Control>>): List<Control> {
        rows.firstNotNullOfOrNull { row -> row.firstOrNull { it is Control.Toggle } }?.let { return listOf(it) }
        fun Control.isKey() = this is Control.Button && symbol != null
        return rows.firstOrNull { row -> row.any { it.isKey() } }?.filter { it.isKey() }.orEmpty()
    }

    private fun control(
        device: Device,
        entry: String,
        caption: String?,
        sets: List<SetCommand>,
        state: String,
        icons: Map<String, StateIcon>,
    ): Control {
        val words = entry.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return Control.Gap(caption)
        val name = words.first()
        val set = if (name == "state") {
            // "state" stands for the value itself: a widget given to it by widgetOverride,
            // otherwise a command without a name (dummy with `setList :slider,…`).
            sets.firstOrNull { it.name == name && it.widget.isRealWidget() }
                ?: sets.firstOrNull { it.name.isEmpty() }
                ?: sets.firstOrNull { it.name == name }
        } else {
            sets.firstOrNull { it.name == name }
        }
        if (set != null && words.size == 1 && set.widget.isRealWidget()) {
            val value = device.readings[set.name]?.takeIf { set.name.isNotEmpty() }?.value ?: state
            // Like FHEMWEB, the widget of "state" sends only the value: `set <device> <value>`.
            val setName = if (set.name == "state") "" else set.name
            return Control.Widget(caption, device.name, setName, set.widget, value)
        }
        return Control.Button(
            label = entry.trim(),
            command = DeviceCommand(device.name, name, words.drop(1)),
            isCurrent = entry.trim().equals(state, ignoreCase = true),
            icon = icons[entry.trim()],
            caption = caption,
            colorSpec = set?.widget?.takeIf { words.size == 2 && it.hasColor(words[1]) },
        )
    }

    /** Whether [value] stands for a colour in this widget: a colour code, a colour temperature or a hue. */
    private fun WidgetSpec.hasColor(value: String): Boolean = when (this) {
        is WidgetSpec.ColorPicker -> HEX_COLOR.matches(value)
        is WidgetSpec.ColorSlider ->
            channel != ColorChannel.BRIGHTNESS && value.toDoubleOrNull()?.let { it in min..max } == true
        else -> false
    }

    /** Detection order of docs/05-ui-ux.md, 5.4. */
    fun tileType(device: Device, sets: List<SetCommand> = device.setCommands): TileType {
        val names = sets.mapTo(HashSet()) { it.name.lowercase() }
        val hasOnOff = "on" in names && "off" in names
        val hasLevel = sets.any { it.name.lowercase() in LEVEL_SETS && it.widget.isNumeric() }
        when (device.attributes["genericDeviceType"]?.lowercase()) {
            "light" -> return if (hasLevel) TileType.Dimmer else TileType.Switch
            "switch", "outlet", "socket" -> return TileType.Switch
            "blind", "blinds", "shutter" -> return TileType.Shutter
            "thermostat" -> return TileType.Thermostat
            "contact", "window", "door" -> return TileType.Contact
            "sensor", "temperature", "humidity" -> return TileType.Sensor
            "scene" -> return TileType.Scene
        }
        return when {
            hasOnOff && hasLevel -> TileType.Dimmer
            hasOnOff -> TileType.Switch
            ("up" in names && "down" in names) || ("open" in names && ("close" in names || "closed" in names)) -> TileType.Shutter
            "desired-temp" in names || "desiredtemperature" in names -> TileType.Thermostat
            sets.isEmpty() && device.state.lowercase() in CONTACT_STATES -> TileType.Contact
            sets.isEmpty() -> TileType.Sensor
            else -> TileType.Generic
        }
    }

    /**
     * Whether the tile is drawn as "on". A switch is on only in a state that
     * says so (`on`, `on-for-timer …`, `on-till …` or the `eventMap` text);
     * an unknown state such as `not_allowed` stays neutral. A dimmer is on in
     * every state but off and zero.
     */
    private fun isActive(tileType: TileType, state: String, onText: String, offText: String): Boolean {
        val lower = state.lowercase()
        return when (tileType) {
            TileType.Switch -> state.equals(onText, true) || lower == "on" || lower.startsWith("on-") || lower.startsWith("on ")
            TileType.Dimmer -> lower !in INACTIVE_STATES && !state.equals(offText, true) && numericZero.matchEntire(lower) == null
            TileType.Contact -> lower == "open" || lower == "tilted"
            else -> false
        }
    }

    /**
     * Whether the device has a state a switch can show: the `state` reading,
     * a `STATE` without `stateFormat`, or a state that says on or off. A
     * `stateFormat` text without `state` reading, such as the values of an
     * inverter, tells nothing; there `on` and `off` stay buttons, as in
     * FHEMWEB, instead of a switch that would always show off.
     */
    private fun hasSwitchState(device: Device, tileType: TileType, state: String, onText: String, offText: String): Boolean {
        if (tileType == TileType.Dimmer || "state" in device.readings || device.attributes["stateFormat"].isNullOrEmpty()) return true
        val lower = state.lowercase()
        return isActive(TileType.Switch, state, onText, offText) ||
            state.equals(offText, true) || lower == "off" || lower.startsWith("off-") || lower.startsWith("off ")
    }

    private val numericZero = Regex("""(?:dim)?0+(?:[.,]0+)?\s*%?""")

    /** Commands for the level of a dimmer; the first one a device has is used. */
    private val LEVEL_SETS = listOf("pct", "dim", "level", "brightness", "bri")
    private val LEVEL_STATE = Regex("""(?:dim)?\s*(\d+(?:[.,]\d+)?)\s*%?""", RegexOption.IGNORE_CASE)

    private const val MAX_OPTION_BUTTONS = 4

    /** Commands for the position of a shutter; the first one a device has is used. */
    private val POSITION_SETS = listOf("pct", "position")
    private val TARGET_SETS = listOf("desired-temp", "desiredTemperature")
    private val ACTUAL_READINGS = listOf("measured-temp", "temperature")
    private val SHUTTER_DIRECTIONS = listOf("up" to "down", "open" to "close", "open" to "closed")
    private val SHUTTER_SYMBOLS = mapOf(
        "up" to CommandSymbol.Up,
        "open" to CommandSymbol.Up,
        "stop" to CommandSymbol.Stop,
        "down" to CommandSymbol.Down,
        "close" to CommandSymbol.Down,
        "closed" to CommandSymbol.Down,
    )
    private val CONTACT_STATES = setOf("open", "closed", "tilted")

    private fun WidgetSpec.isRealWidget(): Boolean = this !is WidgetSpec.NoArg && this !is WidgetSpec.FreeText

    private fun WidgetSpec.isNumeric(): Boolean =
        this is WidgetSpec.Slider || this is WidgetSpec.SelectNumbers || this is WidgetSpec.Knob ||
            (this is WidgetSpec.ColorSlider && channel == io.github.kail3.fhemgo.core.model.ColorChannel.BRIGHTNESS)

    private fun Device.attributeOrInternal(key: String): String? = attributes[key] ?: internals[key]

    private fun String?.isTruthy(): Boolean = this != null && this != "0" && this.isNotBlank()

    /** Perl's `split`: trailing empty fields are dropped. */
    private fun String.perlSplit(separator: Char): List<String> = split(separator).dropLastWhile { it.isEmpty() }

    /** A `webCmdLabel` entry as text: FHEMWEB writes it as HTML, so tags go and white space collapses. */
    private fun caption(label: String): String? =
        stripHtml(label).replace(NO_BREAK_SPACE, ' ').replace(WHITE_SPACE, " ").trim().ifEmpty { null }

    private const val NO_BREAK_SPACE = '\u00A0'
    private val WHITE_SPACE = Regex("\\s+")

    /** White space that collapses in HTML; `&nbsp;` does not. */
    private val HTML_WHITE_SPACE = Regex("[ \\t\\r\\f]+")
    private val TAG = Regex("<[^>]*>")
    private val BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)

    /**
     * `STATE` may contain HTML: line breaks become new lines, other tags are
     * removed, `&nbsp;` becomes a no-break space.
     */
    fun stripHtml(text: String): String = text.replace(BREAK, "\n").replace(TAG, "")
        .replace("&nbsp;", NO_BREAK_SPACE.toString()).replace("&deg;", "°").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&amp;", "&")
}

/**
 * The simple forms of `eventMap` (`on:An off:Aus` or `/on:An/off:Aus/`); the
 * Perl form is not evaluated.
 */
internal class EventMap private constructor(private val pairs: List<Pair<String, String>>) {

    /** The value FHEM shows for the device value [value], e.g. `on` → `An`. */
    fun toDisplay(value: String): String = pairs.firstOrNull { it.first == value }?.second ?: value

    companion object {
        fun parse(text: String?): EventMap {
            val trimmed = text?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.startsWith("{")) return EventMap(emptyList())
            val first = trimmed.first()
            val entries = if (first.isLetterOrDigit()) trimmed.split(Regex("\\s+")) else trimmed.split(first)
            return EventMap(
                entries.map { it.trim() }.filter { ':' in it }.map { it.substringBefore(':') to it.substringAfter(':') },
            )
        }
    }
}
