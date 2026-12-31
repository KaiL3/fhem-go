package io.github.kail3.fhemgo.core.data.dashboard

import androidx.room.Room
import io.github.kail3.fhemgo.core.data.FakeCredentialStore
import io.github.kail3.fhemgo.core.data.FakeDeviceCache
import io.github.kail3.fhemgo.core.data.database.AppDatabase
import io.github.kail3.fhemgo.core.data.database.DashboardTileEntity
import io.github.kail3.fhemgo.core.data.instance.RoomInstanceRepository
import io.github.kail3.fhemgo.core.data.testInstance
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DashboardRepositoryTest {

    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val home = testInstance("home", "http://fhem.example:8083/fhem")
    private val active = MutableStateFlow<Instance?>(home)
    private var ids = 0
    private val repository = DatabaseDashboardRepository(database.dashboardDao(), active) { "id${++ids}" }

    @After
    fun tearDown() = database.close()

    private suspend fun dashboards(): List<Dashboard> = repository.observeDashboards().first()

    private suspend fun tiles(dashboard: DashboardId) = dashboards().single { it.id == dashboard }.tiles

    @Test
    fun `creates dashboards in order and makes the first one the start page`() = runBlocking<Unit> {
        val favourites = repository.create("Favourites")!!
        val garden = repository.create("Garden")!!

        val list = dashboards()

        assertEquals(listOf(favourites, garden), list.map { it.id })
        assertEquals(listOf("Favourites", "Garden"), list.map { it.name })
        assertEquals(listOf(true, false), list.map { it.isStart })
    }

    @Test
    fun `keeps at most one start page per instance`() = runBlocking<Unit> {
        repository.create("Favourites")!!
        val garden = repository.create("Garden")!!

        repository.setStart(garden)
        assertEquals(listOf(false, true), dashboards().map { it.isStart })

        repository.setStart(null)
        assertEquals(listOf(false, false), dashboards().map { it.isStart })
    }

    @Test
    fun `leaves the room overview the start page when a dashboard is added`() = runBlocking<Unit> {
        repository.create("Favourites")!!
        repository.setStart(null)

        repository.create("Garden")!!
        assertEquals(listOf(false, false), dashboards().map { it.isStart })

        // Without any dashboard left, the next one is the first again.
        dashboards().forEach { repository.delete(it.id) }
        repository.create("Evening")!!
        assertEquals(listOf(true), dashboards().map { it.isStart })
    }

    @Test
    fun `renames and moves dashboards`() = runBlocking<Unit> {
        val a = repository.create("A")!!
        val b = repository.create("B")!!
        val c = repository.create("C")!!

        repository.move(c, 0)
        repository.rename(a, "First")

        assertEquals(listOf(c, a, b), dashboards().map { it.id })
        assertEquals("First", dashboards().single { it.id == a }.name)
    }

    @Test
    fun `stores every kind of tile and keeps their order`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        val contents = listOf(
            TileContent.Device("Lamp"),
            TileContent.Reading("Outdoor", "temperature"),
            TileContent.Chart("SVG_Outdoor"),
            TileContent.Command("Evening", "set Scene evening", confirm = true),
            TileContent.Command("", "set Scene night", confirm = false),
        )
        val sizes = listOf(TileSize.Small, TileSize.Small, TileSize.Large, TileSize.Wide, TileSize.Small)

        contents.zip(sizes).forEach { (content, size) -> repository.addTile(dashboard, content, size) }

        val tiles = tiles(dashboard)
        assertEquals(contents, tiles.map { it.content })
        assertEquals(sizes, tiles.map { it.size })
    }

    @Test
    fun `moves, resizes and removes tiles`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        val lamp = repository.addTile(dashboard, TileContent.Device("Lamp"), TileSize.Small)
        val socket = repository.addTile(dashboard, TileContent.Device("Socket"), TileSize.Small)
        val shutter = repository.addTile(dashboard, TileContent.Device("Shutter"), TileSize.Small)

        repository.moveTile(dashboard, shutter, 0)
        repository.resizeTile(lamp, TileSize.Wide)
        repository.removeTile(socket)

        val tiles = tiles(dashboard)
        assertEquals(listOf(shutter, lamp), tiles.map { it.id })
        assertEquals(listOf(TileSize.Small, TileSize.Wide), tiles.map { it.size })
        // The gap is closed: a new tile goes right behind the others.
        val radio = repository.addTile(dashboard, TileContent.Device("Radio"), TileSize.Small)
        assertEquals(listOf(shutter, lamp, radio), tiles(dashboard).map { it.id })
    }

    @Test
    fun `changes what a tile shows and keeps its place and size`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        val evening = repository.addTile(dashboard, TileContent.Command("Evening", "set Scene x", false), TileSize.Wide)
        val lamp = repository.addTile(dashboard, TileContent.Device("Lamp"), TileSize.Small)
        val changed = TileContent.Command("Movie", "set Scene movie", confirm = true)

        repository.changeTile(evening, changed)

        val tiles = tiles(dashboard)
        assertEquals(listOf(evening, lamp), tiles.map { it.id })
        assertEquals(listOf(changed, TileContent.Device("Lamp")), tiles.map { it.content })
        assertEquals(TileSize.Wide, tiles.first().size)
    }

    @Test
    fun `puts a removed tile back where it was`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        val lamp = repository.addTile(dashboard, TileContent.Device("Lamp"), TileSize.Small)
        repository.addTile(dashboard, TileContent.Device("Socket"), TileSize.Wide)
        val shutter = repository.addTile(dashboard, TileContent.Device("Shutter"), TileSize.Small)
        val socket = tiles(dashboard)[1]

        repository.removeTile(socket.id)
        val back = repository.addTile(dashboard, socket.content, socket.size, index = 1)

        assertEquals(listOf(lamp, back, shutter), tiles(dashboard).map { it.id })
        assertEquals(TileSize.Wide, tiles(dashboard)[1].size)
    }

    @Test
    fun `deletes a dashboard with its tiles`() = runBlocking<Unit> {
        val a = repository.create("A")!!
        val b = repository.create("B")!!
        val c = repository.create("C")!!
        repository.addTile(b, TileContent.Device("Lamp"), TileSize.Small)

        repository.delete(b)
        repository.move(c, 0)

        assertEquals(listOf(c, a), dashboards().map { it.id })
        assertEquals(emptyList<DashboardTileEntity>(), database.dashboardDao().tiles(b.value))
    }

    @Test
    fun `shows the dashboards of the active instance only`() = runBlocking<Unit> {
        repository.create("Home")!!
        active.value = testInstance("office", "http://fhem.example:8084/fhem")
        val office = repository.create("Office")!!

        assertEquals(listOf(office), dashboards().map { it.id })
        // The first dashboard of each instance is its start page.
        assertEquals(listOf(true), dashboards().map { it.isStart })

        active.value = null
        assertEquals(emptyList<Dashboard>(), dashboards())
        assertNull(repository.create("Nowhere"))
    }

    @Test
    fun `creates a dashboard with tiles for an instance that is not active yet`() = runBlocking<Unit> {
        val tiles = listOf(
            TileDraft(TileContent.Device("Lamp"), TileSize.Wide),
            TileDraft(TileContent.Device("Window"), TileSize.Small),
        )

        val dashboard = repository.create(InstanceId("demo"), "Favourites", tiles)

        assertEquals(emptyList<Dashboard>(), dashboards())
        active.value = testInstance("demo", "http://demo.invalid")
        val created = dashboards().single()
        assertEquals(dashboard, created.id)
        assertEquals(true, created.isStart)
        assertEquals(tiles.map { it.content }, created.tiles.map { it.content })
        assertEquals(tiles.map { it.size }, created.tiles.map { it.size })
    }

    @Test
    fun `skips tiles of a kind it does not know`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        database.dashboardDao().addTile(
            DashboardTileEntity("camera", dashboard.value, "camera", "Door", null, position = 0, width = 1, height = 1),
        )
        repository.addTile(dashboard, TileContent.Device("Lamp"), TileSize.Small)

        assertEquals(listOf<TileContent>(TileContent.Device("Lamp")), tiles(dashboard).map { it.content })
    }

    @Test
    fun `removes the dashboards of a deleted instance`() = runBlocking<Unit> {
        val dashboard = repository.create("Favourites")!!
        repository.addTile(dashboard, TileContent.Device("Lamp"), TileSize.Small)
        val instances = RoomInstanceRepository(
            database.instanceDao(),
            FakeCredentialStore(),
            FakeDeviceCache(),
            database.roomColorDao(),
            database.dashboardDao(),
        )
        instances.save(home, sortOrder = 0)

        instances.delete(InstanceId("home"))

        assertEquals(emptyList<Dashboard>(), dashboards())
        assertEquals(emptyList<DashboardTileEntity>(), database.dashboardDao().tiles(dashboard.value))
    }
}
