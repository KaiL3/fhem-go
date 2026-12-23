package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.ColorModel
import io.github.kail3.fhemgo.core.model.IconSwitchState
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec

/**
 * Parses `PossibleSets` and FHEMWEB widget specifications.
 *
 * The rules follow `FW_replaceWidget` and the `FW_create*` functions in
 * `www/pgm2/fhemweb*.js`: a widget whose parameters do not fit is not shown as
 * that widget; FHEMWEB falls back to a select box over all comma-separated
 * parts instead, and so does this parser (docs/02-fhem-interface.md, 2.8.1).
 */
object WidgetSpecParser {

    /** Widgets that come from FHEMWEB plugins the app does not rebuild (yet). */
    private val unsupportedWidgets = setOf(
        "bitfield", "controlminidash", "fbcalllist", "gauge", "iconAnimated", "iconButtons",
        "iconLabel", "iconRadio", "multigauge", "popup", "readingsGroup",
        "readingsHistory", "sortable", "sortable-given",
        "sortable-strict", "uzsu", "uzsuDropDown", "uzsuList", "uzsuSelect", "uzsuSelectRadio",
        "uzsuTimerEntry", "weekprofile", "widgetList",
    )

    private val textFieldWidgets = setOf("textField", "textFieldNL", "textField-long", "textFieldNL-long")

    /** Knob defaults of jQuery Knob, which FHEMWEB uses without overriding them. */
    private const val KNOB_DEFAULT_MIN = 0.0
    private const val KNOB_DEFAULT_MAX = 100.0
    private const val KNOB_DEFAULT_STEP = 1.0

    /** `colorpicker,HSV,<hue>,<min>,<step>,<max>,<sat>,…,<bri>,…` controls three commands at once. */
    private const val HSV_THREE_COMMAND_PARTS = 14

    /**
     * Splits a `PossibleSets` string into commands in FHEM's order.
     *
     * Entries are separated by any amount of whitespace (modules emit leading and
     * double spaces). The name ends at the first `:`; everything after it is the
     * spec, which may itself contain colons (`knob,min:0,max:100`). If a name occurs
     * twice, the first entry wins.
     */
    /**
     * The commands listed in FHEM's answer to `set <device> ?` or
     * `get <device> ?` (`Unknown argument ?, choose one of …`); empty if the
     * answer has no list.
     */
    fun parseChoices(answer: String): List<SetCommand> {
        val list = answer.substringAfter("choose one of ", missingDelimiterValue = "")
        return if (list.isBlank()) emptyList() else parsePossibleSets(list.trim())
    }

    fun parsePossibleSets(possibleSets: String): List<SetCommand> {
        val seen = HashSet<String>()
        return possibleSets.split(' ', '\t', '\n')
            .filter { it.isNotEmpty() }
            .mapNotNull { entry ->
                val colon = entry.indexOf(':')
                val name = if (colon < 0) entry else entry.substring(0, colon)
                val spec = if (colon < 0) null else entry.substring(colon + 1)
                if (seen.add(name)) SetCommand(name, parse(spec)) else null
            }
    }

    /** Parses the spec part of one entry (after the first `:`); null means no spec. */
    fun parse(spec: String?): WidgetSpec {
        if (spec.isNullOrEmpty()) return WidgetSpec.FreeText
        val parts = spec.split(',')
        val widget = when (parts[0]) {
            "noArg" -> if (parts.size == 1) WidgetSpec.NoArg else null
            "slider" -> slider(parts)
            "selectnumbers" -> selectNumbers(parts)
            "knob" -> knob(parts)
            "colorpicker" -> colorPicker(spec, parts)
            "time" -> if (parts.size == 1) WidgetSpec.Time else null
            in textFieldWidgets -> if (parts.size <= 3) WidgetSpec.TextField(parts[0].endsWith("-long")) else null
            "select" -> if (parts.size >= 2) WidgetSpec.Select(options(parts.drop(1))) else null
            "multiple", "multiple-strict" -> multiple(parts)
            "uzsuToggle" -> if (parts.size >= 3) WidgetSpec.Toggle(off = parts[1], on = parts[2]) else null
            "iconSwitch" -> iconSwitch(parts)
            "shutter_v", "shutter_h" -> shutter(parts)
            in unsupportedWidgets -> WidgetSpec.Unsupported(spec)
            else -> null
        }
        return widget ?: WidgetSpec.Select(options(parts))
    }

