package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.model.CommandSymbol
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import io.github.kail3.fhemgo.core.model.TileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardLogicTest {

    private val favourites = Dashboard(DashboardId("a"), "Favourites", isStart = false, tiles = emptyList())
    private val evening = Dashboard(DashboardId("b"), "Evening", isStart = true, tiles = emptyList())
    private val garden = Dashboard(DashboardId("c"), "Garden", isStart = false, tiles = emptyList())

    @Test
    fun `shows the chosen dashboard, otherwise the start page, otherwise the first one`() {
        val list = listOf(favourites, evening, garden)

        assertEquals(garden, shownDashboard(list, DashboardId("c")))
        assertEquals(evening, shownDashboard(list, selected = null))
        // A choice from another instance does not match: the start page of this one.
        assertEquals(evening, shownDashboard(list, DashboardId("other")))
        assertEquals(favourites, shownDashboard(listOf(favourites, garden), selected = null))
        assertNull(shownDashboard(emptyList(), selected = null))
    }

    @Test
    fun `spans as many columns as the tile is wide, at most a line`() {
        assertEquals(1, TileSize.Small.span(maxColumns = 2))
        assertEquals(2, TileSize.Wide.span(maxColumns = 2))
        assertEquals(2, TileSize.Large.span(maxColumns = 5))
        // On a very narrow screen the grid has one column only.
        assertEquals(1, TileSize.Wide.span(maxColumns = 1))
    }

    @Test
    fun `tells a missing device from one that is still loading`() {
        val outlines = mapOf("Lamp" to outline("Lamp"))

        val lamp = presentation("Lamp")

        assertEquals(DeviceTileState.Shown(lamp), deviceTileState("Lamp", outlines, lamp))
        assertEquals(DeviceTileState.Loading, deviceTileState("Lamp", outlines, presentation = null))
        assertEquals(DeviceTileState.Missing, deviceTileState("Renamed", outlines, presentation = null))
        // Without any devices yet, nothing is known to be missing.
        assertEquals(DeviceTileState.Loading, deviceTileState("Renamed", emptyMap(), presentation = null))
    }

    @Test
    fun `shows the first room that FHEMWEB shows`() {
        assertEquals("Kitchen", outline("Lamp", RoomOutline.HIDDEN, "Kitchen").tileRoom())
        assertNull(outline("Lamp").tileRoom())
    }

    @Test
    fun `finds the tiles of a device on a dashboard`() {
        val lamp = DashboardTile(DashboardTileId("1"), TileContent.Device("Lamp"), TileSize.Small)
        val chart = DashboardTile(DashboardTileId("2"), TileContent.Chart("Lamp"), TileSize.Wide)
        val reading = DashboardTile(DashboardTileId("3"), TileContent.Reading("Lamp", "pct"), TileSize.Small)
        val dashboard = favourites.copy(tiles = listOf(lamp, chart, reading))

        // Only device tiles count: a chart or reading of the same name is something else.
        assertEquals(listOf(lamp), dashboard.tilesOf("Lamp"))
        assertEquals(emptyList<DashboardTile>(), dashboard.tilesOf("Window"))
    }

    @Test
    fun `gives a device 1x1 unless it has controls a tile cannot show`() {
        val toggle = Control.Toggle(DeviceCommand("Lamp", "on"), DeviceCommand("Lamp", "off"), isOn = true)
        val switches = IconAction.Send(DeviceCommand("Lamp", "toggle"))
        val up = Control.Button("up", DeviceCommand("Shutter", "up"), isCurrent = false, symbol = CommandSymbol.Up)

        assertEquals(TileSize.Small, defaultTileSize(presentation("Sensor")))
        val lamp = presentation("Lamp", titleControls = listOf(toggle), icon = switches)
        assertEquals(TileSize.Small, defaultTileSize(lamp))
        // A switch the tap on the tile cannot work: the row with the switch.
        assertEquals(TileSize.Wide, defaultTileSize(presentation("Lamp", titleControls = listOf(toggle))))
        assertEquals(TileSize.Wide, defaultTileSize(presentation("Shutter", titleControls = listOf(up))))
        val dimmer = presentation("Dimmer", controlRows = listOf(listOf(up)), icon = switches)
        assertEquals(TileSize.Wide, defaultTileSize(dimmer))
        assertEquals(TileSize.Small, defaultTileSize(presentation = null))
    }

    @Test
    fun `takes a dashboard name without the spaces around it`() {
        assertEquals("Evening", dashboardName("  Evening "))
        assertNull(dashboardName("   "))
        assertNull(dashboardName(""))
    }

    private fun outline(name: String, vararg rooms: String) = DeviceOutline(
        name = name,
        type = "dummy",
        alias = null,
        rooms = rooms.toList(),
        groups = emptyList(),
        sortBy = null,
        icon = null,
        attributes = emptyMap(),
    )

    private fun presentation(
        name: String,
        titleControls: List<Control> = emptyList(),
        controlRows: List<List<Control>> = emptyList(),
        icon: IconAction = IconAction.None,
    ) = DevicePresentation(
        name = name,
        displayName = name,
        type = "dummy",
        tileType = TileType.Switch,
        stateLines = listOf("on"),
        stateIcon = null,
        iconAction = icon,
        titleControls = titleControls,
        controlRows = controlRows,
        isActive = true,
    )
}
