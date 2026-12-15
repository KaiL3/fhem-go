package de.kail3.fhem.app.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * The app's screens. A plain back stack is enough for the few destinations of
 * the first version; it survives configuration changes and process death
 * through [Navigator.Saver].
 */
sealed interface Screen {
    /** Main destinations, shown in the navigation bar. */
    sealed interface TopLevel : Screen

    data object Rooms : TopLevel

    data object Charts : TopLevel

    data class Room(val name: String) : Screen

    data class Device(val name: String, val room: String?) : Screen

    data class Chart(val name: String) : Screen

    data object Instances : Screen

    /** Editor for an instance; a null [id] creates a new one. */
    data class InstanceEditor(val id: String?) : Screen

    data object Settings : Screen

    /** Whether the screen shows data of the active instance and must close when the instance changes. */
    val isInstanceSpecific: Boolean get() = this is Room || this is Device || this is Chart

    /** A stable string form, used as the key of the screen's saved state. */
    val key: String get() = encode(this)

    companion object {
        private const val SEPARATOR = '\u001F'

        fun encode(screen: Screen): String = when (screen) {
            Rooms -> "rooms"
            Charts -> "charts"
            is Room -> join("room", screen.name)
            is Device -> join("device", screen.name, screen.room.orEmpty())
            is Chart -> join("chart", screen.name)
            Instances -> "instances"
            is InstanceEditor -> join("instanceEditor", screen.id.orEmpty())
            Settings -> "settings"
        }

        fun decode(text: String): Screen? {
            val parts = text.split(SEPARATOR)
            return when (parts[0]) {
                "rooms" -> Rooms
                "charts" -> Charts
                "room" -> parts.getOrNull(1)?.let(::Room)
                "device" -> parts.getOrNull(1)?.let { Device(it, parts.getOrNull(2)?.ifEmpty { null }) }
                "chart" -> parts.getOrNull(1)?.let(::Chart)
                "instances" -> Instances
                "instanceEditor" -> InstanceEditor(parts.getOrNull(1)?.ifEmpty { null })
                "settings" -> Settings
                else -> null
            }
        }

        private fun join(vararg parts: String) = parts.joinToString(SEPARATOR.toString())
    }
}

/** The back stack; its first entry is always a [Screen.TopLevel]. */
@Stable
class Navigator(initial: List<Screen>) {
    val stack = mutableStateListOf<Screen>().apply {
        addAll(initial.ifEmpty { listOf(Screen.Rooms) })
        if (first() !is Screen.TopLevel) add(0, Screen.Rooms)
    }

    val current: Screen get() = stack.last()

    val topLevel: Screen.TopLevel get() = stack.first() as Screen.TopLevel

    fun push(screen: Screen) {
        if (current != screen) stack.add(screen)
    }

    /** Returns the removed screen, or null if only the top-level screen is left. */
    fun pop(): Screen? = if (stack.size > 1) stack.removeAt(stack.lastIndex) else null

    /** Shows [screen] and returns the screens that were closed. */
    fun select(screen: Screen.TopLevel): List<Screen> {
        val closed = stack.toList()
        stack.clear()
        stack.add(screen)
        return closed.filter { it != screen }
    }

    /** Closes the screens of the previous instance; returns them. */
    fun closeInstanceScreens(): List<Screen> {
        val closed = stack.filter { it.isInstanceSpecific }
        stack.removeAll { it.isInstanceSpecific }
        return closed
    }

    companion object {
        val Saver: Saver<Navigator, Any> = listSaver(
            save = { navigator -> navigator.stack.map(Screen::encode) },
            restore = { saved -> Navigator(saved.mapNotNull(Screen::decode)) },
        )
    }
}
