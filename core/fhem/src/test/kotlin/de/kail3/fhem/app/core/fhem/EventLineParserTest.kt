package de.kail3.fhem.app.core.fhem

import de.kail3.fhem.app.core.testing.EventFixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EventLineParserTest {

    @Test
    fun `parses the documented sample message`() {
        val events = EventLineParser.parseMessage(EventFixtures.SAMPLE_MESSAGE)

        assertEquals(
            listOf(
                FhemEvent.StateChanged("Light_LR", "on", "<div class=\"col2\">on</div>"),
                FhemEvent.ReadingChanged("Light_LR", "state", "on"),
                FhemEvent.ReadingTimestamp("Light_LR", "state", "2026-12-14 15:30:12"),
                FhemEvent.ReadingChanged("Thermo_LR", "measured-temp", "21.4"),
                FhemEvent.ReadingTimestamp("Thermo_LR", "measured-temp", "2026-12-14 15:30:15"),
                FhemEvent.AttributeChanged("Light_LR", "room", "LivingRoom,Lights"),
                FhemEvent.GlobalEvent("DEFINED", "Sensor_neu"),
                FhemEvent.BrowserScript("WEBapp"),
            ),
            events,
        )
    }

    @Test
    fun `parses async output lines`() {
        assertEquals(FhemEvent.AsyncOutput("done"), EventLineParser.parseLine("[\"done\"]"))
    }

    @Test
    fun `skips malformed lines`() {
        assertNull(EventLineParser.parseLine("not json"))
        assertNull(EventLineParser.parseLine("{\"a\":1}"))
        assertNull(EventLineParser.parseLine("[\"Light-\",\"x\",\"x\"]"))
        assertEquals(1, EventLineParser.parseMessage("garbage\n[\"Light\",\"off\",\"\"]\n").size)
    }
}
