package io.github.kail3.fhemgo.core.data.transfer

import androidx.room.Room
import io.github.kail3.fhemgo.core.data.FakeAppSettings
import io.github.kail3.fhemgo.core.data.FakeCredentialStore
import io.github.kail3.fhemgo.core.data.FakeDeviceCache
import io.github.kail3.fhemgo.core.data.database.AppDatabase
import io.github.kail3.fhemgo.core.data.database.DashboardEntity
import io.github.kail3.fhemgo.core.data.database.DashboardTileEntity
import io.github.kail3.fhemgo.core.data.database.RoomColorEntity
import io.github.kail3.fhemgo.core.data.instance.RoomInstanceRepository
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.data.testInstance
import io.github.kail3.fhemgo.core.data.transfer.TransferException.Reason
import io.github.kail3.fhemgo.core.model.Endpoint
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ConfigTransferTest {

    /** One phone with its own database, password store and settings. */
    private class Phone {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val credentials = FakeCredentialStore()
        val settings = FakeAppSettings()
        val instances = RoomInstanceRepository(
            database.instanceDao(),
            credentials,
            FakeDeviceCache(),
            database.roomColorDao(),
            database.dashboardDao(),
        )
        val transfer = ConfigTransfer(RuntimeEnvironment.getApplication(), database, instances, credentials, settings)

        suspend fun list(): List<Instance> = instances.observeInstances().first()

        suspend fun export(includePasswords: Boolean = true) =
            transfer.exportBytes(PASSWORD.copyOf(), includePasswords, ITERATIONS)

        suspend fun import(file: ByteArray, applySettings: Boolean = true) =
            transfer.importBytes(file, PASSWORD.copyOf(), applySettings)
    }

    private val old = Phone()
    private val new = Phone()

    @After
    fun tearDown() {
        old.database.close()
        new.database.close()
    }

    private val home = Instance(
        id = InstanceId("home"),
        name = "Home",
        color = 0xFF4CAF50,
        icon = "house",
        endpoints = listOf(
            Endpoint("https://fhem.example:8084/fhem", 0, listOf("pin-a"), trustUserAuthorities = true),
            Endpoint("http://192.0.2.10:8083/fhem", priority = 1),
        ),
        username = "user",
        fhemWebName = "WEBphone",
    )

    private suspend fun Phone.addHome() {
        instances.save(home, sortOrder = 0)
        credentials.savePassword(home.id, "secret-password".toCharArray())
        database.roomColorDao().upsert(RoomColorEntity(home.id.value, "Garden", 0xFF8BC34A))
        val dashboards = database.dashboardDao()
        dashboards.insert(DashboardEntity("d1", home.id.value, "Favourites", position = 0, isStart = false))
        dashboards.insert(DashboardEntity("d2", home.id.value, "Evening", position = 1, isStart = true))
        dashboards.insert(DashboardTileEntity("t1", "d2", "device", "lamp", null, position = 0, width = 2, height = 1))
        dashboards.insert(DashboardTileEntity("t2", "d2", "reading", "sensor", READING, 1, 1, 1))
    }

    @Test
    fun `carries instances, passwords, room colours, dashboards and settings to another phone`() = runBlocking<Unit> {
        old.addHome()
        old.settings.setAppStyleControls(true)
        old.settings.setDynamicColor(false)
        old.settings.setConnectionMode(ConnectionMode.Manual)

        val (file, exported) = old.export()
        val result = new.import(file)

        assertEquals(ExportResult(instances = 1, passwords = 1), exported)
        assertEquals(ImportResult(imported = 1, skipped = 0, settingsApplied = true), result)
        val copy = new.list().single()
        assertNotEquals(home.id, copy.id)
        assertEquals(home.copy(id = copy.id), copy)
        assertEquals("secret-password", new.credentials.loadPassword(copy.id)?.let(::String))
        assertEquals(
            listOf(RoomColorEntity(copy.id.value, "Garden", 0xFF8BC34A)),
            new.database.roomColorDao().observe(copy.id.value).first(),
        )
        val dashboards = new.database.dashboardDao().dashboards(copy.id.value)
        assertEquals(listOf("Favourites", "Evening"), dashboards.map { it.name })
        assertEquals(listOf(false, true), dashboards.map { it.isStart })
        assertEquals(listOf(0, 1), dashboards.map { it.position })
        assertTrue(dashboards.none { it.id == "d1" || it.id == "d2" })
        val tiles = new.database.dashboardDao().tiles(dashboards[1].id)
        assertEquals(listOf("lamp", "sensor"), tiles.map { it.reference })
        assertEquals(listOf(null, READING), tiles.map { it.options })
        assertEquals(listOf(2 to 1, 1 to 1), tiles.map { it.width to it.height })
        assertTrue(new.settings.appStyleControls.value)
        assertFalse(new.settings.dynamicColor.value)
        assertEquals(ConnectionMode.Manual, new.settings.connectionMode.value)
    }

    @Test
    fun `leaves the passwords out when asked`() = runBlocking<Unit> {
        old.addHome()

        val (file, exported) = old.export(includePasswords = false)
        val plaintext = String(TransferFile.decrypt(file, PASSWORD.copyOf()))
        new.import(file)

        assertEquals(0, exported.passwords)
        assertFalse(plaintext.contains("secret-password"))
        assertFalse(plaintext.contains("\"password\""))
        assertNull(new.credentials.loadPassword(new.list().single().id))
    }

    @Test
    fun `skips an instance whose address already exists`() = runBlocking<Unit> {
        old.addHome()
        old.instances.save(testInstance("garden", "https://garden.fhem.example/fhem"), sortOrder = 1)
        // The same address, typed differently.
        new.instances.save(testInstance("existing", "HTTP://192.0.2.10:8083/fhem/"), sortOrder = 0)

        val result = new.import(old.export().first)

        assertEquals(ImportResult(imported = 1, skipped = 1, settingsApplied = true), result)
        val list = new.list()
        assertEquals(listOf("Instance existing", "Instance garden"), list.map { it.name })
        // The existing instance keeps its place; the new one comes after it.
        assertEquals(listOf(0, 1), new.database.instanceDao().observeAll().first().map { it.sortOrder })
    }

    @Test
    fun `importing the same file twice adds nothing the second time`() = runBlocking<Unit> {
        old.addHome()
        val file = old.export().first

        new.import(file)
        val second = new.import(file)

        assertEquals(ImportResult(imported = 0, skipped = 1, settingsApplied = true), second)
        assertEquals(1, new.list().size)
    }

    @Test
    fun `leaves the settings alone when not asked to take them over`() = runBlocking<Unit> {
        old.addHome()
        old.settings.setShowHiddenDevices(true)
        old.settings.setConnectionMode(ConnectionMode.LiveOnUnmetered)

        val result = new.import(old.export().first, applySettings = false)

        assertFalse(result.settingsApplied)
        assertFalse(new.settings.showHiddenDevices.value)
        assertEquals(ConnectionMode.Live, new.settings.connectionMode.value)
    }

    @Test
    fun `keeps at most one start page and ignores unknown fields and words`() = runBlocking<Unit> {
        val content = """
            {"format":1,"future":"ignored","settings":{"connectionMode":"someday","chartAxisPanels":true},
             "instances":[{"name":"Lab","color":4280391411,"icon":"home","colour":"ignored",
               "endpoints":[{"url":"https://lab.fhem.example/fhem"}],
               "dashboards":[{"name":"A","isStart":true},{"name":"B","isStart":true}]}]}
        """.trimIndent()

        new.import(encrypt(content))

        val lab = new.list().single()
        assertEquals(listOf(true, false), new.database.dashboardDao().dashboards(lab.id.value).map { it.isStart })
        assertTrue(new.settings.chartAxisPanels.value)
        assertEquals(ConnectionMode.Live, new.settings.connectionMode.value)
    }

    @Test
    fun `skips an instance without an address`() = runBlocking<Unit> {
        val content = """{"instances":[{"name":"Empty","color":0,"icon":"home","endpoints":[{"url":" "}]}]}"""

        val result = new.import(encrypt(content))

        assertEquals(ImportResult(imported = 0, skipped = 1, settingsApplied = false), result)
        assertTrue(new.list().isEmpty())
    }

    @Test
    fun `refuses a newer format and content that is not an export`() = runBlocking<Unit> {
        val newer = encrypt("""{"format":2}""")
        val broken = encrypt("not json")
        // An instance without colour and icon.
        val wrongShape = encrypt("""{"instances":[{"name":"x"}]}""")

        assertEquals(Reason.NewerVersion, reasonOf { new.import(newer) })
        assertEquals(Reason.Damaged, reasonOf { new.import(broken) })
        assertEquals(Reason.Damaged, reasonOf { new.import(wrongShape) })
        assertTrue(new.list().isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses a short export password`() = runBlocking<Unit> {
        old.transfer.exportBytes("too short".toCharArray(), includePasswords = true, ITERATIONS)
    }

    @Test
    fun `writes a format the next version can read`() = runBlocking<Unit> {
        old.addHome()

        val plaintext = String(TransferFile.decrypt(old.export().first, PASSWORD.copyOf()))
        val content = Json.decodeFromString(TransferContent.serializer(), plaintext)

        assertEquals(TransferContent.FORMAT, content.format)
        assertEquals("live", content.settings?.connectionMode)
        assertEquals(home.endpoints.map { it.url }, content.instances.single().endpoints.map { it.url })
    }

    private fun encrypt(content: String) = TransferFile.encrypt(content.toByteArray(), PASSWORD.copyOf(), ITERATIONS)

    private suspend fun reasonOf(block: suspend () -> Unit): Reason = try {
        block()
        throw AssertionError("No TransferException")
    } catch (e: TransferException) {
        e.reason
    }

    private companion object {
        val PASSWORD = "export password 1".toCharArray()
        val ITERATIONS = TransferFile.ITERATION_RANGE.first
        const val READING = """{"reading":"temperature"}"""
    }
}
