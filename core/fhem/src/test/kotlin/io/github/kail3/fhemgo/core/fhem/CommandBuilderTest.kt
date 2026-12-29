package io.github.kail3.fhemgo.core.fhem

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CommandBuilderTest {

    @Test
    fun `builds a simple set command`() {
        assertEquals("set Light_LR pct 80", CommandBuilder.set("Light_LR", "pct", "80"))
    }

    @Test
    fun `allows dashes in command names`() {
        assertEquals("set Thermo_LR desired-temp 21.5", CommandBuilder.set("Thermo_LR", "desired-temp", "21.5"))
    }

    @Test
    fun `doubles semicolons in values`() {
        assertEquals("set Display text a;;b", CommandBuilder.set("Display", "text", "a;b"))
    }

    @Test
    fun `rejects device names that could inject commands`() {
        assertThrows<IllegalArgumentException> { CommandBuilder.set("Light;shutdown", "on") }
        assertThrows<IllegalArgumentException> { CommandBuilder.set("Light LR", "on") }
        assertThrows<IllegalArgumentException> { CommandBuilder.set("", "on") }
    }

    @Test
    fun `rejects invalid command names`() {
        assertThrows<IllegalArgumentException> { CommandBuilder.set("Light", "on;shutdown") }
        assertThrows<IllegalArgumentException> { CommandBuilder.set("Light", "{system('x')}") }
    }

    @Test
    fun `rejects line breaks in values`() {
        assertThrows<IllegalArgumentException> { CommandBuilder.set("Display", "text", "a\nb") }
    }

    @Test
    fun `builds a set command without a command name`() {
        assertEquals("set Radio_Volume 42", CommandBuilder.setValue("Radio_Volume", "42"))
        assertEquals("set Display a;;b", CommandBuilder.setValue("Display", "a;b"))
    }

    @Test
    fun `rejects empty values and bad device names for nameless set commands`() {
        assertThrows<IllegalArgumentException> { CommandBuilder.setValue("Radio_Volume", "") }
        assertThrows<IllegalArgumentException> { CommandBuilder.setValue("Radio_Volume", " ") }
        assertThrows<IllegalArgumentException> { CommandBuilder.setValue("Radio;Volume", "42") }
        assertThrows<IllegalArgumentException> { CommandBuilder.setValue("Radio_Volume", "4\n2") }
    }

    @Test
    fun `splits a line of set commands as FHEM does`() {
        assertEquals(listOf("set Lamp on"), CommandBuilder.setCommands(" set Lamp on "))
        assertEquals(
            listOf("set Lamp,Socket off", "set room=Kitchen:FILTER=STATE!=off off"),
            CommandBuilder.setCommands("set Lamp,Socket off; set room=Kitchen:FILTER=STATE!=off off;"),
        )
        // A doubled semicolon belongs to the value.
        assertEquals(
            listOf("set Display text a;;b", "set Lamp on"),
            CommandBuilder.setCommands("set Display text a;;b;set Lamp on"),
        )
    }

    @Test
    fun `accepts only set commands in a line`() {
        val refused = listOf(
            "", " ; ", "set Lamp", "shutdown", "set Lamp on; shutdown", "delete Lamp", "{ system('x') }",
            "set Lamp on;{ system('x') }", "set {Lamp} on", "setreading Lamp state on", "set Lamp on\nshutdown",
        )
        for (line in refused) {
            assertThrows<IllegalArgumentException>(line) { CommandBuilder.setCommands(line) }
        }
    }

    @Test
    fun `builds jsonlist2 for all or one device`() {
        assertEquals("jsonlist2", CommandBuilder.jsonList2())
        assertEquals("jsonlist2 Light_LR", CommandBuilder.jsonList2("Light_LR"))
    }

    @Test
    fun `validates names like fhem pl`() {
        assertTrue(CommandBuilder.isValidDeviceName("Thermo.WZ_1"))
        assertFalse(CommandBuilder.isValidDeviceName("Thermo-WZ"))
        assertTrue(CommandBuilder.isValidCommandName("on-for-timer"))
    }
}
