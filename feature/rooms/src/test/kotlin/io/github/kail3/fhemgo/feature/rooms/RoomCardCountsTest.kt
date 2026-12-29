package io.github.kail3.fhemgo.feature.rooms

import io.github.kail3.fhemgo.core.model.GroupOutline
import io.github.kail3.fhemgo.core.model.RoomOutline
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomCardCountsTest {

    @Test
    fun `counts the devices and charts of a room`() {
        val room = room(groups = listOf(GroupOutline("Lights", listOf("lamp", "ceiling"))), charts = listOf("plot"))

        assertEquals(listOf(RoomCount.Devices to 2, RoomCount.Charts to 1), room.cardCounts())
    }

    @Test
    fun `leaves out the system devices of a room with other devices`() {
        val room = room(groups = listOf(GroupOutline(null, listOf("lamp"))), system = listOf("WEB"))

        assertEquals(listOf(RoomCount.Devices to 1), room.cardCounts())
    }

    @Test
    fun `counts the system devices of a room without other devices`() {
        val room = room(system = listOf("global", "WEB", "telnetPort"))

        assertEquals(listOf(RoomCount.System to 3), room.cardCounts())
    }

    @Test
    fun `counts the charts and system devices of a room without devices`() {
        val room = room(charts = listOf("plot"), system = listOf("FileLog_temperature"))

        assertEquals(listOf(RoomCount.Charts to 1, RoomCount.System to 1), room.cardCounts())
    }

    @Test
    fun `says no devices for a room whose groups are all hidden`() {
        assertEquals(listOf(RoomCount.Devices to 0), room().cardCounts())
    }

    private fun room(
        groups: List<GroupOutline> = emptyList(),
        charts: List<String> = emptyList(),
        system: List<String> = emptyList(),
    ) = RoomOutline(name = RoomOutline.UNSORTED, groups = groups, charts = charts, system = system)
}
