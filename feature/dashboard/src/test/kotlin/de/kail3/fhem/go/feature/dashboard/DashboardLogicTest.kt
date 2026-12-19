package de.kail3.fhem.go.feature.dashboard

import de.kail3.fhem.go.core.model.Dashboard
import de.kail3.fhem.go.core.model.DashboardId
import de.kail3.fhem.go.core.model.DeviceOutline
import de.kail3.fhem.go.core.model.DevicePresentation
import de.kail3.fhem.go.core.model.IconAction
import de.kail3.fhem.go.core.model.RoomOutline
import de.kail3.fhem.go.core.model.TileSize
import de.kail3.fhem.go.core.model.TileType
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

    private fun presentation(name: String) = DevicePresentation(
        name = name,
        displayName = name,
        type = "dummy",
        tileType = TileType.Switch,
        stateLines = listOf("on"),
        stateIcon = null,
        iconAction = IconAction.None,
        titleControls = emptyList(),
        controlRows = emptyList(),
        isActive = true,
    )
}
