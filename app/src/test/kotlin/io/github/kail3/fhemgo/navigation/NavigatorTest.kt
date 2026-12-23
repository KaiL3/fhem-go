package io.github.kail3.fhemgo.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigatorTest {

    @Test
    fun `opens the start page below the screens on top`() {
        val navigator = Navigator(listOf(Screen.Rooms, Screen.Settings, Screen.Instances))

        val replaced = navigator.replaceTopLevel(Screen.Home)

        assertEquals(listOf<Screen>(Screen.Rooms), replaced)
        assertEquals(listOf(Screen.Home, Screen.Settings, Screen.Instances), navigator.stack.toList())
        assertEquals(Screen.Home, navigator.topLevel)
    }

    @Test
    fun `keeps the start page that is already shown`() {
        val navigator = Navigator(listOf(Screen.Home, Screen.Device("Lamp", room = null)))

        assertEquals(emptyList<Screen>(), navigator.replaceTopLevel(Screen.Home))
        assertEquals(listOf(Screen.Home, Screen.Device("Lamp", room = null)), navigator.stack.toList())
    }

    @Test
    fun `restores every screen from its saved form`() {
        val screens = listOf(
            Screen.Home,
            Screen.Rooms,
            Screen.Charts,
            Screen.Room("Kitchen"),
            Screen.Device("Lamp", room = "Kitchen"),
            Screen.Device("Lamp", room = null),
            Screen.Chart("SVG_Climate"),
            Screen.Instances,
            Screen.InstanceEditor(id = null),
            Screen.InstanceEditor(id = "home"),
            Screen.Settings,
        )

        assertEquals(screens, screens.map { Screen.decode(Screen.encode(it)) })
    }
}
