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
    fun `finds the place among all tiles when some are not on screen`() {
        // A chart tile the screen does not show yet stays at index 1.
        val all = listOf(id("lamp"), id("chart"), id("socket"), id("shutter"))

        assertEquals(3, targetIndex(all, ids(socket, shutter, lamp), id("lamp")))
        assertEquals(0, targetIndex(all, ids(shutter, lamp, socket), id("shutter")))
        assertEquals(2, targetIndex(all, ids(lamp, socket, shutter), id("socket")))
    }

    @Test
    fun `switches a device tile between 1x1 and 2x1`() {
        assertEquals(TileSize.Wide, TileSize.Small.toggled())
        assertEquals(TileSize.Small, TileSize.Wide.toggled())
        assertEquals(TileSize.Small, TileSize.Large.toggled())
    }

    private fun id(value: String) = DashboardTileId(value)

    private fun ids(vararg tiles: DashboardTile) = tiles.map { it.id }

    private fun tile(name: String) = DashboardTile(id(name), TileContent.Device(name), TileSize.Small)
}
