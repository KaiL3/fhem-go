package io.github.kail3.fhemgo.core.fhem.session

import io.github.kail3.fhemgo.core.fhem.EventStreamClosedException
import io.github.kail3.fhemgo.core.fhem.FhemEvent
import io.github.kail3.fhemgo.core.fhem.StreamUpdate
import io.github.kail3.fhemgo.core.model.Device
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@Timeout(30)
class SyncEngineTest {

    private val store = DeviceStore()
    private val phases = mutableListOf<SyncPhase>()

    /** One channel per opened stream, in order. */
    private val streams = mutableListOf<Channel<StreamUpdate>>()

    /** Snapshot requests the test answers itself: device name (null = all) and the answer. */
    private val snapshots = Channel<Pair<String?, CompletableDeferred<List<Device>>>>(Channel.UNLIMITED)

    private val engine = SyncEngine(
        snapshot = { device ->
            val answer = CompletableDeferred<List<Device>>()
            snapshots.send(device to answer)
            answer.await()
        },
        events = { Channel<StreamUpdate>(Channel.UNLIMITED).also { streams += it }.consumeAsFlow() },
        store = store,
        onPhase = { phases += it },
    )

    @Test
    fun `opens the stream before it fetches the snapshot`() = runTest {
        backgroundScope.launch { engine.run() }
        runCurrent()

        assertEquals(1, streams.size)
        assertTrue(snapshots.isEmpty)
        assertEquals(listOf(SyncPhase.ConnectingStream), phases)

        streams[0].send(StreamUpdate.Opened)
        runCurrent()
        val (device, answer) = snapshots.receive()
        assertNull(device)
        assertEquals(SyncPhase.Syncing, phases.last())

        answer.complete(listOf(testDevice("Lamp", state = "off")))
        runCurrent()
        assertEquals(SyncPhase.Live, phases.last())
        assertEquals("off", store.device("Lamp")!!.value.state)
    }

    @Test
    fun `replays events from the snapshot time but keeps newer snapshot readings`() = runTest {
        backgroundScope.launch { engine.run() }
        runCurrent()
        streams[0].send(StreamUpdate.Opened)
        runCurrent()
        val (_, answer) = snapshots.receive()

        streams[0].send(
            batch(
                FhemEvent.ReadingChanged("Thermo", "temperature", "19.5"),
                FhemEvent.ReadingTimestamp("Thermo", "temperature", "2026-12-14 09:59:59"),
                FhemEvent.ReadingChanged("Thermo", "humidity", "50"),
                FhemEvent.ReadingTimestamp("Thermo", "humidity", "2026-12-14 10:00:10"),
            ),
        )
        runCurrent()
        answer.complete(
            listOf(
                testDevice(
                    "Thermo",
                    readings = listOf(
                        reading("temperature", "20.0", "2026-12-14 10:00:00"),
                        reading("humidity", "40", "2026-12-14 10:00:00"),
                    ),
                ),
            ),
        )
        runCurrent()

        val readings = store.device("Thermo")!!.value.readings
        assertEquals(reading("temperature", "20.0", "2026-12-14 10:00:00"), readings["temperature"])
        assertEquals(reading("humidity", "50", "2026-12-14 10:00:10"), readings["humidity"])
        assertEquals(SyncPhase.Live, phases.last())
    }

    @Test
    fun `applies live events even with older timestamps`() = runTest {
        goLive(testDevice("Thermo", state = "20.0", readings = listOf(reading("temperature", "20.0", "2026-12-14 03:00:00"))))

        // After the end of daylight saving time, FHEM's local timestamps go back an hour.
        streams[0].send(
            batch(
                FhemEvent.StateChanged("Thermo", "19.5", "<div>19.5</div>"),
                FhemEvent.ReadingChanged("Thermo", "temperature", "19.5"),
                FhemEvent.ReadingTimestamp("Thermo", "temperature", "2026-12-14 02:01:00"),
            ),
        )
        runCurrent()

        val thermo = store.device("Thermo")!!.value
        assertEquals("19.5", thermo.state)
        assertEquals(reading("temperature", "19.5", "2026-12-14 02:01:00"), thermo.readings["temperature"])
    }

