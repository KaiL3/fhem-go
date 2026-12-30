package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import org.junit.Assert.assertEquals
import org.junit.Test

class TileOrderTest {

    private val lamp = tile("lamp")
    private val socket = tile("socket")
    private val shutter = tile("shutter")

    @Test
    fun `moves an element forwards and backwards`() {
        val list = listOf("a", "b", "c", "d")

        assertEquals(listOf("b", "c", "a", "d"), list.moved(0, 2))
        assertEquals(listOf("d", "a", "b", "c"), list.moved(3, 0))
        // Out of range, e.g. "Move earlier" on the first tile: nothing changes.
        assertEquals(list, list.moved(0, -1))
        assertEquals(list, list.moved(3, 4))
    }

    @Test
    fun `shows the tiles in the dragged order`() {
        val tiles = listOf(lamp, socket, shutter)

        assertEquals(tiles, arranged(tiles, order = null))
        assertEquals(listOf(shutter, lamp, socket), arranged(tiles, ids(shutter, lamp, socket)))
    }

    @Test
    fun `keeps new tiles and drops removed ones from the dragged order`() {
        val radio = tile("radio")

        assertEquals(listOf(socket, lamp, radio), arranged(listOf(lamp, socket, radio), ids(socket, shutter, lamp)))
    }

    @Test
    fun `switches a tile between the two sizes of its kind`() {
        assertEquals(TileSize.Wide, lamp.otherSize)
        assertEquals(TileSize.Small, lamp.copy(size = TileSize.Wide).otherSize)
        val chart = DashboardTile(id("chart"), TileContent.Chart("SVG_Climate"), TileSize.Wide)
        assertEquals(TileSize.Large, chart.otherSize)
        assertEquals(TileSize.Wide, chart.copy(size = TileSize.Large).otherSize)
    }

    @Test
    fun `shows a size the content does not have as its smallest one`() {
        assertEquals(TileSize.Small, lamp.copy(size = TileSize.Large).shownSize)
        val chart = DashboardTile(id("chart"), TileContent.Chart("SVG_Climate"), TileSize.Small)
        assertEquals(TileSize.Wide, chart.shownSize)
        assertEquals(TileSize.Large, chart.otherSize)
    }

    private fun id(value: String) = DashboardTileId(value)

    private fun ids(vararg tiles: DashboardTile) = tiles.map { it.id }

    private fun tile(name: String) = DashboardTile(id(name), TileContent.Device(name), TileSize.Small)
}
