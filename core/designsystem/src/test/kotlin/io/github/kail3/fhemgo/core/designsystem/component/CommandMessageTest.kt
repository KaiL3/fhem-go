package io.github.kail3.fhemgo.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

/** Shortening of FHEM's answers (docs/03-architecture.md, 3.10). */
class CommandMessageTest {

    private val list = "on:noArg off:noArg  pct:slider,0,1,100 rgb:colorpicker,RGB on-for-timer"
    private val names = "on\noff\npct\nrgb\non-for-timer"

    @Test
    fun `cuts the list of commands and keeps it as details`() {
        assertEquals(
            CommandMessage("Unknown argument opened", names),
            commandMessage("Unknown argument opened, choose one of $list\n"),
        )
    }

    @Test
    fun `knows the spellings of other modules`() {
        assertEquals(
            CommandMessage("Lamp: unknown command opened", names),
            commandMessage("Lamp: unknown command opened: Choose one of $list"),
        )
        assertEquals(
            CommandMessage("Unknown argument opened", names),
            commandMessage("Unknown argument opened choose one of $list"),
        )
    }

    @Test
    fun `leaves a short answer as it is`() {
        val answer = "Unknown argument dim, choose one of on off"
        assertEquals(CommandMessage(answer, null), commandMessage(answer))
    }

    @Test
    fun `leaves any other answer as it is`() {
        val other = "The value is out of range, please choose one of the values from 5 to 30 degrees"
        assertEquals(CommandMessage(other, null), commandMessage(other))
        assertEquals(CommandMessage("x".repeat(400), null), commandMessage("x".repeat(1_000)))
    }

    @Test
    fun `offers no details for an empty list`() {
        val argument = "a".repeat(60)
        assertEquals(
            CommandMessage("Unknown argument $argument", null),
            commandMessage("Unknown argument $argument, choose one of "),
        )
    }

    @Test
    fun `names the same problem of several devices once`() {
        assertEquals(
            CommandMessage(
                "Please define Attic first\nUnknown argument dim",
                "Unknown argument dim\n$names\n\nUnknown argument dim\nopen\nclose",
            ),
            commandMessage(
                "Please define Attic first\n" +
                    "Unknown argument dim, choose one of $list\n" +
                    "Unknown argument dim, choose one of open close",
            ),
        )
    }

    @Test
    fun `keeps lines after the list in the details`() {
        assertEquals(
            CommandMessage("Unknown argument dim", "$names\nPlease define Attic first"),
            commandMessage("Unknown argument dim, choose one of $list\nPlease define Attic first"),
        )
    }
}
