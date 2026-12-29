package io.github.kail3.fhemgo.core.data.session

import io.github.kail3.fhemgo.core.data.FakeActiveInstanceStore
import io.github.kail3.fhemgo.core.data.FakeAppSettings
import io.github.kail3.fhemgo.core.data.FakeCredentialStore
import io.github.kail3.fhemgo.core.data.FakeDeviceCache
import io.github.kail3.fhemgo.core.data.FakeInstanceRepository
import io.github.kail3.fhemgo.core.data.FakeLocalNetworkAccess
import io.github.kail3.fhemgo.core.data.FakeNetworkMonitor
import io.github.kail3.fhemgo.core.data.device.CommandResult
import io.github.kail3.fhemgo.core.data.device.SessionDeviceRepository
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.data.testInstance
import io.github.kail3.fhemgo.core.fhem.session.SessionTimings
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.testing.FakeFhemServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SessionManagerTest {

    private val server = FakeFhemServer()
    private val otherServer = FakeFhemServer()
    private val okHttp = OkHttpClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val instances = FakeInstanceRepository(
        testInstance("home", server.baseUrl.toString(), username = "app"),
        testInstance("holiday", otherServer.baseUrl.toString()),
    )
    private val active = FakeActiveInstanceStore()
    private val credentials = FakeCredentialStore()
    private val network = FakeNetworkMonitor()
    private val cache = FakeDeviceCache()
    private val settings = FakeAppSettings()
    private val localNetwork = FakeLocalNetworkAccess(localHosts = setOf("127.0.0.1"))

    private val manager = SessionManager(
        repository = instances,
        activeInstanceStore = active,
        credentials = credentials,
        httpClient = okHttp,
        networkMonitor = network,
        deviceCache = cache,
        settings = settings,
        localNetwork = localNetwork,
        scope = scope,
        pauseGrace = 300.milliseconds,
        timings = SessionTimings(
            probeTimeout = 2.seconds,
            staggerDelay = 100.milliseconds,
            initialBackoff = 50.milliseconds,
            maxBackoff = 200.milliseconds,
            jitter = 0.0,
        ),
    )
    private val devices = SessionDeviceRepository(manager, settings, scope)

    private val home = InstanceId("home")

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
        otherServer.close()
        okHttp.dispatcher.executorService.shutdown()
        okHttp.connectionPool.evictAll()
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T = withTimeout(5.seconds) { first(predicate) }

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(5.seconds) {
        while (!condition()) delay(20.milliseconds)
    }

    private fun FakeFhemServer.streamsOpened() = requests.count { it.isWebSocket }

    private suspend fun goLiveWithPassword() {
        server.login = FakeFhemServer.Login("app", "secret")
        credentials.savePassword(home, "secret".toCharArray())
        manager.resume()
        manager.connectionState.await { it == ConnectionState.Live }
    }

    @Test
    fun `stays paused until the app is in the foreground`() = runBlocking<Unit> {
        manager.activeInstance.await { it?.id == home }
        delay(300.milliseconds)

        assertEquals(ConnectionState.Paused, manager.connectionState.value)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `connects with the stored password and shows the devices`() = runBlocking<Unit> {
        goLiveWithPassword()

        assertEquals(18, devices.observeStructure().await { it.isNotEmpty() }.size)
        server.pushEvents("""["Radio_Volume","42","<div>42</div>"]""")
        devices.observeDevice("Radio_Volume").await { it?.state == "42" }
        // Derived from the session's last error: read it as a flow, not as a snapshot.
        manager.problem.await { it == null }
    }

    @Test
    fun `reports a rejected login and retries with a new password`() = runBlocking<Unit> {
        server.login = FakeFhemServer.Login("app", "secret")
        credentials.savePassword(home, "wrong".toCharArray())
        manager.resume()

        manager.connectionState.await { it == ConnectionState.AuthFailed }
        // The problem is derived from the session's last error and may follow a moment later.
        assertEquals(ConnectionProblem.Kind.LoginRejected, manager.problem.await { it != null }?.kind)

        credentials.savePassword(home, "secret".toCharArray())
        manager.connectionState.await { it == ConnectionState.Live }
    }

    @Test
    fun `sends commands through the active session`() = runBlocking<Unit> {
        val volume = DeviceCommand("Radio_Volume", "", listOf("40"))
        assertEquals(CommandResult.NotConnected, devices.send(volume))

        goLiveWithPassword()
        server.commandHandler = {
            when {
                it.startsWith("set") -> ""
                it == "get Radio_Volume ?" -> "Unknown argument ?, choose one of status:noArg level:slider,0,1,9"
                else -> "Unknown argument"
            }
        }

        assertEquals(CommandResult.Done, devices.send(volume))
        assertEquals("set Radio_Volume 40", server.commands.last())
        assertEquals(volume, devices.pendingCommands.value["Radio_Volume"])
        server.pushEvents("""["Radio_Volume","40","<div>40</div>"]""")
        devices.pendingCommands.await { it.isEmpty() }

        assertEquals(CommandResult.Message("Unknown argument"), devices.get("Radio_Volume", "status"))
        assertEquals(listOf("status", "level"), devices.getCommands("Radio_Volume").map { it.name })
    }

    @Test
    fun `sends the set commands of a command tile and refuses anything else`() = runBlocking<Unit> {
        assertEquals(CommandResult.NotConnected, devices.sendLine("set Radio_Volume 40"))
        goLiveWithPassword()
        server.commandHandler = { if (it.startsWith("set Unknown")) "Please define Unknown first" else "" }

        assertEquals(CommandResult.Done, devices.sendLine("set Radio_Volume 40;set Lamp,Socket off;"))
        assertEquals("set Radio_Volume 40; set Lamp,Socket off", server.commands.last())
        assertEquals(CommandResult.Message("Please define Unknown first"), devices.sendLine("set Unknown on"))

        val sent = server.commands.size
        assertTrue(devices.sendLine("set Lamp on; shutdown") is CommandResult.Failed)
        assertEquals(sent, server.commands.size)
    }

    @Test
    fun `reads the devices of a command tile again in manual mode`() = runBlocking<Unit> {
        settings.connectionMode.value = ConnectionMode.Manual
        server.login = FakeFhemServer.Login("app", "secret")
        credentials.savePassword(home, "secret".toCharArray())
        manager.resume()
        manager.connectionState.await { it == ConnectionState.Manual }
        server.commandHandler = { "" }
        server.onCommand = { command ->
            if (command == "set Unknown,Radio_Volume 40") {
                server.jsonList2 = server.jsonList2.replace("\"STATE\": \"93\"", "\"STATE\": \"40\"")
            }
        }

        assertEquals(CommandResult.Done, devices.sendLine("set Unknown,Radio_Volume 40"))

        withTimeout(5.seconds) { devices.observeDevice("Radio_Volume").first { it?.state == "40" } }
    }

    private fun FakeFhemServer.loads() = requests.count { it.parameters["cmd"] == "jsonlist2" }

    @Test
    fun `loads on request instead of opening the event stream in manual mode`() = runBlocking<Unit> {
        val cachedAt = Instant.parse("2026-12-14T18:30:00Z")
        cache.write(home, emptyList(), emptyList(), cachedAt)
        settings.connectionMode.value = ConnectionMode.Manual
        server.login = FakeFhemServer.Login("app", "secret")
        credentials.savePassword(home, "secret".toCharArray())
        manager.resume()

        manager.connectionState.await { it == ConnectionState.Manual }
        assertTrue(manager.manualMode.value)
        assertEquals(18, devices.observeStructure().await { it.isNotEmpty() }.size)
        // As of the load, and current as far as the mode promises.
        manager.dataAsOf.await { it != null && it.isAfter(cachedAt) }
        manager.dataStale.await { !it }

        manager.reconnectNow()
        eventually { server.loads() == 2 }
        manager.connectionState.await { it == ConnectionState.Manual }
        assertEquals(0, server.streamsOpened())
    }

    @Test
    fun `confirms a command by reading the device again in manual mode`() = runBlocking<Unit> {
        settings.connectionMode.value = ConnectionMode.Manual
        manager.resume()
        manager.connectionState.await { it == ConnectionState.Manual }
        server.onCommand = { command ->
            if (command == "set Radio_Volume 40") server.jsonList2 = server.jsonList2.replace("\"STATE\": \"93\"", "\"STATE\": \"40\"")
        }

        assertEquals(CommandResult.Done, devices.send(DeviceCommand("Radio_Volume", "", listOf("40"))))

        devices.pendingCommands.await { it.isEmpty() }
        assertEquals("40", devices.observeDevice("Radio_Volume").first()?.state)
        assertTrue(server.requests.any { it.parameters["cmd"] == "jsonlist2 Radio_Volume" })
    }

    @Test
    fun `explains a server out of reach by the blocked local network`() = runBlocking<Unit> {
        val port = java.net.ServerSocket(0).use { it.localPort }
        instances.instances.value = listOf(testInstance("lan", "http://127.0.0.1:$port/fhem"))
        localNetwork.blocked.value = true
        manager.resume()

        assertEquals(ConnectionProblem.Kind.LocalNetworkBlocked, manager.problem.await { it != null }?.kind)

        // Allowed now, but nothing listens there: that is the explanation then.
        localNetwork.blocked.value = false
        manager.problem.await { it?.kind == ConnectionProblem.Kind.Unreachable }
    }

    @Test
    fun `connects again right away once the local network is allowed`() = runBlocking<Unit> {
        // In manual mode the session only loads again on request, so the load below has one cause.
        settings.connectionMode.value = ConnectionMode.Manual
        localNetwork.blocked.value = true
        manager.resume()
        manager.connectionState.await { it == ConnectionState.Manual }
        val loads = server.loads()

        localNetwork.blocked.value = false

        eventually { server.loads() == loads + 1 }
    }

    @Test
    fun `is live on unmetered networks and loads on request on metered ones`() = runBlocking<Unit> {
        settings.connectionMode.value = ConnectionMode.LiveOnUnmetered
        goLiveWithPassword()

        network.unmetered.value = false
        manager.connectionState.await { it == ConnectionState.Manual }
        eventually { server.openEventStreams == 0 }
        assertTrue(manager.manualMode.value)

        network.unmetered.value = true
        manager.connectionState.await { it == ConnectionState.Live }
        assertEquals(2, server.streamsOpened())
        assertFalse(manager.manualMode.value)
    }

    @Test
    fun `keeps the connection during a short pause and ends it after the grace period`() = runBlocking<Unit> {
        goLiveWithPassword()

        manager.pause()
        delay(100.milliseconds)
        manager.resume()
        delay(400.milliseconds)
        assertEquals(ConnectionState.Live, manager.connectionState.value)
        assertEquals(1, server.streamsOpened())

        manager.pause()
        manager.connectionState.await { it == ConnectionState.Paused }
        eventually { server.openEventStreams == 0 }
        // The last state stays visible while paused.
        assertEquals(18, devices.observeStructure().first().size)

        manager.resume()
        manager.connectionState.await { it == ConnectionState.Live }
        assertEquals(2, server.streamsOpened())
    }

    @Test
    fun `switches to another instance`() = runBlocking<Unit> {
        goLiveWithPassword()

        manager.switchTo(InstanceId("holiday"))

        manager.activeInstance.await { it?.id == InstanceId("holiday") }
        eventually { otherServer.streamsOpened() == 1 }
        manager.connectionState.await { it == ConnectionState.Live }
        eventually { server.openEventStreams == 0 }
    }

    @Test
    fun `selects the endpoint again when the network changes`() = runBlocking<Unit> {
        goLiveWithPassword()

        network.changes.emit(Unit)

        eventually { server.streamsOpened() == 2 }
        manager.connectionState.await { it == ConnectionState.Live }
    }

    @Test
    fun `reports an instance without a usable endpoint`() = runBlocking<Unit> {
        instances.instances.value = listOf(testInstance("broken", "ftp://example.org"))
        manager.resume()

        manager.connectionState.await { it == ConnectionState.ConfigurationError }
        assertNotNull(manager.activeInstance.value)
    }

    @Test
    fun `connects to a self-signed server once the user trusts its certificate`() = runBlocking<Unit> {
        FakeFhemServer().apply { useHttps() }.use { secure ->
            instances.instances.value = listOf(testInstance("secure", secure.baseUrl.toString()))
            manager.resume()

            manager.connectionState.await { it == ConnectionState.CertificateUntrusted }
            val certificate = manager.problem.await { it?.certificate != null }!!.certificate!!
            assertEquals(ConnectionProblem.Kind.Certificate, manager.problem.value?.kind)

            manager.trustCertificate(certificate)

            manager.connectionState.await { it == ConnectionState.Live }
            assertEquals(listOf(certificate.pin), instances.instances.value.single().endpoints.single().certificatePins)
        }
    }

    @Test
    fun `trusts the user's authorities for the endpoint instead of pinning the certificate`() = runBlocking<Unit> {
        FakeFhemServer().apply { useHttps() }.use { secure ->
            instances.instances.value = listOf(testInstance("secure", secure.baseUrl.toString()))
            manager.resume()
            val certificate = manager.problem.await { it?.certificate != null }!!.certificate!!

            manager.trustCertificate(certificate, viaAuthority = true)

            val endpoint = instances.instances.value.single().endpoints.single()
            assertTrue(endpoint.trustUserAuthorities)
            assertEquals(emptyList<String>(), endpoint.certificatePins)
        }
    }

    @Test
    fun `shows the cached devices as stale until the session is live`() = runBlocking<Unit> {
        val asOf = Instant.parse("2026-12-14T18:30:00Z")
        val lamp = Device(
            name = "Cached_Lamp", type = "dummy", alias = null, rooms = listOf("Kitchen"), groups = emptyList(),
            sortBy = null, icon = null, state = "on", readings = emptyMap(), attributes = mapOf("room" to "Kitchen"),
            internals = emptyMap(), setCommands = emptyList(),
        )
        cache.write(home, listOf(lamp), emptyList(), asOf)
        // No stored password: the session stops at the login, the cache stays visible.
        server.login = FakeFhemServer.Login("app", "secret")
        manager.resume()

        manager.connectionState.await { it == ConnectionState.AuthFailed }
        assertEquals(setOf("Cached_Lamp"), devices.observeStructure().await { it.isNotEmpty() }.keys)
        // Derived from the state: it follows a moment later.
        manager.dataAsOf.await { it == asOf }
        manager.dataStale.await { it }

        credentials.savePassword(home, "secret".toCharArray())
        manager.connectionState.await { it == ConnectionState.Live }
        assertEquals(18, devices.observeStructure().await { "Cached_Lamp" !in it }.size)
        manager.dataAsOf.await { it == null }
        manager.dataStale.await { !it }
    }

    @Test
    fun `writes the devices to the cache when the app pauses`() = runBlocking<Unit> {
        goLiveWithPassword()
        devices.observeStructure().await { it.size == 18 }
        manager.pause()

        eventually { cache.devices[home]?.size == 18 && cache.confirmedAt[home] != null }
        manager.connectionState.await { it == ConnectionState.Paused }
        // Derived from the state: it follows a moment later.
        manager.dataAsOf.await { it != null }
    }
}
