package de.kail3.fhem.app.core.model

/**
 * Widget specification of a set command, parsed from FHEMWEB's widget syntax
 * (see docs/02-fhem-interface.md, section 2.8).
 *
 * The remaining widget types (colorpicker, time, multiple, icon widgets) are
 * added together with the WidgetSpecParser.
 */
sealed interface WidgetSpec {
    /** Command without argument (`noArg`). */
    data object NoArg : WidgetSpec

    /** No spec given: command with an optional free-text argument. */
    data object FreeText : WidgetSpec

    /** `slider,<min>,<step>,<max>[,1]`; the trailing `1` enables decimals. */
    data class Slider(
        val min: Double,
        val step: Double,
        val max: Double,
        val isFloat: Boolean,
    ) : WidgetSpec

    /** `select,<v1>,<v2>,…` or a plain comma-separated value list. */
    data class Select(val options: List<String>) : WidgetSpec

    /** Anything the app cannot render natively yet; shown as raw text input. */
    data class Unsupported(val raw: String) : WidgetSpec
}
