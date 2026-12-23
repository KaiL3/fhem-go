package io.github.kail3.fhemgo.core.fhem

import io.github.kail3.fhemgo.core.testing.EventFixtures
import io.github.kail3.fhemgo.core.testing.Fixtures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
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
                FhemEvent.GlobalEvent("DEFINED", "Sensor_new"),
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

    @Test
    fun `parses every line of the recorded stream`() {
        val message = Fixtures.read(Fixtures.EVENTS_SAMPLE)
        val lines = message.lines().filter { it.isNotBlank() }

        val events = EventLineParser.parseMessage(message)

        assertEquals(lines.size, events.size)
    }

    @Test
    fun `splits dotted device names and dashed readings at the first dash`() {
        val events = EventLineParser.parseMessage(Fixtures.read(Fixtures.EVENTS_SAMPLE))

        assertTrue(FhemEvent.ReadingChanged("GF.LivingRoom.Heating.Clima", "desired-temp", "17.0") in events)
        assertTrue(
            FhemEvent.ReadingTimestamp("GF.LivingRoom.Heating.Clima", "desired-temp", "2026-12-14 23:02:20") in events,
        )
    }

    @Test
    fun `keeps readings that end in _ts apart from their timestamps`() {
        val events = EventLineParser.parseMessage(Fixtures.read(Fixtures.EVENTS_SAMPLE))

        assertTrue(FhemEvent.ReadingChanged("MQTT2_Fridge", "pm1_0_aenergy_minute_ts", "1797285720") in events)
        assertTrue(
            FhemEvent.ReadingTimestamp("MQTT2_Fridge", "pm1_0_aenergy_minute_ts", "2026-12-14 23:02:00") in events,
        )
    }

    @Test
    fun `treats a dash-ts key as a timestamp only if the value is one`() {
        assertEquals(
            FhemEvent.ReadingChanged("Pump", "run-ts", "42"),
            EventLineParser.parseLine("[\"Pump-run-ts\",\"42\",\"42\"]"),
        )
        assertEquals(
            FhemEvent.ReadingTimestamp("Pump", "run", "2026-12-14 15:30:12"),
            EventLineParser.parseLine("[\"Pump-run-ts\",\"2026-12-14 15:30:12\",\"2026-12-14 15:30:12\"]"),
        )
    }

    @Test
    fun `drops the timestamp line of an attribute change`() {
        assertEquals(
            FhemEvent.AttributeChanged("Light_LR", "room", "Garden"),
            EventLineParser.parseLine("[\"Light_LR-a-room\",\"Garden\",\"Garden\"]"),
        )
        assertNull(EventLineParser.parseLine("[\"Light_LR-a-room-ts\",\"2026-12-14 15:31:00\",\"2026-12-14 15:31:00\"]"))
    }

    @Test
    fun `maps the MODIFIED line of a device to a global event`() {
        assertEquals(
            FhemEvent.GlobalEvent("MODIFIED", "Light_LR"),
            EventLineParser.parseLine("[\"Light_LR-MODIFIED\",\"Light_LR\",\"Light_LR\"]"),
        )
        assertEquals(
            FhemEvent.ReadingChanged("Counter", "MODIFIED", "3"),
            EventLineParser.parseLine("[\"Counter-MODIFIED\",\"3\",\"3\"]"),
        )
    }

    @Test
    fun `decodes FHEMWEB's unicode escapes in state and html`() {
        val events = EventLineParser.parseMessage(Fixtures.read(Fixtures.EVENTS_SAMPLE))

        val charger = events.filterIsInstance<FhemEvent.StateChanged>().first { it.device == "myGoE" }
        assertEquals("not_allowed\n0.00 kW", charger.state)
        assertTrue(charger.html.startsWith("<div id=\"myGoE\""))

        val lamp = events.filterIsInstance<FhemEvent.StateChanged>().first { it.device == "HUEDevice7" }
        assertTrue("<svg class=\" dim18%\" data-txt=\"dim18%\"" in lamp.html)
        assertTrue("cmd.HUEDevice7=set HUEDevice7 toggle&room=GF%2ELivingRoom" in lamp.html)
    }

    @Test
    fun `initial states contain one state line per device`() {
        val events = EventLineParser.parseMessage(Fixtures.read(Fixtures.EVENTS_INITIAL_STATES))

        val states = events.filterIsInstance<FhemEvent.StateChanged>()
        assertEquals(events.size, states.size)
        assertEquals(states.size, states.map { it.device }.toSet().size)
        val shutter = states.single { it.device == "GF.Shutter.Office" }
        assertEquals("closed", shutter.state)
        assertTrue("<svg class=\" fts_shutter_100\" data-txt=\"closed\"" in shutter.html)
        assertTrue("set GF.Shutter.Office open" in shutter.html)
    }
}
