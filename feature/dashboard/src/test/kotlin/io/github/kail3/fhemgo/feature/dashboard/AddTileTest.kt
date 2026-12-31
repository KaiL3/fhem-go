package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.TileContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddTileTest {

    private val lamp = outline("Lamp", alias = "ceiling light", rooms = listOf("Kitchen"))
    private val socket = outline("Socket", rooms = listOf("Garden"))
    private val helper = outline("Helper", rooms = listOf(RoomOutline.HIDDEN))
    private val plot = outline("SVG_Climate", type = "SVG", alias = "Climate")
    private val all = listOf(socket, plot, helper, lamp)

    private fun names(plots: Boolean, query: String) = pickerEntries(all, plots, query).map { it.name }

    @Test
    fun `offers devices and plots apart, by display name`() {
        assertEquals(listOf("Lamp", "Socket"), names(plots = false, query = ""))
        assertEquals(listOf("SVG_Climate"), names(plots = true, query = ""))
    }

    @Test
    fun `finds devices by display name, name and room`() {
        assertEquals(listOf("Lamp"), names(plots = false, query = " Ceiling "))
        assertEquals(listOf("Lamp"), names(plots = false, query = "lam"))
        assertEquals(listOf("Socket"), names(plots = false, query = "garden"))
        // Hidden devices only on request.
        assertEquals(listOf("Helper"), names(plots = false, query = "help"))
    }

    @Test
    fun `takes only set commands, with or without a name`() {
        assertEquals(
            TileContent.Command("Evening", "set Lamp off; set Socket off", confirm = true),
            commandContent(" Evening ", " set Lamp off; set Socket off ", confirm = true),
        )
        assertEquals(
            TileContent.Command("", "set Lamp off", confirm = false),
            commandContent(" ", "set Lamp off", confirm = false),
        )
        assertNull(commandContent("Evening", "", confirm = false))
        assertNull(commandContent("Evening", "set Lamp off; shutdown", confirm = false))
    }

    @Test
    fun `names a tile after what it shows`() {
        val outlines = all.associateBy { it.name }

        assertEquals("ceiling light", TileContent.Device("Lamp").label(outlines))
        assertEquals("ceiling light: power", TileContent.Reading("Lamp", "power").label(outlines))
        assertEquals("Climate", TileContent.Chart("SVG_Climate").label(outlines))
        assertEquals("Evening", TileContent.Command("Evening", "set Lamp off", false).label(outlines))
        assertEquals("set Lamp off", TileContent.Command("", "set Lamp off", false).label(outlines))
        // Gone from FHEM: only the name is left.
        assertEquals("Renamed: power", TileContent.Reading("Renamed", "power").label(outlines))
    }

    private fun outline(
        name: String,
        type: String = "dummy",
        alias: String? = null,
        rooms: List<String> = emptyList(),
    ) = DeviceOutline(
        name = name,
        type = type,
        alias = alias,
        rooms = rooms,
        groups = emptyList(),
        sortBy = null,
        icon = null,
        attributes = emptyMap(),
    )
}