    @Test
    fun `ignores the borrowed state of an attribute message and reloads the device`() = runTest {
        goLive(testDevice("Lamp", state = "on", rooms = listOf("Kitchen")))

        streams[0].send(
            batch(
                FhemEvent.BrowserScript("WEB"),
                FhemEvent.StateChanged("Lamp", "no definition", "<div>on</div>"),
                FhemEvent.AttributeChanged("Lamp", "room", "Garden"),
            ),
        )
        runCurrent()
        assertEquals("on", store.device("Lamp")!!.value.state)

        val (device, answer) = snapshots.receive()
        assertEquals("Lamp", device)
        answer.complete(listOf(testDevice("Lamp", state = "on", rooms = listOf("Garden"))))
        runCurrent()
        assertEquals(listOf("Garden"), store.structure.value.getValue("Lamp").rooms)
    }

    @Test
    fun `opens a new stream before it loads a defined device`() = runTest {
        goLive(testDevice("Lamp"))

        streams[0].send(batch(FhemEvent.GlobalEvent("DEFINED", "Sensor_new")))
        runCurrent()
        assertEquals(2, streams.size)
        assertTrue(snapshots.isEmpty)

        streams[1].send(StreamUpdate.Opened)
        runCurrent()
        val (device, answer) = snapshots.receive()
        assertEquals("Sensor_new", device)
        answer.complete(listOf(testDevice("Sensor_new", state = "21.0")))
        runCurrent()

        assertEquals(setOf("Lamp", "Sensor_new"), store.structure.value.keys)
        assertTrue(streams[0].trySend(StreamUpdate.Opened).isClosed, "old stream still collected")
        streams[1].send(batch(FhemEvent.StateChanged("Sensor_new", "21.5", "")))
        runCurrent()
        assertEquals("21.5", store.device("Sensor_new")!!.value.state)
    }

    @Test
    fun `removes deleted devices and follows renamed ones`() = runTest {
        goLive(testDevice("Lamp"), testDevice("Pump"))

        streams[0].send(batch(FhemEvent.GlobalEvent("DELETED", "Pump"), FhemEvent.GlobalEvent("RENAMED", "Lamp Light")))
        runCurrent()
        streams[1].send(StreamUpdate.Opened)
        runCurrent()
        val (device, answer) = snapshots.receive()
        assertEquals("Light", device)
        answer.complete(listOf(testDevice("Light", state = "off")))
        runCurrent()

        assertEquals(setOf("Light"), store.structure.value.keys)
    }

    @Test
    fun `starts over after rereadcfg`() = runTest {
        goLive(testDevice("Lamp"))

        streams[0].send(batch(FhemEvent.GlobalEvent("REREADCFG", "")))
        runCurrent()

        assertEquals(2, streams.size)
        assertTrue(streams[0].trySend(StreamUpdate.Opened).isClosed, "old stream still collected")
        assertEquals(SyncPhase.ConnectingStream, phases.last())
        streams[1].send(StreamUpdate.Opened)
        runCurrent()
        assertNull(snapshots.receive().first)
    }

    @Test
    fun `fails when the stream fails or ends`() = runTest {
        val broken = backgroundScope.async { failureOf { engine.run() } }
        runCurrent()
        streams[0].send(StreamUpdate.Opened)
        runCurrent()
        snapshots.receive().second.complete(emptyList())
        runCurrent()
        streams[0].close(IOException("connection reset"))
        runCurrent()
        assertEquals("connection reset", broken.await().message)

        val ended = backgroundScope.async { failureOf { engine.run() } }
        runCurrent()
        streams[1].close()
        runCurrent()
        assertInstanceOf(EventStreamClosedException::class.java, ended.await())
    }

    private suspend fun TestScope.goLive(vararg devices: Device) {
        backgroundScope.launch { engine.run() }
        runCurrent()
        streams[0].send(StreamUpdate.Opened)
        runCurrent()
        snapshots.receive().second.complete(devices.toList())
        runCurrent()
        assertEquals(SyncPhase.Live, phases.last())
    }

    private inline fun failureOf(block: () -> Unit): Exception = try {
        block()
        throw AssertionError("Expected a failure")
    } catch (e: IOException) {
        e
    }

    private fun batch(vararg events: FhemEvent) = StreamUpdate.Events(events.toList())
}
