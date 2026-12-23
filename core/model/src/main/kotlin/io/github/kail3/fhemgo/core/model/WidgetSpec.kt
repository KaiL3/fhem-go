package io.github.kail3.fhemgo.core.model

import kotlinx.serialization.Serializable

/**
 * Widget specification of a set command, parsed from FHEMWEB's widget syntax
 * (see docs/02-fhem-interface.md, section 2.8.1).
 *
 * The types mirror the widgets FHEMWEB registers in `www/pgm2/fhemweb*.js`.
 * Like FHEMWEB, the parser turns an unknown widget, or a known one with
 * invalid parameters, into a [Select] over all comma-separated parts.
 */
@Serializable
sealed interface WidgetSpec {
    /** `noArg`: command without argument. */
    @Serializable
    data object NoArg : WidgetSpec

    /** No spec given: command with an optional free-text argument. */
    @Serializable
    data object FreeText : WidgetSpec

    /** `slider,<min>,<step>,<max>[,1]`; the trailing `1` enables decimals. */
    @Serializable
    data class Slider(
        val min: Double,
        val step: Double,
        val max: Double,
        val isFloat: Boolean,
    ) : WidgetSpec

    /** `selectnumbers,<min>,<step>,<max>,<decimals>,lin|log10`. */
    @Serializable
    data class SelectNumbers(
        val min: Double,
        val step: Double,
        val max: Double,
        val decimals: Int,
        val isLogarithmic: Boolean,
    ) : WidgetSpec

    /** `knob,min:<v>,max:<v>,step:<v>,…`; missing values use the jQuery Knob defaults. */
    @Serializable
    data class Knob(
        val min: Double,
        val step: Double,
        val max: Double,
    ) : WidgetSpec

    /** `colorpicker[,RGB|HSV|HSVp]`: full colour selection, the value is a hex colour. */
    @Serializable
    data class ColorPicker(val model: ColorModel) : WidgetSpec

    /**
     * `colorpicker,CT|BRI|HUE,<min>,<step>,<max>`: a slider with a colour gradient.
     * For [ColorChannel.COLOR_TEMPERATURE], FHEMWEB treats a [max] below 1000 as mired
     * (e.g. `154,1,500`), otherwise as kelvin (e.g. `2000,1,6500`).
     */
    @Serializable
    data class ColorSlider(
        val channel: ColorChannel,
        val min: Double,
        val step: Double,
        val max: Double,
    ) : WidgetSpec

    /** `time`: time of day `HH:MM`. */
    @Serializable
    data object Time : WidgetSpec

    /** `textField`, `textFieldNL` and their `-long` variants (multi-line editor). */
    @Serializable
    data class TextField(val isMultiline: Boolean) : WidgetSpec

    /** `select,<v1>,<v2>,…` or a plain comma-separated value list. */
    @Serializable
    data class Select(val options: List<String>) : WidgetSpec

    /** `multiple,<v1>,…` allows additional free values, `multiple-strict,<v1>,…` does not. */
    @Serializable
    data class MultipleChoice(
        val options: List<String>,
        val isStrict: Boolean,
    ) : WidgetSpec

    /**
     * `uzsuToggle,<off>,<on>`: a switch between two values; FHEMWEB draws it
     * as a toggle button labelled with the value.
     */
    @Serializable
    data class Toggle(val off: String, val on: String) : WidgetSpec

    /**
     * `iconSwitch,<value>,<icon>[@<colour>],…`: a key that steps through the
     * values. Like FHEMWEB it shows the icon given after the matching value's
     * successor and sends that successor's value (docs/02-fhem-interface.md, 2.8.1).
     */
    @Serializable
    data class IconSwitch(val states: List<IconSwitchState>) : WidgetSpec

    /**
     * `shutter_v` or `shutter_h,<set command>,<position reading>,<up>,<down>,<stop>`:
     * keys for up, stop and down and a position from 0 to 100, sent with
     * [setCommand] and read from [positionReading].
     */
    @Serializable
    data class Shutter(
        val setCommand: String,
        val positionReading: String,
        val up: String,
        val down: String,
        val stop: String,
    ) : WidgetSpec

    /** Widgets the app cannot render natively (yet), e.g. `uzsu…` or `iconRadio`. */
    @Serializable
    data class Unsupported(val raw: String) : WidgetSpec
}

/**
 * One value of an [WidgetSpec.IconSwitch] with the icon that follows it; a
 * null [icon] shows the value as text, [color] colours icon or text.
 */
@Serializable
data class IconSwitchState(val value: String, val icon: String?, val color: String?)

enum class ColorModel {
    RGB,
    HSV,

    /** `HSVp`: HSV picker shown in a popup. */
    HSV_POPUP,
}

enum class ColorChannel {
    COLOR_TEMPERATURE,
    BRIGHTNESS,
    HUE,
}
