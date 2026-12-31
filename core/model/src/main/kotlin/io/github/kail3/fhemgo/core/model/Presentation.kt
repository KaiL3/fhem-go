package io.github.kail3.fhemgo.core.model

/**
 * Rooms, groups and devices in the order FHEMWEB shows them
 * (docs/03-architecture.md, 3.9). Devices are referenced by name; their
 * presentation is resolved per row, so an event redraws only that row.
 */
data class HomeStructure(
    val rooms: List<RoomOutline>,
) {
    fun room(name: String): RoomOutline? = rooms.firstOrNull { it.name == name }

    companion object {
        val EMPTY = HomeStructure(emptyList())
    }
}

data class RoomOutline(
    val name: String,
    val groups: List<GroupOutline>,
    /** SVG plots of the room, shown in its chart section. */
    val charts: List<String>,
    /** Technical devices without a control value (FHEMWEB, notify, FileLog …). */
    val system: List<String>,
    /**
     * The room's icon as FHEMWEB picks it: `roomIcons` of the FHEMWEB
     * instance, otherwise `ico<room>`. The instance may not have it; null if
     * the name cannot be an icon name.
     */
    val icon: StateIcon? = null,
) {
    val deviceCount: Int get() = groups.sumOf { it.devices.size }

    companion object {
        /** FHEMWEB's room for devices without a `room` attribute. */
        const val UNSORTED = "Unsorted"

        /** FHEM's room for devices that are not to be shown; the app hides them unless asked to. */
        const val HIDDEN = "hidden"
    }
}

/** A `group` within a room; [name] is null for the devices without a group. */
data class GroupOutline(
    val name: String?,
    val devices: List<String>,
)

/** How a device appears in a room row (docs/05-ui-ux.md, 5.6). */
data class DevicePresentation(
    val name: String,
    val displayName: String,
    val type: String,
    val tileType: TileType,
    /** `STATE`, one entry per line, without HTML; empty if the state is hidden. */
    val stateLines: List<String>,
    val stateIcon: StateIcon?,
    val iconAction: IconAction,
    /**
     * Controls at the end of the title line: the target of a thermostat, the
     * on/off switch or the keys of a shutter (docs/05-ui-ux.md, 5.6); empty
     * otherwise.
     */
    val titleControls: List<Control>,
    /**
     * Controls from `webCmd`, split into rows by `webCmdLabel`, without
     * [titleControls]; controls in the title line show no caption. The last
     * row of a dimmer or shutter is the slider for its level or position if
     * `webCmd` has none.
     */
    val controlRows: List<List<Control>>,
    /** Whether the state means "on/active", for the tile colour. */
    val isActive: Boolean,
    /**
     * The level of a dimmer: on a 1×1 tile, dragging sets it and the fill
     * shows it (docs/05-ui-ux.md, 5.4). Its value is null if the device does
     * not report one; null for other devices.
     */
    val level: Control.Widget? = null,
    /** The target temperature of a thermostat, also part of [titleControls]; null for other devices. */
    val target: Control.Stepper? = null,
    /** The temperature a thermostat measures, as a number; null if it reports none. */
    val actualTemperature: String? = null,
)

/**
 * A FHEM icon name with its colour (a name such as `red` or hex without `#`):
 * the state icon from `devStateIcon` or `icon`, the icon of a command key or
 * of a room.
 */
data class StateIcon(val name: String, val color: String?)

sealed interface IconAction {
    /** `noFhemwebLink`, or nothing sensible to do. */
    data object None : IconAction

    data class Send(val command: DeviceCommand) : IconAction

    /** The rule names commands with widgets: show the device's commands. */
    data object ShowCommands : IconAction
}

sealed interface Control {
    /**
     * The text placed before the control, as FHEMWEB places the `webCmdLabel`
     * of its entry (docs/02-fhem-interface.md, 2.8.3), without HTML; null
     * if there is none.
     */
    val caption: String?

    /**
     * A button that sends [command]; [label] is the text on it, the entry of
     * `webCmd`. [isCurrent] marks the command matching the current state.
     * With an [icon] (FHEM's `cmdIcon` or `iconSwitch`) or a [symbol] it is
     * drawn as an icon key and [label] becomes its description; the icon
     * wins, the symbol marks a shutter key.
     */
    data class Button(
        val label: String,
        val command: DeviceCommand,
        val isCurrent: Boolean,
        val symbol: CommandSymbol? = null,
        val icon: StateIcon? = null,
        override val caption: String? = null,
        /** The colour widget of the command if it sets a fixed colour, such as `rgb ff0000` or `ct 370`. */
        val colorSpec: WidgetSpec? = null,
    ) : Control

    /**
     * A control for a set command with a widget. [setName] is empty for a
     * command without a name, whose value is sent as `set <device> <value>`.
     * [value] is the current value: the reading of the same name, otherwise
     * the state. [meaning] is set for a slider the app adds itself, which
     * then has a readable name instead of [setName].
     */
    data class Widget(
        override val caption: String?,
        val device: String,
        val setName: String,
        val spec: WidgetSpec,
        val value: String?,
        val meaning: WidgetMeaning? = null,
    ) : Control {
        fun command(newValue: String): DeviceCommand = DeviceCommand(device, setName, listOf(newValue))
    }

    /**
     * A switch (docs/05-ui-ux.md, 5.6): FHEM's `uzsuToggle` widget, or with
     * app-style controls the `on` and `off` entries of a row and `toggle` if
     * listed. [isOn] is the current state; the switch sends [on] or [off],
     * never `toggle`, so the state it shows is the state it sets.
     */
    data class Toggle(
        val on: DeviceCommand,
        val off: DeviceCommand,
        val isOn: Boolean,
        override val caption: String? = null,
    ) : Control

    /**
     * − and + around a number (docs/05-ui-ux.md, 5.4): the target of a
     * thermostat. [value] is the reading of the same name; [others] are the
     * values of the command that are no numbers, such as `off`.
     */
    data class Stepper(
        val device: String,
        val setName: String,
        val range: NumberRange,
        val value: String?,
        val others: List<String> = emptyList(),
        override val caption: String? = null,
    ) : Control {
        fun command(newValue: String): DeviceCommand = DeviceCommand(device, setName, listOf(newValue))
    }

    /** An entry consisting of a single space: an empty cell, after its [caption] if any. */
    data class Gap(override val caption: String? = null) : Control
}

/** What a slider sets that the app adds to a dimmer or a shutter; both are shown in percent. */
enum class WidgetMeaning { Brightness, Position }

/** Icons of the shutter keys (▲ ■ ▼). */
enum class CommandSymbol { Up, Stop, Down }

/**
 * `set <device> <name> <arguments>`; with an empty [name] the arguments are
 * sent as the value (`set <device> <value>`).
 */
data class DeviceCommand(
    val device: String,
    val name: String,
    val arguments: List<String> = emptyList(),
) {
    /** What follows `set <device> `. */
    val text: String get() = (listOf(name) + arguments).filter { it.isNotEmpty() }.joinToString(" ")
}

/** Look of a tile (docs/05-ui-ux.md, 5.4); the controls come from FHEM first. */
enum class TileType {
    Switch,
    Dimmer,
    Shutter,
    Thermostat,
    Contact,
    Sensor,
    Scene,
    Generic,
}
