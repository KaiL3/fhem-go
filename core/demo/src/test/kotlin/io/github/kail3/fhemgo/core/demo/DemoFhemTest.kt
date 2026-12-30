package io.github.kail3.fhemgo.core.demo

import app.cash.turbine.test
import io.github.kail3.fhemgo.core.fhem.CommandBuilder
import io.github.kail3.fhemgo.core.fhem.FhemEndpoint
import io.github.kail3.fhemgo.core.fhem.FhemEvent
import io.github.kail3.fhemgo.core.fhem.FhemEventStream
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.fhem.StreamUpdate
import io.github.kail3.fhemgo.core.fhem.chart.GplotParser
import io.github.kail3.fhemgo.core.fhem.chart.LogDataParser
import io.github.kail3.fhemgo.core.fhem.presentation.DevicePresentationResolver
import io.github.kail3.fhemgo.core.fhem.presentation.StructureBuilder
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.WidgetSpec
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.random.Random

class DemoFhemTest {

    /** A clock the test moves forward; the demo simulates up to its time. */
    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now

        fun advanceSeconds(seconds: Long) {
            now = now.plusSeconds(seconds)
        }
    }

    // A Wednesday at 10:00, so the heating runs on its day schedule.
    private val clock = TestClock(Instant.parse("2026-12-16T10:00:00Z"))
    private var language = "en"
    private val demo = DemoFhem(clock, language = { language }, random = Random(1))
    private val okHttp = OkHttpClient.Builder().addInterceptor(demo).build()
    private val endpoint = FhemEndpoint.parse(DemoFhem.URL)
    private val client = FhemHttpClient(endpoint, okHttp)

    @AfterEach
    fun tearDown() {
        okHttp.dispatcher.executorService.shutdown()
    }

    private suspend fun device(name: String): Device = client.jsonList2(name).single()

    @Test
    fun `answers the connection check with a CSRF token`() = runTest {
        val token = client.connect()

        assertNotNull(token)
        assertTrue(token!!.startsWith("csrf_"))
    }

    @Test
    fun `lists the house and the FHEMWEB device the app talks through`() = runTest {
        val token = client.connect()
        val devices = client.jsonList2()

        assertEquals(DemoDefinition.load().map { it.name }, devices.map { it.name })
        assertEquals("WEB", StructureBuilder.findWebInstance(devices, configured = null, csrfToken = token, port = null)?.name)
    }

    @Test
    fun `fills the demo dashboard with devices of the house`() {
        val names = DemoDefinition.load().map { it.name }.toSet()

        assertTrue(DemoFhem.FAVOURITES.isNotEmpty())
        assertEquals(emptyList<String>(), DemoFhem.FAVOURITES.map { it.device }.filterNot { it in names })
    }

    @Test
    fun `names rooms and devices in the language of the phone, English otherwise`() = runTest {
        language = "de"
        assertEquals(listOf("Wohnzimmer"), device("LivingRoom_Light").rooms)
        assertEquals("Deckenlicht", device("LivingRoom_Light").alias)

        language = "fr"
        assertEquals(listOf("Living room"), device("LivingRoom_Light").rooms)
        assertEquals("Ceiling light", device("LivingRoom_Light").alias)
    }

    @Test
    fun `every device can be presented without an unsupported widget`() = runTest {
        val devices = client.jsonList2()
        val web = devices.single { it.name == "WEB" }

        for (device in devices) {
            val unsupported = device.setCommands.filter { it.widget is WidgetSpec.Unsupported }
            assertTrue(unsupported.isEmpty(), "${device.name}: $unsupported")
            DevicePresentationResolver.resolve(device, device.rooms.firstOrNull(), web)
        }
    }

    @Test
    fun `stores what a device is set to and refuses unknown commands`() = runTest {
        assertNull(client.set("Kitchen_Light", "on"))
        assertEquals("on", device("Kitchen_Light").state)

        assertNull(client.set("Garden_Irrigation", "start", "07:15"))
        assertEquals("07:15", device("Garden_Irrigation").readings.getValue("start").value)

        assertNull(client.setValue("Bedroom_BedsideLamp", "55"))
        assertEquals("55", device("Bedroom_BedsideLamp").state)

        assertEquals("Unknown argument dance, choose one of on off toggle", client.set("Kitchen_Light", "dance"))
    }

    @Test
    fun `executes several commands and devices in one line`() = runTest {
        assertEquals("", client.execute("set Kitchen_Light,LivingRoom_Light on; set Garden_Irrigation start 07:15"))
        assertEquals("on", device("Kitchen_Light").state)
        assertEquals("on", device("LivingRoom_Light").state)
        assertEquals("07:15", device("Garden_Irrigation").readings.getValue("start").value)

        assertEquals("Please define Nothing first", client.execute("set Nothing on; set Kitchen_Light off"))
        assertEquals("off", device("Kitchen_Light").state)
    }

    @Test
    fun `a dimmer is on while its level is above zero`() = runTest {
        assertNull(client.set("LivingRoom_Light", "pct", "0"))
        assertEquals("off", device("LivingRoom_Light").state)

        assertNull(client.set("LivingRoom_Light", "on"))
        val light = device("LivingRoom_Light")
        assertEquals("on", light.state)
        assertEquals("100", light.readings.getValue("pct").value)
    }

    @Test
    fun `has a dimmer whose slider comes from its tile type`() = runTest {
        val light = DevicePresentationResolver.resolve(device("Bedroom_CeilingLight"))

        assertEquals("60", light.level?.value)
        assertEquals(light.level, light.controlRows.last().single())
    }

    @Test
    fun `has a shutter and a thermostat whose controls come from their tile types`() = runTest {
        val shutter = DevicePresentationResolver.resolve(device("Office_Shutter"))
        assertEquals(3, shutter.titleControls.size)
        assertEquals(1, shutter.controlRows.size)

        assertNull(client.set("Office_Heating", "desired-temp", "22.5"))
        val heating = DevicePresentationResolver.resolve(device("Office_Heating"))
        assertEquals("22.5", heating.target?.value)
        assertEquals(listOf("off", "on"), heating.target?.others)
    }

    @Test
    fun `a shutter moves ten percent per second`() = runTest {
        assertNull(client.set("LivingRoom_Shutter", "down"))
        assertEquals("down", device("LivingRoom_Shutter").state)

        clock.advanceSeconds(5)
        assertEquals("50", device("LivingRoom_Shutter").readings.getValue("pct").value)

        clock.advanceSeconds(10)
        val shutter = device("LivingRoom_Shutter")
        assertEquals("100", shutter.readings.getValue("pct").value)
        assertEquals("closed", shutter.state)
    }

    @Test
    fun `a scene sets the devices it stands for`() = runTest {
        assertNull(client.set("AllShutters", "down"))

        assertEquals("down", device("AllShutters").state)
        assertEquals("down", device("LivingRoom_Shutter").state)
        assertEquals("close", device("Bedroom_Shutter").state)
    }

    @Test
    fun `sensors follow their curve and the room heats towards the desired temperature`() = runTest {
        assertNull(client.set("LivingRoom_Heating", "desired-temp", "25"))
        val before = device("LivingRoom_Heating").readings.getValue("measured-temp").value.toDouble()

        clock.advanceSeconds(10 * 60)
        val weather = device("Garden_Weather")
        val heating = device("LivingRoom_Heating")

        val now = LocalDateTime.ofInstant(clock.now, ZoneOffset.UTC)
        assertEquals(DemoCurves.text("outdoorTemperature", now), weather.readings.getValue("temperature").value)
        assertEquals("T: ${weather.readings.getValue("temperature").value} °C H: ${weather.readings.getValue("humidity").value} %", weather.state)
        assertTrue(heating.readings.getValue("measured-temp").value.toDouble() > before + 1)
    }

    @Test
    fun `serves the plot definitions and log data of its charts`() = runTest {
        val devices = client.jsonList2().associateBy { it.name }
        val charts = devices.values.filter { it.type == "SVG" }
        val to = LocalDateTime.ofInstant(clock.now, ZoneOffset.UTC)
        val format = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm:ss")

        assertEquals(2, charts.size)
        for (svg in charts) {
            val gplot = client.gplot(svg.internals.getValue("GPLOTFILE"))
            assertNotNull(gplot, svg.name)
            val context = GplotParser.Context(
                logDevice = svg.internals["LOGDEVICE"],
                logDeviceType = devices[svg.internals["LOGDEVICE"]]?.type,
                logFile = svg.internals.getValue("LOGFILE"),
                typeOf = { devices[it]?.type },
            )
            val definition = assertInstanceOf(GplotParser.Result.Success::class.java, GplotParser.parse(gplot!!, context)).definition
            for (source in definition.sources) {
                val command = CommandBuilder.getLogData(
                    source.device,
                    source.file,
                    to.minusDays(1).format(format),
                    to.format(format),
                    source.specs,
                )
                val series = LogDataParser.parse(client.logData(command))
                assertEquals(source.specs.size, series.size)
                // One value per ten minutes over the day, the current time included.
                assertTrue(series.all { it.times.size == 145 }, "${svg.name}: ${series.map { it.times.size }}")
            }
        }
    }

    @Test
    fun `sends events over long polling and stops the stream when the app closes it`() = runTest {
        val events = FhemEventStream(endpoint, okHttp)

        events.events().test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            assertNull(client.set("Kitchen_Light", "on"))
            val update = assertInstanceOf(StreamUpdate.Events::class.java, awaitItem())
            assertEquals(FhemEvent.StateChanged("Kitchen_Light", "on", "on"), update.events.first())
            assertTrue(update.events.any { it is FhemEvent.ReadingChanged && it.reading == "state" && it.value == "on" })
            cancelAndIgnoreRemainingEvents()
        }

        assertTrue(events.usesLongPoll)
        runBlocking { withTimeout(5_000) { while (demo.openStreams > 0) delay(50) } }
    }

    @Test
    fun `sends the states changed since the given time when a stream opens`() = runTest {
        val since = clock.now.epochSecond
        assertNull(client.set("Garden_Lights", "on"))

        FhemEventStream(endpoint, okHttp).events(filter = "Garden_.*", since = since).test {
            assertEquals(StreamUpdate.Opened, awaitItem())
            val update = assertInstanceOf(StreamUpdate.Events::class.java, awaitItem())
            assertTrue(FhemEvent.StateChanged("Garden_Lights", "on", "on") in update.events)
            assertFalse(update.events.any { it is FhemEvent.StateChanged && !it.device.startsWith("Garden_") })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ignores a webname in the address`() = runTest {
        val withWebName = FhemHttpClient(FhemEndpoint.parse("${DemoFhem.URL}/fhem"), okHttp)

        assertNotNull(withWebName.connect())
        assertNull(withWebName.set("Kitchen_Light", "on"))
        assertNotNull(withWebName.gplot("demo_climate"))
        assertNull(withWebName.gplot("missing"))
    }

    @Test
    fun `passes requests to other hosts through`() = runTest {
        FakeFhemServer().use { server ->
            val token = FhemHttpClient(FhemEndpoint(server.baseUrl), okHttp).connect()

            assertEquals(server.csrfToken, token)
            assertFalse(server.requests.isEmpty())
        }
    }

    @Test
    fun `recognises the demo address`() {
        assertEquals("http://demo.invalid", DemoFhem.URL)
        assertTrue(DemoFhem.isDemoUrl(DemoFhem.URL))
        assertTrue(DemoFhem.isDemoUrl("http://DEMO.invalid:8083/fhem"))
        assertFalse(DemoFhem.isDemoUrl("http://fhem.example:8083/fhem"))
        assertFalse(DemoFhem.isDemoUrl("not a url"))
    }
}
