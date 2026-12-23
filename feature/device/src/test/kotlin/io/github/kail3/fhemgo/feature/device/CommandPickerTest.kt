package io.github.kail3.fhemgo.feature.device

import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.WidgetSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandPickerTest {

    private val commands = listOf("attrTemplate", "limit_all", "limit_L1", "").map { SetCommand(it, WidgetSpec.FreeText) }

    @Test
    fun `a blank query keeps every command`() {
        assertEquals(commands, filterCommands(commands, "  "))
    }

    @Test
    fun `the query matches part of the name, ignoring case`() {
        assertEquals(listOf("limit_all", "limit_L1"), filterCommands(commands, " LIMIT ").map { it.name })
        assertEquals(listOf("limit_L1"), filterCommands(commands, "l1").map { it.name })
    }

    @Test
    fun `set without a command name is listed and found as state`() {
        assertEquals("state", commandLabel(""))
        assertEquals(listOf(""), filterCommands(commands, "stat").map { it.name })
    }
}