    /**
     * Pairs of value and icon as `fhemweb_iconSwitch.js` reads them: a
     * `class…@` prefix of the first value is dropped, `#` in a value stands for
     * a space, `@<colour>` alone colours a text.
     */
    private fun iconSwitch(parts: List<String>): WidgetSpec? {
        val fields = parts.drop(1).toMutableList()
        if (fields.isEmpty()) return null
        fields[0] = fields[0].replaceFirst(Regex("class.*?@"), "")
        val states = fields.chunked(2).map { pair ->
            val value = pair[0].replace('#', ' ')
            val icon = pair.getOrNull(1)?.takeIf { it.isNotEmpty() }
            when {
                icon == null -> IconSwitchState(value, null, null)
                icon.startsWith("@") -> IconSwitchState(value, null, icon.substring(1))
                '@' in icon -> IconSwitchState(value, icon.substringBefore('@'), icon.substringAfter('@'))
                else -> IconSwitchState(value, icon, null)
            }
        }
        return WidgetSpec.IconSwitch(states)
    }

    /** The parameters with the defaults of `fhemweb_shutter_v.js`, which reads them the same way. */
    private fun shutter(parts: List<String>): WidgetSpec = WidgetSpec.Shutter(
        setCommand = if (parts.size > 2) parts[1] else "target_position",
        positionReading = if (parts.size > 3) parts[2] else "current_position",
        up = parts.getOrNull(3)?.takeIf { it.isNotEmpty() } ?: "up",
        down = parts.getOrNull(4)?.takeIf { it.isNotEmpty() } ?: "down",
        stop = parts.getOrNull(5)?.takeIf { it.isNotEmpty() } ?: "stop",
    )

    private fun slider(parts: List<String>): WidgetSpec? {
        if (parts.size !in 4..5) return null
        val (min, step, max) = numbers(parts, 1, 3) ?: return null
        if (min == max) return null
        return WidgetSpec.Slider(min, step, max, isFloat = parts.size == 5 && parts[4] == "1")
    }

    private fun selectNumbers(parts: List<String>): WidgetSpec? {
        if (parts.size < 6) return null
        val (min, step, max) = numbers(parts, 1, 3) ?: return null
        val decimals = parts[4].toDoubleOrNull()?.toInt() ?: return null
        val isLogarithmic = when (parts[5]) {
            "lin" -> false
            "log10" -> true
            else -> return null
        }
        if (min == max) return null
        return WidgetSpec.SelectNumbers(min, step, max, decimals, isLogarithmic)
    }

    private fun knob(parts: List<String>): WidgetSpec {
        val config = parts.drop(1).associate { it.substringBefore(':') to it.substringAfter(':', "") }
        return WidgetSpec.Knob(
            min = config["min"]?.toDoubleOrNull() ?: KNOB_DEFAULT_MIN,
            step = config["step"]?.toDoubleOrNull() ?: KNOB_DEFAULT_STEP,
            max = config["max"]?.toDoubleOrNull() ?: KNOB_DEFAULT_MAX,
        )
    }

    private fun colorPicker(spec: String, parts: List<String>): WidgetSpec? {
        val channel = when (parts.getOrNull(1)) {
            "CT" -> ColorChannel.COLOR_TEMPERATURE
            "BRI" -> ColorChannel.BRIGHTNESS
            "HUE" -> ColorChannel.HUE
            else -> null
        }
        if (channel != null) {
            val (min, step, max) = numbers(parts, 2, 4) ?: return null
            return WidgetSpec.ColorSlider(channel, min, step, max)
        }
        if (parts.size == HSV_THREE_COMMAND_PARTS) return WidgetSpec.Unsupported(spec)
        return when (parts.getOrNull(1)) {
            null, "RGB" -> WidgetSpec.ColorPicker(ColorModel.RGB)
            "HSV" -> WidgetSpec.ColorPicker(ColorModel.HSV)
            "HSVp" -> WidgetSpec.ColorPicker(ColorModel.HSV_POPUP)
            else -> WidgetSpec.Unsupported(spec)
        }
    }

    private fun multiple(parts: List<String>): WidgetSpec? {
        if (parts.size < 2) return null
        // A trailing "#<n>" only sets the input width in FHEMWEB.
        val values = parts.drop(1).let { if (it.last().startsWith("#")) it.dropLast(1) else it }
        return WidgetSpec.MultipleChoice(options(values), isStrict = parts[0] == "multiple-strict")
    }

    /** Reads three consecutive numbers starting at [from]; null if one is missing or not a number. */
    private fun numbers(parts: List<String>, from: Int, to: Int): Triple<Double, Double, Double>? {
        if (parts.size <= to) return null
        val values = (from..to).map { parts[it].toDoubleOrNull() ?: return null }
        return Triple(values[0], values[1], values[2])
    }

    /** FHEMWEB shows and sends `#` in option values as a space. */
    private fun options(values: List<String>): List<String> = values.map { it.replace('#', ' ') }
}
