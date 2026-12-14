package de.kail3.fhem.app.core.fhem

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
