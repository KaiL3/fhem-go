package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.model.ColorChannel
import io.github.kail3.fhemgo.core.model.ColorModel
import io.github.kail3.fhemgo.core.model.IconSwitchState
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WidgetSpecParserTest {

    private fun parse(spec: String?) = WidgetSpecParser.parse(spec)

    @Test
    fun `missing or empty spec means free text`() {
        assertEquals(WidgetSpec.FreeText, parse(null))
        assertEquals(WidgetSpec.FreeText, parse(""))
    }

    @Test
    fun `noArg only as the single part`() {
        assertEquals(WidgetSpec.NoArg, parse("noArg"))
        assertEquals(WidgetSpec.Select(listOf("noArg", "x")), parse("noArg,x"))
    }

    @Test
    fun `slider with and without decimals`() {
        assertEquals(WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false), parse("slider,0,1,100"))
        assertEquals(WidgetSpec.Slider(5.0, 0.5, 30.0, isFloat = true), parse("slider,5,0.5,30,1"))
        assertEquals(WidgetSpec.Slider(5.0, 0.5, 30.0, isFloat = false), parse("slider,5,0.5,30,0"))
    }

    @Test
    fun `invalid widget parameters fall back to a select over all parts like FHEMWEB`() {
        assertEquals(WidgetSpec.Select(listOf("slider", "0", "1")), parse("slider,0,1"))
        assertEquals(WidgetSpec.Select(listOf("slider", "5", "1", "5")), parse("slider,5,1,5"))
        assertEquals(WidgetSpec.Select(listOf("slider", "a", "1", "10")), parse("slider,a,1,10"))
        assertEquals(WidgetSpec.Select(listOf("time", "x")), parse("time,x"))
    }

    @Test
    fun `plain value lists and select`() {
        assertEquals(WidgetSpec.Select(listOf("auto", "manual", "boost")), parse("auto,manual,boost"))
        assertEquals(WidgetSpec.Select(listOf("a", "b")), parse("select,a,b"))
        assertEquals(WidgetSpec.Select(listOf("0", "10", "20")), parse("0,10,20"))
    }

    @Test
    fun `noArg inside a value list is an ordinary option`() {
        assertEquals(WidgetSpec.Select(listOf("off", "noArg", "on")), parse("off,noArg,on"))
    }

    @Test
    fun `hash in options becomes a space`() {
        assertEquals(WidgetSpec.Select(listOf("Classic A60", "CLA60 RGBW")), parse("Classic#A60,CLA60#RGBW"))
    }

    @Test
    fun `selectnumbers linear and logarithmic`() {
        assertEquals(
            WidgetSpec.SelectNumbers(0.0, 0.5, 30.0, decimals = 1, isLogarithmic = false),
            parse("selectnumbers,0,0.5,30,1,lin"),
        )
        assertEquals(
            WidgetSpec.SelectNumbers(1.0, 0.25, 4.0, decimals = 0, isLogarithmic = true),
            parse("selectnumbers,1,0.25,4,0,log10"),
        )
        assertEquals(
            WidgetSpec.Select(listOf("selectnumbers", "0", "1", "10", "0", "exp")),
            parse("selectnumbers,0,1,10,0,exp"),
        )
    }

    @Test
    fun `knob reads key value pairs and keeps defaults`() {
        assertEquals(WidgetSpec.Knob(min = 10.0, step = 2.0, max = 50.0), parse("knob,min:10,max:50,step:2,width:80"))
        assertEquals(WidgetSpec.Knob(min = 0.0, step = 1.0, max = 100.0), parse("knob"))
    }

    @Test
    fun `colour pickers`() {
        assertEquals(WidgetSpec.ColorPicker(ColorModel.RGB), parse("colorpicker"))
        assertEquals(WidgetSpec.ColorPicker(ColorModel.RGB), parse("colorpicker,RGB"))
        assertEquals(WidgetSpec.ColorPicker(ColorModel.HSV), parse("colorpicker,HSV"))
        assertEquals(WidgetSpec.ColorPicker(ColorModel.HSV_POPUP), parse("colorpicker,HSVp"))
        assertEquals(
            WidgetSpec.ColorSlider(ColorChannel.COLOR_TEMPERATURE, 154.0, 1.0, 500.0),
            parse("colorpicker,CT,154,1,500"),
        )
        assertEquals(WidgetSpec.ColorSlider(ColorChannel.BRIGHTNESS, 0.0, 1.0, 100.0), parse("colorpicker,BRI,0,1,100"))
        assertEquals(WidgetSpec.ColorSlider(ColorChannel.HUE, 0.0, 1.0, 65535.0), parse("colorpicker,HUE,0,1,65535"))
    }

    @Test
    fun `hsv picker driving three commands is not rebuilt`() {
        val spec = "colorpicker,HSV,hue,0,1,360,sat,0,1,100,bri,0,1,100"
        assertEquals(WidgetSpec.Unsupported(spec), parse(spec))
    }

    @Test
    fun `time and text fields`() {
        assertEquals(WidgetSpec.Time, parse("time"))
        assertEquals(WidgetSpec.TextField(isMultiline = false), parse("textField"))
        assertEquals(WidgetSpec.TextField(isMultiline = false), parse("textFieldNL,,10"))
        assertEquals(WidgetSpec.TextField(isMultiline = true), parse("textField-long"))
    }

    @Test
    fun `multiple choice drops the width suffix`() {
        assertEquals(
            WidgetSpec.MultipleChoice(listOf("Mon", "Tue", "Wed"), isStrict = false),
            parse("multiple,Mon,Tue,Wed"),
        )
        assertEquals(
            WidgetSpec.MultipleChoice(listOf("Mon", "Tue"), isStrict = true),
            parse("multiple-strict,Mon,Tue,#20"),
        )
    }

    @Test
    fun `plugin widgets are unsupported`() {
        assertEquals(
            WidgetSpec.Unsupported("uzsuDropDown,on-for-timer 600"),
            parse("uzsuDropDown,on-for-timer 600"),
        )
        assertEquals(WidgetSpec.Unsupported("iconRadio,on,light_on"), parse("iconRadio,on,light_on"))
    }

    @Test
    fun `uzsuToggle, iconSwitch and the shutter widgets`() {
        assertEquals(WidgetSpec.Toggle(off = "off", on = "on"), parse("uzsuToggle,off,on"))
        assertEquals(
            WidgetSpec.IconSwitch(
                listOf(
                    IconSwitchState("on", "light_off", null),
                    IconSwitchState("off", "light_on", "orange"),
                    IconSwitchState("half open", null, "red"),
                ),
            ),
            parse("iconSwitch,classbig@on,light_off,off,light_on@orange,half#open,@red"),
        )
        assertEquals(
            WidgetSpec.Shutter("pct", "position", "up", "down", "stop"),
            parse("shutter_v,pct,position,up,down,stop"),
        )
        // The defaults of fhemweb_shutter_v.js.
        assertEquals(
            WidgetSpec.Shutter("target_position", "current_position", "up", "down", "stop"),
            parse("shutter_h"),
        )
    }

    @Test
    fun `possible sets keep order and tolerate extra whitespace`() {
        val commands = WidgetSpecParser.parsePossibleSets(" up:noArg pct:0,50,100  rename   on-till ")

        assertEquals(
            listOf(
                SetCommand("up", WidgetSpec.NoArg),
                SetCommand("pct", WidgetSpec.Select(listOf("0", "50", "100"))),
                SetCommand("rename", WidgetSpec.FreeText),
                SetCommand("on-till", WidgetSpec.FreeText),
            ),
            commands,
        )
    }

    @Test
    fun `possible sets split the name at the first colon only`() {
        val commands = WidgetSpecParser.parsePossibleSets("volume:knob,min:0,max:30")

        assertEquals(listOf(SetCommand("volume", WidgetSpec.Knob(0.0, 1.0, 30.0))), commands)
    }

    @Test
    fun `possible sets accept an empty command name and keep the first duplicate`() {
        assertEquals(
            listOf(SetCommand("", WidgetSpec.Slider(0.0, 1.0, 100.0, isFloat = false))),
            WidgetSpecParser.parsePossibleSets(":slider,0,1,100"),
        )
        assertEquals(
            listOf(SetCommand("on", WidgetSpec.NoArg)),
            WidgetSpecParser.parsePossibleSets("on:noArg on"),
        )
    }
}
